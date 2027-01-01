package com.dreamyreader.app.extensions.remote

import com.dreamyreader.app.data.ChapterContent
import com.dreamyreader.app.data.NovelDetail
import com.dreamyreader.app.data.NovelSummary
import com.dreamyreader.app.data.ScheduleEntry
import com.dreamyreader.app.extensions.NovelSource
import com.dreamyreader.app.extensions.SourceCapabilities
import com.dreamyreader.app.extensions.SourceMetadata
import com.dreamyreader.app.extensions.defaultSplitParagraphs
import com.dreamyreader.app.extensions.dreamy.RscParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URI

/**
 * Over-the-air configurable Next.js RSC [NovelSource] (`type = "nextjs_rsc"`).
 * Allows updating URLs, paths, headers, and capabilities for Dreamy Translations
 * (or compatible Next.js RSC novel sites) directly from GitHub without an APK update.
 */
class DynamicRscSource(
    val definition: RemoteExtensionDef,
    private val okHttpClient: OkHttpClient,
) : NovelSource {

    private val parsedIconColor: Long = try {
        val clean = definition.iconColor.trim().removePrefix("#")
        when (clean.length) {
            6 -> ("FF$clean").toLong(16)
            8 -> clean.toLong(16)
            else -> 0xFF6342D2
        }
    } catch (_: Exception) {
        0xFF6342D2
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

    private suspend fun getHtml(url: String): String = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", definition.userAgent)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        definition.headers.forEach { (k, v) -> builder.header(k, v) }
        okHttpClient.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("${definition.name} returned HTTP ${response.code} for $url")
            }
            response.body.string()
        }
    }

    private fun resolveUrl(path: String): String =
        if (path.startsWith("http://") || path.startsWith("https://")) path
        else "${definition.baseUrl.trimEnd('/')}/${path.trimStart('/')}"

    override suspend fun fetchCatalog(): List<NovelSummary> {
        val html = getHtml(resolveUrl(definition.catalogPath))
        val list = withContext(Dispatchers.Default) {
            RscParser.parseSeriesCatalog(html).map { it.copy(sourceId = definition.id) }
        }
        if (list.isEmpty()) throw IOException("Unable to parse catalog from ${definition.name}")
        return list
    }

    override suspend fun fetchSchedules(): List<ScheduleEntry> {
        if (!definition.capabilities.schedules) return emptyList()
        val html = getHtml(resolveUrl(definition.schedulesPath))
        return withContext(Dispatchers.Default) {
            RscParser.parseSchedules(html).map { it.copy(sourceId = definition.id) }
        }
    }

    override suspend fun fetchNovelDetail(slug: String): NovelDetail {
        val template = definition.detailUrlTemplate.ifBlank { "/novel/{slug}" }
        val html = getHtml(resolveUrl(template.replace("{slug}", slug)))
        return withContext(Dispatchers.Default) {
            RscParser.parseNovelDetail(html)?.copy(sourceId = definition.id)
        } ?: throw IOException("Unable to parse novel '$slug' on ${definition.name}")
    }

    override suspend fun fetchChapter(slug: String, index: Int): ChapterContent {
        val template = definition.chapterUrlTemplate.ifBlank { "/novel/{slug}/chapter/{index}" }
        val html = getHtml(
            resolveUrl(
                template.replace("{slug}", slug).replace("{index}", index.toString()),
            ),
        )
        return withContext(Dispatchers.Default) {
            RscParser.parseChapter(html)?.let { ch ->
                ch.copy(
                    sourceId = definition.id,
                    recommended = ch.recommended.map { it.copy(sourceId = definition.id) },
                )
            }
        } ?: throw IOException("Unable to parse chapter $index of '$slug' on ${definition.name}")
    }

    override fun splitParagraphs(content: String): List<String> = defaultSplitParagraphs(content)

    override fun matchDeepLink(url: String): String? {
        if (definition.deepLinkHosts.isEmpty()) return null
        return try {
            val uri = URI(url)
            val host = uri.host?.lowercase() ?: return null
            if (definition.deepLinkHosts.none { it.equals(host, true) }) return null
            val segments = uri.path.orEmpty().trim('/').split('/')
            if (segments.size >= 2 && segments[0] == definition.deepLinkPrefix && segments[1].isNotBlank()) {
                segments[1]
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }
}
