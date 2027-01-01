package com.dreamyreader.app.data

import android.content.Context
import com.dreamyreader.app.extensions.DEFAULT_SOURCE_ID
import com.dreamyreader.app.extensions.NovelSource
import com.dreamyreader.app.extensions.SourceRegistry
import com.dreamyreader.app.extensions.remote.RemoteSourceFactory
import com.dreamyreader.app.extensions.remote.compareSemVer
import com.dreamyreader.app.extensions.store.DEFAULT_STORE_MANIFEST_URL
import com.dreamyreader.app.extensions.store.ExtensionStoreClient
import com.dreamyreader.app.extensions.store.ExtensionStoreManifest
import com.dreamyreader.app.extensions.store.StoreExtensionEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Collections
import java.util.LinkedHashMap
import java.util.UUID

const val GLOBAL_SOURCE_ID = "__global__"

class DreamyRepository(
    val sourceRegistry: SourceRegistry,
    private val store: LocalStore,
) {
    private val _activeSourceId = MutableStateFlow("")
    val activeSourceId: StateFlow<String> = _activeSourceId.asStateFlow()

    private val _sources = MutableStateFlow(sourceRegistry.allSources())
    val sources: StateFlow<List<NovelSource>> = _sources.asStateFlow()

    private val _remoteExtensionIds = MutableStateFlow<Set<String>>(emptySet())
    val remoteExtensionIds: StateFlow<Set<String>> = _remoteExtensionIds.asStateFlow()

    private val _updatingExtensionIds = MutableStateFlow<Set<String>>(emptySet())
    val updatingExtensionIds: StateFlow<Set<String>> = _updatingExtensionIds.asStateFlow()

    private val _catalog = MutableStateFlow<List<NovelSummary>>(emptyList())
    val catalog: StateFlow<List<NovelSummary>> = _catalog.asStateFlow()

    private val _schedules = MutableStateFlow<List<ScheduleEntry>>(emptyList())
    val schedules: StateFlow<List<ScheduleEntry>> = _schedules.asStateFlow()

    private val _library = MutableStateFlow<List<LibraryEntry>>(emptyList())
    val library: StateFlow<List<LibraryEntry>> = _library.asStateFlow()

    private val _blacklist = MutableStateFlow(BlacklistState())
    val blacklist: StateFlow<BlacklistState> = _blacklist.asStateFlow()

    private val _updates = MutableStateFlow<List<UpdateRecord>>(emptyList())
    val updates: StateFlow<List<UpdateRecord>> = _updates.asStateFlow()

    private val _isCatalogLoading = MutableStateFlow(false)
    val isCatalogLoading: StateFlow<Boolean> = _isCatalogLoading.asStateFlow()

    private val _isCheckingUpdates = MutableStateFlow(false)
    val isCheckingUpdates: StateFlow<Boolean> = _isCheckingUpdates.asStateFlow()

    private val _catalogError = MutableStateFlow<String?>(null)
    val catalogError: StateFlow<String?> = _catalogError.asStateFlow()

    private val _offlineCacheBytes = MutableStateFlow(0L)
    val offlineCacheBytes: StateFlow<Long> = _offlineCacheBytes.asStateFlow()

    private val _storeExtensions = MutableStateFlow<List<StoreExtensionEntry>>(emptyList())
    val storeExtensions: StateFlow<List<StoreExtensionEntry>> = _storeExtensions.asStateFlow()

    private val _isStoreLoading = MutableStateFlow(false)
    val isStoreLoading: StateFlow<Boolean> = _isStoreLoading.asStateFlow()

    private val _storeError = MutableStateFlow<String?>(null)
    val storeError: StateFlow<String?> = _storeError.asStateFlow()

    private val storeClient = ExtensionStoreClient(sourceRegistry.httpClient)

    val settingsFlow = store.settingsFlow

    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val detailCache = Collections.synchronizedMap(mutableMapOf<String, NovelDetail>())
    private val catalogBySource = Collections.synchronizedMap(mutableMapOf<String, List<NovelSummary>>())

    private val chapterMemoryCache: MutableMap<String, ChapterContent> =
        Collections.synchronizedMap(
            object : LinkedHashMap<String, ChapterContent>(8, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ChapterContent>): Boolean =
                    size > 6
            },
        )
    private val inFlightPrefetches: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    private fun entryKey(sourceId: String, slug: String): String = "$sourceId::$slug"
    private fun chapterCacheKey(sourceId: String, slug: String, index: Int): String = "$sourceId::$slug::$index"

    @Volatile
    private var initialized = false

    fun allSources(): List<NovelSource> = sourceRegistry.allSources()

    fun sourceFor(sourceId: String): NovelSource = sourceRegistry.getOrDefault(sourceId)

    fun activeSource(): NovelSource = sourceFor(_activeSourceId.value)

    suspend fun ensureInitialized() {
        if (initialized) return
        // Load persisted OTA-installed/updated extensions before selecting the active source
        val remoteDefs = store.loadRemoteExtensions()
        val activeRemoteIds = mutableSetOf<String>()
        for (def in remoteDefs) {
            val existing = sourceRegistry.getOrNull(def.id)
            if (existing == null || compareSemVer(def.version, existing.metadata.version) >= 0) {
                sourceRegistry.register(RemoteSourceFactory.create(def, sourceRegistry.httpClient))
                activeRemoteIds.add(def.id)
            }
        }
        _remoteExtensionIds.value = activeRemoteIds
        _sources.value = sourceRegistry.allSources()

        val settings = store.settingsFlow.first()
        // Fresh installs have activeSourceId = "" (no source selected).
        // Returning users automatically restore the last source (or Global Feed) they used.
        val resolvedActive = when {
            settings.activeSourceId.isBlank() -> ""
            settings.activeSourceId == GLOBAL_SOURCE_ID -> GLOBAL_SOURCE_ID
            else -> sourceRegistry.getOrNull(settings.activeSourceId)?.id ?: ""
        }
        _activeSourceId.value = resolvedActive
        when (resolvedActive) {
            GLOBAL_SOURCE_ID -> {
                _catalog.value = loadCachedGlobalCatalog()
                _schedules.value = loadCachedGlobalSchedules()
            }
            "" -> {
                _catalog.value = emptyList()
                _schedules.value = emptyList()
            }
            else -> {
                val cachedCatalog = store.loadCatalog(resolvedActive)
                catalogBySource[resolvedActive] = cachedCatalog
                _catalog.value = cachedCatalog
                _schedules.value = store.loadSchedules(resolvedActive)
            }
        }
        _library.value = store.loadLibrary()
        _blacklist.value = store.loadBlacklist()
        _updates.value = store.loadUpdates()
        _storeExtensions.value = store.loadStoreManifests().flatMap { it.extensions }.distinctBy { it.id }
        _offlineCacheBytes.value = store.offlineCacheSizeBytes()
        initialized = true
    }

    private suspend fun loadCachedGlobalCatalog(): List<NovelSummary> {
        val all = sourceRegistry.allSources()
        val merged = mutableListOf<NovelSummary>()
        for (src in all) {
            val cached = catalogBySource[src.id] ?: store.loadCatalog(src.id).also {
                catalogBySource[src.id] = it
            }
            merged.addAll(cached)
        }
        return merged.distinctBy { entryKey(it.sourceId, it.slug) }
    }

    private suspend fun loadCachedGlobalSchedules(): List<ScheduleEntry> {
        val all = sourceRegistry.allSources().filter { it.metadata.capabilities.supportsSchedules }
        val merged = mutableListOf<ScheduleEntry>()
        for (src in all) {
            merged.addAll(store.loadSchedules(src.id))
        }
        return merged
    }

    private fun currentMergedGlobalCatalog(): List<NovelSummary> =
        sourceRegistry.allSources()
            .flatMap { catalogBySource[it.id].orEmpty() }
            .distinctBy { entryKey(it.sourceId, it.slug) }

    suspend fun setActiveSource(sourceId: String) {
        ensureInitialized()
        if (sourceId == GLOBAL_SOURCE_ID) {
            if (_activeSourceId.value == GLOBAL_SOURCE_ID) return
            _activeSourceId.value = GLOBAL_SOURCE_ID
            updateSettings { it.copy(activeSourceId = GLOBAL_SOURCE_ID) }
            val cached = loadCachedGlobalCatalog()
            _catalog.value = cached
            _schedules.value = loadCachedGlobalSchedules()
            _catalogError.value = null
            // Always fetch missing sources in background; full force only if nothing is cached yet
            refreshCatalog(force = false, sourceId = GLOBAL_SOURCE_ID)
            return
        }
        val resolved = sourceRegistry.getOrDefault(sourceId)
        if (_activeSourceId.value == resolved.id) return
        _activeSourceId.value = resolved.id
        updateSettings {
            it.copy(
                activeSourceId = resolved.id,
                enabledSourceIds = it.enabledSourceIds + resolved.id,
            )
        }
        val cached = catalogBySource[resolved.id] ?: store.loadCatalog(resolved.id).also {
            catalogBySource[resolved.id] = it
        }
        _catalog.value = cached
        _schedules.value = store.loadSchedules(resolved.id)
        _catalogError.value = null
        refreshCatalog(force = cached.isEmpty(), sourceId = resolved.id)
    }

    suspend fun refreshExtensionStore(forceRepos: List<String>? = null): Result<List<StoreExtensionEntry>> {
        ensureInitialized()
        _isStoreLoading.value = true
        _storeError.value = null
        return try {
            val settings = store.settingsFlow.first()
            val repos = (forceRepos ?: settings.extensionStoreRepos).ifEmpty {
                listOf(DEFAULT_STORE_MANIFEST_URL)
            }
            val manifests = mutableListOf<ExtensionStoreManifest>()
            var lastErr: Exception? = null
            for (repoUrl in repos) {
                try {
                    manifests.add(storeClient.fetchManifest(repoUrl))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastErr = e
                }
            }
            if (manifests.isEmpty() && lastErr != null) {
                throw lastErr
            }
            store.saveStoreManifests(manifests)
            val merged = manifests.flatMap { it.extensions }.distinctBy { it.id }
            _storeExtensions.value = merged
            Result.success(merged)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _storeError.value = e.message ?: "Failed to load extension store"
            Result.failure(e)
        } finally {
            _isStoreLoading.value = false
        }
    }

    suspend fun addStoreRepoUrl(url: String) {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return
        updateSettings { current ->
            if (current.extensionStoreRepos.contains(trimmed)) current
            else current.copy(extensionStoreRepos = current.extensionStoreRepos + trimmed)
        }
        refreshExtensionStore()
    }

    /**
     * Downloads an extension JSON schema from the store, persists it locally, and
     * hot-registers it in [SourceRegistry] immediately — zero APK reinstall needed!
     */
    suspend fun installOrUpdateExtension(entry: StoreExtensionEntry): Result<NovelSource> {
        val schemaUrl = entry.schemaUrl
            ?: return Result.failure(IllegalStateException("This extension has no OTA schema URL yet."))
        _updatingExtensionIds.value = _updatingExtensionIds.value + entry.id
        return try {
            val def = storeClient.fetchExtensionDef(schemaUrl)
            store.saveRemoteExtension(def)
            val liveSource = RemoteSourceFactory.create(def, sourceRegistry.httpClient)
            sourceRegistry.register(liveSource)
            _remoteExtensionIds.value = _remoteExtensionIds.value + def.id
            _sources.value = sourceRegistry.allSources()
            // Clear stale detail cache for this source so updated field mappings take effect immediately
            detailCache.keys.removeAll { it.startsWith("${def.id}::") }
            updateSettings { it.copy(enabledSourceIds = it.enabledSourceIds + def.id) }
            Result.success(liveSource)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            _updatingExtensionIds.value = _updatingExtensionIds.value - entry.id
        }
    }

    /** Reverts a built-in source to its compiled version, or removes a pure remote extension. */
    suspend fun removeOrRevertExtension(sourceId: String): Boolean {
        store.deleteRemoteExtension(sourceId)
        _remoteExtensionIds.value = _remoteExtensionIds.value - sourceId
        val wasBuiltin = sourceRegistry.isBuiltin(sourceId)
        sourceRegistry.revertOrRemove(sourceId)
        val remaining = sourceRegistry.allSources()
        _sources.value = remaining
        detailCache.keys.removeAll { it.startsWith("$sourceId::") }
        if (!wasBuiltin && _activeSourceId.value == sourceId && remaining.isNotEmpty()) {
            setActiveSource(remaining.first().id)
        }
        return wasBuiltin
    }

    suspend fun removeStoreRepoUrl(url: String) {
        updateSettings { current ->
            val next = current.extensionStoreRepos.filterNot { it == url }
            current.copy(extensionStoreRepos = next.ifEmpty { listOf(DEFAULT_STORE_MANIFEST_URL) })
        }
        refreshExtensionStore()
    }

    suspend fun setSourceEnabled(sourceId: String, enabled: Boolean) {
        ensureInitialized()
        updateSettings { current ->
            val next = current.enabledSourceIds.toMutableSet()
            if (enabled) next.add(sourceId) else next.remove(sourceId)
            if (next.isEmpty()) next.add(current.activeSourceId)
            current.copy(enabledSourceIds = next)
        }
    }

    suspend fun refreshCatalog(
        force: Boolean = false,
        sourceId: String = _activeSourceId.value,
    ): Result<List<NovelSummary>> {
        ensureInitialized()
        if (sourceId.isBlank()) {
            _catalog.value = emptyList()
            _catalogError.value = null
            return Result.success(emptyList())
        }
        if (sourceId == GLOBAL_SOURCE_ID) {
            return refreshGlobalCatalog(force = force)
        }
        val source = sourceFor(sourceId)
        val existing = catalogBySource[source.id].orEmpty()
        if (!force && existing.isNotEmpty() && _catalogError.value == null) {
            if (source.id == _activeSourceId.value) _catalog.value = existing
            return Result.success(existing)
        }
        if (source.id == _activeSourceId.value) {
            _isCatalogLoading.value = true
            _catalogError.value = null
        }
        return try {
            val fresh = source.fetchCatalog()
            catalogBySource[source.id] = fresh
            store.saveCatalog(fresh, source.id)
            if (source.id == _activeSourceId.value) {
                _catalog.value = fresh
            }
            Result.success(fresh)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (source.id == _activeSourceId.value) {
                _catalogError.value = e.message ?: "Failed to load catalog from ${source.name}"
            }
            Result.failure(e)
        } finally {
            if (source.id == _activeSourceId.value) {
                _isCatalogLoading.value = false
            }
        }
    }

    private suspend fun refreshGlobalCatalog(force: Boolean): Result<List<NovelSummary>> = coroutineScope {
        val all = sourceRegistry.allSources()
        if (all.isEmpty()) {
            _catalog.value = emptyList()
            _catalogError.value = "No sources installed yet"
            return@coroutineScope Result.success(emptyList())
        }

        // Only refresh sources that are empty (when !force) or all sources (when force)
        val targets = if (force) {
            all
        } else {
            all.filter { catalogBySource[it.id].isNullOrEmpty() }
        }
        if (targets.isEmpty()) {
            val merged = currentMergedGlobalCatalog()
            if (_activeSourceId.value == GLOBAL_SOURCE_ID) _catalog.value = merged
            return@coroutineScope Result.success(merged)
        }

        if (_activeSourceId.value == GLOBAL_SOURCE_ID) {
            _isCatalogLoading.value = true
            _catalogError.value = null
        }

        return@coroutineScope try {
            val failures = Collections.synchronizedList(mutableListOf<String>())
            targets.map { src ->
                async {
                    try {
                        val fresh = src.fetchCatalog()
                        catalogBySource[src.id] = fresh
                        store.saveCatalog(fresh, src.id)
                        if (_activeSourceId.value == GLOBAL_SOURCE_ID) {
                            _catalog.value = currentMergedGlobalCatalog()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failures.add("${src.name}: ${e.message ?: "failed"}")
                    }
                }
            }.awaitAll()

            val merged = currentMergedGlobalCatalog()
            if (_activeSourceId.value == GLOBAL_SOURCE_ID) {
                _catalog.value = merged
                _catalogError.value = if (failures.isNotEmpty() && merged.isEmpty()) {
                    failures.joinToString("\n")
                } else if (failures.isNotEmpty()) {
                    "Partial refresh (${failures.size} source failed)"
                } else {
                    null
                }
            }
            if (merged.isEmpty() && failures.isNotEmpty()) {
                Result.failure(Exception(failures.joinToString("; ")))
            } else {
                Result.success(merged)
            }
        } finally {
            if (_activeSourceId.value == GLOBAL_SOURCE_ID) {
                _isCatalogLoading.value = false
            }
        }
    }

    suspend fun refreshSchedules(
        force: Boolean = false,
        sourceId: String = _activeSourceId.value,
    ): Result<List<ScheduleEntry>> {
        ensureInitialized()
        if (sourceId.isBlank()) {
            _schedules.value = emptyList()
            return Result.success(emptyList())
        }
        if (sourceId == GLOBAL_SOURCE_ID) {
            return coroutineScope {
                val schedSources = sourceRegistry.allSources().filter { it.metadata.capabilities.supportsSchedules }
                val lists = schedSources.map { src ->
                    async {
                        try {
                            val fresh = src.fetchSchedules()
                            val catalogBySlug = catalogBySource[src.id].orEmpty().associateBy { it.slug }
                            val enriched = fresh.map { entry ->
                                if (entry.coverUrl != null) entry
                                else entry.copy(coverUrl = catalogBySlug[entry.slug]?.bestImageUrl)
                            }
                            store.saveSchedules(enriched, src.id)
                            enriched
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            store.loadSchedules(src.id)
                        }
                    }
                }.awaitAll()
                val merged = lists.flatten()
                if (_activeSourceId.value == GLOBAL_SOURCE_ID) {
                    _schedules.value = merged
                }
                Result.success(merged)
            }
        }
        val source = sourceFor(sourceId)
        if (!source.metadata.capabilities.supportsSchedules) {
            if (source.id == _activeSourceId.value) _schedules.value = emptyList()
            return Result.success(emptyList())
        }
        if (!force && _schedules.value.isNotEmpty() && source.id == _activeSourceId.value) {
            return Result.success(_schedules.value)
        }
        return try {
            val fresh = source.fetchSchedules()
            val catalogBySlug = catalogBySource[source.id].orEmpty().associateBy { it.slug }
            val enriched = fresh.map { entry ->
                if (entry.coverUrl != null) entry
                else entry.copy(coverUrl = catalogBySlug[entry.slug]?.bestImageUrl)
            }
            store.saveSchedules(enriched, source.id)
            if (source.id == _activeSourceId.value) {
                _schedules.value = enriched
            }
            Result.success(enriched)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getNovelDetail(
        slug: String,
        forceRefresh: Boolean = false,
        sourceId: String = _activeSourceId.value,
    ): Result<NovelDetail> {
        ensureInitialized()
        val source = sourceFor(sourceId)
        val cacheKey = entryKey(source.id, slug)
        if (!forceRefresh) {
            detailCache[cacheKey]?.let { return Result.success(it) }
        }
        return try {
            val detail = source.fetchNovelDetail(slug)
            detailCache[cacheKey] = detail
            val freeCount = detail.chapters.count { ch -> ch.free }
            // Enrich cached catalog summary with real chapter counts (crucial for sources
            // like Konkon whose bulk catalog endpoint omits chapter counts).
            catalogBySource[source.id]?.let { existingList ->
                val patched = existingList.map { summary ->
                    if (summary.slug == slug) {
                        summary.copy(
                            totalChapters = maxOf(summary.totalChapters, detail.totalChapters),
                            latestFreeChapter = freeCount,
                        )
                    } else {
                        summary
                    }
                }
                catalogBySource[source.id] = patched
                if (source.id == _activeSourceId.value) {
                    _catalog.value = patched
                }
            }
            _library.value.firstOrNull { it.sourceId == source.id && it.slug == slug }?.let {
                updateLibraryEntry(source.id, slug) { current ->
                    current.copy(
                        coverUrl = detail.coverUrl ?: current.coverUrl,
                        lastKnownTotalChapters = maxOf(current.lastKnownTotalChapters, detail.totalChapters),
                        lastKnownFreeChapters = maxOf(current.lastKnownFreeChapters, freeCount),
                    )
                }
            }
            Result.success(detail)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getChapter(
        slug: String,
        index: Int,
        preferOffline: Boolean = false,
        sourceId: String = _activeSourceId.value,
    ): Result<ChapterContent> {
        ensureInitialized()
        val source = sourceFor(sourceId)
        val key = chapterCacheKey(source.id, slug, index)
        chapterMemoryCache[key]?.let { return Result.success(it) }
        if (preferOffline) {
            store.loadOfflineChapter(source.id, slug, index)?.let {
                chapterMemoryCache[key] = it
                return Result.success(it)
            }
        }
        return try {
            val chapter = source.fetchChapter(slug, index)
            if (chapter.free && chapter.hasAccess && chapter.content.isNotBlank()) {
                chapterMemoryCache[key] = chapter
                bgScope.launch {
                    val settings = store.settingsFlow.first()
                    if (settings.autoCacheReadChapters) {
                        store.saveOfflineChapter(chapter)
                    }
                }
            }
            Result.success(chapter)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            store.loadOfflineChapter(source.id, slug, index)?.let {
                chapterMemoryCache[key] = it
                return Result.success(it)
            }
            Result.failure(e)
        }
    }

    fun prefetchChapter(slug: String, index: Int, sourceId: String = _activeSourceId.value) {
        val source = sourceFor(sourceId)
        val key = chapterCacheKey(source.id, slug, index)
        if (chapterMemoryCache.containsKey(key)) return
        if (!inFlightPrefetches.add(key)) return
        bgScope.launch {
            try {
                val chapter = source.fetchChapter(slug, index)
                if (chapter.free && chapter.hasAccess && chapter.content.isNotBlank()) {
                    chapterMemoryCache[key] = chapter
                    val settings = store.settingsFlow.first()
                    if (settings.autoCacheReadChapters) {
                        store.saveOfflineChapter(chapter)
                    }
                }
            } catch (_: Exception) {
                // Best-effort prefetch
            } finally {
                inFlightPrefetches.remove(key)
            }
        }
    }

    suspend fun downloadChapter(
        slug: String,
        index: Int,
        sourceId: String = _activeSourceId.value,
    ): Result<ChapterContent> {
        val source = sourceFor(sourceId)
        return try {
            val ch = source.fetchChapter(slug, index)
            if (ch.free && ch.hasAccess && ch.content.isNotBlank()) {
                store.saveOfflineChapter(ch)
                _offlineCacheBytes.value = store.offlineCacheSizeBytes()
                Result.success(ch)
            } else {
                Result.failure(IllegalStateException("Premium or locked chapter cannot be cached offline"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun offlineChapterIndices(slug: String, sourceId: String = _activeSourceId.value): Set<Int> =
        store.offlineChapterIndices(sourceId, slug)

    suspend fun refreshOfflineCacheSize() {
        _offlineCacheBytes.value = store.offlineCacheSizeBytes()
    }

    suspend fun clearOfflineCache() {
        store.clearAllOfflineChapters()
        _offlineCacheBytes.value = 0L
    }

    fun splitParagraphs(content: String, sourceId: String = _activeSourceId.value): List<String> =
        sourceFor(sourceId).splitParagraphs(content)

    // --- Library Management ---

    fun isInLibrary(slug: String, sourceId: String = _activeSourceId.value): Boolean =
        _library.value.any { it.sourceId == sourceId && it.slug == slug }

    suspend fun addToLibrary(
        novel: NovelSummary,
        category: LibraryCategory = LibraryCategory.READING,
    ) {
        ensureInitialized()
        val existing = _library.value.firstOrNull { it.sourceId == novel.sourceId && it.slug == novel.slug }
        if (existing != null) {
            updateLibraryEntry(novel.sourceId, novel.slug) { it.copy(category = category) }
            return
        }
        val entry = LibraryEntry(
            slug = novel.slug,
            title = novel.title,
            sourceId = novel.sourceId,
            author = novel.author,
            coverUrl = novel.coverUrl,
            squareUrl = novel.squareUrl,
            category = category,
            notifyUpdates = true,
            lastKnownTotalChapters = novel.totalChapters,
            lastKnownFreeChapters = novel.latestFreeChapter,
            latestReleaseIso = novel.latestRelease,
        )
        val updated = listOf(entry) + _library.value
        _library.value = updated
        store.saveLibrary(updated)
    }

    suspend fun addDetailToLibrary(
        detail: NovelDetail,
        category: LibraryCategory = LibraryCategory.READING,
    ) {
        val summary = catalogBySource[detail.sourceId].orEmpty().firstOrNull { it.slug == detail.slug }
        if (summary != null) {
            addToLibrary(summary, category)
        } else {
            addToLibrary(
                NovelSummary(
                    id = detail.id,
                    title = detail.title,
                    slug = detail.slug,
                    sourceId = detail.sourceId,
                    shortSynopsis = detail.shortSynopsis,
                    author = detail.author,
                    genres = detail.genres,
                    tags = detail.tags,
                    totalChapters = detail.totalChapters,
                    latestFreeChapter = detail.chapters.count { it.free },
                    completed = detail.completed,
                    coverUrl = detail.coverUrl,
                ),
                category,
            )
        }
    }

    suspend fun removeFromLibrary(slug: String, sourceId: String = _activeSourceId.value) {
        ensureInitialized()
        val updated = _library.value.filterNot { it.sourceId == sourceId && it.slug == slug }
        _library.value = updated
        store.saveLibrary(updated)
    }

    suspend fun updateLibraryEntry(
        sourceId: String,
        slug: String,
        transform: (LibraryEntry) -> LibraryEntry,
    ) {
        ensureInitialized()
        val updated = _library.value.map {
            if (it.sourceId == sourceId && it.slug == slug) transform(it) else it
        }
        _library.value = updated
        store.saveLibrary(updated)
    }

    suspend fun toggleNovelNotifications(slug: String, sourceId: String = _activeSourceId.value) {
        updateLibraryEntry(sourceId, slug) { it.copy(notifyUpdates = !it.notifyUpdates) }
    }

    suspend fun setLibraryCategory(
        slug: String,
        category: LibraryCategory,
        sourceId: String = _activeSourceId.value,
    ) {
        updateLibraryEntry(sourceId, slug) { it.copy(category = category) }
    }

    suspend fun markNovelUpdatesSeen(slug: String, sourceId: String = _activeSourceId.value) {
        updateLibraryEntry(sourceId, slug) { it.copy(unreadUpdateCount = 0) }
        val newUpdates = _updates.value.map {
            if (it.sourceId == sourceId && it.slug == slug) it.copy(isRead = true) else it
        }
        _updates.value = newUpdates
        store.saveUpdates(newUpdates)
    }

    suspend fun markAllUpdatesRead() {
        val newLib = _library.value.map { it.copy(unreadUpdateCount = 0) }
        _library.value = newLib
        store.saveLibrary(newLib)
        val newUpdates = _updates.value.map { it.copy(isRead = true) }
        _updates.value = newUpdates
        store.saveUpdates(newUpdates)
    }

    suspend fun recordChapterRead(
        slug: String,
        chapterIndex: Int,
        chapterTitle: String,
        scrollProgress: Float = 0f,
        sourceId: String = _activeSourceId.value,
    ) {
        if (!isInLibrary(slug, sourceId)) return
        updateLibraryEntry(sourceId, slug) { current ->
            current.copy(
                lastReadChapterIndex = chapterIndex,
                lastReadChapterTitle = chapterTitle,
                lastReadScrollProgress = scrollProgress.coerceIn(0f, 1f),
                lastReadAt = System.currentTimeMillis(),
                readChapters = current.readChapters + chapterIndex,
                unreadUpdateCount = 0,
            )
        }
    }

    fun recordChapterReadAsync(
        slug: String,
        chapterIndex: Int,
        chapterTitle: String,
        scrollProgress: Float = 0f,
        sourceId: String = _activeSourceId.value,
    ) {
        bgScope.launch {
            recordChapterRead(slug, chapterIndex, chapterTitle, scrollProgress, sourceId)
        }
    }

    suspend fun markChaptersRead(detail: NovelDetail, indices: Set<Int>): Boolean {
        if (indices.isEmpty()) return false
        ensureInitialized()
        var autoAdded = false
        if (!isInLibrary(detail.slug, detail.sourceId)) {
            addDetailToLibrary(detail, LibraryCategory.READING)
            autoAdded = true
        }
        val highestNew = indices.maxOrNull()
        val highestTitle = highestNew?.let { idx ->
            detail.chapters.firstOrNull { it.index == idx }?.title
        }
        val latestKnown = detail.chapters.filter { it.free }.maxOfOrNull { it.index }
            ?: detail.chapters.count { it.free }
        updateLibraryEntry(detail.sourceId, detail.slug) { current ->
            val currentLast = current.lastReadChapterIndex ?: -1
            val nextLast = if (highestNew != null && highestNew >= currentLast) highestNew else current.lastReadChapterIndex
            val nextTitle = if (highestNew != null && highestNew >= currentLast) highestTitle ?: current.lastReadChapterTitle else current.lastReadChapterTitle
            val updatedRead = current.readChapters + indices
            val clearedUpdates = if (indices.contains(latestKnown)) 0 else current.unreadUpdateCount
            current.copy(
                readChapters = updatedRead,
                lastReadChapterIndex = nextLast,
                lastReadChapterTitle = nextTitle,
                lastReadAt = if (nextLast == highestNew) System.currentTimeMillis() else current.lastReadAt,
                unreadUpdateCount = clearedUpdates,
            )
        }
        return autoAdded
    }

    suspend fun markChaptersUnread(
        slug: String,
        indices: Set<Int>,
        sourceId: String = _activeSourceId.value,
    ) {
        if (indices.isEmpty() || !isInLibrary(slug, sourceId)) return
        updateLibraryEntry(sourceId, slug) { current ->
            val remaining = current.readChapters - indices
            val nextLast = if (current.lastReadChapterIndex in indices) {
                remaining.maxOrNull()
            } else {
                current.lastReadChapterIndex
            }
            current.copy(
                readChapters = remaining,
                lastReadChapterIndex = nextLast,
            )
        }
    }

    suspend fun toggleBookmarkChapter(
        slug: String,
        chapterIndex: Int,
        sourceId: String = _activeSourceId.value,
    ) {
        if (!isInLibrary(slug, sourceId)) return
        updateLibraryEntry(sourceId, slug) { current ->
            val set = current.bookmarkedChapters.toMutableSet()
            if (!set.add(chapterIndex)) set.remove(chapterIndex)
            current.copy(bookmarkedChapters = set)
        }
    }

    // --- Blacklist Management ---

    suspend fun updateBlacklist(transform: (BlacklistState) -> BlacklistState) {
        ensureInitialized()
        val next = transform(_blacklist.value)
        _blacklist.value = next
        store.saveBlacklist(next)
    }

    suspend fun toggleBlacklistTag(tag: String) = updateBlacklist { s ->
        val next = s.tags.toMutableSet()
        if (!next.add(tag)) next.remove(tag)
        s.copy(tags = next)
    }

    suspend fun toggleBlacklistGenre(genre: String) = updateBlacklist { s ->
        val next = s.genres.toMutableSet()
        if (!next.add(genre)) next.remove(genre)
        s.copy(genres = next)
    }

    suspend fun toggleBlacklistAuthor(author: String) = updateBlacklist { s ->
        if (author.isBlank()) return@updateBlacklist s
        val next = s.authors.toMutableSet()
        if (!next.add(author)) next.remove(author)
        s.copy(authors = next)
    }

    suspend fun toggleBlacklistNovel(slug: String) = updateBlacklist { s ->
        val next = s.novelSlugs.toMutableSet()
        if (!next.add(slug)) next.remove(slug)
        s.copy(novelSlugs = next)
    }

    suspend fun setBlacklistMode(mode: BlacklistMode) = updateBlacklist { it.copy(mode = mode) }

    suspend fun clearBlacklist() = updateBlacklist { BlacklistState(mode = it.mode) }

    // --- Settings ---

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val current = store.settingsFlow.first()
        store.saveSettings(transform(current))
    }

    // --- Multi-Source Free-Only Update Checker ---

    suspend fun checkForLibraryUpdates(): Result<List<UpdateRecord>> {
        ensureInitialized()
        val libSnapshot = _library.value
        if (libSnapshot.isEmpty()) {
            updateSettings { it.copy(lastUpdateCheckMs = System.currentTimeMillis()) }
            return Result.success(emptyList())
        }
        _isCheckingUpdates.value = true
        return try {
            val settings = store.settingsFlow.first()
            val bySource = libSnapshot.groupBy { it.sourceId }
            val remoteByKey = mutableMapOf<String, NovelSummary>()
            var lastError: Exception? = null
            var succeededAny = false

            for ((srcId, _) in bySource) {
                if (srcId !in settings.enabledSourceIds && srcId != settings.activeSourceId) continue
                val source = sourceRegistry.getOrNull(srcId) ?: continue
                try {
                    val freshCatalog = source.fetchCatalog()
                    succeededAny = true
                    catalogBySource[source.id] = freshCatalog
                    store.saveCatalog(freshCatalog, source.id)
                    if (source.id == _activeSourceId.value) {
                        _catalog.value = freshCatalog
                    }
                    freshCatalog.forEach { remoteByKey[entryKey(source.id, it.slug)] = it }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                }
            }

            if (!succeededAny && lastError != null) {
                throw lastError
            }

            val detected = mutableListOf<UpdateRecord>()
            val updatedLib = libSnapshot.map { entry ->
                var remote = remoteByKey[entryKey(entry.sourceId, entry.slug)] ?: return@map entry
                // Sources whose bulk catalog omits chapter counts (e.g. Konkon)
                // require a per-novel detail fetch for saved library stories.
                if (remote.latestFreeChapter == 0 && remote.totalChapters == 0) {
                    val detail = sourceRegistry.getOrNull(entry.sourceId)?.let { src ->
                        try {
                            src.fetchNovelDetail(entry.slug)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                    }
                    if (detail != null) {
                        val freeCount = detail.chapters.count { it.free }
                        remote = remote.copy(
                            totalChapters = detail.totalChapters,
                            latestFreeChapter = freeCount,
                        )
                    } else {
                        return@map entry
                    }
                }
                val newTotal = remote.totalChapters
                val newFree = remote.latestFreeChapter
                val freeDelta = newFree - entry.lastKnownFreeChapters
                // Only alert/notify when a NEW FREE chapter is released.
                if (freeDelta > 0) {
                    val rec = UpdateRecord(
                        id = UUID.randomUUID().toString(),
                        slug = entry.slug,
                        novelTitle = remote.title,
                        sourceId = entry.sourceId,
                        coverUrl = remote.bestImageUrl ?: entry.bestImageUrl,
                        newChaptersCount = freeDelta,
                        newFreeChaptersCount = freeDelta,
                        newTotalChapters = newTotal,
                        newFreeChapters = newFree,
                        detectedAt = System.currentTimeMillis(),
                        isRead = false,
                    )
                    if (entry.notifyUpdates) {
                        detected.add(rec)
                    }
                    entry.copy(
                        title = remote.title,
                        coverUrl = remote.coverUrl ?: entry.coverUrl,
                        squareUrl = remote.squareUrl ?: entry.squareUrl,
                        lastKnownTotalChapters = maxOf(entry.lastKnownTotalChapters, newTotal),
                        lastKnownFreeChapters = maxOf(entry.lastKnownFreeChapters, newFree),
                        unreadUpdateCount = entry.unreadUpdateCount + freeDelta,
                        latestReleaseIso = remote.latestRelease ?: entry.latestReleaseIso,
                    )
                } else {
                    entry.copy(
                        coverUrl = remote.coverUrl ?: entry.coverUrl,
                        squareUrl = remote.squareUrl ?: entry.squareUrl,
                        lastKnownTotalChapters = maxOf(entry.lastKnownTotalChapters, newTotal),
                        lastKnownFreeChapters = maxOf(entry.lastKnownFreeChapters, newFree),
                        latestReleaseIso = remote.latestRelease ?: entry.latestReleaseIso,
                    )
                }
            }

            _library.value = updatedLib
            store.saveLibrary(updatedLib)

            if (detected.isNotEmpty()) {
                val merged = (detected + _updates.value).take(100)
                _updates.value = merged
                store.saveUpdates(merged)
            }
            updateSettings { it.copy(lastUpdateCheckMs = System.currentTimeMillis()) }
            Result.success(detected)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            _isCheckingUpdates.value = false
        }
    }

    suspend fun triggerTestUpdateNotification(context: Context): UpdateRecord {
        ensureInitialized()
        val sample = _library.value.firstOrNull()
        val record = if (sample != null) {
            UpdateRecord(
                id = UUID.randomUUID().toString(),
                slug = sample.slug,
                novelTitle = sample.title,
                sourceId = sample.sourceId,
                coverUrl = sample.bestImageUrl,
                newChaptersCount = 1,
                newFreeChaptersCount = 1,
                newTotalChapters = sample.lastKnownTotalChapters + 1,
                newFreeChapters = sample.lastKnownFreeChapters + 1,
                detectedAt = System.currentTimeMillis(),
                isRead = false,
                isSimulated = true,
            )
        } else {
            val first = _catalog.value.firstOrNull()
            UpdateRecord(
                id = UUID.randomUUID().toString(),
                slug = first?.slug ?: "9yutrsa",
                novelTitle = first?.title ?: "93 Years Until the Rescue Ship Arrives",
                sourceId = first?.sourceId ?: _activeSourceId.value,
                coverUrl = first?.bestImageUrl,
                newChaptersCount = 2,
                newFreeChaptersCount = 2,
                newTotalChapters = (first?.totalChapters ?: 241) + 2,
                newFreeChapters = (first?.latestFreeChapter ?: 241) + 2,
                detectedAt = System.currentTimeMillis(),
                isRead = false,
                isSimulated = true,
            )
        }
        UpdateNotificationHelper.showUpdateNotifications(context, listOf(record))
        val merged = (listOf(record) + _updates.value).take(100)
        _updates.value = merged
        store.saveUpdates(merged)
        return record
    }

    // --- Backup / Restore ---

    fun exportBackupJson(): String = store.exportBackupJson(_library.value, _blacklist.value)

    suspend fun importBackupJson(raw: String): Result<Int> = try {
        val backup = store.parseBackupJson(raw)
        val mergedLib = (backup.library + _library.value).distinctBy { it.key }
        _library.value = mergedLib
        store.saveLibrary(mergedLib)
        val mergedBl = _blacklist.value.let { current ->
            current.copy(
                tags = current.tags + backup.blacklist.tags,
                genres = current.genres + backup.blacklist.genres,
                authors = current.authors + backup.blacklist.authors,
                novelSlugs = current.novelSlugs + backup.blacklist.novelSlugs,
                mode = backup.blacklist.mode,
            )
        }
        _blacklist.value = mergedBl
        store.saveBlacklist(mergedBl)
        Result.success(backup.library.size)
    } catch (e: Exception) {
        Result.failure(e)
    }

    // --- Pure Filtering & Sorting Helper ---

    fun filterCatalog(
        source: List<NovelSummary>,
        query: String,
        filters: TagFilterState,
        blacklist: BlacklistState,
    ): List<FilteredNovelItem> {
        val q = query.trim().lowercase()
        val result = ArrayList<FilteredNovelItem>(source.size)
        for (novel in source) {
            if (q.isNotEmpty()) {
                val matchesQuery = novel.title.lowercase().contains(q) ||
                    novel.author.lowercase().contains(q) ||
                    novel.shortSynopsis.lowercase().contains(q) ||
                    novel.genres.any { it.lowercase().contains(q) } ||
                    novel.tags.any { it.lowercase().contains(q) }
                if (!matchesQuery) continue
            }
            when (filters.statusFilter) {
                StatusFilter.ONGOING -> if (novel.completed) continue
                StatusFilter.COMPLETED -> if (!novel.completed) continue
                StatusFilter.ALL -> Unit
            }
            if (filters.commissionOnly && !novel.dreamyCommission) continue
            if (filters.freeOnly && novel.numberPremiumChapters > 0) continue
            if (filters.minChapters > 0 && novel.latestFreeChapter < filters.minChapters) continue

            if (filters.includedGenres.isNotEmpty()) {
                val match = if (filters.matchAllTags) {
                    filters.includedGenres.all { g -> novel.genres.any { it.equals(g, true) } }
                } else {
                    filters.includedGenres.any { g -> novel.genres.any { it.equals(g, true) } }
                }
                if (!match) continue
            }
            if (filters.excludedGenres.isNotEmpty()) {
                if (filters.excludedGenres.any { g -> novel.genres.any { it.equals(g, true) } }) continue
            }

            if (filters.includedTags.isNotEmpty()) {
                val match = if (filters.matchAllTags) {
                    filters.includedTags.all { t -> novel.tags.any { it.equals(t, true) } }
                } else {
                    filters.includedTags.any { t -> novel.tags.any { it.equals(t, true) } }
                }
                if (!match) continue
            }
            if (filters.excludedTags.isNotEmpty()) {
                if (filters.excludedTags.any { t -> novel.tags.any { it.equals(t, true) } }) continue
            }

            val reason = blacklist.matchReason(novel)
            if (reason != null && blacklist.mode == BlacklistMode.HIDE) {
                continue
            }
            result.add(FilteredNovelItem(novel = novel, blacklistReason = reason))
        }

        val comparator: Comparator<FilteredNovelItem> = when (filters.sortOption) {
            SortOption.LATEST_RELEASE -> compareByDescending<FilteredNovelItem> {
                it.novel.latestRelease ?: it.novel.lastUpdatedAt ?: ""
            }.thenByDescending { it.novel.viewCount }
            SortOption.POPULAR -> compareByDescending { it.novel.viewCount }
            SortOption.MOST_CHAPTERS -> compareByDescending { it.novel.latestFreeChapter }
            SortOption.NEWEST -> compareByDescending { it.novel.createdAt ?: "" }
            SortOption.TITLE_AZ -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.novel.title }
        }
        return result.sortedWith(comparator)
    }

    fun countBlacklisted(source: List<NovelSummary>, blacklist: BlacklistState): Int =
        source.count { blacklist.matchReason(it) != null }

    fun novelWebUrl(slug: String, sourceId: String = _activeSourceId.value): String =
        sourceFor(sourceId).novelWebUrl(slug)

    fun chapterWebUrl(slug: String, index: Int, sourceId: String = _activeSourceId.value): String =
        sourceFor(sourceId).chapterWebUrl(slug, index)
}
