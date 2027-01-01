package com.dreamyreader.app

import com.dreamyreader.app.extensions.SourceRegistry
import com.dreamyreader.app.extensions.remote.DynamicRscSource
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
