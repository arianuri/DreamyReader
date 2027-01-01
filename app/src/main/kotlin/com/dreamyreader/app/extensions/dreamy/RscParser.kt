package com.dreamyreader.app.extensions.dreamy

import com.dreamyreader.app.data.*
import com.dreamyreader.app.extensions.defaultSplitParagraphs

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.nio.charset.StandardCharsets

/**
 * Pure Kotlin parser for Next.js App Router RSC payloads embedded in
 * dreamy-translations.com HTML pages (`self.__next_f.push([1,"..."])`).
 */
object RscParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private const val PUSH_PREFIX = "self.__next_f.push([1,\""

    private val REF_REGEX = Regex("""^\$([0-9a-zA-Z]+)$""")

    /**
     * Joins and JSON-unescapes all string RSC payload chunks from an HTML page.
     * Uses an O(n) linear scanner instead of regex alternation so huge Next.js
     * payloads (300 KB – 2 MB+) never cause Regex StackOverflowError on Android.
     */
    fun extractRscStream(html: String): String {
        val sb = StringBuilder(html.length / 2)
        var searchFrom = 0
        while (true) {
            val prefixIdx = html.indexOf(PUSH_PREFIX, searchFrom)
            if (prefixIdx < 0) break
            val contentStart = prefixIdx + PUSH_PREFIX.length
            var i = contentStart
            var escaped = false
            var endIdx = -1
            while (i < html.length) {
                val c = html[i]
                if (escaped) {
                    escaped = false
                } else if (c == '\\') {
                    escaped = true
                } else if (c == '"') {
                    endIdx = i
                    break
                }
                i++
            }
            if (endIdx < 0) break
            val rawLiteral = html.substring(contentStart, endIdx)
            val unescaped = try {
                json.parseToJsonElement("\"$rawLiteral\"").jsonPrimitive.content
            } catch (_: Exception) {
                unescapeFallback(rawLiteral)
            }
            sb.append(unescaped)
            if (!unescaped.endsWith('\n')) sb.append('\n')
            searchFrom = endIdx + 1
        }
        return sb.toString()
    }

    private fun unescapeFallback(raw: String): String {
        val out = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    '\\' -> { out.append('\\'); i += 2 }
                    '"' -> { out.append('"'); i += 2 }
                    'n' -> { out.append('\n'); i += 2 }
                    'r' -> { out.append('\r'); i += 2 }
                    't' -> { out.append('\t'); i += 2 }
                    'u' -> {
                        if (i + 5 < raw.length) {
                            val hex = raw.substring(i + 2, i + 6)
                            val code = hex.toIntOrNull(16)
                            if (code != null) {
                                out.append(code.toChar())
                                i += 6
                            } else {
                                out.append(c); i++
                            }
                        } else {
                            out.append(c); i++
                        }
                    }
                    else -> { out.append(next); i += 2 }
                }
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }

    /**
     * Extracts a balanced JSON object starting at [markerIndex] (pointing to `{`)
     * while respecting string literals and backslash escapes.
     */
    internal fun extractBalancedJson(source: String, startIndex: Int): String? {
        if (startIndex < 0 || startIndex >= source.length) return null
        val open = source[startIndex]
        val close = when (open) {
            '{' -> '}'
            '[' -> ']'
            else -> return null
        }
        var depth = 0
        var inString = false
        var escaped = false
        for (i in startIndex until source.length) {
            val ch = source[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
            } else {
                when (ch) {
                    '"' -> inString = true
                    open -> depth++
                    close -> {
                        depth--
                        if (depth == 0) {
                            return source.substring(startIndex, i + 1)
                        }
                    }
                }
            }
        }
        return null
    }

    /**
     * Resolves a Next.js RSC byte-length-prefixed text chunk:
     * `<refId>:T<hexByteLength>,<utf8Text>`
     */
    internal fun resolveTextRef(stream: String, refId: String): String? {
        val marker = "$refId:T"
        var searchFrom = 0
        while (true) {
            val idx = stream.indexOf(marker, searchFrom)
            if (idx < 0) return null
            // Ensure marker begins at start of stream or immediately after newline / closing brace / bracket
            val validStart = idx == 0 || stream[idx - 1] == '\n'
            if (validStart) {
                val commaIdx = stream.indexOf(',', idx + marker.length)
                if (commaIdx > idx) {
                    val hexLen = stream.substring(idx + marker.length, commaIdx)
                    val byteLen = hexLen.toIntOrNull(16)
                    if (byteLen != null && byteLen >= 0) {
                        val contentStart = commaIdx + 1
                        val tailBytes = stream.substring(contentStart).toByteArray(StandardCharsets.UTF_8)
                        val sliceLen = minOf(byteLen, tailBytes.size)
                        return String(tailBytes, 0, sliceLen, StandardCharsets.UTF_8)
                    }
                }
            }
            searchFrom = idx + marker.length
        }
    }

    fun parseSeriesCatalog(html: String): List<NovelSummary> {
        val stream = extractRscStream(html)
        val startIdx = stream.indexOf("{\"projects\":[")
        if (startIdx < 0) return emptyList()
        val objJson = extractBalancedJson(stream, startIdx) ?: return emptyList()
        val root = json.parseToJsonElement(objJson).jsonObject
        val projects = root["projects"]?.jsonArray ?: return emptyList()
        val squareUrls = root["squareImageUrls"].asStringMap()
        val coverUrls = root["coverImageUrls"].asStringMap()

        return projects.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val id = obj.long("id") ?: return@mapNotNull null
            val slug = obj.string("slug") ?: return@mapNotNull null
            val title = obj.string("title") ?: slug
            val idKey = id.toString()
            NovelSummary(
                id = id,
                title = title,
                slug = slug,
                shortSynopsis = obj.string("short_synopsis").orEmpty().trim(),
                author = obj.string("author").orEmpty().trim(),
                genres = obj.stringList("genres"),
                tags = obj.stringList("tags"),
                totalChapters = obj.int("total_chapters") ?: 0,
                latestFreeChapter = obj.int("latest_free_chapter") ?: 0,
                numberPremiumChapters = obj.int("number_premium_chapters") ?: 0,
                completed = obj.bool("completed") ?: false,
                dreamyCommission = obj.bool("dreamy_commission") ?: false,
                latestRelease = obj.string("latest_release"),
                lastUpdatedAt = obj.string("last_updated_at"),
                createdAt = obj.string("created_at"),
                viewCount = obj.long("view_count") ?: 0L,
                illustrationCount = obj.int("illustration_count") ?: 0,
                editedChaptersCount = obj.int("edited_chapters_count") ?: 0,
                coverUrl = coverUrls[idKey] ?: obj.string("cover"),
                squareUrl = squareUrls[idKey] ?: obj.string("square_main"),
            )
        }
    }

    fun parseSchedules(html: String): List<ScheduleEntry> {
        val stream = extractRscStream(html)
        val startIdx = stream.indexOf("{\"schedules\":[")
        if (startIdx < 0) return emptyList()
        val objJson = extractBalancedJson(stream, startIdx) ?: return emptyList()
        val root = json.parseToJsonElement(objJson).jsonObject
        val arr = root["schedules"]?.jsonArray ?: return emptyList()
        val coverUrls = root["squareImageUrls"].asStringMap().ifEmpty {
            root["coverUrls"].asStringMap()
        }
        val dayNames = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val project = obj["project"] as? JsonObject ?: return@mapNotNull null
            val projectId = obj.long("project_id") ?: project.long("id") ?: return@mapNotNull null
            val slug = project.string("slug") ?: return@mapNotNull null
            val title = project.string("title") ?: slug
            val daysMap = buildMap<String, Int> {
                for (day in dayNames) {
                    val active = obj.bool(day) ?: false
                    val count = obj.int("${day}_chapters") ?: 0
                    if (active && count > 0) put(day, count)
                }
            }
            ScheduleEntry(
                projectId = projectId,
                title = title,
                slug = slug,
                completed = project.bool("completed") ?: false,
                premiumChapters = project.int("number_premium_chapters") ?: 0,
                releaseTimeIso = obj.string("releaseTimeIso"),
                chaptersCount = obj.int("chaptersCount") ?: 1,
                days = daysMap,
                coverUrl = coverUrls[projectId.toString()],
            )
        }
    }

    fun parseNovelDetail(html: String): NovelDetail? {
        val stream = extractRscStream(html)
        val startIdx = stream.indexOf("{\"project\":{")
        if (startIdx < 0) return null
        val objJson = extractBalancedJson(stream, startIdx) ?: return null
        val root = json.parseToJsonElement(objJson).jsonObject
        val project = root["project"] as? JsonObject ?: return null
        val id = project.long("id") ?: return null
        val slug = project.string("slug") ?: return null
        val title = project.string("title") ?: slug
        val viewsMap = root["chapterViews"].asLongMap()
        val chapters = root["chapters"]?.jsonArray?.mapNotNull { elem ->
            val ch = elem as? JsonObject ?: return@mapNotNull null
            val chId = ch.long("id") ?: return@mapNotNull null
            val idx = ch.int("index") ?: return@mapNotNull null
            ChapterInfo(
                id = chId,
                title = cleanChapterTitle(ch.string("title").orEmpty(), idx),
                index = idx,
                free = ch.bool("free") ?: true,
                views = viewsMap[chId] ?: 0L,
            )
        }?.sortedBy { it.index }.orEmpty()

        val illustrations = root["illustrations"]?.jsonArray?.mapNotNull { elem ->
            val ill = elem as? JsonObject ?: return@mapNotNull null
            val illId = ill.long("id") ?: return@mapNotNull null
            val imgUrl = ill.string("imageUrl") ?: ill.string("originalUrl") ?: return@mapNotNull null
            val chIdx = ill.int("chapterIndex") ?: 0
            val rawTitle = ill.string("chapterTitle").orEmpty()
            NovelIllustration(
                id = illId,
                chapterId = ill.long("chapterId") ?: 0L,
                chapterIndex = chIdx,
                chapterTitle = cleanIllustrationTitle(rawTitle, chIdx),
                imageUrl = imgUrl,
                originalUrl = ill.string("originalUrl"),
            )
        }?.sortedWith(compareBy({ it.chapterIndex }, { it.id })).orEmpty()

        return NovelDetail(
            id = id,
            title = title,
            slug = slug,
            synopsis = project.string("synopsis").orEmpty().trim(),
            shortSynopsis = project.string("short_synopsis").orEmpty().trim(),
            author = project.string("author").orEmpty().trim(),
            genres = project.stringList("genres"),
            tags = project.stringList("tags"),
            status = project.string("status").orEmpty(),
            completed = project.bool("completed") ?: false,
            totalChapters = project.int("total_chapters") ?: chapters.size,
            editedChaptersCount = project.int("edited_chapters_count") ?: 0,
            coverUrl = root.string("coverUrl"),
            totalViews = root.long("totalViews") ?: 0L,
            themeColors = (root["themeColors"] as? JsonObject)?.toThemeColors(),
            chapters = chapters,
            illustrations = illustrations,
        )
    }

    fun parseChapter(html: String): ChapterContent? {
        val stream = extractRscStream(html)
        val marker = "\"chapter\":{"
        val chKeyIdx = stream.indexOf(marker)
        if (chKeyIdx < 0) return null
        // Walk back to the enclosing `{`
        val startIdx = stream.lastIndexOf('{', chKeyIdx)
        if (startIdx < 0) return null
        val objJson = extractBalancedJson(stream, startIdx) ?: return null
        val root = json.parseToJsonElement(objJson).jsonObject
        val ch = root["chapter"] as? JsonObject ?: return null
        val project = root["project"] as? JsonObject
        val slug = ch.string("slug") ?: project?.string("slug") ?: return null
        val index = ch.int("index") ?: 0
        val free = ch.bool("free") ?: true
        val hasAccess = root.bool("hasAccess") ?: free
        val rawContent = ch.string("content").orEmpty()
        val resolvedContent = if (free && hasAccess) {
            val refMatch = REF_REGEX.matchEntire(rawContent.trim())
            if (refMatch != null) {
                resolveTextRef(stream, refMatch.groupValues[1]).orEmpty()
            } else {
                rawContent
            }
        } else {
            ""
        }

        val recommended = root["recommendedProjects"]?.jsonArray?.mapNotNull { elem ->
            val rec = elem as? JsonObject ?: return@mapNotNull null
            val recId = rec.long("id") ?: return@mapNotNull null
            val recSlug = rec.string("slug") ?: return@mapNotNull null
            NovelSummary(
                id = recId,
                title = rec.string("title") ?: recSlug,
                slug = recSlug,
                genres = rec.stringList("genres"),
                tags = rec.stringList("tags"),
                coverUrl = rec.string("cover"),
                squareUrl = rec.string("square_main"),
            )
        }.orEmpty()

        return ChapterContent(
            id = ch.long("id") ?: 0L,
            slug = slug,
            index = index,
            title = cleanChapterTitle(ch.string("title").orEmpty(), index),
            free = free,
            hasAccess = hasAccess,
            releasedOn = ch.string("released_on"),
            content = resolvedContent.trim(),
            projectId = project?.long("id") ?: 0L,
            projectTitle = project?.string("title").orEmpty(),
            totalChapters = root.int("totalChapters") ?: project?.int("totalChapters") ?: 0,
            prevChapter = (root["prevChapter"] as? JsonObject)?.toNavRef(),
            nextChapter = (root["nextChapter"] as? JsonObject)?.toNavRef(),
            themeColors = (root["themeColors"] as? JsonObject)?.toThemeColors(),
            coverUrl = root.string("coverUrl"),
            recommended = recommended,
        )
    }

    /** Formats chapter text cleanly into readable paragraphs. */
    fun splitParagraphs(content: String): List<String> {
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

    internal fun cleanChapterTitle(raw: String, index: Int): String {
        val cleaned = raw.trim().trimEnd(':', ' ', '-', '—', '·')
        return when {
            cleaned.isBlank() -> if (index == 0) "Prologue" else "Chapter $index"
            else -> cleaned
        }
    }

    internal fun cleanIllustrationTitle(raw: String, index: Int): String {
        val withoutTag = raw.replace(Regex("""\s*\(Illustrations?\)\s*""", RegexOption.IGNORE_CASE), " ").trim()
        return cleanChapterTitle(withoutTag, index)
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            ?: (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it != "null" }

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull

    private fun JsonObject.stringList(key: String): List<String> =
        (this[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()

    private fun JsonElement?.asStringMap(): Map<String, String> {
        val obj = this as? JsonObject ?: return emptyMap()
        return buildMap {
            for ((k, v) in obj) {
                val str = (v as? JsonPrimitive)?.contentOrNull
                if (!str.isNullOrBlank() && str != "null") put(k, str)
            }
        }
    }

    private fun JsonElement?.asLongMap(): Map<Long, Long> {
        val obj = this as? JsonObject ?: return emptyMap()
        return buildMap {
            for ((k, v) in obj) {
                val id = k.toLongOrNull() ?: continue
                val count = (v as? JsonPrimitive)?.longOrNull ?: continue
                put(id, count)
            }
        }
    }

    private fun JsonObject.toThemeColors(): NovelThemeColors = NovelThemeColors(
        r = int("R") ?: 124,
        g = int("G") ?: 77,
        b = int("B") ?: 255,
        sr = int("S_R") ?: 236,
        sg = int("S_G") ?: 72,
        sb = int("S_B") ?: 153,
    )

    private fun JsonObject.toNavRef(): ChapterNavRef? {
        val slug = string("slug") ?: return null
        val index = int("index") ?: return null
        return ChapterNavRef(
            index = index,
            slug = slug,
            title = cleanChapterTitle(string("title").orEmpty(), index),
        )
    }
}
