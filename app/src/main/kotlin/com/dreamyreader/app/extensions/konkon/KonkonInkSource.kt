package com.dreamyreader.app.extensions.konkon

import com.dreamyreader.app.data.ChapterContent
import com.dreamyreader.app.data.ChapterInfo
import com.dreamyreader.app.data.NovelDetail
import com.dreamyreader.app.data.NovelSummary
import com.dreamyreader.app.extensions.NovelSource
import com.dreamyreader.app.extensions.SourceCapabilities
import com.dreamyreader.app.extensions.SourceMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URI
import java.util.Collections

/**
 * Built-in extension for Konkon (https://www.konkon.ink).
 *
 * Uses Konkon's public Laravel JSON API (`https://api-k.konkon.ink/api/public/...`).
 * Strictly respects `is_locked` / `locked` / `user_has_access` flags.
 */
class KonkonInkSource(
    private val okHttpClient: OkHttpClient = OkHttpClient(),
) : NovelSource {

    override val metadata = SourceMetadata(
        id = KonkonParser.SOURCE_ID,
        name = "Konkon",
        baseUrl = KonkonParser.WEB_BASE_URL,
        version = "1.1.0",
        language = "en",
        description = "950+ web novels & light novels via Konkon's public API with genres, tags, and multi-page chapter listings.",
        iconColorArgb = 0xFF2E9E6B,
        capabilities = SourceCapabilities(
            supportsSchedules = false,
            supportsIllustrations = false,
            supportsThemeColors = false,
            supportsRecommendations = false,
            supportsCommissions = false,
            supportsFreeOnlyUpdates = true,
        ),
    )

    // Maps novel slug -> (chapter index -> Konkon chapter ID & slug)
    private val chapterMetaCache = Collections.synchronizedMap(
        mutableMapOf<String, Map<Int, KonkonChapterMeta>>(),
    )

    private suspend fun getJson(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .header("Origin", "https://konkon.ink")
            .header("Referer", "https://konkon.ink/")
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Konkon API returned HTTP ${response.code} for $url")
            }
            response.body.string()
        }
    }

    override suspend fun fetchCatalog(): List<NovelSummary> = coroutineScope {
        val catalogDeferred = async {
            val raw = getJson("${KonkonParser.API_BASE_URL}/api/public/novels")
            withContext(Dispatchers.Default) { KonkonParser.parseCatalog(raw) }
        }
        // Best-effort parallel fetch of latest 3 update pages (60 recently updated novels)
        // so cards display real release timestamps and chapter numbers immediately.
        val latestDeferred = (1..3).map { page ->
            async {
                try {
                    val raw = getJson("${KonkonParser.API_BASE_URL}/api/public/latest-updates?page=$page")
                    withContext(Dispatchers.Default) { KonkonParser.parseLatestUpdates(raw) }
                } catch (_: Exception) {
                    emptyMap()
                }
            }
        }

        val list = catalogDeferred.await()
        if (list.isEmpty()) {
            throw IOException("Unable to parse catalog from $name")
        }
        val latestMap = buildMap<String, KonkonLatestUpdate> {
            latestDeferred.awaitAll().forEach { putAll(it) }
        }

        list.filterNot { it.viewCount == 0L && it.coverUrl == null && !latestMap.containsKey(it.slug) }
            .map { novel ->
                val upd = latestMap[novel.slug]
                if (upd != null) {
                    novel.copy(
                        latestFreeChapter = maxOf(novel.latestFreeChapter, upd.chapterCount),
                        totalChapters = maxOf(novel.totalChapters, upd.chapterCount),
                        latestRelease = upd.releasedIso ?: novel.latestRelease,
                    )
                } else {
                    novel
                }
            }
    }

    override suspend fun fetchNovelDetail(slug: String): NovelDetail {
        val firstRaw = getJson("${KonkonParser.API_BASE_URL}/api/public/novels/$slug?page=1")
        val firstPage = withContext(Dispatchers.Default) {
            KonkonParser.parseDetailPage(firstRaw)
        } ?: throw IOException("Unable to parse novel details for '$slug' on $name")

        val allChapters = mutableListOf<KonkonChapterMeta>()
        allChapters.addAll(firstPage.chapters)

        val maxPages = firstPage.lastPage.coerceAtMost(MAX_CHAPTER_PAGES)
        for (page in 2..maxPages) {
            val pageRaw = getJson("${KonkonParser.API_BASE_URL}/api/public/novels/$slug?page=$page")
            val parsed = withContext(Dispatchers.Default) {
                KonkonParser.parseDetailPage(pageRaw)
            }
            if (parsed != null) {
                allChapters.addAll(parsed.chapters)
            }
        }

        // Deduplicate by unique chapter ID, sort across multi-volume novels cleanly,
        // and assign strictly sequential 1-based global indices so volumes never collide.
        val deduped = allChapters
            .distinctBy { it.id }
            .sortedWith(
                compareBy<KonkonChapterMeta>(
                    { KonkonParser.volumeSortKey(it.volumeTitle) },
                    { it.volumeId },
                    { it.sortOrder },
                    { it.id },
                ),
            )
            .mapIndexed { idx, meta -> meta.copy(index = idx + 1) }

        chapterMetaCache[slug] = deduped.associateBy { it.index }

        return firstPage.detail.copy(
            totalChapters = maxOf(firstPage.totalChapters, deduped.size),
            chapters = deduped.map {
                ChapterInfo(
                    id = it.id,
                    title = it.title,
                    index = it.index,
                    free = it.free,
                    views = it.views,
                )
            },
        )
    }

    override suspend fun fetchChapter(slug: String, index: Int): ChapterContent {
        var metaByIndex = chapterMetaCache[slug]
        if (metaByIndex == null || !metaByIndex.containsKey(index)) {
            fetchNovelDetail(slug)
            metaByIndex = chapterMetaCache[slug]
        }
        val chapterMeta = metaByIndex?.get(index)
            ?: throw IOException("Chapter $index not found for '$slug' on $name")

        if (!chapterMeta.free) {
            return ChapterContent(
                id = chapterMeta.id,
                slug = slug,
                sourceId = id,
                index = index,
                title = chapterMeta.title,
                free = false,
                hasAccess = false,
                content = "",
            )
        }

        val raw = getJson("${KonkonParser.API_BASE_URL}/api/public/chapters/${chapterMeta.id}")
        val idToIndex = metaByIndex.values.associate { it.id to it.index }
        return withContext(Dispatchers.Default) {
            KonkonParser.parseChapter(
                rawJson = raw,
                novelSlug = slug,
                chapterIndex = index,
                idToIndexMap = idToIndex,
            )
        } ?: throw IOException("Unable to parse chapter $index of '$slug' on $name")
    }

    override fun splitParagraphs(content: String): List<String> =
        KonkonParser.splitParagraphs(content)

    override fun matchDeepLink(url: String): String? {
        return try {
            val uri = URI(url)
            val host = uri.host?.lowercase() ?: return null
            if (host != "konkon.ink" && host != "www.konkon.ink") return null
            val segments = uri.path.orEmpty().trim('/').split('/')
            if (segments.size >= 2 && segments[0] == "read" && segments[1] != "chapter") {
                segments[1]
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    override fun novelWebUrl(slug: String): String = "${KonkonParser.WEB_BASE_URL}/read/$slug"

    override fun chapterWebUrl(slug: String, index: Int): String {
        val meta = chapterMetaCache[slug]?.get(index)
        return if (meta != null && meta.slug.isNotBlank()) {
            "${KonkonParser.WEB_BASE_URL}/read/chapter/${meta.id}/${meta.slug}"
        } else {
            novelWebUrl(slug)
        }
    }

    companion object {
        private const val MAX_CHAPTER_PAGES = 20
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; DreamyReader/1.2) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
