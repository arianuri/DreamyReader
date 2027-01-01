package com.dreamyreader.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.dreamyreader.app.data.AppSettings
import com.dreamyreader.app.data.AppThemeMode
import com.dreamyreader.app.data.DreamyRepository
import com.dreamyreader.app.data.GLOBAL_SOURCE_ID
import com.dreamyreader.app.data.LibraryUpdateWorker
import com.dreamyreader.app.data.TagFilterState
import com.dreamyreader.app.data.UpdateNotificationHelper
import com.dreamyreader.app.extensions.DEFAULT_SOURCE_ID
import com.dreamyreader.app.extensions.ExtensionsScreen
import com.dreamyreader.app.ui.blacklist.BlacklistScreen
import com.dreamyreader.app.ui.detail.NovelDetailScreen
import com.dreamyreader.app.ui.discover.DiscoverScreen
import com.dreamyreader.app.ui.library.LibraryScreen
import com.dreamyreader.app.ui.reader.ReaderScreen
import com.dreamyreader.app.ui.settings.SettingsScreen
import com.dreamyreader.app.ui.theme.DreamyReaderTheme
import com.dreamyreader.app.ui.updates.UpdatesScreen
import kotlinx.coroutines.launch

private enum class HomeTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    DISCOVER("Discover", Icons.Rounded.AutoStories, Icons.Outlined.AutoStories),
    UPDATES("Updates", Icons.Rounded.Notifications, Icons.Outlined.Notifications),
    LIBRARY("Library", Icons.Rounded.Bookmarks, Icons.Outlined.Bookmarks),
    SETTINGS("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings),
}

@Composable
fun DreamyReaderApp(
    repository: DreamyRepository,
    initialNovelSlug: String? = null,
    initialSourceId: String = DEFAULT_SOURCE_ID,
    initialOpenUpdates: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val activeSourceId by repository.activeSourceId.collectAsStateWithLifecycle()
    val allSources by repository.sources.collectAsStateWithLifecycle()
    val remoteExtensionIds by repository.remoteExtensionIds.collectAsStateWithLifecycle()
    val updatingExtensionIds by repository.updatingExtensionIds.collectAsStateWithLifecycle()
    val activeSource = remember(activeSourceId, allSources) {
        if (activeSourceId.isBlank() || activeSourceId == GLOBAL_SOURCE_ID) null
        else repository.sourceFor(activeSourceId)
    }
    val catalog by repository.catalog.collectAsStateWithLifecycle()
    val schedules by repository.schedules.collectAsStateWithLifecycle()
    val library by repository.library.collectAsStateWithLifecycle()
    val blacklist by repository.blacklist.collectAsStateWithLifecycle()
    val updates by repository.updates.collectAsStateWithLifecycle()
    val isCatalogLoading by repository.isCatalogLoading.collectAsStateWithLifecycle()
    val isCheckingUpdates by repository.isCheckingUpdates.collectAsStateWithLifecycle()
    val catalogError by repository.catalogError.collectAsStateWithLifecycle()
    val offlineCacheBytes by repository.offlineCacheBytes.collectAsStateWithLifecycle()
    val storeExtensions by repository.storeExtensions.collectAsStateWithLifecycle()
    val isStoreLoading by repository.isStoreLoading.collectAsStateWithLifecycle()
    val storeError by repository.storeError.collectAsStateWithLifecycle()
    val settings by repository.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())

    var searchQuery by remember { mutableStateOf("") }
    var filters by remember { mutableStateOf(TagFilterState()) }
    var selectedTabIndex by remember { mutableIntStateOf(if (initialOpenUpdates) HomeTab.UPDATES.ordinal else HomeTab.DISCOVER.ordinal) }

    val backStack = rememberNavBackStack(HomeRoute)

    val darkTheme = when (settings.themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    LaunchedEffect(Unit) {
        repository.ensureInitialized()
        val isGlobal = repository.activeSourceId.value == GLOBAL_SOURCE_ID
        repository.refreshCatalog(force = !isGlobal && catalog.isEmpty())
    }

    LaunchedEffect(selectedTabIndex) {
        if (selectedTabIndex == HomeTab.SETTINGS.ordinal) {
            repository.refreshOfflineCacheSize()
        }
    }

    LaunchedEffect(initialNovelSlug, initialSourceId) {
        if (!initialNovelSlug.isNullOrBlank()) {
            backStack.add(NovelDetailRoute(slug = initialNovelSlug, sourceId = initialSourceId))
        }
    }

    LaunchedEffect(initialOpenUpdates) {
        if (initialOpenUpdates) {
            selectedTabIndex = HomeTab.UPDATES.ordinal
        }
    }

    val allSourcesById = remember(allSources) { allSources.associateBy { it.id } }
    val libraryKeys = remember(library) {
        library.map { "${it.sourceId}::${it.slug}" }.toSet()
    }
    val librarySlugs = remember(library, activeSourceId) {
        if (activeSourceId == GLOBAL_SOURCE_ID) library.map { it.slug }.toSet()
        else library.filter { it.sourceId == activeSourceId }.map { it.slug }.toSet()
    }
    val filteredItems = remember(catalog, searchQuery, filters, blacklist) {
        repository.filterCatalog(catalog, searchQuery, filters, blacklist)
    }
    val blacklistedHiddenCount = remember(catalog, blacklist) {
        repository.countBlacklisted(catalog, blacklist)
    }
    val featured = remember(filteredItems) {
        filteredItems
            .filter { it.blacklistReason == null }
            .sortedByDescending { it.novel.viewCount }
            .take(8)
            .map { it.novel }
    }
    val unreadAlertsCount = remember(updates) { updates.count { !it.isRead } }
    val libraryUnreadTotal = remember(library) { library.sumOf { it.unreadUpdateCount } }

    fun showMessage(msg: String) {
        scope.launch {
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun triggerUpdateCheck() {
        scope.launch {
            if (library.isEmpty()) {
                showMessage("Add stories to your library first to check for updates")
                return@launch
            }
            repository.checkForLibraryUpdates().fold(
                onSuccess = { detected ->
                    if (detected.isNotEmpty()) {
                        UpdateNotificationHelper.showUpdateNotifications(context, detected)
                        showMessage("${detected.size} stor${if (detected.size == 1) "y has" else "ies have"} new chapters!")
                    } else {
                        showMessage("All library stories are up to date")
                    }
                },
                onFailure = {
                    showMessage(it.message ?: "Update check failed")
                },
            )
        }
    }

    DreamyReaderTheme(
        darkTheme = darkTheme,
        dynamicColor = settings.dynamicColor,
    ) {
        Scaffold(
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = 92.dp),
                )
            },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { _ ->
            NavDisplay(
                backStack = backStack,
                onBack = {
                    if (backStack.size > 1) backStack.removeLastOrNull()
                },
                entryProvider = entryProvider {
                    entry<HomeRoute> {
                        val activeTab = HomeTab.entries[selectedTabIndex]
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.statusBars),
                        ) {
                            AnimatedContent(
                                targetState = activeTab,
                                transitionSpec = {
                                    (fadeIn() + scaleIn(initialScale = 0.985f)) togetherWith fadeOut()
                                },
                                label = "homeTab",
                            ) { tab ->
                                when (tab) {
                                    HomeTab.DISCOVER -> DiscoverScreen(
                                        sources = allSources,
                                        activeSourceId = activeSourceId,
                                        catalog = catalog,
                                        filteredItems = filteredItems,
                                        featured = featured,
                                        libraryKeys = libraryKeys,
                                        query = searchQuery,
                                        filters = filters,
                                        blacklist = blacklist,
                                        blacklistedHiddenCount = blacklistedHiddenCount,
                                        isLoading = isCatalogLoading,
                                        error = catalogError,
                                        onSelectSource = { srcId ->
                                            scope.launch {
                                                repository.setActiveSource(srcId)
                                                val name = if (srcId == GLOBAL_SOURCE_ID) "All Sources (Global Feed)"
                                                else repository.sourceFor(srcId).name
                                                showMessage("Switched to $name")
                                            }
                                        },
                                        onOpenExtensions = { backStack.add(ExtensionsRoute) },
                                        onQueryChange = { searchQuery = it },
                                        onFiltersChange = { filters = it },
                                        onRefresh = {
                                            scope.launch { repository.refreshCatalog(force = true) }
                                        },
                                        onNovelClick = { novel ->
                                            backStack.add(NovelDetailRoute(slug = novel.slug, sourceId = novel.sourceId))
                                        },
                                        onToggleLibrary = { novel ->
                                            scope.launch {
                                                if (libraryKeys.contains("${novel.sourceId}::${novel.slug}")) {
                                                    repository.removeFromLibrary(novel.slug, novel.sourceId)
                                                    showMessage("Removed \"${novel.title}\" from Library")
                                                } else {
                                                    repository.addToLibrary(novel)
                                                    showMessage("Added \"${novel.title}\" to Library")
                                                }
                                            }
                                        },
                                        onBlacklistNovel = { novel ->
                                            scope.launch {
                                                repository.toggleBlacklistNovel(novel.slug)
                                                showMessage("Blacklisted \"${novel.title}\"")
                                            }
                                        },
                                        onOpenBlacklistManager = { backStack.add(BlacklistRoute) },
                                    )

                                    HomeTab.UPDATES -> UpdatesScreen(
                                        updates = updates,
                                        catalog = catalog,
                                        schedules = schedules,
                                        librarySlugs = librarySlugs,
                                        blacklist = blacklist,
                                        isChecking = isCheckingUpdates,
                                        lastCheckMs = settings.lastUpdateCheckMs,
                                        onCheckUpdates = { triggerUpdateCheck() },
                                        onMarkAllRead = {
                                            scope.launch { repository.markAllUpdatesRead() }
                                        },
                                        onSendTestNotification = {
                                            scope.launch {
                                                val rec = repository.triggerTestUpdateNotification(context)
                                                showMessage("Sent test alert for ${rec.novelTitle}")
                                            }
                                        },
                                        onNovelClick = { slug ->
                                            val matchedSource = updates.firstOrNull { it.slug == slug }?.sourceId ?: activeSourceId
                                            backStack.add(NovelDetailRoute(slug = slug, sourceId = matchedSource))
                                        },
                                        onRefreshSchedules = {
                                            scope.launch { repository.refreshSchedules(force = true) }
                                        },
                                    )

                                    HomeTab.LIBRARY -> LibraryScreen(
                                        library = library,
                                        sourcesById = allSourcesById,
                                        isCheckingUpdates = isCheckingUpdates,
                                        onCheckUpdates = { triggerUpdateCheck() },
                                        onNovelClick = { entry ->
                                            backStack.add(NovelDetailRoute(slug = entry.slug, sourceId = entry.sourceId))
                                        },
                                        onResumeChapter = { entry, idx ->
                                            backStack.add(ReaderRoute(slug = entry.slug, chapterIndex = idx, sourceId = entry.sourceId))
                                        },
                                        onToggleNotify = { entry ->
                                            scope.launch { repository.toggleNovelNotifications(entry.slug, entry.sourceId) }
                                        },
                                        onChangeCategory = { entry, cat ->
                                            scope.launch {
                                                repository.setLibraryCategory(entry.slug, cat, entry.sourceId)
                                                showMessage("Moved to ${cat.label}")
                                            }
                                        },
                                        onRemove = { entry ->
                                            scope.launch {
                                                repository.removeFromLibrary(entry.slug, entry.sourceId)
                                                showMessage("Removed from library")
                                            }
                                        },
                                        onBrowseClick = { selectedTabIndex = HomeTab.DISCOVER.ordinal },
                                    )

                                    HomeTab.SETTINGS -> SettingsScreen(
                                        settings = settings,
                                        blacklist = blacklist,
                                        activeSourceName = when {
                                            activeSourceId == GLOBAL_SOURCE_ID -> "All Sources (${allSources.size})"
                                            activeSource != null -> activeSource.name
                                            else -> "None selected"
                                        },
                                        activeSourceUrl = activeSource?.baseUrl ?: "https://github.com/arianuri/DreamyReader",
                                        extensionCount = allSources.size,
                                        offlineCacheBytes = offlineCacheBytes,
                                        onUpdateSettings = { next ->
                                            scope.launch {
                                                repository.updateSettings { next }
                                                LibraryUpdateWorker.schedule(context, next)
                                            }
                                        },
                                        onOpenBlacklist = { backStack.add(BlacklistRoute) },
                                        onOpenExtensions = { backStack.add(ExtensionsRoute) },
                                        onSendTestNotification = {
                                            scope.launch {
                                                val rec = repository.triggerTestUpdateNotification(context)
                                                showMessage("Test notification posted for ${rec.novelTitle}")
                                            }
                                        },
                                        onClearCache = {
                                            scope.launch {
                                                repository.clearOfflineCache()
                                                showMessage("Cleared offline chapter cache")
                                            }
                                        },
                                        onExportBackup = { repository.exportBackupJson() },
                                        onImportBackup = { raw ->
                                            scope.launch {
                                                repository.importBackupJson(raw).fold(
                                                    onSuccess = { count -> showMessage("Imported $count stories!") },
                                                    onFailure = { showMessage("Invalid backup JSON") },
                                                )
                                            }
                                        },
                                        onMessage = ::showMessage,
                                    )
                                }
                            }

                            // Floating Expressive Navigation Dock
                            Surface(
                                shape = RoundedCornerShape(32.dp),
                                tonalElevation = 6.dp,
                                shadowElevation = 12.dp,
                                border = BorderStroke(
                                    0.75.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                                ),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .windowInsetsPadding(WindowInsets.navigationBars)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                NavigationBar(
                                    containerColor = Color.Transparent,
                                    windowInsets = WindowInsets(0, 0, 0, 0),
                                    modifier = Modifier.height(68.dp),
                                ) {
                                    HomeTab.entries.forEachIndexed { index, tab ->
                                        val selected = selectedTabIndex == index
                                        val badgeCount = when (tab) {
                                            HomeTab.UPDATES -> unreadAlertsCount
                                            HomeTab.LIBRARY -> libraryUnreadTotal
                                            else -> 0
                                        }
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { selectedTabIndex = index },
                                            icon = {
                                                BadgedBox(
                                                    badge = {
                                                        if (badgeCount > 0) {
                                                            Badge { Text(if (badgeCount > 99) "99+" else "$badgeCount") }
                                                        }
                                                    },
                                                ) {
                                                    Icon(
                                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = tab.label,
                                                    )
                                                }
                                            },
                                            label = { Text(tab.label, maxLines = 1) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    entry<NovelDetailRoute> { route ->
                        val entry = library.firstOrNull { it.sourceId == route.sourceId && it.slug == route.slug }
                        NovelDetailScreen(
                            slug = route.slug,
                            sourceId = route.sourceId,
                            repository = repository,
                            libraryEntry = entry,
                            blacklist = blacklist,
                            chapterSortDescending = settings.chapterSortDescending,
                            onChapterSortChange = { desc ->
                                scope.launch {
                                    repository.updateSettings { it.copy(chapterSortDescending = desc) }
                                }
                            },
                            useNovelAccent = settings.useNovelAccent,
                            darkTheme = darkTheme,
                            dynamicColor = settings.dynamicColor,
                            onBack = { backStack.removeLastOrNull() },
                            onOpenChapter = { idx ->
                                backStack.add(ReaderRoute(route.slug, idx, route.sourceId))
                            },
                            onFilterByTag = { label, isGenre ->
                                filters = if (isGenre) {
                                    filters.copy(includedGenres = filters.includedGenres + label)
                                } else {
                                    filters.copy(includedTags = filters.includedTags + label)
                                }
                                selectedTabIndex = HomeTab.DISCOVER.ordinal
                                while (backStack.size > 1) backStack.removeLastOrNull()
                            },
                            onMessage = ::showMessage,
                        )
                    }

                    entry<ReaderRoute> { route ->
                        val entry = library.firstOrNull { it.sourceId == route.sourceId && it.slug == route.slug }
                        ReaderScreen(
                            slug = route.slug,
                            sourceId = route.sourceId,
                            initialChapterIndex = route.chapterIndex,
                            repository = repository,
                            libraryEntry = entry,
                            readerSettings = settings.reader,
                            onUpdateReaderSettings = { nextReader ->
                                scope.launch {
                                    repository.updateSettings { it.copy(reader = nextReader) }
                                }
                            },
                            onBack = { backStack.removeLastOrNull() },
                            onOpenNovel = { slug -> backStack.add(NovelDetailRoute(slug, route.sourceId)) },
                            onMessage = ::showMessage,
                        )
                    }

                    entry<ExtensionsRoute> {
                        ExtensionsScreen(
                            sources = allSources,
                            activeSourceId = activeSourceId,
                            enabledSourceIds = settings.enabledSourceIds,
                            remoteExtensionIds = remoteExtensionIds,
                            updatingExtensionIds = updatingExtensionIds,
                            storeExtensions = storeExtensions,
                            storeRepos = settings.extensionStoreRepos,
                            isStoreLoading = isStoreLoading,
                            storeError = storeError,
                            onSelectActive = { srcId ->
                                scope.launch {
                                    repository.setActiveSource(srcId)
                                    val name = repository.sourceFor(srcId).name
                                    showMessage("Switched active source to $name")
                                }
                            },
                            onToggleEnabled = { srcId, enabled ->
                                scope.launch {
                                    repository.setSourceEnabled(srcId, enabled)
                                }
                            },
                            onInstallOrUpdate = { entry ->
                                scope.launch {
                                    repository.installOrUpdateExtension(entry).fold(
                                        onSuccess = { src ->
                                            showMessage("Installed ${src.name} v${src.metadata.version} (no app update needed!)")
                                        },
                                        onFailure = { err ->
                                            showMessage(err.message ?: "Extension download failed")
                                        },
                                    )
                                }
                            },
                            onRevertOrRemove = { srcId ->
                                scope.launch {
                                    val wasBuiltin = repository.removeOrRevertExtension(srcId)
                                    showMessage(if (wasBuiltin) "Reverted to built-in version" else "Removed extension")
                                }
                            },
                            onRefreshStore = {
                                scope.launch {
                                    repository.refreshExtensionStore().onFailure {
                                        showMessage(it.message ?: "Failed to refresh store")
                                    }
                                }
                            },
                            onAddStoreRepo = { url ->
                                scope.launch {
                                    repository.addStoreRepoUrl(url)
                                    showMessage("Added extension repository")
                                }
                            },
                            onRemoveStoreRepo = { url ->
                                scope.launch {
                                    repository.removeStoreRepoUrl(url)
                                    showMessage("Removed extension repository")
                                }
                            },
                            onMessage = ::showMessage,
                            onBack = { backStack.removeLastOrNull() },
                        )
                    }

                    entry<BlacklistRoute> {
                        BlacklistScreen(
                            catalog = catalog,
                            blacklist = blacklist,
                            hiddenCount = blacklistedHiddenCount,
                            onBack = { backStack.removeLastOrNull() },
                            onSetMode = { mode -> scope.launch { repository.setBlacklistMode(mode) } },
                            onToggleTag = { tag -> scope.launch { repository.toggleBlacklistTag(tag) } },
                            onToggleGenre = { genre -> scope.launch { repository.toggleBlacklistGenre(genre) } },
                            onToggleAuthor = { author -> scope.launch { repository.toggleBlacklistAuthor(author) } },
                            onToggleNovel = { slug -> scope.launch { repository.toggleBlacklistNovel(slug) } },
                            onClearAll = {
                                scope.launch {
                                    repository.clearBlacklist()
                                    showMessage("Cleared all blacklist rules")
                                }
                            },
                        )
                    }
                },
            )
        }
    }
}
