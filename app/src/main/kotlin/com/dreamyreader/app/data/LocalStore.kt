package com.dreamyreader.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dreamyreader.app.extensions.DEFAULT_SOURCE_ID
import com.dreamyreader.app.extensions.remote.RemoteExtensionDef
import com.dreamyreader.app.extensions.store.ExtensionStoreManifest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

private val Context.settingsDataStore by preferencesDataStore(name = "dreamy_settings")

class LocalStore(private val context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val stateMutex = Mutex()
    private val chapterMutex = Mutex()
    private val rootDir: File get() = context.filesDir
    private val catalogFile: File get() = File(rootDir, "catalog_cache.json")
    private val libraryFile: File get() = File(rootDir, "library.json")
    private val blacklistFile: File get() = File(rootDir, "blacklist.json")
    private val updatesFile: File get() = File(rootDir, "updates_history.json")
    private val schedulesFile: File get() = File(rootDir, "schedules_cache.json")
    private val storeCacheFile: File get() = File(rootDir, "extension_store_cache.json")
    private val extensionsDir: File get() = File(rootDir, "remote_extensions").apply { mkdirs() }
    private val chaptersDir: File get() = File(rootDir, "offline_chapters").apply { mkdirs() }

    private val settingsKey = stringPreferencesKey("app_settings_json")

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val raw = prefs[settingsKey] ?: return@map AppSettings()
        try {
            json.decodeFromString<AppSettings>(raw)
        } catch (_: Exception) {
            AppSettings()
        }
    }

    suspend fun saveSettings(settings: AppSettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[settingsKey] = json.encodeToString(settings)
        }
    }

    private suspend inline fun <reified T> readJsonFile(file: File, default: T): T =
        withContext(Dispatchers.IO) {
            stateMutex.withLock {
                if (!file.exists()) return@withLock default
                try {
                    json.decodeFromString<T>(file.readText())
                } catch (_: Exception) {
                    default
                }
            }
        }

    private suspend inline fun <reified T> writeJsonFile(file: File, value: T) =
        withContext(Dispatchers.IO) {
            stateMutex.withLock {
                file.parentFile?.mkdirs()
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(json.encodeToString(value))
                if (file.exists()) file.delete()
                tmp.renameTo(file)
            }
        }

    private fun safeId(raw: String): String = raw.replace(Regex("[^a-zA-Z0-9_-]"), "_")

    private fun catalogFileFor(sourceId: String): File {
        val scoped = File(rootDir, "catalog_${safeId(sourceId)}.json")
        return if (!scoped.exists() && sourceId == DEFAULT_SOURCE_ID && catalogFile.exists()) {
            catalogFile
        } else {
            scoped
        }
    }

    private fun schedulesFileFor(sourceId: String): File {
        val scoped = File(rootDir, "schedules_${safeId(sourceId)}.json")
        return if (!scoped.exists() && sourceId == DEFAULT_SOURCE_ID && schedulesFile.exists()) {
            schedulesFile
        } else {
            scoped
        }
    }

    suspend fun loadCatalog(sourceId: String = DEFAULT_SOURCE_ID): List<NovelSummary> =
        readJsonFile<List<NovelSummary>>(catalogFileFor(sourceId), emptyList()).map {
            if (it.sourceId.isBlank()) it.copy(sourceId = sourceId) else it
        }

    suspend fun saveCatalog(list: List<NovelSummary>, sourceId: String = DEFAULT_SOURCE_ID) =
        writeJsonFile(File(rootDir, "catalog_${safeId(sourceId)}.json"), list)

    suspend fun loadSchedules(sourceId: String = DEFAULT_SOURCE_ID): List<ScheduleEntry> =
        readJsonFile<List<ScheduleEntry>>(schedulesFileFor(sourceId), emptyList()).map {
            if (it.sourceId.isBlank()) it.copy(sourceId = sourceId) else it
        }

    suspend fun saveSchedules(list: List<ScheduleEntry>, sourceId: String = DEFAULT_SOURCE_ID) =
        writeJsonFile(File(rootDir, "schedules_${safeId(sourceId)}.json"), list)

    suspend fun loadLibrary(): List<LibraryEntry> = readJsonFile(libraryFile, emptyList())
    suspend fun saveLibrary(list: List<LibraryEntry>) = writeJsonFile(libraryFile, list)

    suspend fun loadBlacklist(): BlacklistState = readJsonFile(blacklistFile, BlacklistState())
    suspend fun saveBlacklist(state: BlacklistState) = writeJsonFile(blacklistFile, state)

    suspend fun loadUpdates(): List<UpdateRecord> = readJsonFile(updatesFile, emptyList())
    suspend fun saveUpdates(list: List<UpdateRecord>) = writeJsonFile(updatesFile, list)

    suspend fun loadStoreManifests(): List<ExtensionStoreManifest> =
        readJsonFile<List<ExtensionStoreManifest>>(storeCacheFile, emptyList())
    suspend fun saveStoreManifests(list: List<ExtensionStoreManifest>) =
        writeJsonFile(storeCacheFile, list)

    suspend fun loadRemoteExtensions(): List<RemoteExtensionDef> = withContext(Dispatchers.IO) {
        stateMutex.withLock {
            extensionsDir.listFiles()
                ?.filter { it.extension == "json" }
                ?.mapNotNull { file ->
                    try {
                        json.decodeFromString<RemoteExtensionDef>(file.readText())
                    } catch (_: Exception) {
                        null
                    }
                }
                .orEmpty()
        }
    }

    suspend fun saveRemoteExtension(def: RemoteExtensionDef) {
        writeJsonFile(File(extensionsDir, "${safeId(def.id)}.json"), def)
    }

    suspend fun deleteRemoteExtension(sourceId: String) = withContext(Dispatchers.IO) {
        stateMutex.withLock {
            File(extensionsDir, "${safeId(sourceId)}.json").delete()
        }
    }

    private fun chapterFile(sourceId: String, slug: String, index: Int): File {
        val dir = File(File(chaptersDir, safeId(sourceId)), safeId(slug)).apply { mkdirs() }
        return File(dir, "$index.json")
    }

    private fun legacyChapterFile(slug: String, index: Int): File =
        File(File(chaptersDir, safeId(slug)), "$index.json")

    suspend fun saveOfflineChapter(chapter: ChapterContent) = withContext(Dispatchers.IO) {
        if (!chapter.free || !chapter.hasAccess || chapter.content.isBlank()) return@withContext
        val file = chapterFile(chapter.sourceId, chapter.slug, chapter.index)
        chapterMutex.withLock {
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.encodeToString(chapter.copy(fromOfflineCache = true)))
            if (file.exists()) file.delete()
            tmp.renameTo(file)
        }
    }

    suspend fun loadOfflineChapter(
        sourceId: String,
        slug: String,
        index: Int,
    ): ChapterContent? = withContext(Dispatchers.IO) {
        val scoped = chapterFile(sourceId, slug, index)
        val file = if (!scoped.exists() && sourceId == DEFAULT_SOURCE_ID) {
            legacyChapterFile(slug, index)
        } else {
            scoped
        }
        chapterMutex.withLock {
            if (!file.exists()) return@withLock null
            try {
                json.decodeFromString<ChapterContent>(file.readText())
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun offlineChapterIndices(sourceId: String, slug: String): Set<Int> =
        withContext(Dispatchers.IO) {
            val indices = mutableSetOf<Int>()
            val scopedDir = File(File(chaptersDir, safeId(sourceId)), safeId(slug))
            if (scopedDir.exists()) {
                scopedDir.listFiles()
                    ?.filter { it.extension == "json" }
                    ?.mapNotNullTo(indices) { it.nameWithoutExtension.toIntOrNull() }
            }
            if (sourceId == DEFAULT_SOURCE_ID) {
                val legacyDir = File(chaptersDir, safeId(slug))
                if (legacyDir.exists()) {
                    legacyDir.listFiles()
                        ?.filter { it.extension == "json" }
                        ?.mapNotNullTo(indices) { it.nameWithoutExtension.toIntOrNull() }
                }
            }
            indices
        }

    suspend fun deleteOfflineChaptersForNovel(sourceId: String, slug: String) =
        withContext(Dispatchers.IO) {
            File(File(chaptersDir, safeId(sourceId)), safeId(slug)).deleteRecursively()
        }

    suspend fun offlineCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        chaptersDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    suspend fun clearAllOfflineChapters() = withContext(Dispatchers.IO) {
        chapterMutex.withLock {
            chaptersDir.deleteRecursively()
            chaptersDir.mkdirs()
        }
    }

    fun exportBackupJson(library: List<LibraryEntry>, blacklist: BlacklistState): String =
        json.encodeToString(
            LibraryBackup(
                version = 1,
                exportedAt = System.currentTimeMillis(),
                library = library,
                blacklist = blacklist,
            ),
        )

    fun parseBackupJson(raw: String): LibraryBackup = json.decodeFromString(raw)
}
