package com.dreamyreader.app

import com.dreamyreader.app.extensions.SourceRegistry
import com.dreamyreader.app.extensions.konkon.KonkonInkSource
import com.dreamyreader.app.extensions.konkon.KonkonParser
import com.dreamyreader.app.extensions.store.ExtensionStoreManifest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KonkonParserTest {

    @Test
    fun buildMediaUrl_base64EncodesWithoutPadding() {
        val url = KonkonParser.buildMediaUrl("novels/abc/cover_medium.webp", width = 320, quality = 70)
        assertNotNull(url)
        assertTrue(url!!.startsWith("https://api-k.konkon.ink/api/media/k/"))
        assertTrue(url.endsWith("?w=320&q=70&format=webp"))
        assertFalse(url.substringBefore("?").contains("="))
    }

    @Test
    fun parseCatalog_extractsNovelsGenresAndCovers() {
        val raw = """
            {"data":[{"id":775,"title":"Sky Guild","slug":"sky-guild","tagline":"null","author_name":"FZX","featured_image_thumb_medium_key":"novels/775/cover_medium.webp","featured_image_thumb_small_key":"novels/775/cover_small.webp","total_views":4200,"novel_status":"completed","primary_genre":{"id":1,"name":"Fantasy"},"genres":[{"id":1,"name":"Fantasy"},{"id":2,"name":"Adventure"}]}]}
        """.trimIndent()
        val list = KonkonParser.parseCatalog(raw)
        assertEquals(1, list.size)
        val n = list.first()
        assertEquals(KonkonParser.SOURCE_ID, n.sourceId)
        assertEquals("sky-guild", n.slug)
        assertEquals("FZX", n.author)
        assertTrue(n.completed)
        assertEquals(listOf("Fantasy", "Adventure"), n.genres)
        assertEquals("", n.shortSynopsis)
        assertNotNull(n.coverUrl)
        assertNotNull(n.squareUrl)
    }

    @Test
    fun parseDetailPage_handlesLockedAndFreeChapters() {
        val raw = """
            {"data":{"id":815,"title":"Great King","slug":"great-king","author_name":"Author","description":"<p>Line one.</p><p><br>Line two.</p>","novel_status":"ongoing","total_views":900,"genres":[{"id":1,"name":"Action"}],"tags":[{"id":4,"name":"Clever"}],"chapters_pagination":{"current_page":1,"last_page":3,"per_page":100,"total":206},"volumes":[{"id":1,"title":"Vol 1","order":1,"chapters":[{"id":100,"title":"Ch 1","slug":"ch-1","sort_order":1,"is_locked":false,"views_count":50},{"id":101,"title":"Ch 2","slug":"ch-2","sort_order":2,"is_locked":true,"views_count":5}]}]}}
        """.trimIndent()
        val page = KonkonParser.parseDetailPage(raw)
        assertNotNull(page)
        page!!
        assertEquals(3, page.lastPage)
        assertEquals(206, page.totalChapters)
        assertEquals(2, page.chapters.size)
        assertTrue(page.chapters[0].free)
        assertFalse(page.chapters[1].free)
        assertTrue(page.detail.synopsis.contains("Line one."))
        assertEquals(listOf("Clever"), page.detail.tags)
    }

    @Test
    fun parseChapter_respectsLockFlagAndExtractsParagraphs() {
        val freeRaw = """
            {"data":{"id":71104,"title":"Chapter 17","is_locked":false,"locked":false,"user_has_access":true,"content":"<p><br><br></p><p>&ldquo;Hello!&rdquo;</p><p>Second line.</p>","novel":{"id":1,"slug":"my-book","title":"My Book"},"nav":{"prev":{"id":71103,"title":"Ch 16"},"next":{"id":71105,"title":"Ch 18"},"chapters":[{"id":71103,"index":16},{"id":71104,"index":17},{"id":71105,"index":18}]}}}
        """.trimIndent()
        val ch = KonkonParser.parseChapter(freeRaw, "my-book", 17)
        assertNotNull(ch)
        ch!!
        assertTrue(ch.free)
        assertTrue(ch.hasAccess)
        assertEquals(16, ch.prevChapter?.index)
        assertEquals(18, ch.nextChapter?.index)
        assertEquals(listOf("“Hello!”", "Second line."), KonkonParser.splitParagraphs(ch.content))

        val lockedRaw = """
            {"data":{"id":44188,"title":"Chapter 200","is_locked":true,"locked":true,"user_has_access":false,"content":"secret","novel":{"id":1,"slug":"my-book","title":"My Book"}}}
        """.trimIndent()
        val locked = KonkonParser.parseChapter(lockedRaw, "my-book", 200)
        assertNotNull(locked)
        assertFalse(locked!!.free)
        assertFalse(locked.hasAccess)
        assertEquals("", locked.content)
    }

    @Test
    fun registry_matchesKonkonDeepLinks() {
        val registry = SourceRegistry.defaultRegistry()
        assertNotNull(registry.getOrNull(KonkonParser.SOURCE_ID))
        val match = registry.resolveDeepLink("https://www.konkon.ink/read/my-awesome-novel")
        assertEquals(KonkonParser.SOURCE_ID, match?.sourceId)
        assertEquals("my-awesome-novel", match?.slug)
        val src = KonkonInkSource(OkHttpClient())
        assertEquals("https://www.konkon.ink/read/my-awesome-novel", src.novelWebUrl("my-awesome-novel"))
    }

    private val testJson = Json { ignoreUnknownKeys = true }

    @Test
    fun parseLatestUpdates_extractsChapterNumberAndIsoTimestamp() {
        val raw = """
            {"data":[{"slug":"male-knight","latest_chapter":{"title":"Chapter 500: Decisive Battle","scheduled_for":"2027-01-01 07:04:00","is_locked":false}},{"slug":"locked-book","latest_chapter":{"title":"Chapter 99","scheduled_for":"2027-01-02 10:00:00","is_locked":true}}]}
        """.trimIndent()
        val map = KonkonParser.parseLatestUpdates(raw)
        assertEquals(500, map["male-knight"]?.chapterCount)
        assertEquals("2027-01-01T07:04:00Z", map["male-knight"]?.releasedIso)
        assertEquals(0, map["locked-book"]?.chapterCount)
        assertEquals(101, KonkonParser.volumeSortKey("Chapter 101-200"))
        assertEquals(1, KonkonParser.volumeSortKey("Chapter 1-100"))
    }

    @Test
    fun storeManifest_decodesCleanly() {
        val raw = """
            {"schemaVersion":1,"repository":"https://github.com/arianuri/DreamyReader","extensions":[{"id":"konkon_ink","name":"Konkon","baseUrl":"https://www.konkon.ink","version":"1.1.0","language":"en","iconColor":"#2E9E6B","capabilities":["free_only_updates"]}]}
        """.trimIndent()
        val manifest = testJson.decodeFromString<ExtensionStoreManifest>(raw)
        assertEquals(1, manifest.extensions.size)
        assertEquals("konkon_ink", manifest.extensions.first().id)
    }
}
