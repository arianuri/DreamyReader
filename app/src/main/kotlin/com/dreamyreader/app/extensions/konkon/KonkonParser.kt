package com.dreamyreader.app.extensions.konkon

import com.dreamyreader.app.data.ChapterContent
import com.dreamyreader.app.data.ChapterInfo
import com.dreamyreader.app.data.ChapterNavRef
import com.dreamyreader.app.data.NovelDetail
import com.dreamyreader.app.data.NovelSummary
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.nio.charset.StandardCharsets
import java.util.Base64

data class KonkonChapterMeta(
    val id: Long,
    val index: Int,
    val sortOrder: Int,
    val volumeId: Long,
    val volumeTitle: String,
    val slug: String,
    val title: String,
    val free: Boolean,
    val views: Long,
)

data class KonkonLatestUpdate(
    val chapterCount: Int,
    val releasedIso: String?,
)

data class KonkonDetailPage(
    val detail: NovelDetail,
    val chapters: List<KonkonChapterMeta>,
    val currentPage: Int,
    val lastPage: Int,
    val totalChapters: Int,
)

/**
 * Pure Kotlin JSON parser for Konkon's public Laravel API (`https://api-k.konkon.ink`).
 */
object KonkonParser {
    const val SOURCE_ID = "konkon_ink"
    const val WEB_BASE_URL = "https://www.konkon.ink"
    const val API_BASE_URL = "https://api-k.konkon.ink"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun buildMediaUrl(key: String?, width: Int = 320, quality: Int = 70): String? {
        if (key.isNullOrBlank() || key == "null") return null
        val b64 = Base64.getEncoder()
            .withoutPadding()
            .encodeToString(key.toByteArray(StandardCharsets.UTF_8))
        return "$API_BASE_URL/api/media/k/$b64?w=$width&q=$quality&format=webp"
    }

    private val CHAPTER_NUM_REGEX = Regex("""(?i)(?:chapter|ch\.?|episode|ep\.?)\s*(\d+)""")

    fun parseLatestUpdates(rawJson: String): Map<String, KonkonLatestUpdate> {
        val root = try {
            json.parseToJsonElement(rawJson).jsonObject
        } catch (_: Exception) {
            return emptyMap()
        }
        val arr = root["data"] as? JsonArray ?: return emptyMap()
        return buildMap {
            for (elem in arr) {
                val obj = elem as? JsonObject ?: continue
                val slug = obj.string("slug") ?: continue
                val latest = obj["latest_chapter"] as? JsonObject ?: continue
                val isLocked = latest.bool("is_locked") ?: false
                val title = latest.string("title").orEmpty()
                val num = if (!isLocked) {
                    CHAPTER_NUM_REGEX.find(title)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                } else {
                    0
                }
                val rawDate = latest.string("scheduled_for")
                val iso = rawDate?.let { d ->
                    when {
                        d.contains('T') -> d
                        d.contains(' ') -> d.replace(' ', 'T') + "Z"
                        else -> d
                    }
                }
                if (num > 0 || iso != null) {
                    put(slug, KonkonLatestUpdate(chapterCount = num, releasedIso = iso))
                }
            }
        }
    }

    /** Extracts a sortable volume range start number from titles like "Chapter 101-200" or "Volume 2". */
    fun volumeSortKey(title: String): Int {
        val numMatch = Regex("""\d+""").find(title)
        return numMatch?.value?.toIntOrNull() ?: Int.MAX_VALUE
    }

    fun parseCatalog(rawJson: String): List<NovelSummary> {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val arr = root["data"] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val id = obj.long("id") ?: return@mapNotNull null
            val slug = obj.string("slug") ?: return@mapNotNull null
            val title = obj.string("title") ?: slug
            val genres = (obj["genres"] as? JsonArray)?.mapNotNull { g ->
                (g as? JsonObject)?.string("name")
            }.orEmpty()
            val primaryGenre = (obj["primary_genre"] as? JsonObject)?.string("name")
            val mergedGenres = if (!primaryGenre.isNullOrBlank() && genres.none { it.equals(primaryGenre, true) }) {
                listOf(primaryGenre) + genres
            } else {
                genres
            }
            val mediumKey = obj.string("featured_image_thumb_medium_key")
                ?: obj.string("featured_image_key")
            val smallKey = obj.string("featured_image_thumb_small_key")
                ?: mediumKey
            val statusStr = obj.string("novel_status").orEmpty()
            val tagline = obj.string("tagline").orEmpty().takeUnless { it.equals("null", true) }.orEmpty()

            NovelSummary(
                id = id,
                title = title,
                slug = slug,
                sourceId = SOURCE_ID,
                shortSynopsis = tagline,
                author = obj.string("author_name").orEmpty().trim(),
                genres = mergedGenres,
                tags = emptyList(),
                completed = statusStr.equals("completed", ignoreCase = true),
                viewCount = obj.long("total_views") ?: 0L,
                coverUrl = buildMediaUrl(mediumKey, width = 360),
                squareUrl = buildMediaUrl(smallKey, width = 260),
            )
        }
    }

    fun parseDetailPage(rawJson: String): KonkonDetailPage? {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val obj = root["data"] as? JsonObject ?: return null
        val id = obj.long("id") ?: return null
        val slug = obj.string("slug") ?: return null
        val title = obj.string("title") ?: slug

        val genres = (obj["genres"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.string("name") }.orEmpty()
        val tags = (obj["tags"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.string("name") }.orEmpty()
        val rawDesc = obj.string("description").orEmpty()
        val cleanDesc = splitParagraphs(rawDesc).joinToString("\n\n")
        val tagline = obj.string("tagline").orEmpty().takeUnless { it.equals("null", true) }.orEmpty()
        val coverKey = obj.string("featured_image_thumb_medium_key") ?: obj.string("featured_image_key")
        val statusStr = obj.string("novel_status").orEmpty()

        val pagination = obj["chapters_pagination"] as? JsonObject
        val currentPage = pagination?.int("current_page") ?: 1
        val lastPage = pagination?.int("last_page") ?: 1
        val total = pagination?.int("total") ?: 0

        val parsedChapters = mutableListOf<KonkonChapterMeta>()
        val volumes = obj["volumes"] as? JsonArray
        var fallbackOrder = (currentPage - 1) * (pagination?.int("per_page") ?: 100)
        volumes?.forEach { volElem ->
            val vol = volElem as? JsonObject ?: return@forEach
            val volId = vol.long("id") ?: 0L
            val volTitle = vol.string("title").orEmpty()
            val chArr = vol["chapters"] as? JsonArray ?: return@forEach
            chArr.forEach { chElem ->
                val ch = chElem as? JsonObject ?: return@forEach
                val chId = ch.long("id") ?: return@forEach
                fallbackOrder++
                val sortOrder = ch.int("sort_order") ?: fallbackOrder
                val isLocked = ch.bool("is_locked") ?: ch.bool("locked") ?: false
                parsedChapters.add(
                    KonkonChapterMeta(
                        id = chId,
                        index = sortOrder,
                        sortOrder = sortOrder,
                        volumeId = volId,
                        volumeTitle = volTitle,
                        slug = ch.string("slug").orEmpty(),
                        title = ch.string("title").orEmpty().ifBlank { "Chapter $sortOrder" },
                        free = !isLocked,
                        views = ch.long("views_count") ?: 0L,
                    ),
                )
            }
        }

        val detail = NovelDetail(
            id = id,
            title = title,
            slug = slug,
            sourceId = SOURCE_ID,
            synopsis = cleanDesc.ifBlank { tagline },
            shortSynopsis = tagline,
            author = obj.string("author_name").orEmpty().trim(),
            genres = genres,
            tags = tags,
            status = statusStr,
            completed = statusStr.equals("completed", ignoreCase = true),
            totalChapters = if (total > 0) total else parsedChapters.size,
            coverUrl = buildMediaUrl(coverKey, width = 420),
            totalViews = obj.long("total_views") ?: 0L,
            chapters = parsedChapters.map {
                ChapterInfo(
                    id = it.id,
                    title = it.title,
                    index = it.index,
                    free = it.free,
                    views = it.views,
                )
            },
        )
        return KonkonDetailPage(
            detail = detail,
            chapters = parsedChapters,
            currentPage = currentPage,
            lastPage = lastPage,
            totalChapters = if (total > 0) total else parsedChapters.size,
        )
    }

    fun parseChapter(
        rawJson: String,
        novelSlug: String,
        chapterIndex: Int,
        idToIndexMap: Map<Long, Int> = emptyMap(),
    ): ChapterContent? {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val obj = root["data"] as? JsonObject ?: return null
        val chId = obj.long("id") ?: 0L
        val title = obj.string("title").orEmpty().ifBlank { "Chapter $chapterIndex" }
        val isLocked = (obj.bool("is_locked") ?: false) || (obj.bool("locked") ?: false)
        val hasAccess = if (isLocked) false else (obj.bool("user_has_access") ?: true)
        val rawContent = if (!isLocked && hasAccess) obj.string("content").orEmpty() else ""

        val novelObj = obj["novel"] as? JsonObject
        val resolvedNovelSlug = novelObj?.string("slug") ?: novelSlug
        val projectTitle = novelObj?.string("title").orEmpty()
        val coverKey = novelObj?.string("featured_image_key")

        val nav = obj["nav"] as? JsonObject
        val prevObj = nav?.get("prev") as? JsonObject
        val nextObj = nav?.get("next") as? JsonObject
        val navChapters = nav?.get("chapters") as? JsonArray

        val navIndexMap = buildMap<Long, Int> {
            putAll(idToIndexMap)
            navChapters?.forEach { elem ->
                val c = elem as? JsonObject ?: return@forEach
                val id = c.long("id") ?: return@forEach
                val idx = c.int("index") ?: c.int("sort_order") ?: return@forEach
                putIfAbsent(id, idx)
            }
        }

        val prevRef = prevObj?.long("id")?.let { pid ->
            val pIdx = navIndexMap[pid] ?: (chapterIndex - 1).takeIf { it >= 0 }
            pIdx?.let {
                ChapterNavRef(
                    index = it,
                    slug = resolvedNovelSlug,
                    title = prevObj.string("title").orEmpty(),
                )
            }
        }
        val nextRef = nextObj?.long("id")?.let { nid ->
            val nIdx = navIndexMap[nid] ?: (chapterIndex + 1)
            ChapterNavRef(
                index = nIdx,
                slug = resolvedNovelSlug,
                title = nextObj.string("title").orEmpty(),
            )
        }

        val resolvedContent = buildString {
            append(rawContent)
            val note = obj.string("author_note").orEmpty().trim()
            if (note.isNotBlank() && note != "null" && rawContent.isNotBlank()) {
                append("\n\n<p><strong>Author's Note:</strong></p>\n")
                append(note)
            }
        }

        return ChapterContent(
            id = chId,
            slug = resolvedNovelSlug,
            sourceId = SOURCE_ID,
            index = chapterIndex,
            title = title,
            free = !isLocked,
            hasAccess = hasAccess && rawContent.isNotBlank(),
            releasedOn = obj.string("scheduled_for") ?: obj.string("created_at"),
            content = resolvedContent,
            projectId = novelObj?.long("id") ?: 0L,
            projectTitle = projectTitle,
            totalChapters = navChapters?.size ?: 0,
            prevChapter = prevRef,
            nextChapter = nextRef,
            coverUrl = buildMediaUrl(coverKey, width = 360),
        )
    }

    /** Cleans Konkon's HTML chapter content (strips empty spacer tags & inline styles). */
    fun splitParagraphs(html: String): List<String> {
        if (html.isBlank()) return emptyList()
        val cleaned = html
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace(Regex("(?is)<style.*?</style>"), "")
            .replace(Regex("(?is)<script.*?</script>"), "")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(?:p|div|h[1-6]|li|blockquote)>"), "\n\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&hellip;", "…")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&rsquo;", "’")
            .replace("&lsquo;", "‘")
            .replace("&rdquo;", "”")
            .replace("&ldquo;", "“")

        return cleaned
            .split(Regex("\n\\s*\n+"))
            .map { line -> line.trim().replace(Regex("\n{2,}"), "\n") }
            .filter { it.isNotBlank() }
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it != "null" }

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull
}
