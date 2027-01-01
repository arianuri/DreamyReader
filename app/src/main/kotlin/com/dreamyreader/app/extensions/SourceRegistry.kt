package com.dreamyreader.app.extensions

import com.dreamyreader.app.extensions.dreamy.DreamyTranslationsSource
import com.dreamyreader.app.extensions.konkon.KonkonInkSource
import com.dreamyreader.app.extensions.store.ExtensionStoreClient
import okhttp3.Cache
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

data class DeepLinkMatch(
    val sourceId: String,
    val slug: String,
)

/**
 * Central registry for all compiled-in site extensions.
 *
 * Future extensions only need to be appended to [defaultRegistry] (or registered
 * dynamically via [register]).
 */
class SourceRegistry(
    val httpClient: OkHttpClient,
    initialSources: List<NovelSource> = emptyList(),
) {
    private val sourcesById = LinkedHashMap<String, NovelSource>()
    private val builtinSourcesById = LinkedHashMap<String, NovelSource>()

    init {
        initialSources.forEach {
            builtinSourcesById[it.id] = it
            sourcesById[it.id] = it
        }
    }

    @Synchronized
    fun register(source: NovelSource) {
        sourcesById[source.id] = source
    }

    /** Reverts a built-in source back to its compiled version, or removes a pure remote source. */
    @Synchronized
    fun revertOrRemove(sourceId: String): Boolean {
        val builtin = builtinSourcesById[sourceId]
        return if (builtin != null) {
            sourcesById[sourceId] = builtin
            true
        } else {
            sourcesById.remove(sourceId) != null
        }
    }

    fun isBuiltin(sourceId: String): Boolean = builtinSourcesById.containsKey(sourceId)

    @Synchronized
    fun allSources(): List<NovelSource> = sourcesById.values.toList()

    @Synchronized
    fun getOrNull(id: String): NovelSource? = sourcesById[id]

    @Synchronized
    fun getOrDefault(id: String): NovelSource =
        sourcesById[id] ?: sourcesById.values.first()

    fun resolveDeepLink(url: String): DeepLinkMatch? {
        for (source in sourcesById.values) {
            val slug = source.matchDeepLink(url)
            if (!slug.isNullOrBlank()) {
                return DeepLinkMatch(sourceId = source.id, slug = slug)
            }
        }
        return null
    }

    companion object {
        fun createSharedHttpClient(cacheDir: File? = null): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .followRedirects(true)
                .apply {
                    if (cacheDir != null) {
                        cache(Cache(File(cacheDir, "dreamy_http_cache"), 16L * 1024L * 1024L))
                    }
                }
                .build()

        /**
         * Builds the default registry containing all built-in extensions.
         * Add new site extensions right here!
         */
        fun defaultRegistry(cacheDir: File? = null): SourceRegistry {
            val client = createSharedHttpClient(cacheDir)
            return SourceRegistry(
                httpClient = client,
                initialSources = listOf(
                    DreamyTranslationsSource(okHttpClient = client),
                    KonkonInkSource(okHttpClient = client),
                    // Example: MyNewSiteSource(okHttpClient = client),
                ),
            )
        }
    }
}
