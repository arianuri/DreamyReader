package com.dreamyreader.app

import com.dreamyreader.app.extensions.SourceRegistry
import com.dreamyreader.app.extensions.remote.DynamicRscSource
import com.dreamyreader.app.extensions.remote.HtmlSsrExtensionSource
import com.dreamyreader.app.extensions.remote.JsonApiExtensionSource
import com.dreamyreader.app.extensions.remote.JsonCatalogMapping
import com.dreamyreader.app.extensions.remote.JsonLatestUpdatesMapping
import com.dreamyreader.app.extensions.remote.RemoteExtensionDef
import com.dreamyreader.app.extensions.remote.RemoteSourceFactory
import com.dreamyreader.app.extensions.remote.compareSemVer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RemoteExtensionTest {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun compareSemVer_handlesMultiDigitSegments() {
        assertTrue(compareSemVer("1.2.0", "1.1.0") > 0)
        assertTrue(compareSemVer("1.10.0", "1.2.9") > 0)
        assertTrue(compareSemVer("v2.0.0", "1.9.9") > 0)
        assertEquals(0, compareSemVer("1.1.0", "1.1.0"))
        assertTrue(compareSemVer("1.0.0", "1.0.1") < 0)
    }

    @Test
    fun remoteFactory_createsLiveSourcesFromRepoSchemas() {
        val client = OkHttpClient()
        val konkonFile = File("../extensions/sites/konkon_ink.json")
        if (konkonFile.exists()) {
            val def = json.decodeFromString<RemoteExtensionDef>(konkonFile.readText())
            val src = RemoteSourceFactory.create(def, client)
            assertTrue(src is JsonApiExtensionSource)
            assertEquals("konkon_ink", src.id)
            assertEquals("1.1.0", src.metadata.version)
            assertEquals("my-novel", src.matchDeepLink("https://www.konkon.ink/read/my-novel"))
        }

        val dreamyFile = File("../extensions/sites/dreamy_translations.json")
        if (dreamyFile.exists()) {
            val def = json.decodeFromString<RemoteExtensionDef>(dreamyFile.readText())
            val src = RemoteSourceFactory.create(def, client)
            assertTrue(src is DynamicRscSource)
            assertEquals("dreamy_translations", src.id)
            assertTrue(src.metadata.capabilities.supportsIllustrations)
            assertEquals("ipuagwbtfp", src.matchDeepLink("https://dreamy-translations.com/novel/ipuagwbtfp"))
        }

        val novelrollFile = File("../extensions/sites/novelroll.json")
        if (novelrollFile.exists()) {
            val def = json.decodeFromString<RemoteExtensionDef>(novelrollFile.readText())
            val src = RemoteSourceFactory.create(def, client)
            assertTrue(src is HtmlSsrExtensionSource)
            assertEquals("novelroll", src.id)
            assertEquals("1.0.0", src.metadata.version)
            assertEquals(
                "shadows-of-the-deep-space",
                src.matchDeepLink("https://novelroll.com/book/shadows-of-the-deep-space"),
            )
            assertEquals(
                "https://novelroll.com/book/shadows-of-the-deep-space",
                src.novelWebUrl("shadows-of-the-deep-space"),
            )
        }
    }

    @Test
    fun htmlSsrSource_parsesCatalogDetailAndChapterWithNovelRollSchema() {
        val novelrollFile = File("../extensions/sites/novelroll.json")
        assertTrue("Expected extensions/sites/novelroll.json to exist", novelrollFile.exists())
        val def = json.decodeFromString<RemoteExtensionDef>(novelrollFile.readText())
        val src = HtmlSsrExtensionSource(def, OkHttpClient())

        val catalogHtml = """
            <html>
              <head><link rel="next" href="https://novelroll.com/book?page=2" /></head>
              <body>
                <section class="flex relative flex-col">
                  <a data-card-link-type="poster" href="/book/star-forge" title="Star Forge">
                    <img src="https://img.novelroll.com/posters/1/cover_sm.jpg" />
                  </a>
                  <div class="absolute m-1 pointer-events-none">
                    <span class="badge badge-info">Ongoing</span>
                  </div>
                  <h3><a data-card-link-type="title" href="/book/star-forge" title="Star Forge">Star Forge</a></h3>
                  <a data-card-link-type="chapter" href="/book/star-forge/chapter-42-orbit" title="Chapter 42: Orbit">
                    <span>Chapter 42: Orbit</span>
                  </a>
                  <time datetime="2026-12-01T10:00:00+00:00">1 December 2026</time>
                  <a data-card-link-type="genre" href="/genre/sci-fi">Sci-fi</a>
                  <a data-card-link-type="genre" href="/genre/action">Action</a>
                </section>
                <a href="https://novelroll.com/book?page=32">32</a>
              </body>
            </html>
        """.trimIndent()
        val cat = src.parseCatalogPage(catalogHtml, "https://novelroll.com/book?page=1", def.htmlCatalogMapping!!)
        assertEquals(1, cat.items.size)
        assertEquals("star-forge", cat.items[0].slug)
        assertEquals("Star Forge", cat.items[0].title)
        assertEquals(42, cat.items[0].latestFreeChapter)
        assertEquals(listOf("Sci-fi", "Action"), cat.items[0].genres)
        assertFalse(cat.items[0].completed)
        assertTrue(cat.hasNextPage)
        assertEquals(32, cat.detectedLastPage)

        val detailHtml = """
            <html><body>
              <h1>Star Forge</h1>
              <img src="https://img.novelroll.com/posters/1/cover.jpg" />
              <a href="/book?status[0]=Completed"><span class="badge">Completed</span></a>
              <a href="/genre/sci-fi" class="badge badge-secondary">Sci-fi</a>
              <a href="/genre/action" data-card-link-type="genre" class="badge badge-secondary badge-sm">Action</a>
              <div x-ref="content"><div class="text-left">
                <h2>About Star Forge</h2>
                <div><p>Line one.</p><p>Line two.</p></div>
              </div></div>
              <nav>
                <a href="?toc&amp;page=1" data-toc-page aria-current="page">2 - 1</a>
                <a href="?toc&amp;page=2" data-toc-page>0 - 0</a>
              </nav>
              <a href="/book/star-forge/chapter-3">When will Chapter 3 come out?</a>
              <ul>
                <li data-chapter-slug="chapter-2-orbit">
                  <a href="/book/star-forge/chapter-2-orbit" title="Chapter 2: Orbit"><span>Chapter 2: Orbit</span></a>
                  <time datetime="2026-12-01T10:00:00+00:00">1 Dec 2026</time>
                </li>
                <li data-chapter-slug="chapter-1-launch">
                  <a href="/book/star-forge/chapter-1-launch" title="Chapter 1: Launch"><span>Chapter 1: Launch</span></a>
                  <time datetime="2026-11-30T10:00:00+00:00">30 Nov 2026</time>
                </li>
              </ul>
            </body></html>
        """.trimIndent()
        val det = src.parseDetailPage(
            detailHtml,
            "https://novelroll.com/book/star-forge?toc&page=1",
            "star-forge",
            def.htmlDetailMapping!!,
        )
        assertEquals("Star Forge", det.title)
        assertEquals("Completed", det.status)
        assertEquals(listOf("Sci-fi"), det.genres)
        assertEquals("Line one.\n\nLine two.", det.synopsis)
        assertEquals(2, det.chapters.size)
        assertEquals("https://novelroll.com/book/star-forge?toc&page=2", det.nextPageUrl)

        val chapterHtml = """
            <html><body>
              <article data-chapter-slug="chapter-1-launch"
                       data-chapter-name="Chapter 1: Launch"
                       data-prev-url=""
                       data-next-url="/book/star-forge/chapter-2-orbit">
                <h1><a href="/book/star-forge">Star Forge</a></h1>
                <div class="not-prose">~3 minute read</div>
                <p>First paragraph.</p>
                <p>Second paragraph.</p>
                <div x-intersect="preloadNextChapter"></div>
              </article>
            </body></html>
        """.trimIndent()
        val ch = src.parseChapterHtml(
            chapterHtml,
            "https://novelroll.com/book/star-forge/chapter-1-launch",
            "star-forge",
            1,
            "Fallback",
            def.htmlChapterMapping!!,
        )
        assertTrue(ch.free)
        assertTrue(ch.hasAccess)
        assertEquals("Chapter 1: Launch", ch.title)
        assertEquals("First paragraph.\n\nSecond paragraph.", ch.content)

        val predictedHtml = """
            <html><body>
              <article data-chapter-slug="chapter-3" data-predicted="1" data-chapter-name="Chapter 3">
                <p>Will the hero survive?</p>
              </article>
            </body></html>
        """.trimIndent()
        val predicted = src.parseChapterHtml(
            predictedHtml,
            "https://novelroll.com/book/star-forge/chapter-3",
            "star-forge",
            3,
            "Chapter 3",
            def.htmlChapterMapping,
        )
        assertFalse(predicted.free)
        assertFalse(predicted.hasAccess)
    }

    @Test
    fun jsonApiSource_parsesCatalogAndLatestUpdates() {
        val def = RemoteExtensionDef(
            id = "custom_json",
            name = "Custom JSON",
            type = "json_api",
            baseUrl = "https://custom.example",
            apiBaseUrl = "https://api.custom.example",
            version = "1.2.0",
            catalogMapping = JsonCatalogMapping(
                mediaUrlTemplate = "https://api.custom.example/img/{key_b64}?w={width}",
            ),
            latestUpdatesMapping = JsonLatestUpdatesMapping(),
        )
        val src = JsonApiExtensionSource(def, OkHttpClient())
        val cat = src.parseCatalog(
            """{"data":[{"id":7,"title":"Moon","slug":"moon","author_name":"Lin","featured_image_thumb_medium_key":"cov/7.webp","total_views":100,"novel_status":"ongoing","genres":[{"name":"Sci-Fi"}]}]}""",
            def.catalogMapping!!,
        )
        assertEquals(1, cat.size)
        assertEquals("custom_json", cat[0].sourceId)
        assertEquals(listOf("Sci-Fi"), cat[0].genres)
        assertNotNull(cat[0].coverUrl)

        val upd = src.parseLatestUpdates(
            """{"data":[{"slug":"moon","latest_chapter":{"title":"Chapter 42: Orbit","is_locked":false,"scheduled_for":"2027-01-01 05:00:00"}}]}""",
            def.latestUpdatesMapping!!,
        )
        assertEquals(42, upd["moon"]?.first)
        assertEquals("2027-01-01T05:00:00Z", upd["moon"]?.second)
    }

    @Test
    fun registry_hotReplacesAndRevertsExtensions() {
        val client = OkHttpClient()
        val registry = SourceRegistry.defaultRegistry()
        val def = RemoteExtensionDef(
            id = "brand_new_site",
            name = "Brand New Site",
            type = "json_api",
            baseUrl = "https://new.example",
            version = "1.0.0",
        )
        assertNull(registry.getOrNull("brand_new_site"))
        registry.register(RemoteSourceFactory.create(def, client))
        assertNotNull(registry.getOrNull("brand_new_site"))
        assertFalse(registry.isBuiltin("brand_new_site"))
        registry.revertOrRemove("brand_new_site")
        assertNull(registry.getOrNull("brand_new_site"))

        // Override a built-in extension with a newer OTA version, then revert
        val updatedKonkon = RemoteExtensionDef(
            id = "konkon_ink",
            name = "Konkon",
            type = "json_api",
            baseUrl = "https://www.konkon.ink",
            version = "9.9.9",
        )
        registry.register(RemoteSourceFactory.create(updatedKonkon, client))
        assertEquals("9.9.9", registry.getOrNull("konkon_ink")?.metadata?.version)
        assertTrue(registry.isBuiltin("konkon_ink"))
        registry.revertOrRemove("konkon_ink")
        assertEquals("1.1.0", registry.getOrNull("konkon_ink")?.metadata?.version)
    }
}
