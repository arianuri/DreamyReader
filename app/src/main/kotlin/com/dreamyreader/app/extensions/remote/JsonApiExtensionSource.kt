package com.dreamyreader.app.extensions.remote

import com.dreamyreader.app.data.ChapterContent
import com.dreamyreader.app.data.ChapterInfo
import com.dreamyreader.app.data.ChapterNavRef
import com.dreamyreader.app.data.NovelDetail
import com.dreamyreader.app.data.NovelSummary
import com.dreamyreader.app.extensions.NovelSource
import com.dreamyreader.app.extensions.SourceCapabilities
import com.dreamyreader.app.extensions.SourceMetadata
import com.dreamyreader.app.extensions.konkon.KonkonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.Collections

/**
 * Generic, data-driven [NovelSource] powered by a remotely updatable
 * [RemoteExtensionDef] JSON manifest (`type = "json_api"`).
 *
 * Allows updating API endpoints, headers, field mappings, pagination, or
 * adding brand-new REST-based novel sites purely from GitHub — no APK update required!
 */
class JsonApiExtensionSource(
    val definition: RemoteExtensionDef,
    private val okHttpClient: OkHttpClient,
) : NovelSource {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private data class CachedChapterRef(
        val id: Long,
        val index: Int,
        val slug: String,
        val title: String,
        val free: Boolean,
    )

    private val chapterMetaCache = Collections.synchronizedMap(
        mutableMapOf<String, Map<Int, CachedChapterRef>>(),
    )

    private val parsedIconColor: Long = try {
        val clean = definition.iconColor.trim().removePrefix("#")
        when (clean.length) {
            6 -> ("FF$clean").toLong(16)
            8 -> clean.toLong(16)
            else -> 0xFF2E9E6B
        }
    } catch (_: Exception) {
        0xFF2E9E6B
    }

    override val metadata = SourceMetadata(
        id = definition.id,
        name = definition.name,
        baseUrl = definition.baseUrl,
        version = definition.version,
        language = definition.language,
        description = definition.description,
        iconColorArgb = parsedIconColor,
        capabilities = SourceCapabilities(
            supportsSchedules = definition.capabilities.schedules,
            supportsIllustrations = definition.capabilities.illustrations,
            supportsThemeColors = definition.capabilities.themeColors,
            supportsRecommendations = definition.capabilities.recommendations,
            supportsCommissions = definition.capabilities.commissions,
            supportsFreeOnlyUpdates = definition.capabilities.freeOnlyUpdates,
        ),
    )

    private suspend fun getJson(url: String): String = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", definition.userAgent)
            .header("Accept", "application/json")
        definition.headers.forEach { (k, v) -> builder.header(k, v) }
        okHttpClient.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("${definition.name} returned HTTP ${response.code} for $url")
            }
            response.body.string()
        }
    }

    private fun resolveUrl(templateOrPath: String, vars: Map<String, String> = emptyMap()): String {
        var out = templateOrPath
        vars.forEach { (k, v) -> out = out.replace("{$k}", v) }
        return if (out.startsWith("http://") || out.startsWith("https://")) {
            out
        } else {
            val base = definition.apiBaseUrl.ifBlank { definition.baseUrl }.trimEnd('/')
            "$base/${out.trimStart('/')}"
        }
    }

    private fun formatMediaUrl(key: String?, template: String, width: Int): String? {
        if (key.isNullOrBlank() || key == "null") return null
        if (key.startsWith("http://") || key.startsWith("https://")) return key
        if (template.isBlank()) return null
        val b64 = Base64.getEncoder()
            .withoutPadding()
            .encodeToString(key.toByteArray(StandardCharsets.UTF_8))
        return template
            .replace("{key_b64}", b64)
            .replace("{key}", key)
            .replace("{width}", width.toString())
    }

    override suspend fun fetchCatalog(): List<NovelSummary> = coroutineScope {
        val map = definition.catalogMapping ?: JsonCatalogMapping()
        val catalogUrl = resolveUrl(definition.catalogPath)
        val catDeferred = async {
            val raw = getJson(catalogUrl)
            withContext(Dispatchers.Default) { parseCatalog(raw, map) }
        }

        val luMap = definition.latestUpdatesMapping
        val luDeferred = if (luMap != null && luMap.urlTemplate.isNotBlank() && luMap.pages > 0) {
            (1..luMap.pages).map { page ->
                async {
                    try {
                        val raw = getJson(resolveUrl(luMap.urlTemplate, mapOf("page" to page.toString())))
                        withContext(Dispatchers.Default) { parseLatestUpdates(raw, luMap) }
                    } catch (_: Exception) {
                        emptyMap()
                    }
                }
            }
        } else {
            emptyList()
        }

        val list = catDeferred.await()
        if (list.isEmpty()) {
            throw IOException("Unable to parse catalog from ${definition.name}")
        }
        val updates = buildMap<String, Pair<Int, String?>> {
            luDeferred.awaitAll().forEach { putAll(it) }
        }

        val filtered = if (map.filterEmptyDrafts) {
            list.filterNot { it.viewCount == 0L && it.coverUrl == null && !updates.containsKey(it.slug) }
        } else {
            list
        }
        filtered.map { novel ->
            val upd = updates[novel.slug]
            if (upd != null) {
                novel.copy(
                    latestFreeChapter = maxOf(novel.latestFreeChapter, upd.first),
                    totalChapters = maxOf(novel.totalChapters, upd.first),
                    latestRelease = upd.second ?: novel.latestRelease,
                )
            } else {
                novel
            }
        }
    }

    internal fun parseCatalog(raw: String, map: JsonCatalogMapping): List<NovelSummary> {
        val root = json.parseToJsonElement(raw)
        val arr = root.getPath(map.itemsPath) as? JsonArray ?: return emptyList()
        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val slug = obj.str(map.slugField) ?: return@mapNotNull null
            val id = obj.lng(map.idField) ?: slug.hashCode().toLong()
            val title = obj.str(map.titleField) ?: slug
            val genres = obj.extractNames(map.genresArrayField, map.genreNameField)
            val primary = obj.getPath(map.primaryGenreField)?.asStr()
            val mergedGenres = if (!primary.isNullOrBlank() && genres.none { it.equals(primary, true) }) {
                listOf(primary) + genres
            } else {
                genres
            }
            val coverKey = obj.str(map.coverKeyField) ?: obj.str(map.fallbackCoverKeyField)
            val squareKey = obj.str(map.squareKeyField) ?: coverKey
            val statusStr = obj.str(map.statusField).orEmpty()
            val totalCh = if (map.totalChaptersField.isNotBlank()) obj.int(map.totalChaptersField) ?: 0 else 0
            val freeCh = if (map.freeChaptersField.isNotBlank()) obj.int(map.freeChaptersField) ?: totalCh else totalCh
            NovelSummary(
                id = id,
                title = title,
                slug = slug,
                sourceId = definition.id,
                shortSynopsis = obj.str(map.synopsisField).orEmpty(),
                author = obj.str(map.authorField).orEmpty().trim(),
                genres = mergedGenres,
                completed = statusStr.equals("completed", true),
                totalChapters = totalCh,
                latestFreeChapter = freeCh,
                viewCount = obj.lng(map.viewsField) ?: 0L,
                coverUrl = formatMediaUrl(coverKey, map.mediaUrlTemplate, 360),
                squareUrl = formatMediaUrl(squareKey, map.mediaUrlTemplate, 260),
            )
        }
    }

    internal fun parseLatestUpdates(
        raw: String,
        map: JsonLatestUpdatesMapping,
    ): Map<String, Pair<Int, String?>> {
        val root = try {
            json.parseToJsonElement(raw)
        } catch (_: Exception) {
            return emptyMap()
        }
        val arr = root.getPath(map.itemsPath) as? JsonArray ?: return emptyMap()
        val chRegex = Regex(map.chapterNumberRegex)
        return buildMap {
            for (elem in arr) {
                val obj = elem as? JsonObject ?: continue
                val slug = obj.str(map.slugField) ?: continue
                val isLocked = obj.getPath(map.chapterLockedPath)?.asBool() ?: false
                val title = obj.getPath(map.chapterTitlePath)?.asStr().orEmpty()
                val num = if (!isLocked) {
                    chRegex.find(title)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                } else {
                    0
                }
                val rawDate = obj.getPath(map.chapterDatePath)?.asStr()
                val iso = rawDate?.let { d ->
                    when {
                        d.contains('T') -> d
                        d.contains(' ') -> d.replace(' ', 'T') + "Z"
                        else -> d
                    }
                }
                if (num > 0 || iso != null) put(slug, num to iso)
            }
        }
    }

    override suspend fun fetchNovelDetail(slug: String): NovelDetail {
        val map = definition.detailMapping ?: JsonDetailMapping()
        val catMap = definition.catalogMapping ?: JsonCatalogMapping()
        val firstRaw = getJson(resolveUrl(definition.detailUrlTemplate, mapOf("slug" to slug, "page" to "1")))
        val firstRoot = withContext(Dispatchers.Default) { json.parseToJsonElement(firstRaw) }
        val dataObj = (firstRoot.getPath(map.rootPath) as? JsonObject)
            ?: throw IOException("Unable to parse details for '$slug' on ${definition.name}")

        val lastPage = (dataObj.getPath(map.paginationLastPagePath)?.asInt() ?: 1)
            .coerceIn(1, map.maxPages)
        val total = dataObj.getPath(map.paginationTotalPath)?.asInt() ?: 0

        data class RawChapter(
            val id: Long,
            val slug: String,
            val title: String,
            val free: Boolean,
            val views: Long,
            val volKey: Int,
            val volId: Long,
            val sortOrder: Int,
        )

        val collected = mutableListOf<RawChapter>()
        fun collectFrom(obj: JsonObject) {
            if (map.directChaptersPath.isNotBlank()) {
                val arr = obj.getPath(map.directChaptersPath) as? JsonArray ?: return
                arr.forEachIndexed { i, e ->
                    val c = e as? JsonObject ?: return@forEachIndexed
                    val cid = c.lng(map.chapterIdField) ?: return@forEachIndexed
                    val order = c.int(map.chapterOrderField) ?: (i + 1)
                    val locked = c.bool(map.chapterLockedField) ?: false
                    collected.add(
                        RawChapter(cid, c.str(map.chapterSlugField).orEmpty(), c.str(map.chapterTitleField) ?: "Chapter $order", !locked, c.lng(map.chapterViewsField) ?: 0L, 0, 0L, order),
                    )
                }
            } else {
                val vols = obj[map.volumesArrayField] as? JsonArray ?: return
                vols.forEach { ve ->
                    val v = ve as? JsonObject ?: return@forEach
                    val vid = v.lng(map.volumeIdField) ?: 0L
                    val vTitle = v.str(map.volumeTitleField).orEmpty()
                    val vKey = KonkonParser.volumeSortKey(vTitle)
                    val chArr = v[map.chaptersArrayField] as? JsonArray ?: return@forEach
                    chArr.forEachIndexed { i, ce ->
                        val c = ce as? JsonObject ?: return@forEachIndexed
                        val cid = c.lng(map.chapterIdField) ?: return@forEachIndexed
                        val order = c.int(map.chapterOrderField) ?: (i + 1)
                        val locked = c.bool(map.chapterLockedField) ?: false
                        collected.add(
                            RawChapter(cid, c.str(map.chapterSlugField).orEmpty(), c.str(map.chapterTitleField) ?: "Chapter $order", !locked, c.lng(map.chapterViewsField) ?: 0L, vKey, vid, order),
                        )
                    }
                }
            }
        }

        collectFrom(dataObj)
        for (page in 2..lastPage) {
            val raw = getJson(resolveUrl(definition.detailUrlTemplate, mapOf("slug" to slug, "page" to page.toString())))
            val pObj = withContext(Dispatchers.Default) { json.parseToJsonElement(raw).getPath(map.rootPath) as? JsonObject }
            if (pObj != null) collectFrom(pObj)
        }

        val sorted = collected
            .distinctBy { it.id }
            .sortedWith(compareBy({ it.volKey }, { it.volId }, { it.sortOrder }, { it.id }))
            .mapIndexed { idx, rc ->
                CachedChapterRef(rc.id, idx + 1, rc.slug, rc.title, rc.free) to rc.views
            }

        chapterMetaCache[slug] = sorted.associate { (ref, _) -> ref.index to ref }

        val rawDesc = dataObj.str(map.descriptionField).orEmpty()
        val cleanDesc = splitParagraphs(rawDesc).joinToString("\n\n")
        val tagline = dataObj.str(map.taglineField).orEmpty()
        val coverKey = dataObj.str(map.coverKeyField) ?: dataObj.str(map.fallbackCoverKeyField)
        val statusStr = dataObj.str(map.statusField).orEmpty()

        return NovelDetail(
            id = dataObj.lng(map.idField) ?: slug.hashCode().toLong(),
            title = dataObj.str(map.titleField) ?: slug,
            slug = dataObj.str(map.slugField) ?: slug,
            sourceId = definition.id,
            synopsis = cleanDesc.ifBlank { tagline },
            shortSynopsis = tagline,
            author = dataObj.str(map.authorField).orEmpty().trim(),
            genres = dataObj.extractNames(map.genresArrayField, map.tagNameField),
            tags = dataObj.extractNames(map.tagsArrayField, map.tagNameField),
            status = statusStr,
            completed = statusStr.equals("completed", true),
            totalChapters = maxOf(total, sorted.size),
            coverUrl = formatMediaUrl(coverKey, catMap.mediaUrlTemplate, 420),
            totalViews = dataObj.lng(map.viewsField) ?: 0L,
            chapters = sorted.map { (ref, views) ->
                ChapterInfo(ref.id, ref.title, ref.index, ref.free, views)
            },
        )
    }

    override suspend fun fetchChapter(slug: String, index: Int): ChapterContent {
        val map = definition.chapterMapping ?: JsonChapterMapping()
        val catMap = definition.catalogMapping ?: JsonCatalogMapping()
        var cached = chapterMetaCache[slug]
        if (cached == null || !cached.containsKey(index)) {
            fetchNovelDetail(slug)
            cached = chapterMetaCache[slug]
        }
        val ref = cached?.get(index)
            ?: throw IOException("Chapter $index not found for '$slug' on ${definition.name}")

        if (!ref.free) {
            return ChapterContent(ref.id, slug, definition.id, index, ref.title, free = false, hasAccess = false)
        }

        val url = resolveUrl(
            definition.chapterUrlTemplate,
            mapOf("slug" to slug, "index" to index.toString(), "chapterId" to ref.id.toString()),
        )
        val raw = getJson(url)
        val obj = withContext(Dispatchers.Default) { json.parseToJsonElement(raw).getPath(map.rootPath) as? JsonObject }
            ?: throw IOException("Unable to parse chapter $index of '$slug' on ${definition.name}")

        val isLocked = map.lockedFields.any { obj.bool(it) == true }
        val hasAccess = if (isLocked) false else (obj.bool(map.accessField) ?: true)
        val rawContent = if (!isLocked && hasAccess) obj.str(map.contentField).orEmpty() else ""
        val idToIndex = cached.values.associate { it.id to it.index }

        val prevRef = obj.getPath(map.prevIdPath)?.asLng()?.let { pid ->
            idToIndex[pid]?.let { ChapterNavRef(it, slug, obj.getPath(map.prevTitlePath)?.asStr().orEmpty()) }
        }
        val nextRef = obj.getPath(map.nextIdPath)?.asLng()?.let { nid ->
            idToIndex[nid]?.let { ChapterNavRef(it, slug, obj.getPath(map.nextTitlePath)?.asStr().orEmpty()) }
        }

        val combined = buildString {
            append(rawContent)
            val note = obj.str(map.authorNoteField).orEmpty().trim()
            if (note.isNotBlank() && rawContent.isNotBlank()) {
                append("\n\n<p><strong>Author's Note:</strong></p>\n")
                append(note)
            }
        }

        val coverKey = obj.getPath(map.coverKeyPath)?.asStr()
        return ChapterContent(
            id = obj.lng(map.idField) ?: ref.id,
            slug = obj.getPath(map.novelSlugPath)?.asStr() ?: slug,
            sourceId = definition.id,
            index = index,
            title = obj.str(map.titleField) ?: ref.title,
            free = !isLocked,
            hasAccess = hasAccess && rawContent.isNotBlank(),
            releasedOn = map.dateFields.firstNotNullOfOrNull { obj.str(it) },
            content = combined,
            projectId = obj.getPath(map.novelIdPath)?.asLng() ?: 0L,
            projectTitle = obj.getPath(map.novelTitlePath)?.asStr().orEmpty(),
            totalChapters = cached.size,
            prevChapter = prevRef,
            nextChapter = nextRef,
            coverUrl = formatMediaUrl(coverKey, catMap.mediaUrlTemplate, 360),
        )
    }

    override fun splitParagraphs(content: String): List<String> = KonkonParser.splitParagraphs(content)

    override fun matchDeepLink(url: String): String? {
        if (definition.deepLinkHosts.isEmpty()) return null
        return try {
            val uri = URI(url)
            val host = uri.host?.lowercase() ?: return null
            if (definition.deepLinkHosts.none { it.equals(host, true) }) return null
            val segments = uri.path.orEmpty().trim('/').split('/')
            if (segments.size >= 2 && segments[0] == definition.deepLinkPrefix && segments[1] != "chapter") {
                segments[1]
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    override fun novelWebUrl(slug: String): String =
        if (definition.webNovelUrlTemplate.isNotBlank()) {
            definition.webNovelUrlTemplate.replace("{slug}", slug)
        } else {
            "${definition.baseUrl.trimEnd('/')}/${definition.deepLinkPrefix}/$slug"
        }

    override fun chapterWebUrl(slug: String, index: Int): String {
        val ref = chapterMetaCache[slug]?.get(index)
        return if (definition.webChapterUrlTemplate.isNotBlank() && ref != null && ref.slug.isNotBlank()) {
            definition.webChapterUrlTemplate
                .replace("{slug}", slug)
                .replace("{chapterId}", ref.id.toString())
                .replace("{chapterSlug}", ref.slug)
                .replace("{index}", index.toString())
        } else {
            novelWebUrl(slug)
        }
    }

    private fun JsonElement.getPath(path: String): JsonElement? {
        if (path.isBlank()) return this
        var cur: JsonElement? = this
        for (part in path.split('.')) {
            cur = (cur as? JsonObject)?.get(part) ?: return null
        }
        return cur
    }

    private fun JsonElement.asStr(): String? =
        (this as? JsonPrimitive)?.contentOrNull?.takeIf { it != "null" }

    private fun JsonElement.asLng(): Long? = (this as? JsonPrimitive)?.longOrNull
    private fun JsonElement.asInt(): Int? = (this as? JsonPrimitive)?.intOrNull
    private fun JsonElement.asBool(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull

    private fun JsonObject.str(key: String): String? = this[key]?.asStr()
    private fun JsonObject.lng(key: String): Long? = this[key]?.asLng()
    private fun JsonObject.int(key: String): Int? = this[key]?.asInt()
    private fun JsonObject.bool(key: String): Boolean? = this[key]?.asBool()

    private fun JsonObject.extractNames(arrayField: String, nameField: String): List<String> {
        val arr = this[arrayField] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { elem ->
            when (elem) {
                is JsonPrimitive -> elem.contentOrNull?.takeIf { it != "null" }
                is JsonObject -> elem.str(nameField)
                else -> null
            }
        }
    }
}
