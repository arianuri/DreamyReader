package com.dreamyreader.app

import androidx.navigation3.runtime.NavKey
import com.dreamyreader.app.extensions.DEFAULT_SOURCE_ID
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute : NavKey
@Serializable data class NovelDetailRoute(
    val slug: String,
    val sourceId: String = DEFAULT_SOURCE_ID,
) : NavKey
@Serializable data class ReaderRoute(
    val slug: String,
    val chapterIndex: Int,
    val sourceId: String = DEFAULT_SOURCE_ID,
) : NavKey
@Serializable data object BlacklistRoute : NavKey
@Serializable data object ExtensionsRoute : NavKey
