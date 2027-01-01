package com.dreamyreader.app

import com.dreamyreader.app.data.BlacklistMode
import com.dreamyreader.app.data.BlacklistState
import com.dreamyreader.app.data.DreamyRepository
import com.dreamyreader.app.data.NovelSummary
import com.dreamyreader.app.data.SortOption
import com.dreamyreader.app.data.StatusFilter
import com.dreamyreader.app.data.TagFilterState
import com.dreamyreader.app.extensions.dreamy.RscParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class RscParserTest {

    private fun wrapPush(payload: String): String {
        val escaped = payload
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
        return """<html><body><script>self.__next_f.push([1,"$escaped"])</script></body></html>"""
    }

    @Test
    fun parseSeriesCatalog_extractsProjectsAndImageMaps() {
        val payload = """
            30:["$","${'$'}L35",null,{"projects":[{"id":216,"title":"93 Years Until the Rescue Ship Arrives","slug":"9yutrsa","short_synopsis":"A bizarre planet.","created_at":"2026-01-08T14:19:08Z","genres":["Sci-Fi","Horror"],"tags":["AI","Survival"],"total_chapters":241,"author":"싸이킥","latest_free_chapter":241,"number_premium_chapters":0,"completed":true,"dreamy_commission":false,"latest_release":"2026-08-26T05:19:00Z","last_updated_at":"2026-08-26T05:19:00Z","view_count":382020}],"squareImageUrls":{"216":"https://cdn.example/216/sq.webp"},"coverImageUrls":{"216":"https://cdn.example/216/cov.webp"}}]
        """.trimIndent()
        val html = wrapPush(payload)
        val result = RscParser.parseSeriesCatalog(html)
        assertEquals(1, result.size)
        val novel = result.first()
        assertEquals("9yutrsa", novel.slug)
        assertEquals("싸이킥", novel.author)
        assertEquals(241, novel.totalChapters)
        assertTrue(novel.completed)
        assertEquals(listOf("Sci-Fi", "Horror"), novel.genres)
        assertEquals("https://cdn.example/216/sq.webp", novel.squareUrl)
        assertEquals("https://cdn.example/216/cov.webp", novel.coverUrl)
    }

    @Test
    fun parseNovelDetail_extractsChaptersThemeColorsAndViews() {
        val payload = """
            2f:["$","${'$'}L34",null,{"project":{"id":1,"title":"Starlight Café","slug":"starlight","synopsis":"Cozy fantasy café.","short_synopsis":"Cozy.","author":"Mira","genres":["Fantasy","Slice of Life"],"tags":["Cooking","Warm"],"status":"dreamy","completed":false,"total_chapters":2},"chapters":[{"id":10,"title":"Starlight :: ","index":1,"free":true},{"id":9,"title":"Prologue","index":0,"free":true},{"id":11,"title":"Locked Bonus","index":2,"free":false}],"themeColors":{"R":100,"G":50,"B":220,"S_R":240,"S_G":100,"S_B":160},"coverUrl":"https://cdn.example/star.webp","totalViews":12500,"chapterViews":{"9":4200,"10":3100},"illustrations":[{"id":200,"chapterId":10,"chapterIndex":1,"chapterTitle":"Opening Night (Illustration)","imageUrl":"https://cdn.example/ill1.webp","originalUrl":"https://cdn.example/ill1_orig.webp"}]}]
        """.trimIndent()
        val detail = RscParser.parseNovelDetail(wrapPush(payload))
        assertNotNull(detail)
        detail!!
        assertEquals("Starlight Café", detail.title)
        assertEquals(3, detail.chapters.size)
        assertEquals(0, detail.chapters[0].index)
        assertEquals("Starlight", detail.chapters[1].title)
        assertFalse(detail.chapters[2].free)
        assertEquals(4200L, detail.chapters[0].views)
        assertEquals(220, detail.themeColors?.b)
        assertEquals(1, detail.illustrations.size)
        assertEquals("Opening Night", detail.illustrations[0].chapterTitle)
        assertEquals(1, detail.illustrations[0].chapterIndex)
        assertEquals("https://cdn.example/ill1.webp", detail.illustrations[0].imageUrl)
        assertEquals("https://cdn.example/ill1_orig.webp", detail.illustrations[0].originalUrl)
    }

    @Test
    fun parseChapter_resolvesUtf8ByteLengthTextRef() {
        val body = "“Hello world…”\n\nSecond paragraph with café."
        val byteLenHex = body.toByteArray(StandardCharsets.UTF_8).size.toString(16)
        val payload = "48:T$byteLenHex,$body\n" +
            """42:["$","${'$'}L47",null,{"slug":"starlight","chapter":{"id":10,"free":true,"slug":"starlight","index":1,"title":"Chapter 1","status":"published","content":"${'$'}48","released_on":"2026-12-01T00:00:00Z"},"project":{"id":1,"title":"Starlight Café","slug":"starlight","totalChapters":10},"prevChapter":{"index":0,"slug":"starlight","title":"Prologue"},"nextChapter":{"index":2,"slug":"starlight","title":"Chapter 2"},"hasAccess":true,"recommendedProjects":[]}]"""

        val ch = RscParser.parseChapter(wrapPush(payload))
        assertNotNull(ch)
        ch!!
        assertEquals(body, ch.content)
        val paragraphs = RscParser.splitParagraphs(ch.content)
        assertEquals(2, paragraphs.size)
        assertEquals("“Hello world…”", paragraphs[0])
        assertEquals("Second paragraph with café.", paragraphs[1])
        assertEquals(0, ch.prevChapter?.index)
        assertEquals(2, ch.nextChapter?.index)
    }

    @Test
    fun parseChapter_respectsPremiumLock() {
        val body = "Should never be returned when locked"
        val byteLenHex = body.toByteArray(StandardCharsets.UTF_8).size.toString(16)
        val payload = """
            48:T$byteLenHex,$body
            42:["$","${'$'}L47",null,{"slug":"starlight","chapter":{"id":11,"free":false,"slug":"starlight","index":2,"title":"Chapter 2","status":"published","content":"${'$'}48"},"project":{"id":1,"title":"Starlight Café","slug":"starlight","totalChapters":10},"hasAccess":false}]
        """.trimIndent()
        val ch = RscParser.parseChapter(wrapPush(payload))
        assertNotNull(ch)
        assertFalse(ch!!.free)
        assertFalse(ch.hasAccess)
        assertEquals("", ch.content)
    }

    @Test
    fun parseSchedules_extractsDayCounts() {
        val payload = """
            1a:["$","${'$'}L23",null,{"schedules":[{"project_id":42,"Sunday":false,"Monday":true,"Tuesday":false,"Wednesday":true,"Thursday":false,"Friday":false,"Saturday":false,"Sunday_chapters":0,"Monday_chapters":2,"Tuesday_chapters":0,"Wednesday_chapters":1,"Thursday_chapters":0,"Friday_chapters":0,"Saturday_chapters":0,"project":{"id":42,"title":"Moonlit Garden","slug":"moonlit","completed":false,"number_premium_chapters":5},"releaseTimeIso":"2026-12-29T00:00:00Z","chaptersCount":2}],"squareImageUrls":{"42":"https://cdn.example/42.webp"}}]
        """.trimIndent()
        val list = RscParser.parseSchedules(wrapPush(payload))
        assertEquals(1, list.size)
        assertEquals(2, list[0].days["Monday"])
        assertEquals(1, list[0].days["Wednesday"])
        assertNull(list[0].days["Sunday"])
    }

    @Test
    fun parseChapter_handlesInlineTextAndHtmlEntities() {
        val payload = """42:["$","${'$'}L47",null,{"slug":"ipuagwbtfp","chapter":{"id":237,"free":true,"slug":"ipuagwbtfp","index":237,"title":"Reopening","status":"published","content":"Eden Theme Park &amp; Café.\n\n&quot;Welcome!&quot;"},"project":{"id":174,"title":"I Picked Up a Grimoire Written by an Outer God","slug":"ipuagwbtfp","totalChapters":250},"prevChapter":{"index":236,"slug":"ipuagwbtfp","title":"Prev"},"nextChapter":{"index":238,"slug":"ipuagwbtfp","title":"Next"},"hasAccess":true,"recommendedProjects":[]}]"""
        val ch = RscParser.parseChapter(wrapPush(payload))
        assertNotNull(ch)
        ch!!
        assertEquals("Reopening", ch.title)
        assertEquals("I Picked Up a Grimoire Written by an Outer God", ch.projectTitle)
        val paras = RscParser.splitParagraphs(ch.content)
        assertEquals(listOf("Eden Theme Park & Café.", "\"Welcome!\""), paras)
    }

    @Test
    fun blacklistMatchingAndModes_workProperly() {
        val n1 = NovelSummary(
            id = 1,
            title = "Cozy Bakery",
            slug = "bakery",
            author = "Alice",
            genres = listOf("Fantasy", "Slice of Life"),
            tags = listOf("Cooking", "Healing"),
            totalChapters = 50,
            completed = true,
            viewCount = 5000,
        )
        val n2 = NovelSummary(
            id = 2,
            title = "Dark Dungeon",
            slug = "dungeon",
            author = "Bob",
            genres = listOf("Dark", "Action"),
            tags = listOf("Gore", "Survival"),
            totalChapters = 120,
            completed = false,
            viewCount = 9000,
        )
        val bl = BlacklistState(tags = setOf("Gore"), mode = BlacklistMode.HIDE)
        assertNull(bl.matchReason(n1))
        assertEquals("Tag: Gore", bl.matchReason(n2))

        val filter = TagFilterState(
            includedGenres = setOf("Fantasy"),
            statusFilter = StatusFilter.COMPLETED,
            sortOption = SortOption.POPULAR,
        )
        val matches = listOf(n1, n2).filter { bl.matchReason(it) == null }
            .filter { filter.statusFilter == StatusFilter.COMPLETED && it.completed }
        assertEquals(1, matches.size)
        assertEquals("bakery", matches[0].slug)
    }
}
