package com.dreamyreader.app.extensions.store

import kotlinx.serialization.Serializable

const val GITHUB_REPO_OWNER = "arianuri"
const val GITHUB_REPO_NAME = "DreamyReader"
const val GITHUB_REPO_URL = "https://github.com/$GITHUB_REPO_OWNER/$GITHUB_REPO_NAME"
const val GITHUB_RELEASES_URL = "$GITHUB_REPO_URL/releases"
const val DEFAULT_STORE_MANIFEST_URL =
    "https://raw.githubusercontent.com/$GITHUB_REPO_OWNER/$GITHUB_REPO_NAME/main/extensions/index.json"

@Serializable
data class ExtensionStoreManifest(
    val schemaVersion: Int = 1,
    val repository: String = GITHUB_REPO_URL,
    val updatedAt: String = "",
    val extensions: List<StoreExtensionEntry> = emptyList(),
)

@Serializable
data class StoreExtensionEntry(
    val id: String,
    val name: String,
    val baseUrl: String,
    val version: String = "1.0.0",
    val language: String = "en",
    val description: String = "",
    val iconColor: String = "#6342D2",
    val packageType: String = "builtin",
    val author: String = "",
    val capabilities: List<String> = emptyList(),
    val schemaUrl: String? = null,
    val sourceUrl: String? = null,
    val releaseUrl: String? = null,
)
