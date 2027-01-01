package com.dreamyreader.app.extensions.store

import com.dreamyreader.app.extensions.remote.RemoteExtensionDef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Fetches GitHub-hosted extension store manifests (`extensions/index.json`).
 */
class ExtensionStoreClient(
    private val okHttpClient: OkHttpClient,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun fetchManifest(url: String = DEFAULT_STORE_MANIFEST_URL): ExtensionStoreManifest {
        val raw = withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "DreamyReader/1.2")
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Store returned HTTP ${response.code} for $url")
                }
                response.body.string()
            }
        }
        return withContext(Dispatchers.Default) {
            json.decodeFromString<ExtensionStoreManifest>(raw)
        }
    }

    /** Downloads a single OTA-updatable site extension schema JSON file. */
    suspend fun fetchExtensionDef(url: String): RemoteExtensionDef {
        val raw = withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "DreamyReader/1.3")
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Failed to download extension schema (HTTP ${response.code})")
                }
                response.body.string()
            }
        }
        return withContext(Dispatchers.Default) {
            json.decodeFromString<RemoteExtensionDef>(raw)
        }
    }
}
