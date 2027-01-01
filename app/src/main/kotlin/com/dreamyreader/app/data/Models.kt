package com.dreamyreader.app.data

import com.dreamyreader.app.extensions.DEFAULT_SOURCE_ID
import com.dreamyreader.app.extensions.store.DEFAULT_STORE_MANIFEST_URL
import kotlinx.serialization.Serializable

@Serializable
data class NovelThemeColors(
    val r: Int = 124,
    val g: Int = 77,
    val b: Int = 255,
    val sr: Int = 236,
    val sg: Int = 72,
    val sb: Int = 153,
)

@Serializable
data class NovelSummary(
    val id: Long,
    val title: String,
    val slug: String,
    val sourceId: String = DEFAULT_SOURCE_ID,
    val shortSynopsis: String = "",
    val author: String = "",
    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val totalChapters: Int = 0,
    val latestFreeChapter: Int = 0,
    val numberPremiumChapters: Int = 0,
    val completed: Boolean = false,
    val dreamyCommission: Boolean = false,
    val latestRelease: String? = null,
    val lastUpdatedAt: String? = null,
    val createdAt: String? = null,
    val viewCount: Long = 0,
    val illustrationCount: Int = 0,
    val editedChaptersCount: Int = 0,
    val coverUrl: String? = null,
    val squareUrl: String? = null,
) {
    val key: String get() = "$sourceId::$slug"
    val bestImageUrl: String? get() = squareUrl ?: coverUrl
    val portraitCoverUrl: String? get() = coverUrl ?: squareUrl
    val isMature: Boolean
        get() = genres.any { it.equals("Adult", true) || it.equals("Smut", true) } ||
            tags.any {
                it.equals("Sexual Content", true) ||
                    it.equals("Smut", true) ||
                    it.equals("Nudity", true) ||
                    it.equals("Explicit", true)
            }
}

@Serializable
data class ChapterInfo(
    val id: Long,
    val title: String,
    val index: Int,
    val free: Boolean = true,
    val views: Long = 0,
)

@Serializable
data class NovelIllustration(
    val id: Long,
    val chapterId: Long = 0L,
    val chapterIndex: Int,
    val chapterTitle: String = "",
    val imageUrl: String,
    val originalUrl: String? = null,
)

@Serializable
data class NovelDetail(
    val id: Long,
    val title: String,
    val slug: String,
    val sourceId: String = DEFAULT_SOURCE_ID,
    val synopsis: String = "",
    val shortSynopsis: String = "",
    val author: String = "",
    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val status: String = "",
    val completed: Boolean = false,
    val totalChapters: Int = 0,
    val editedChaptersCount: Int = 0,
    val coverUrl: String? = null,
    val totalViews: Long = 0,
    val themeColors: NovelThemeColors? = null,
    val chapters: List<ChapterInfo> = emptyList(),
    val illustrations: List<NovelIllustration> = emptyList(),
)

@Serializable
data class ChapterNavRef(
    val index: Int,
    val slug: String,
    val title: String = "",
)

@Serializable
data class ChapterContent(
    val id: Long = 0,
    val slug: String,
    val sourceId: String = DEFAULT_SOURCE_ID,
    val index: Int,
    val title: String,
    val free: Boolean = true,
    val hasAccess: Boolean = true,
    val releasedOn: String? = null,
    val content: String = "",
    val projectId: Long = 0,
    val projectTitle: String = "",
    val totalChapters: Int = 0,
    val prevChapter: ChapterNavRef? = null,
    val nextChapter: ChapterNavRef? = null,
    val themeColors: NovelThemeColors? = null,
    val coverUrl: String? = null,
    val recommended: List<NovelSummary> = emptyList(),
    val fromOfflineCache: Boolean = false,
)

@Serializable
data class ScheduleEntry(
    val projectId: Long,
    val title: String,
    val slug: String,
    val sourceId: String = DEFAULT_SOURCE_ID,
    val completed: Boolean = false,
    val premiumChapters: Int = 0,
    val releaseTimeIso: String? = null,
    val chaptersCount: Int = 1,
    val days: Map<String, Int> = emptyMap(),
    val coverUrl: String? = null,
)

@Serializable
enum class LibraryCategory(val label: String) {
    READING("Reading"),
    PLAN_TO_READ("Plan to Read"),
    COMPLETED("Completed"),
    ON_HOLD("On Hold"),
}

@Serializable
data class LibraryEntry(
    val slug: String,
    val title: String,
    val sourceId: String = DEFAULT_SOURCE_ID,
    val author: String = "",
    val coverUrl: String? = null,
    val squareUrl: String? = null,
    val category: LibraryCategory = LibraryCategory.READING,
    val notifyUpdates: Boolean = true,
    val lastKnownTotalChapters: Int = 0,
    val lastKnownFreeChapters: Int = 0,
    val lastReadChapterIndex: Int? = null,
    val lastReadChapterTitle: String? = null,
    val lastReadScrollProgress: Float = 0f,
    val lastReadAt: Long = 0L,
    val addedAt: Long = System.currentTimeMillis(),
    val unreadUpdateCount: Int = 0,
    val latestReleaseIso: String? = null,
    val readChapters: Set<Int> = emptySet(),
    val bookmarkedChapters: Set<Int> = emptySet(),
) {
    val key: String get() = "$sourceId::$slug"
    val bestImageUrl: String? get() = squareUrl ?: coverUrl
}

@Serializable
enum class BlacklistMode(val label: String) {
    HIDE("Hide completely"),
    BLUR("Dim & mark with warning"),
}

@Serializable
data class BlacklistState(
    val tags: Set<String> = emptySet(),
    val genres: Set<String> = emptySet(),
    val authors: Set<String> = emptySet(),
    val novelSlugs: Set<String> = emptySet(),
    val mode: BlacklistMode = BlacklistMode.HIDE,
) {
    val totalRuleCount: Int get() = tags.size + genres.size + authors.size + novelSlugs.size

    fun matchReason(novel: NovelSummary): String? {
        if (novelSlugs.contains(novel.slug)) return "Blocked story"
        if (authors.any { it.equals(novel.author, ignoreCase = true) }) return "Author: ${novel.author}"
        val matchedGenre = novel.genres.firstOrNull { g -> genres.any { it.equals(g, ignoreCase = true) } }
        if (matchedGenre != null) return "Genre: $matchedGenre"
        val matchedTag = novel.tags.firstOrNull { t -> tags.any { it.equals(t, ignoreCase = true) } }
        if (matchedTag != null) return "Tag: $matchedTag"
        return null
    }
}

enum class StatusFilter(val label: String) {
    ALL("All"),
    ONGOING("Ongoing"),
    COMPLETED("Completed"),
}

enum class SortOption(val label: String) {
    LATEST_RELEASE("Latest"),
    POPULAR("Popular"),
    MOST_CHAPTERS("Chapters"),
    NEWEST("Newest"),
    TITLE_AZ("A–Z"),
}

data class TagFilterState(
    val includedGenres: Set<String> = emptySet(),
    val excludedGenres: Set<String> = emptySet(),
    val includedTags: Set<String> = emptySet(),
    val excludedTags: Set<String> = emptySet(),
    val matchAllTags: Boolean = true,
    val statusFilter: StatusFilter = StatusFilter.ALL,
    val commissionOnly: Boolean = false,
    val freeOnly: Boolean = false,
    val minChapters: Int = 0,
    val sortOption: SortOption = SortOption.LATEST_RELEASE,
) {
    val activeFilterCount: Int
        get() = includedGenres.size + excludedGenres.size +
            includedTags.size + excludedTags.size +
            (if (statusFilter != StatusFilter.ALL) 1 else 0) +
            (if (commissionOnly) 1 else 0) +
            (if (freeOnly) 1 else 0) +
            (if (minChapters > 0) 1 else 0)

    fun clearAll(): TagFilterState = TagFilterState(sortOption = sortOption)
}

@Serializable
enum class ReaderTheme(
    val label: String,
    val bgArgb: Long,
    val fgArgb: Long,
    val surfaceArgb: Long,
    val mutedArgb: Long,
) {
    DREAMY_CREAM("Dreamy Cream", 0xFFFFF8F3, 0xFF2B2229, 0xFFF5E8E0, 0xFF7D6B77),
    SOFT_ROSE("Soft Rose", 0xFFFDF0F5, 0xFF331D29, 0xFFF5DCE7, 0xFF835B70),
    PAPER_WHITE("Paper", 0xFFFFFFFF, 0xFF1E1B24, 0xFFF3EFFA, 0xFF6B6478),
    MIDNIGHT("Midnight", 0xFF14111F, 0xFFECE6F7, 0xFF221D33, 0xFFA49AB8),
    OLED_BLACK("OLED", 0xFF000000, 0xFFE6E1EE, 0xFF141218, 0xFF968FA6),
}

@Serializable
enum class ReaderFontFamily(val label: String) {
    SERIF("Serif"),
    SANS("Sans"),
    MONO("Mono"),
}

@Serializable
enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

@Serializable
data class ReaderSettings(
    val theme: ReaderTheme = ReaderTheme.DREAMY_CREAM,
    val fontFamily: ReaderFontFamily = ReaderFontFamily.SERIF,
    val fontSizeSp: Float = 18f,
    val lineHeightMultiplier: Float = 1.65f,
    val paragraphSpacingDp: Float = 14f,
    val horizontalPaddingDp: Float = 20f,
    val keepScreenOn: Boolean = false,
    val ttsSpeechRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val ttsAutoAdvanceChapter: Boolean = true,
    val ttsVoiceName: String? = null,
)

@Serializable
data class AppSettings(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val useNovelAccent: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val checkIntervalHours: Int = 6,
    val wifiOnlyChecks: Boolean = false,
    val autoCacheReadChapters: Boolean = true,
    val chapterSortDescending: Boolean = true,
    val activeSourceId: String = "",
    val enabledSourceIds: Set<String> = emptySet(),
    val extensionStoreRepos: List<String> = listOf(DEFAULT_STORE_MANIFEST_URL),
    val lastUpdateCheckMs: Long = 0L,
    val reader: ReaderSettings = ReaderSettings(),
)

@Serializable
data class UpdateRecord(
    val id: String,
    val slug: String,
    val novelTitle: String,
    val sourceId: String = DEFAULT_SOURCE_ID,
    val coverUrl: String? = null,
    val newChaptersCount: Int,
    val newFreeChaptersCount: Int = 0,
    val newTotalChapters: Int,
    val newFreeChapters: Int,
    val detectedAt: Long = System.currentTimeMillis(),
    val isRead: Boolean = false,
    val isSimulated: Boolean = false,
)

@Serializable
data class LibraryBackup(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val library: List<LibraryEntry> = emptyList(),
    val blacklist: BlacklistState = BlacklistState(),
)

data class FilteredNovelItem(
    val novel: NovelSummary,
    val blacklistReason: String? = null,
)
