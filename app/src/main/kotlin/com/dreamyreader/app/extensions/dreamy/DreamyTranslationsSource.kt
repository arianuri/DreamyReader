package com.dreamyreader.app.extensions.dreamy

import com.dreamyreader.app.data.ChapterContent
import com.dreamyreader.app.data.NovelDetail
import com.dreamyreader.app.data.NovelSummary
import com.dreamyreader.app.data.ScheduleEntry
import com.dreamyreader.app.extensions.DEFAULT_SOURCE_ID
import com.dreamyreader.app.extensions.NovelSource
import com.dreamyreader.app.extensions.SourceCapabilities
import com.dreamyreader.app.extensions.SourceMetadata
import com.dreamyreader.app.extensions.defaultSplitParagraphs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URI

/**
 * Built-in extension for Dreamy Translations (https://dreamy-translations.com).
 *
 * Fetches public Next.js App Router HTML pages and parses embedded RSC payloads
 * using [RscParser]. Strictly respects access/free flags on chapters.
 */
class DreamyTranslationsSource(
    private val okHttpClient: OkHttpClient = OkHttpClient(),
) : NovelSource {

    override val metadata = SourceMetadata(
        id = DEFAULT_SOURCE_ID,
        name = "Dreamy Translations",
        baseUrl = BASE_URL,
        version = "1.0.0",
        language = "en",
        description = "Translated Korean/Chinese/Japanese web novels with release schedules, chapter illustrations, and per-story accent colors.",
        iconColorArgb = 0xFF6342D2,
        capabilities = SourceCapabilities(
            supportsSchedules = true,
            supportsIllustrations = true,
            supportsThemeColors = true,
            supportsRecommendations = true,
            supportsCommissions = true,
            supportsFreeOnlyUpdates = true,
        ),
    )

    private suspend fun getHtml(path: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$BASE_URL$path")
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Server returned HTTP ${response.code} for $path")
            }
            response.body.string()
        }
    }

    override suspend fun fetchCatalog(): List<NovelSummary> {
        val html = getHtml("/series")
        val list = withContext(Dispatchers.Default) {
            RscParser.parseSeriesCatalog(html).map { it.copy(sourceId = id) }
        }
        if (list.isEmpty()) {
            throw IOException("Unable to parse series catalog from $name")
        }
        return list
    }

    override suspend fun fetchSchedules(): List<ScheduleEntry> {
        val html = getHtml("/latest")
        return withContext(Dispatchers.Default) {
            RscParser.parseSchedules(html).map { it.copy(sourceId = id) }
        }
    }

    override suspend fun fetchNovelDetail(slug: String): NovelDetail {
        val html = getHtml("/novel/$slug")
        return withContext(Dispatchers.Default) {
            RscParser.parseNovelDetail(html)?.copy(sourceId = id)
        } ?: throw IOException("Unable to parse novel details for '$slug' on $name")
    }

    override suspend fun fetchChapter(slug: String, index: Int): ChapterContent {
        val html = getHtml("/novel/$slug/chapter/$index")
        return withContext(Dispatchers.Default) {
            RscParser.parseChapter(html)?.let { ch ->
                ch.copy(
                    sourceId = id,
                    recommended = ch.recommended.map { it.copy(sourceId = id) },
                )
            }
        } ?: throw IOException("Unable to parse chapter $index of '$slug' on $name")
    }

    override fun splitParagraphs(content: String): List<String> = defaultSplitParagraphs(content)

    override fun matchDeepLink(url: String): String? {
        return try {
            val uri = URI(url)
            val host = uri.host?.lowercase() ?: return null
            if (host != "dreamy-translations.com" && host != "www.dreamy-translations.com") {
                return null
            }
            val segments = uri.path.orEmpty().trim('/').split('/')
            if (segments.size >= 2 && segments[0] == "novel" && segments[1].isNotBlank()) {
                segments[1]
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val BASE_URL = "https://dreamy-translations.com"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; DreamyReader/1.1) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
