package com.dreamyreader.app.extensions.remote

import com.dreamyreader.app.extensions.NovelSource
import okhttp3.OkHttpClient

/**
 * Instantiates a live [NovelSource] from a downloaded [RemoteExtensionDef].
 */
object RemoteSourceFactory {
    fun create(definition: RemoteExtensionDef, httpClient: OkHttpClient): NovelSource =
        when (definition.type.lowercase()) {
            "nextjs_rsc" -> DynamicRscSource(definition, httpClient)
            "html_ssr", "html" -> HtmlSsrExtensionSource(definition, httpClient)
            else -> JsonApiExtensionSource(definition, httpClient)
        }
}
