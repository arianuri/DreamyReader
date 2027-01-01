package com.dreamyreader.app

import com.dreamyreader.app.data.ChapterContent
import com.dreamyreader.app.data.NovelDetail
import com.dreamyreader.app.data.NovelSummary
import com.dreamyreader.app.extensions.DEFAULT_SOURCE_ID
import com.dreamyreader.app.extensions.NovelSource
import com.dreamyreader.app.extensions.SourceCapabilities
import com.dreamyreader.app.extensions.SourceMetadata
import com.dreamyreader.app.extensions.SourceRegistry
import com.dreamyreader.app.extensions.dreamy.DreamyTranslationsSource
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeCustomSource : NovelSource {
    override val metadata = SourceMetadata(
        id = "example_site",
        name = "Example Novels",
        baseUrl = "https://example-novels.test",
        capabilities = SourceCapabilities(supportsSchedules = false),
    )

    override suspend fun fetchCatalog(): List<NovelSummary> = listOf(
        NovelSummary(
            id = 1,
            title = "Sample Story",
            slug = "sample-story",
            sourceId = id,
            totalChapters = 12,
            latestFreeChapter = 12,
        ),
    )

    override suspend fun fetchNovelDetail(slug: String): NovelDetail = NovelDetail(
        id = 1,
        title = "Sample Story",
        slug = slug,
        sourceId = id,
    )

    override suspend fun fetchChapter(slug: String, index: Int): ChapterContent = ChapterContent(
        slug = slug,
        sourceId = id,
        index = index,
        title = "Chapter $index",
        content = "Hello from custom extension!",
    )

    override fun matchDeepLink(url: String): String? =
        if (url.startsWith("https://example-novels.test/book/")) {
            url.removePrefix("https://example-novels.test/book/").trim('/')
        } else {
            null
        }
}

class SourceRegistryTest {

    @Test
    fun defaultRegistry_containsDreamyTranslationsExtension() {
        val registry = SourceRegistry.defaultRegistry()
        val dreamy = registry.getOrNull(DEFAULT_SOURCE_ID)
        assertNotNull(dreamy)
        assertTrue(dreamy is DreamyTranslationsSource)
        assertTrue(dreamy!!.metadata.capabilities.supportsIllustrations)
        assertTrue(dreamy.metadata.capabilities.supportsSchedules)
    }

    @Test
    fun registry_resolvesDeepLinksAcrossMultipleExtensions() {
        val client = OkHttpClient()
        val registry = SourceRegistry(
            httpClient = client,
            initialSources = listOf(
                DreamyTranslationsSource(client),
                FakeCustomSource(),
            ),
        )

        val dreamyMatch = registry.resolveDeepLink("https://dreamy-translations.com/novel/ipuagwbtfp")
        assertEquals(DEFAULT_SOURCE_ID, dreamyMatch?.sourceId)
        assertEquals("ipuagwbtfp", dreamyMatch?.slug)

        val fakeMatch = registry.resolveDeepLink("https://example-novels.test/book/sample-story")
        assertEquals("example_site", fakeMatch?.sourceId)
        assertEquals("sample-story", fakeMatch?.slug)

        assertNull(registry.resolveDeepLink("https://unrelated.example/page"))
    }

    @Test
    fun customSource_canFetchCatalogDetailAndChapter() = runTest {
        val source = FakeCustomSource()
        val catalog = source.fetchCatalog()
        assertEquals(1, catalog.size)
        assertEquals("example_site", catalog.first().sourceId)
        assertEquals("example_site::sample-story", catalog.first().key)

        val ch = source.fetchChapter("sample-story", 1)
        assertEquals("Hello from custom extension!", ch.content)
        assertTrue(source.fetchSchedules().isEmpty())
    }
}
