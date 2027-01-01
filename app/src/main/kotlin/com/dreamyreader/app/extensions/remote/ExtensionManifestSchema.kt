package com.dreamyreader.app.extensions.remote

import kotlinx.serialization.Serializable

@Serializable
data class RemoteCapabilities(
    val schedules: Boolean = false,
    val illustrations: Boolean = false,
    val themeColors: Boolean = false,
    val recommendations: Boolean = false,
    val commissions: Boolean = false,
    val freeOnlyUpdates: Boolean = true,
)

@Serializable
data class JsonCatalogMapping(
    val itemsPath: String = "data",
    val idField: String = "id",
    val slugField: String = "slug",
    val titleField: String = "title",
    val synopsisField: String = "tagline",
    val authorField: String = "author_name",
    val statusField: String = "novel_status",
    val viewsField: String = "total_views",
    val coverKeyField: String = "featured_image_thumb_medium_key",
    val fallbackCoverKeyField: String = "featured_image_key",
    val squareKeyField: String = "featured_image_thumb_small_key",
    val genresArrayField: String = "genres",
    val genreNameField: String = "name",
    val primaryGenreField: String = "primary_genre.name",
    val totalChaptersField: String = "",
    val freeChaptersField: String = "",
    val mediaUrlTemplate: String = "",
    val filterEmptyDrafts: Boolean = true,
)

@Serializable
data class JsonLatestUpdatesMapping(
    val urlTemplate: String = "",
    val pages: Int = 3,
    val itemsPath: String = "data",
    val slugField: String = "slug",
    val chapterTitlePath: String = "latest_chapter.title",
    val chapterLockedPath: String = "latest_chapter.is_locked",
    val chapterDatePath: String = "latest_chapter.scheduled_for",
    val chapterNumberRegex: String = "(?i)(?:chapter|ch\\.?|episode|ep\\.?)\\s*(\\d+)",
)

@Serializable
data class JsonDetailMapping(
    val rootPath: String = "data",
    val idField: String = "id",
    val slugField: String = "slug",
    val titleField: String = "title",
    val descriptionField: String = "description",
    val taglineField: String = "tagline",
    val authorField: String = "author_name",
    val statusField: String = "novel_status",
    val viewsField: String = "total_views",
    val coverKeyField: String = "featured_image_thumb_medium_key",
    val fallbackCoverKeyField: String = "featured_image_key",
    val genresArrayField: String = "genres",
    val tagsArrayField: String = "tags",
    val tagNameField: String = "name",
    val paginationCurrentPagePath: String = "chapters_pagination.current_page",
    val paginationLastPagePath: String = "chapters_pagination.last_page",
    val paginationTotalPath: String = "chapters_pagination.total",
    val volumesArrayField: String = "volumes",
    val volumeIdField: String = "id",
    val volumeTitleField: String = "title",
    val chaptersArrayField: String = "chapters",
    val directChaptersPath: String = "",
    val chapterIdField: String = "id",
    val chapterSlugField: String = "slug",
    val chapterTitleField: String = "title",
    val chapterOrderField: String = "sort_order",
    val chapterLockedField: String = "is_locked",
    val chapterViewsField: String = "views_count",
    val maxPages: Int = 20,
)

@Serializable
data class JsonChapterMapping(
    val rootPath: String = "data",
    val idField: String = "id",
    val titleField: String = "title",
    val contentField: String = "content",
    val authorNoteField: String = "author_note",
    val lockedFields: List<String> = listOf("is_locked", "locked"),
    val accessField: String = "user_has_access",
    val dateFields: List<String> = listOf("scheduled_for", "created_at"),
    val novelSlugPath: String = "novel.slug",
    val novelTitlePath: String = "novel.title",
    val novelIdPath: String = "novel.id",
    val coverKeyPath: String = "novel.featured_image_key",
    val prevIdPath: String = "nav.prev.id",
    val prevTitlePath: String = "nav.prev.title",
    val nextIdPath: String = "nav.next.id",
    val nextTitlePath: String = "nav.next.title",
    val chapterIdMode: String = "id",
)

@Serializable
data class HtmlCatalogMapping(
    val urlTemplate: String = "",
    val maxPages: Int = 10,
    val concurrency: Int = 6,
    val nextPageSelector: String = "a[rel='next'], link[rel='next']",
    val itemSelector: String = "",
    val titleSelector: String = "a",
    val linkSelector: String = "a",
    val slugRegex: String = "/([^/?#]+)$",
    val coverSelector: String = "img",
    val coverAttr: String = "src",
    val synopsisSelector: String = "",
    val authorSelector: String = "",
    val statusSelector: String = "",
    val completedKeyword: String = "completed",
    val genresSelector: String = "",
    val latestChapterTitleSelector: String = "",
    val latestChapterDateSelector: String = "time",
    val latestChapterDateAttr: String = "datetime",
    val chapterNumberRegex: String = "(?i)(?:chapter|ch\\.?|episode|ep\\.?)\\s*(\\d+)",
    val lockedBadgeSelector: String = "",
)

@Serializable
data class HtmlDetailMapping(
    val urlTemplate: String = "",
    val maxPages: Int = 20,
    val nextPageSelector: String = "",
    val titleSelector: String = "h1",
    val coverSelector: String = "img",
    val coverAttr: String = "src",
    val authorSelector: String = "",
    val statusSelector: String = "",
    val completedKeyword: String = "completed",
    val genresSelector: String = "",
    val tagsSelector: String = "",
    val synopsisSelector: String = "",
    val synopsisRemoveSelectors: List<String> = emptyList(),
    val chapterItemSelector: String = "li a",
    val chapterLinkSelector: String = "a",
    val chapterSlugAttr: String = "",
    val chapterSlugRegex: String = "/([^/?#]+)$",
    val chapterTitleSelector: String = "",
    val chapterDateSelector: String = "time",
    val chapterDateAttr: String = "datetime",
    val chapterLockedSelector: String = "",
    val chapterNumberRegex: String = "(?i)(?:chapter|ch\\.?|episode|ep\\.?)\\s*(\\d+)",
    val chaptersReverseOrder: Boolean = false,
)

@Serializable
data class HtmlChapterMapping(
    val articleSelector: String = "article",
    val titleSelector: String = "h1",
    val titleAttr: String = "",
    val contentSelector: String = "article",
    val removeSelectors: List<String> = listOf("script", "style", "noscript", "button"),
    val paragraphSelector: String = "p",
    val prevUrlSelector: String = "",
    val prevUrlAttr: String = "",
    val prevTitleAttr: String = "",
    val nextUrlSelector: String = "",
    val nextUrlAttr: String = "",
    val nextTitleAttr: String = "",
    val lockedAttr: String = "",
    val lockedSelector: String = "",
    val dateSelector: String = "time",
    val dateAttr: String = "datetime",
)

/**
 * Serializable, over-the-air updatable site extension definition.
 * Hosted on GitHub under `extensions/sites/<id>.json` and hot-loaded
 * inside the app without reinstalling or updating the APK.
 */
@Serializable
data class RemoteExtensionDef(
    val schemaVersion: Int = 1,
    val id: String,
    val name: String,
    val type: String = "json_api", // "json_api", "nextjs_rsc", or "html_ssr"
    val baseUrl: String,
    val apiBaseUrl: String = "",
    val version: String = "1.0.0",
    val language: String = "en",
    val description: String = "",
    val iconColor: String = "#6342D2",
    val headers: Map<String, String> = emptyMap(),
    val userAgent: String = "Mozilla/5.0 (Linux; Android 15; DreamyReader) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
    val capabilities: RemoteCapabilities = RemoteCapabilities(),
    val catalogPath: String = "/series",
    val schedulesPath: String = "/latest",
    val detailUrlTemplate: String = "",
    val chapterUrlTemplate: String = "",
    val webNovelUrlTemplate: String = "",
    val webChapterUrlTemplate: String = "",
    val deepLinkHosts: List<String> = emptyList(),
    val deepLinkPrefix: String = "novel",
    val catalogMapping: JsonCatalogMapping? = null,
    val latestUpdatesMapping: JsonLatestUpdatesMapping? = null,
    val detailMapping: JsonDetailMapping? = null,
    val chapterMapping: JsonChapterMapping? = null,
    val htmlCatalogMapping: HtmlCatalogMapping? = null,
    val htmlDetailMapping: HtmlDetailMapping? = null,
    val htmlChapterMapping: HtmlChapterMapping? = null,
)

/**
 * Compares dotted semantic versions (e.g. "1.2.0" vs "1.10.0").
 * Returns > 0 if [a] is newer than [b], < 0 if older, 0 if equal.
 */
fun compareSemVer(a: String, b: String): Int {
    val pa = a.trim().removePrefix("v").split('.').map { it.toIntOrNull() ?: 0 }
    val pb = b.trim().removePrefix("v").split('.').map { it.toIntOrNull() ?: 0 }
    val maxLen = maxOf(pa.size, pb.size)
    for (i in 0 until maxLen) {
        val va = pa.getOrElse(i) { 0 }
        val vb = pb.getOrElse(i) { 0 }
        if (va != vb) return va.compareTo(vb)
    }
    return 0
}
