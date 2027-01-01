# Writing Extensions for Dreamy Reader

Dreamy Reader uses a modular **`NovelSource`** extension framework. Dreamy Translations itself is implemented as the built-in extension [`DreamyTranslationsSource`](app/src/main/kotlin/com/dreamyreader/app/extensions/dreamy/DreamyTranslationsSource.kt).

## How the Architecture Works

- **`extensions/NovelSource.kt`** — Defines `NovelSource`, `SourceMetadata`, and `SourceCapabilities`.
- **`extensions/SourceRegistry.kt`** — Central registry holding all extensions, sharing a single HTTP/2 + 16 MB disk-cached `OkHttpClient`, and routing deep links across extensions.
- **`extensions/dreamy/`** — Self-contained Dreamy Translations extension (`DreamyTranslationsSource.kt` + `RscParser.kt`).
- **Source-scoped storage** — Catalogs, schedules, offline chapters, library entries, and update notifications are all keyed by `sourceId::slug`, so different sites never collide.
- **Free-only update checks** — `DreamyRepository.checkForLibraryUpdates()` groups your saved library by `sourceId`, fetches each enabled source once, and notifies only when `latestFreeChapter` increases.

## Adding a New Website in 3 Steps

### 1. Create a package under `extensions/<site>/`
For example: `app/src/main/kotlin/com/dreamyreader/app/extensions/mysite/MySiteSource.kt`

```kotlin
package com.dreamyreader.app.extensions.mysite

import com.dreamyreader.app.data.*
import com.dreamyreader.app.extensions.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class MySiteSource(
    private val okHttpClient: OkHttpClient,
) : NovelSource {

    override val metadata = SourceMetadata(
        id = "my_site",                     // unique, stable ID (used in cache/library keys)
        name = "My Novel Site",
        baseUrl = "https://example.com",
        version = "1.0.0",
        language = "en",
        description = "Short description shown in Extensions Manager.",
        iconColorArgb = 0xFF0E7C7B,         // badge accent color
        capabilities = SourceCapabilities(
            supportsSchedules = false,
            supportsIllustrations = false,
            supportsThemeColors = false,
            supportsRecommendations = false,
            supportsCommissions = false,
            supportsFreeOnlyUpdates = true,
        ),
    )

    override suspend fun fetchCatalog(): List<NovelSummary> = withContext(Dispatchers.IO) {
        // Fetch & parse list of novels. Always set `sourceId = id`.
        emptyList()
    }

    override suspend fun fetchNovelDetail(slug: String): NovelDetail = withContext(Dispatchers.IO) {
        // Fetch synopsis, genres, tags, free/paid chapter flags, and optional illustrations.
        NovelDetail(id = 0, title = slug, slug = slug, sourceId = id)
    }

    override suspend fun fetchChapter(slug: String, index: Int): ChapterContent = withContext(Dispatchers.IO) {
        // Only populate `content` when the chapter is free/accessible!
        ChapterContent(slug = slug, sourceId = id, index = index, title = "Chapter $index")
    }

    // Optional overrides:
    override suspend fun fetchSchedules(): List<ScheduleEntry> = emptyList()
    override fun splitParagraphs(content: String): List<String> = defaultSplitParagraphs(content)
    override fun matchDeepLink(url: String): String? = null
}
```

### 2. Register it in `SourceRegistry.defaultRegistry()`
In `app/src/main/kotlin/com/dreamyreader/app/extensions/SourceRegistry.kt`:

```kotlin
initialSources = listOf(
    DreamyTranslationsSource(okHttpClient = client),
    MySiteSource(okHttpClient = client),
)
```

### 3. Build & Switch
Open **Settings → Extensions & Sources** in the app, tap your new site to make it active, and browse! Your existing Dreamy Translations library continues receiving free-only update notifications alongside the new source.

## Tips
- Populate `sourceId = id` on **every** returned model (`NovelSummary`, `NovelDetail`, `ChapterContent`, `ScheduleEntry`).
- Populate `latestFreeChapter` accurately in `fetchCatalog()` so free-only update notifications work properly.
- Run CPU-heavy parsing inside `withContext(Dispatchers.Default)` and network calls inside `withContext(Dispatchers.IO)`.
- Reuse the shared `okHttpClient` passed into your constructor to benefit from HTTP/2 pooling and the 16 MB disk cache.
