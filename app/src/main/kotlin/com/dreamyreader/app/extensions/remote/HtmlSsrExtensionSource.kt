package com.dreamyreader.app.extensions.remote

import com.dreamyreader.app.data.ChapterContent
import com.dreamyreader.app.data.ChapterInfo
import com.dreamyreader.app.data.ChapterNavRef
import com.dreamyreader.app.data.NovelDetail
import com.dreamyreader.app.data.NovelSummary
import com.dreamyreader.app.extensions.NovelSource
import com.dreamyreader.app.extensions.SourceCapabilities
import com.dreamyreader.app.extensions.SourceMetadata
import com.dreamyreader.app.extensions.defaultSplitParagraphs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.io.IOException
import java.net.URI
import java.util.Collections

/**
 * Generic, data-driven [NovelSource] for server-rendered HTML websites
 * (`type = "html_ssr"`), powered by Jsoup CSS selectors defined in a remotely
 * updatable [RemoteExtensionDef] JSON manifest.
 *
 * Allows adding or fixing HTML/SSR novel sites (Laravel, WordPress, custom Blade, etc.)
 * purely over the air from GitHub — zero APK rebuild required once shipped.
 */
class HtmlSsrExtensionSource(
    val definition: RemoteExtensionDef,
    private val okHttpClient: OkHttpClient,
) : NovelSource {

    private data class CachedChapterRef(
        val id: Long,
        val index: Int,
        val slug: String,
        val url: String,
        val title: String,
        val free: Boolean,
        val releasedOn: String?,
    )

    private val chapterMetaCache = Collections.synchronizedMap(
        mutableMapOf<String, Map<Int, CachedChapterRef>>(),
    )

    private val parsedIconColor: Long = try {
        val clean = definition.iconColor.trim().removePrefix("#")
        when (clean.length) {
            6 -> ("FF$clean").toLong(16)
            8 -> clean.toLong(16)
            else -> 0xFFEA580C
        }
    } catch (_: Exception) {
        0xFFEA580C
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
            .header("Accept-Language", "en-US,en;q=0.9")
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
        return resolveAbsolute(definition.baseUrl, out)
    }

    private fun resolveAbsolute(baseUrl: String, href: String): String {
        val trimmed = href.trim()
        if (trimmed.isEmpty()) return baseUrl
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        // Java's URI.resolve() follows RFC 2396 and drops the last path segment for query-only
        // references like "?toc&page=2". Handle query-only hrefs per RFC 3986 §5.2.2.
        if (trimmed.startsWith("?")) {
            return baseUrl.substringBefore('#').substringBefore('?') + trimmed
        }
        return try {
            URI(baseUrl).resolve(trimmed).toString()
        } catch (_: Exception) {
            val cleanBase = baseUrl.trimEnd('/')
            "$cleanBase/${trimmed.trimStart('/')}"
        }
    }

    private fun stableId(key: String): Long {
        var h = -3750763034362895579L // FNV-1a 64-bit offset basis
        for (ch in key) {
            h = h xor ch.code.toLong()
            h *= 1099511628211L
        }
        return h and Long.MAX_VALUE
    }

    override suspend fun fetchCatalog(): List<NovelSummary> = coroutineScope {
        val map = definition.htmlCatalogMapping
            ?: throw IOException("Missing htmlCatalogMapping for ${definition.name}")
        val urlTpl = map.urlTemplate.ifBlank { definition.catalogPath }
        val page1Url = resolveUrl(urlTpl, mapOf("page" to "1"))
        val page1Html = getHtml(page1Url)
        val (page1Items, page1HasNext, detectedLastPage) = withContext(Dispatchers.Default) {
            parseCatalogPage(page1Html, page1Url, map)
        }

        if (page1Items.isEmpty()) {
            throw IOException("Unable to parse catalog from ${definition.name}")
        }

        val targetMax = when {
            map.maxPages <= 1 || !page1HasNext -> 1
            detectedLastPage != null -> detectedLastPage.coerceIn(1, map.maxPages)
            else -> map.maxPages
        }

        val extraPages = if (targetMax > 1) {
            val semaphore = Semaphore(map.concurrency.coerceIn(1, 8))
            (2..targetMax).map { page ->
                async {
                    semaphore.withPermit {
                        try {
                            val url = resolveUrl(urlTpl, mapOf("page" to page.toString()))
                            val html = getHtml(url)
                            withContext(Dispatchers.Default) {
                                parseCatalogPage(html, url, map).items
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            emptyList()
                        }
                    }
                }
            }.awaitAll()
        } else {
            emptyList()
        }

        buildList {
            val seen = HashSet<String>()
            for (item in page1Items) {
                if (seen.add(item.slug)) add(item)
            }
            for (pageList in extraPages) {
                for (item in pageList) {
                    if (seen.add(item.slug)) add(item)
                }
            }
        }
    }

    internal data class ParsedCatalogPage(
        val items: List<NovelSummary>,
        val hasNextPage: Boolean,
        val detectedLastPage: Int?,
    )

    internal fun parseCatalogPage(
        html: String,
        pageUrl: String,
        map: HtmlCatalogMapping,
    ): ParsedCatalogPage {
        val doc = Jsoup.parse(html, pageUrl)
        val elements = if (map.itemSelector.isNotBlank()) doc.select(map.itemSelector) else return ParsedCatalogPage(emptyList(), false, null)
        val slugRegex = Regex(map.slugRegex)
        val chRegex = Regex(map.chapterNumberRegex)
        val seen = HashSet<String>()

        val items = elements.mapNotNull { el ->
            val linkEl = el.selectFirst(map.linkSelector) ?: return@mapNotNull null
            val rawHref = linkEl.attr("href").trim()
            if (rawHref.isEmpty()) return@mapNotNull null
            val slug = slugRegex.find(rawHref)?.groupValues?.getOrNull(1)?.trim()
                ?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            if (!seen.add(slug)) return@mapNotNull null

            val titleEl = el.selectFirst(map.titleSelector) ?: linkEl
            val title = titleEl.attr("title").trim().ifBlank { titleEl.text().trim() }.ifBlank { slug }

            val coverEl = if (map.coverSelector.isNotBlank()) el.selectFirst(map.coverSelector) else null
            val rawCover = coverEl?.let { img ->
                val attrVal = img.attr(map.coverAttr).trim()
                attrVal.ifBlank { img.attr("data-src").trim() }.ifBlank { img.attr("src").trim() }
            }.orEmpty()
            val coverUrl = rawCover.takeIf { it.isNotBlank() && !it.startsWith("data:") }
                ?.let { resolveAbsolute(pageUrl, it) }

            val synopsis = if (map.synopsisSelector.isNotBlank()) {
                el.selectFirst(map.synopsisSelector)?.text()?.trim().orEmpty()
            } else {
                ""
            }
            val author = if (map.authorSelector.isNotBlank()) {
                el.selectFirst(map.authorSelector)?.text()?.trim().orEmpty()
            } else {
                ""
            }
            val statusStr = if (map.statusSelector.isNotBlank()) {
                el.selectFirst(map.statusSelector)?.text()?.trim().orEmpty()
            } else {
                ""
            }
            val genres = if (map.genresSelector.isNotBlank()) {
                el.select(map.genresSelector).map { it.text().trim() }.filter { it.isNotBlank() }.distinct()
            } else {
                emptyList()
            }

            val isLatestLocked = map.lockedBadgeSelector.isNotBlank() && el.selectFirst(map.lockedBadgeSelector) != null
            val chTitle = if (map.latestChapterTitleSelector.isNotBlank()) {
                val chEl = el.selectFirst(map.latestChapterTitleSelector)
                chEl?.attr("title")?.trim().orEmpty().ifBlank { chEl?.text()?.trim().orEmpty() }
            } else {
                ""
            }
            val chNum = if (!isLatestLocked && chTitle.isNotBlank()) {
                chRegex.find(chTitle)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            } else {
                0
            }

            val rawDate = if (map.latestChapterDateSelector.isNotBlank()) {
                val dEl = el.selectFirst(map.latestChapterDateSelector)
                dEl?.attr(map.latestChapterDateAttr)?.trim().orEmpty().ifBlank { dEl?.text()?.trim().orEmpty() }
            } else {
                ""
            }
            val isoDate = normalizeDate(rawDate)

            NovelSummary(
                id = stableId(slug),
                title = title,
                slug = slug,
                sourceId = definition.id,
                shortSynopsis = synopsis,
                author = author,
                genres = genres,
                completed = statusStr.contains(map.completedKeyword, ignoreCase = true),
                totalChapters = chNum,
                latestFreeChapter = chNum,
                latestRelease = isoDate,
                coverUrl = coverUrl,
                squareUrl = coverUrl,
            )
        }

        val hasNext = map.nextPageSelector.isNotBlank() && doc.selectFirst(map.nextPageSelector) != null
        val pageRegex = Regex("""[?&]page=(\d+)""")
        val maxPage = doc.select("a[href*='page=']")
            .mapNotNull { pageRegex.find(it.attr("href"))?.groupValues?.getOrNull(1)?.toIntOrNull() }
            .maxOrNull()

        return ParsedCatalogPage(items, hasNext, maxPage)
    }

    override suspend fun fetchNovelDetail(slug: String): NovelDetail {
        val map = definition.htmlDetailMapping
            ?: throw IOException("Missing htmlDetailMapping for ${definition.name}")
        val urlTpl = map.urlTemplate.ifBlank { definition.detailUrlTemplate }
        val firstUrl = resolveUrl(urlTpl, mapOf("slug" to slug, "page" to "1"))
        val firstHtml = getHtml(firstUrl)
        val parsed = withContext(Dispatchers.Default) { parseDetailPage(firstHtml, firstUrl, slug, map) }

        val collected = parsed.chapters.toMutableList()
        val seenSlugs = collected.mapTo(HashSet()) { it.slug }

        var nextUrl = parsed.nextPageUrl
        var page = 1
        while (nextUrl != null && page < map.maxPages) {
            page++
            val currentUrl = nextUrl
            val pageHtml = try {
                getHtml(currentUrl)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                break
            }
            val nextParsed = withContext(Dispatchers.Default) {
                parseChaptersFromHtml(pageHtml, currentUrl, map)
            }
            var added = 0
            for (ch in nextParsed.chapters) {
                if (seenSlugs.add(ch.slug)) {
                    collected.add(ch)
                    added++
                }
            }
            if (added == 0) break
            nextUrl = nextParsed.nextPageUrl
        }

        val ordered = if (map.chaptersReverseOrder) collected.asReversed() else collected
        val cachedRefs = ordered.mapIndexed { idx, ch ->
            CachedChapterRef(
                id = stableId("$slug/${ch.slug}"),
                index = idx + 1,
                slug = ch.slug,
                url = ch.url,
                title = ch.title,
                free = ch.free,
                releasedOn = ch.releasedOn,
            )
        }
        chapterMetaCache[slug] = cachedRefs.associateBy { it.index }

        return NovelDetail(
            id = stableId(slug),
            title = parsed.title.ifBlank { slug },
            slug = slug,
            sourceId = definition.id,
            synopsis = parsed.synopsis,
            shortSynopsis = parsed.synopsis.take(220),
            author = parsed.author,
            genres = parsed.genres,
            tags = parsed.tags,
            status = parsed.status,
            completed = parsed.status.contains(map.completedKeyword, ignoreCase = true),
            totalChapters = cachedRefs.size,
            coverUrl = parsed.coverUrl,
            chapters = cachedRefs.map { ref ->
                ChapterInfo(
                    id = ref.id,
                    title = ref.title,
                    index = ref.index,
                    free = ref.free,
                )
            },
        )
    }

    internal data class RawHtmlChapter(
        val slug: String,
        val url: String,
        val title: String,
        val free: Boolean,
        val releasedOn: String?,
    )

    internal data class ParsedDetailPage(
        val title: String,
        val coverUrl: String?,
        val author: String,
        val status: String,
        val genres: List<String>,
        val tags: List<String>,
        val synopsis: String,
        val chapters: List<RawHtmlChapter>,
        val nextPageUrl: String?,
    )

    internal data class ParsedChaptersPage(
        val chapters: List<RawHtmlChapter>,
        val nextPageUrl: String?,
    )

    internal fun parseDetailPage(
        html: String,
        pageUrl: String,
        slug: String,
        map: HtmlDetailMapping,
    ): ParsedDetailPage {
        val doc = Jsoup.parse(html, pageUrl)
        val title = doc.selectFirst(map.titleSelector)?.text()?.trim().orEmpty().ifBlank { slug }

        val coverEl = if (map.coverSelector.isNotBlank()) doc.selectFirst(map.coverSelector) else null
        val rawCover = coverEl?.let { img ->
            val v = img.attr(map.coverAttr).trim()
            v.ifBlank { img.attr("data-src").trim() }.ifBlank { img.attr("src").trim() }
        }.orEmpty()
        val coverUrl = rawCover.takeIf { it.isNotBlank() && !it.startsWith("data:") }
            ?.let { resolveAbsolute(pageUrl, it) }

        val author = if (map.authorSelector.isNotBlank()) {
            doc.selectFirst(map.authorSelector)?.text()?.trim().orEmpty()
        } else {
            ""
        }
        val status = if (map.statusSelector.isNotBlank()) {
            doc.selectFirst(map.statusSelector)?.text()?.trim().orEmpty()
        } else {
            ""
        }
        val genres = if (map.genresSelector.isNotBlank()) {
            doc.select(map.genresSelector).map { it.text().trim() }.filter { it.isNotBlank() }.distinct()
        } else {
            emptyList()
        }
        val tags = if (map.tagsSelector.isNotBlank()) {
            doc.select(map.tagsSelector).map { it.text().trim() }.filter { it.isNotBlank() }.distinct()
        } else {
            emptyList()
        }

        val synopsis = if (map.synopsisSelector.isNotBlank()) {
            val synEl = doc.selectFirst(map.synopsisSelector)?.clone()
            if (synEl != null) {
                map.synopsisRemoveSelectors.forEach { sel -> synEl.select(sel).remove() }
                extractBlockText(synEl)
            } else {
                ""
            }
        } else {
            ""
        }

        val chPage = parseChaptersFromDocument(doc, pageUrl, map)
        return ParsedDetailPage(
            title = title,
            coverUrl = coverUrl,
            author = author,
            status = status,
            genres = genres,
            tags = tags,
            synopsis = synopsis,
            chapters = chPage.chapters,
            nextPageUrl = chPage.nextPageUrl,
        )
    }

    internal fun parseChaptersFromHtml(
        html: String,
        pageUrl: String,
        map: HtmlDetailMapping,
    ): ParsedChaptersPage {
        val doc = Jsoup.parse(html, pageUrl)
        return parseChaptersFromDocument(doc, pageUrl, map)
    }

    private fun parseChaptersFromDocument(
        doc: Document,
        pageUrl: String,
        map: HtmlDetailMapping,
    ): ParsedChaptersPage {
        val chSlugRegex = Regex(map.chapterSlugRegex)
        val seen = HashSet<String>()
        val chapters = doc.select(map.chapterItemSelector).mapNotNull { row ->
            val linkEl = if (row.tagName().equals("a", true)) row else row.selectFirst(map.chapterLinkSelector)
                ?: return@mapNotNull null
            val rawHref = linkEl.attr("href").trim()
            if (rawHref.isEmpty()) return@mapNotNull null
            val fullUrl = resolveAbsolute(pageUrl, rawHref)

            val chSlug = (if (map.chapterSlugAttr.isNotBlank()) row.attr(map.chapterSlugAttr).trim() else "")
                .ifBlank { chSlugRegex.find(rawHref)?.groupValues?.getOrNull(1)?.trim().orEmpty() }
                .ifBlank { return@mapNotNull null }
            if (!seen.add(chSlug)) return@mapNotNull null

            val titleEl = if (map.chapterTitleSelector.isNotBlank()) row.selectFirst(map.chapterTitleSelector) ?: linkEl else linkEl
            val chTitle = linkEl.attr("title").trim()
                .ifBlank { titleEl.text().trim() }
                .ifBlank { chSlug }

            val locked = map.chapterLockedSelector.isNotBlank() && row.selectFirst(map.chapterLockedSelector) != null
            val rawDate = if (map.chapterDateSelector.isNotBlank()) {
                val dEl = row.selectFirst(map.chapterDateSelector)
                dEl?.attr(map.chapterDateAttr)?.trim().orEmpty().ifBlank { dEl?.text()?.trim().orEmpty() }
            } else {
                ""
            }
            RawHtmlChapter(
                slug = chSlug,
                url = fullUrl,
                title = chTitle,
                free = !locked,
                releasedOn = normalizeDate(rawDate),
            )
        }

        val nextUrl = if (map.nextPageSelector.isNotBlank()) {
            doc.selectFirst(map.nextPageSelector)?.attr("href")?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let { resolveAbsolute(pageUrl, it) }
        } else {
            null
        }
        return ParsedChaptersPage(chapters, nextUrl)
    }

    override suspend fun fetchChapter(slug: String, index: Int): ChapterContent {
        val map = definition.htmlChapterMapping
            ?: throw IOException("Missing htmlChapterMapping for ${definition.name}")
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

        val html = getHtml(ref.url)
        return withContext(Dispatchers.Default) {
            parseChapterHtml(html, ref.url, slug, index, ref, cached, map)
        }
    }

    internal fun parseChapterHtml(
        html: String,
        pageUrl: String,
        slug: String,
        index: Int,
        titleFallback: String,
        map: HtmlChapterMapping,
    ): ChapterContent {
        val ref = CachedChapterRef(stableId("$slug/$index"), index, "", pageUrl, titleFallback, true, null)
        return parseChapterHtml(html, pageUrl, slug, index, ref, mapOf(index to ref), map)
    }

    private fun parseChapterHtml(
        html: String,
        pageUrl: String,
        slug: String,
        index: Int,
        ref: CachedChapterRef,
        cached: Map<Int, CachedChapterRef>,
        map: HtmlChapterMapping,
    ): ChapterContent {
        val doc = Jsoup.parse(html, pageUrl)
        val article = doc.selectFirst(map.articleSelector)

        val lockedByAttr = map.lockedAttr.isNotBlank() && article != null &&
            article.attr(map.lockedAttr).trim().let { it == "1" || it.equals("true", true) }
        val lockedBySelector = map.lockedSelector.isNotBlank() && doc.selectFirst(map.lockedSelector) != null
        if (lockedByAttr || lockedBySelector) {
            return ChapterContent(ref.id, slug, definition.id, index, ref.title, free = false, hasAccess = false)
        }

        val title = (if (map.titleAttr.isNotBlank()) article?.attr(map.titleAttr)?.trim().orEmpty() else "")
            .ifBlank { doc.selectFirst(map.titleSelector)?.text()?.trim().orEmpty() }
            .ifBlank { ref.title }

        val contentRoot = (if (map.contentSelector.isNotBlank()) doc.selectFirst(map.contentSelector) else article)?.clone()
        val paragraphs = if (contentRoot != null) {
            map.removeSelectors.forEach { sel -> contentRoot.select(sel).remove() }
            extractParagraphsFromElement(contentRoot, map.paragraphSelector)
        } else {
            emptyList()
        }

        val contentText = paragraphs.joinToString("\n\n")
        val rawDate = if (map.dateSelector.isNotBlank()) {
            val dEl = doc.selectFirst(map.dateSelector)
            dEl?.attr(map.dateAttr)?.trim().orEmpty().ifBlank { dEl?.text()?.trim().orEmpty() }
        } else {
            ""
        }

        val urlToRef = cached.values.associateBy { normalizePathKey(it.url) }
        val prevUrlRaw = extractNavAttrOrHref(article, doc, map.prevUrlAttr, map.prevUrlSelector)
        val nextUrlRaw = extractNavAttrOrHref(article, doc, map.nextUrlAttr, map.nextUrlSelector)
        val prevRef = prevUrlRaw?.let { raw ->
            val target = urlToRef[normalizePathKey(resolveAbsolute(pageUrl, raw))]
            if (target != null && target.free) {
                val pTitle = if (map.prevTitleAttr.isNotBlank()) article?.attr(map.prevTitleAttr)?.trim().orEmpty() else ""
                ChapterNavRef(target.index, slug, pTitle.ifBlank { target.title })
            } else {
                null
            }
        }
        val nextRef = nextUrlRaw?.let { raw ->
            val target = urlToRef[normalizePathKey(resolveAbsolute(pageUrl, raw))]
            if (target != null && target.free) {
                val nTitle = if (map.nextTitleAttr.isNotBlank()) article?.attr(map.nextTitleAttr)?.trim().orEmpty() else ""
                ChapterNavRef(target.index, slug, nTitle.ifBlank { target.title })
            } else {
                null
            }
        }

        return ChapterContent(
            id = ref.id,
            slug = slug,
            sourceId = definition.id,
            index = index,
            title = title,
            free = true,
            hasAccess = contentText.isNotBlank(),
            releasedOn = normalizeDate(rawDate) ?: ref.releasedOn,
            content = contentText,
            totalChapters = cached.size,
            prevChapter = prevRef,
            nextChapter = nextRef,
        )
    }

    private fun extractNavAttrOrHref(
        article: Element?,
        doc: Document,
        attrName: String,
        selector: String,
    ): String? {
        if (attrName.isNotBlank() && article != null) {
            val v = article.attr(attrName).trim()
            if (v.isNotEmpty()) return v
        }
        if (selector.isNotBlank()) {
            val v = doc.selectFirst(selector)?.attr("href")?.trim().orEmpty()
            if (v.isNotEmpty()) return v
        }
        return null
    }

    private fun normalizePathKey(url: String): String = try {
        URI(url).path.orEmpty().trimEnd('/')
    } catch (_: Exception) {
        url.substringBefore('?').trimEnd('/')
    }

    private fun extractBlockText(root: Element): String {
        root.select("br").after("\\n\\n")
        root.select("p, div").after("\\n\\n")
        val text = root.text().replace("\\n", "\n")
        return text.split(Regex("""\n{2,}"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("<!--[") }
            .joinToString("\n\n")
    }

    private fun extractParagraphsFromElement(root: Element, paragraphSelector: String): List<String> {
        val raw = if (paragraphSelector.isNotBlank()) {
            val selected = root.select(paragraphSelector)
                .map { it.text().trim() }
                .filter { it.isNotBlank() }
            if (selected.isNotEmpty()) selected else defaultSplitParagraphs(root.text())
        } else {
            defaultSplitParagraphs(root.text())
        }
        return raw.filter { line ->
            val t = line.trim()
            t.isNotEmpty() && !t.startsWith("<!--[")
        }
    }

    private fun normalizeDate(raw: String?): String? {
        val d = raw?.trim().orEmpty()
        if (d.isEmpty()) return null
        return when {
            d.contains('T') -> d
            Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}""").matches(d) -> d.replace(' ', 'T') + "Z"
            else -> d
        }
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

    override fun novelWebUrl(slug: String): String =
        if (definition.webNovelUrlTemplate.isNotBlank()) {
            definition.webNovelUrlTemplate.replace("{slug}", slug)
        } else {
            "${definition.baseUrl.trimEnd('/')}/${definition.deepLinkPrefix}/$slug"
        }

    override fun chapterWebUrl(slug: String, index: Int): String =
        chapterMetaCache[slug]?.get(index)?.url ?: novelWebUrl(slug)
}
