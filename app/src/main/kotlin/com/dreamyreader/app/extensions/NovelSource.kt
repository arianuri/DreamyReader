package com.dreamyreader.app.extensions

import com.dreamyreader.app.data.ChapterContent
import com.dreamyreader.app.data.NovelDetail
import com.dreamyreader.app.data.NovelSummary
import com.dreamyreader.app.data.ScheduleEntry

const val DEFAULT_SOURCE_ID = "dreamy_translations"

/**
 * Declares optional features supported by a site extension.
 * The UI adapts automatically (e.g., hiding Schedule tab or Illustrations tab
 * when the active source doesn't support them).
 */
data class SourceCapabilities(
    val supportsSchedules: Boolean = false,
    val supportsIllustrations: Boolean = false,
    val supportsThemeColors: Boolean = false,
    val supportsRecommendations: Boolean = false,
    val supportsCommissions: Boolean = false,
    val supportsFreeOnlyUpdates: Boolean = true,
)

/**
 * Descriptive metadata displayed in the Extensions Manager and source badges.
 */
data class SourceMetadata(
    val id: String,
    val name: String,
    val baseUrl: String,
    val version: String = "1.0.0",
    val language: String = "en",
    val description: String = "",
    val iconColorArgb: Long = 0xFF6342D2,
    val capabilities: SourceCapabilities = SourceCapabilities(),
)

/**
 * Core contract for every site extension in Dreamy Reader.
 *
 * To add a new website:
 * 1. Create a class implementing [NovelSource] under `extensions/<site>/`.
 * 2. Populate `sourceId = id` on every returned [NovelSummary], [NovelDetail],
 *    [ChapterContent], and [ScheduleEntry].
 * 3. Register an instance in [SourceRegistry.defaultRegistry].
 */
interface NovelSource {
    val metadata: SourceMetadata

    val id: String get() = metadata.id
    val name: String get() = metadata.name
    val baseUrl: String get() = metadata.baseUrl

    /** Fetches the browsable/searchable catalog of stories from this site. */
    suspend fun fetchCatalog(): List<NovelSummary>

    /** Fetches full metadata, chapter list, and optional illustrations for a story. */
    suspend fun fetchNovelDetail(slug: String): NovelDetail

    /** Fetches the content of a single chapter. Must respect access/paywall flags. */
    suspend fun fetchChapter(slug: String, index: Int): ChapterContent

    /** Optional: returns release schedule entries if supported by the site. */
    suspend fun fetchSchedules(): List<ScheduleEntry> = emptyList()

    /** Optional: converts raw chapter content into readable display paragraphs. */
    fun splitParagraphs(content: String): List<String> = defaultSplitParagraphs(content)

    /** Optional: if [url] points to a story on this site, return its slug; else null. */
    fun matchDeepLink(url: String): String? = null

    /** Public URL for opening a story in the user's browser. */
    fun novelWebUrl(slug: String): String = "$baseUrl/novel/$slug"

    /** Public URL for opening a chapter in the user's browser. */
    fun chapterWebUrl(slug: String, index: Int): String = "$baseUrl/novel/$slug/chapter/$index"
}

/**
 * Shared HTML-stripping paragraph splitter usable by any extension.
 */
fun defaultSplitParagraphs(content: String): List<String> {
    if (content.isBlank()) return emptyList()
    val normalized = content
        .replace("\r\n", "\n")
        .replace("\r", "\n")
        .replace(Regex("</?(?:p|div|br\\s*/?)>", RegexOption.IGNORE_CASE), "\n\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
    return normalized
        .split(Regex("\n\\s*\n+"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
}
