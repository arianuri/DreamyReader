package com.dreamyreader.app.ui.detail

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RemoveDone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.content.Intent
import coil3.compose.SubcomposeAsyncImage
import com.dreamyreader.app.extensions.DEFAULT_SOURCE_ID
import com.dreamyreader.app.data.BlacklistState
import com.dreamyreader.app.data.ChapterInfo
import com.dreamyreader.app.data.DreamyRepository
import com.dreamyreader.app.data.LibraryCategory
import com.dreamyreader.app.data.LibraryEntry
import com.dreamyreader.app.data.NovelDetail
import com.dreamyreader.app.data.NovelIllustration
import com.dreamyreader.app.ui.components.DreamyCoverImage
import com.dreamyreader.app.ui.components.DreamyErrorState
import com.dreamyreader.app.ui.components.DreamyLoadingState
import com.dreamyreader.app.ui.components.StatusPill
import com.dreamyreader.app.ui.components.formatCompactCount
import com.dreamyreader.app.ui.theme.DreamyReaderTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NovelDetailScreen(
    slug: String,
    sourceId: String = DEFAULT_SOURCE_ID,
    repository: DreamyRepository,
    libraryEntry: LibraryEntry?,
    blacklist: BlacklistState,
    chapterSortDescending: Boolean,
    onChapterSortChange: (Boolean) -> Unit,
    useNovelAccent: Boolean,
    darkTheme: Boolean,
    dynamicColor: Boolean,
    onBack: () -> Unit,
    onOpenChapter: (Int) -> Unit,
    onFilterByTag: (String, Boolean) -> Unit,
    onMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val haptics = LocalHapticFeedback.current

    var detail by remember(sourceId, slug) { mutableStateOf<NovelDetail?>(null) }
    var isLoading by remember(sourceId, slug) { mutableStateOf(true) }
    var error by remember(sourceId, slug) { mutableStateOf<String?>(null) }
    var offlineSet by remember(sourceId, slug) { mutableStateOf<Set<Int>>(emptySet()) }
    var downloadingIndices by remember(sourceId, slug) { mutableStateOf<Set<Int>>(emptySet()) }

    var synopsisExpanded by remember { mutableStateOf(false) }
    var activeSectionTab by remember(slug) { mutableIntStateOf(0) } // 0 = Chapters, 1 = Illustrations
    var viewerInitialIndex by remember(slug) { mutableStateOf<Int?>(null) }
    var chapterQuery by remember { mutableStateOf("") }
    var selectedIndices by remember(slug) { mutableStateOf<Set<Int>>(emptySet()) }
    val inSelectionMode = selectedIndices.isNotEmpty()
    var topMenuExpanded by remember { mutableStateOf(false) }
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var selectedTagAction by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    BackHandler(enabled = inSelectionMode) {
        selectedIndices = emptySet()
    }

    fun load(force: Boolean = false) {
        scope.launch {
            isLoading = true
            error = null
            repository.getNovelDetail(slug, forceRefresh = force, sourceId = sourceId).fold(
                onSuccess = { loaded ->
                    detail = loaded
                    offlineSet = repository.offlineChapterIndices(slug, sourceId = sourceId)
                    repository.markNovelUpdatesSeen(slug, sourceId = sourceId)
                },
                onFailure = { err ->
                    error = err.message ?: "Failed to load novel"
                },
            )
            isLoading = false
        }
    }

    LaunchedEffect(sourceId, slug) { load(false) }

    val loadedDetail = detail
    val accent = if (useNovelAccent) loadedDetail?.themeColors else null

    DreamyReaderTheme(
        darkTheme = darkTheme,
        dynamicColor = dynamicColor && accent == null,
        novelAccent = accent,
    ) {
        Scaffold(
            floatingActionButton = {
                if (activeSectionTab == 0 && !inSelectionMode && loadedDetail != null && loadedDetail.chapters.isNotEmpty()) {
                    val resumeIdx = libraryEntry?.lastReadChapterIndex
                        ?: loadedDetail.chapters.firstOrNull { it.free }?.index
                        ?: loadedDetail.chapters.first().index
                    ExtendedFloatingActionButton(
                        onClick = { onOpenChapter(resumeIdx) },
                        icon = { Icon(Icons.Rounded.PlayArrow, null) },
                        text = {
                            Text(
                                if (libraryEntry?.lastReadChapterIndex != null) {
                                    "Continue Ch. $resumeIdx"
                                } else {
                                    "Start reading"
                                },
                            )
                        },
                        shape = RoundedCornerShape(20.dp),
                    )
                }
            },
        ) { innerPadding ->
            when {
                isLoading && loadedDetail == null -> {
                    Box(Modifier.fillMaxSize().padding(innerPadding)) {
                        DreamyLoadingState("Loading story details…")
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.padding(8.dp).align(Alignment.TopStart),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                        }
                    }
                }
                error != null && loadedDetail == null -> {
                    Box(Modifier.fillMaxSize().padding(innerPadding)) {
                        DreamyErrorState(error.orEmpty(), onRetry = { load(true) })
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.padding(8.dp).align(Alignment.TopStart),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                        }
                    }
                }
                loadedDetail != null -> {
                    val freeChapters = remember(loadedDetail.chapters) {
                        loadedDetail.chapters.filter { it.free }
                    }
                    val visibleIllustrations = remember(loadedDetail.illustrations, loadedDetail.chapters) {
                        val paidIndices = loadedDetail.chapters.filterNot { it.free }.map { it.index }.toSet()
                        loadedDetail.illustrations.filterNot { paidIndices.contains(it.chapterIndex) }
                    }
                    val filteredChapters = remember(freeChapters, chapterQuery, chapterSortDescending) {
                        var list = freeChapters
                        if (chapterQuery.isNotBlank()) {
                            val q = chapterQuery.trim().lowercase()
                            list = list.filter {
                                it.title.lowercase().contains(q) || it.index.toString().contains(q)
                            }
                        }
                        if (chapterSortDescending) list.sortedByDescending { it.index } else list.sortedBy { it.index }
                    }
                    val allVisibleIndices = remember(filteredChapters) {
                        filteredChapters.map { it.index }.toSet()
                    }
                    val allSelected = allVisibleIndices.isNotEmpty() && selectedIndices.containsAll(allVisibleIndices)
                    val illustrationChapterIndices = remember(visibleIllustrations) {
                        visibleIllustrations.map { it.chapterIndex }.toSet()
                    }
                    val illustrationsRows = remember(visibleIllustrations) {
                        visibleIllustrations.chunked(2)
                    }

                    // Full-screen swipeable & zoomable illustration viewer
                    viewerInitialIndex?.let { startIdx ->
                        if (visibleIllustrations.isNotEmpty()) {
                            IllustrationViewerDialog(
                                illustrations = visibleIllustrations,
                                initialPage = startIdx.coerceIn(0, visibleIllustrations.lastIndex),
                                chapters = freeChapters,
                                onOpenChapter = { chIdx ->
                                    viewerInitialIndex = null
                                    onOpenChapter(chIdx)
                                },
                                onOpenInBrowser = { url -> uriHandler.openUri(url) },
                                onShare = { url, title ->
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "$title — $url")
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Share illustration"))
                                },
                                onDismiss = { viewerInitialIndex = null },
                            )
                        }
                    }

                    val inLibrary = libraryEntry != null
                    val isNovelBlocked = blacklist.novelSlugs.contains(loadedDetail.slug)

                    // Tag action dropdown overlay
                    selectedTagAction?.let { (label, isGenre) ->
                        TagActionDialog(
                            label = label,
                            isGenre = isGenre,
                            isBlacklisted = if (isGenre) {
                                blacklist.genres.contains(label)
                            } else {
                                blacklist.tags.contains(label)
                            },
                            onFilter = {
                                selectedTagAction = null
                                onFilterByTag(label, isGenre)
                            },
                            onToggleBlacklist = {
                                selectedTagAction = null
                                scope.launch {
                                    if (isGenre) repository.toggleBlacklistGenre(label)
                                    else repository.toggleBlacklistTag(label)
                                    onMessage("Updated blacklist for \"$label\"")
                                }
                            },
                            onDismiss = { selectedTagAction = null },
                        )
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            top = 0.dp,
                            bottom = innerPadding.calculateBottomPadding() + 96.dp,
                        ),
                    ) {
                        // Hero Header
                        item(key = "hero") {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                // Blurred tonal backdrop
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(260.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    MaterialTheme.colorScheme.primaryContainer,
                                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                                                    MaterialTheme.colorScheme.background,
                                                ),
                                            ),
                                        ),
                                )

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = innerPadding.calculateTopPadding() + 6.dp)
                                        .padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    // Top bar row
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        FilledTonalIconButton(onClick = onBack) {
                                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            FilledTonalIconButton(onClick = {
                                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(
                                                        Intent.EXTRA_TEXT,
                                                        "${loadedDetail.title} — ${repository.novelWebUrl(loadedDetail.slug, sourceId)}",
                                                    )
                                                }
                                                context.startActivity(Intent.createChooser(sendIntent, "Share story"))
                                            }) {
                                                Icon(Icons.Rounded.Share, "Share")
                                            }
                                            Box {
                                                FilledTonalIconButton(onClick = { topMenuExpanded = true }) {
                                                    Icon(Icons.Rounded.MoreVert, "More")
                                                }
                                                DropdownMenu(
                                                    expanded = topMenuExpanded,
                                                    onDismissRequest = { topMenuExpanded = false },
                                                ) {
                                                    DropdownMenuItem(
                                                        text = { Text("Open on website") },
                                                        leadingIcon = { Icon(Icons.Rounded.OpenInBrowser, null) },
                                                        onClick = {
                                                            topMenuExpanded = false
                                                            uriHandler.openUri(repository.novelWebUrl(loadedDetail.slug, sourceId))
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text(if (isNovelBlocked) "Unblock story" else "Blacklist story") },
                                                        leadingIcon = { Icon(Icons.Rounded.Block, null) },
                                                        onClick = {
                                                            topMenuExpanded = false
                                                            scope.launch {
                                                                repository.toggleBlacklistNovel(loadedDetail.slug)
                                                                onMessage(
                                                                    if (isNovelBlocked) "Removed from blacklist"
                                                                    else "Blacklisted \"${loadedDetail.title}\"",
                                                                )
                                                            }
                                                        },
                                                    )
                                                    if (loadedDetail.author.isNotBlank()) {
                                                        val authorBlocked = blacklist.authors.any { it.equals(loadedDetail.author, true) }
                                                        DropdownMenuItem(
                                                            text = {
                                                                Text(if (authorBlocked) "Unblock author" else "Blacklist author")
                                                            },
                                                            leadingIcon = { Icon(Icons.Rounded.PersonOff, null) },
                                                            onClick = {
                                                                topMenuExpanded = false
                                                                scope.launch {
                                                                    repository.toggleBlacklistAuthor(loadedDetail.author)
                                                                    onMessage("Updated author blacklist")
                                                                }
                                                            },
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Cover + metadata
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        verticalAlignment = Alignment.Bottom,
                                    ) {
                                        DreamyCoverImage(
                                            url = loadedDetail.coverUrl,
                                            contentDescription = loadedDetail.title,
                                            cornerRadius = 22.dp,
                                            modifier = Modifier
                                                .width(126.dp)
                                                .aspectRatio(0.72f),
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = loadedDetail.title,
                                                style = MaterialTheme.typography.headlineSmall,
                                                maxLines = 4,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (loadedDetail.author.isNotBlank()) {
                                                Text(
                                                    text = "by ${loadedDetail.author}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                StatusPill(
                                                    text = if (loadedDetail.completed) "Completed" else "Ongoing",
                                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                )
                                                StatusPill(
                                                    text = "${freeChapters.size} chapters",
                                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                if (loadedDetail.totalViews > 0) {
                                                    StatusPill(
                                                        text = "${formatCompactCount(loadedDetail.totalViews)} views",
                                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Expressive Action Bar: Library + Notification Bell
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            if (inLibrary) {
                                                FilledTonalButton(
                                                    onClick = { categoryMenuExpanded = true },
                                                    shape = RoundedCornerShape(50),
                                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                                ) {
                                                    Icon(Icons.Rounded.BookmarkAdded, null, Modifier.size(18.dp))
                                                    Spacer(Modifier.width(8.dp))
                                                    Text("In Library · ${libraryEntry.category.label}", maxLines = 1)
                                                }
                                            } else {
                                                Button(
                                                    onClick = {
                                                        scope.launch {
                                                            repository.addDetailToLibrary(loadedDetail)
                                                            onMessage("Added to Library with update alerts ON")
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(50),
                                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                                ) {
                                                    Icon(Icons.Rounded.BookmarkAdd, null, Modifier.size(18.dp))
                                                    Spacer(Modifier.width(8.dp))
                                                    Text("Add to Library")
                                                }
                                            }
                                            DropdownMenu(
                                                expanded = categoryMenuExpanded,
                                                onDismissRequest = { categoryMenuExpanded = false },
                                            ) {
                                                LibraryCategory.entries.forEach { cat ->
                                                    DropdownMenuItem(
                                                        text = { Text("Category: ${cat.label}") },
                                                        onClick = {
                                                            categoryMenuExpanded = false
                                                            scope.launch {
                                                                repository.setLibraryCategory(loadedDetail.slug, cat, sourceId)
                                                            }
                                                        },
                                                    )
                                                }
                                                HorizontalDivider()
                                                DropdownMenuItem(
                                                    text = { Text("Remove from Library", color = MaterialTheme.colorScheme.error) },
                                                    onClick = {
                                                        categoryMenuExpanded = false
                                                        scope.launch {
                                                            repository.removeFromLibrary(loadedDetail.slug, sourceId)
                                                            onMessage("Removed from Library")
                                                        }
                                                    },
                                                )
                                            }
                                        }

                                        if (inLibrary) {
                                            FilledTonalIconButton(
                                                onClick = {
                                                    scope.launch {
                                                        repository.toggleNovelNotifications(loadedDetail.slug, sourceId)
                                                        val nowOn = !libraryEntry.notifyUpdates
                                                        onMessage(
                                                            if (nowOn) "Chapter update alerts enabled"
                                                            else "Chapter update alerts muted",
                                                        )
                                                    }
                                                },
                                                modifier = Modifier.size(48.dp),
                                            ) {
                                                Icon(
                                                    if (libraryEntry.notifyUpdates) {
                                                        Icons.Rounded.NotificationsActive
                                                    } else {
                                                        Icons.Rounded.NotificationsOff
                                                    },
                                                    contentDescription = "Toggle chapter notifications",
                                                    tint = if (libraryEntry.notifyUpdates) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Synopsis
                        if (loadedDetail.synopsis.isNotBlank() || loadedDetail.shortSynopsis.isNotBlank()) {
                            item(key = "synopsis") {
                                Surface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                        .animateContentSize()
                                        .clickable { synopsisExpanded = !synopsisExpanded },
                                ) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Synopsis", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = loadedDetail.synopsis.ifBlank { loadedDetail.shortSynopsis },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = if (synopsisExpanded) Int.MAX_VALUE else 4,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = if (synopsisExpanded) "Show less" else "Read more",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }

                        // Genres & Tags (tap to filter OR blacklist!)
                        if (loadedDetail.genres.isNotEmpty() || loadedDetail.tags.isNotEmpty()) {
                            item(key = "tags") {
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        "Genres & Tags (tap to filter or blacklist)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        loadedDetail.genres.forEach { genre ->
                                            val blocked = blacklist.genres.contains(genre)
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = if (blocked) {
                                                    MaterialTheme.colorScheme.errorContainer
                                                } else {
                                                    MaterialTheme.colorScheme.primaryContainer
                                                },
                                                contentColor = if (blocked) {
                                                    MaterialTheme.colorScheme.onErrorContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                },
                                                modifier = Modifier.clickable {
                                                    selectedTagAction = genre to true
                                                },
                                            ) {
                                                Text(
                                                    text = if (blocked) "✕ $genre" else genre,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                                )
                                            }
                                        }
                                        loadedDetail.tags.forEach { tag ->
                                            val blocked = blacklist.tags.contains(tag)
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (blocked) {
                                                    MaterialTheme.colorScheme.errorContainer
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                                },
                                                contentColor = if (blocked) {
                                                    MaterialTheme.colorScheme.onErrorContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.clickable {
                                                    selectedTagAction = tag to false
                                                },
                                            ) {
                                                Text(
                                                    text = if (blocked) "✕ $tag" else tag,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Segmented Section Tabs: Chapters | Illustrations
                        item(key = "section_tabs") {
                            SingleChoiceSegmentedButtonRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .padding(top = 18.dp, bottom = 6.dp),
                            ) {
                                SegmentedButton(
                                    selected = activeSectionTab == 0,
                                    onClick = { activeSectionTab = 0 },
                                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                                    icon = { Icon(Icons.AutoMirrored.Rounded.MenuBook, null, Modifier.size(18.dp)) },
                                ) {
                                    Text("Chapters (${freeChapters.size})", maxLines = 1)
                                }
                                SegmentedButton(
                                    selected = activeSectionTab == 1,
                                    onClick = {
                                        selectedIndices = emptySet()
                                        activeSectionTab = 1
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                                    icon = { Icon(Icons.Rounded.Image, null, Modifier.size(18.dp)) },
                                ) {
                                    Text("Illustrations (${visibleIllustrations.size})", maxLines = 1)
                                }
                            }
                        }

                        if (activeSectionTab == 0) {
                        // Chapters Header + Controls
                        item(key = "chapters_header") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .padding(top = 8.dp, bottom = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        if (inSelectionMode) {
                                            "${selectedIndices.size} selected"
                                        } else {
                                            "Chapters (${filteredChapters.size})"
                                        },
                                        style = MaterialTheme.typography.titleLarge,
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        FilledTonalButton(
                                            onClick = { onChapterSortChange(!chapterSortDescending) },
                                            shape = RoundedCornerShape(50),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        ) {
                                            Icon(Icons.Rounded.SwapVert, "Toggle chapter sort order", Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (chapterSortDescending) "Latest" else "Oldest", maxLines = 1)
                                        }
                                    }
                                }
                                if (!inSelectionMode && filteredChapters.isNotEmpty()) {
                                    Text(
                                        text = "Tip: Long-press any chapter to select individually or mark all as read",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    )
                                }
                                OutlinedTextField(
                                    value = chapterQuery,
                                    onValueChange = { chapterQuery = it },
                                    placeholder = { Text("Jump to chapter number or title…") },
                                    leadingIcon = { Icon(Icons.Rounded.Search, null, Modifier.size(18.dp)) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        items(filteredChapters, key = { "ch_${it.id}_${it.index}" }) { chapter ->
                            val isSelected = selectedIndices.contains(chapter.index)
                            ChapterRowItem(
                                chapter = chapter,
                                isRead = libraryEntry?.readChapters?.contains(chapter.index) == true,
                                hasIllustration = illustrationChapterIndices.contains(chapter.index),
                                isOffline = offlineSet.contains(chapter.index),
                                isDownloading = downloadingIndices.contains(chapter.index),
                                inSelectionMode = inSelectionMode,
                                isSelected = isSelected,
                                onClick = {
                                    if (inSelectionMode) {
                                        selectedIndices = if (isSelected) {
                                            selectedIndices - chapter.index
                                        } else {
                                            selectedIndices + chapter.index
                                        }
                                    } else if (chapter.free) {
                                        onOpenChapter(chapter.index)
                                    } else {
                                        uriHandler.openUri(repository.chapterWebUrl(loadedDetail.slug, chapter.index, sourceId))
                                    }
                                },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    selectedIndices = if (isSelected) {
                                        selectedIndices - chapter.index
                                    } else {
                                        selectedIndices + chapter.index
                                    }
                                },
                                onDownload = {
                                    if (!chapter.free || offlineSet.contains(chapter.index)) return@ChapterRowItem
                                    scope.launch {
                                        downloadingIndices = downloadingIndices + chapter.index
                                        repository.downloadChapter(loadedDetail.slug, chapter.index, sourceId).fold(
                                            onSuccess = {
                                                offlineSet = offlineSet + chapter.index
                                                onMessage("Saved Ch. ${chapter.index} for offline reading")
                                            },
                                            onFailure = {
                                                onMessage(it.message ?: "Download failed")
                                            },
                                        )
                                        downloadingIndices = downloadingIndices - chapter.index
                                    }
                                },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 3.dp),
                            )
                        }
                        } else {
                            // Illustrations Tab
                            if (visibleIllustrations.isEmpty()) {
                                item(key = "illustrations_empty") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 32.dp, vertical = 48.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier.size(64.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Rounded.Image,
                                                    null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(30.dp),
                                                )
                                            }
                                        }
                                        Text(
                                            "No illustrations yet",
                                            style = MaterialTheme.typography.titleLarge,
                                        )
                                        Text(
                                            "This story doesn't have any chapter illustrations on Dreamy Translations yet.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            } else {
                                item(key = "illustrations_hint") {
                                    Text(
                                        text = "${visibleIllustrations.size} illustration${if (visibleIllustrations.size == 1) "" else "s"} · Tap any image to view full screen & zoom",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    )
                                }
                                items(illustrationsRows.size, key = { "ill_row_$it" }) { rowIndex ->
                                    val pair = illustrationsRows[rowIndex]
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        pair.forEachIndexed { colIndex, ill ->
                                            val globalIdx = rowIndex * 2 + colIndex
                                            IllustrationGridCard(
                                                illustration = ill,
                                                onClick = { viewerInitialIndex = globalIdx },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (pair.size == 1) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Material 3 Expressive contextual selection floating toolbar
                    AnimatedVisibility(
                        visible = inSelectionMode,
                        enter = fadeIn() + slideInVertically { it },
                        exit = fadeOut() + slideOutVertically { it },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = innerPadding.calculateBottomPadding() + FloatingToolbarDefaults.ScreenOffset),
                    ) {
                        HorizontalFloatingToolbar(
                            expanded = true,
                            colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
                        ) {
                            IconButton(onClick = { selectedIndices = emptySet() }) {
                                Icon(Icons.Rounded.Close, "Cancel selection")
                            }
                            Text(
                                text = "${selectedIndices.size}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp),
                            )
                            IconButton(
                                onClick = {
                                    selectedIndices = if (allSelected) {
                                        emptySet()
                                    } else {
                                        allVisibleIndices
                                    }
                                },
                            ) {
                                Icon(
                                    Icons.Rounded.SelectAll,
                                    if (allSelected) "Clear all" else "Select all",
                                )
                            }
                            FilledIconButton(
                                onClick = {
                                    val targets = selectedIndices
                                    selectedIndices = emptySet()
                                    scope.launch {
                                        val autoAdded = repository.markChaptersRead(loadedDetail, targets)
                                        val count = targets.size
                                        val label = if (count == 1) "1 chapter" else "$count chapters"
                                        onMessage(
                                            if (autoAdded) "Marked $label read (added to Library)"
                                            else "Marked $label as read",
                                        )
                                    }
                                },
                            ) {
                                Icon(Icons.Rounded.DoneAll, "Mark as read")
                            }
                            IconButton(
                                onClick = {
                                    val targets = selectedIndices
                                    selectedIndices = emptySet()
                                    scope.launch {
                                        repository.markChaptersUnread(loadedDetail.slug, targets, sourceId)
                                        val count = targets.size
                                        onMessage("Marked ${if (count == 1) "1 chapter" else "$count chapters"} as unread")
                                    }
                                },
                            ) {
                                Icon(Icons.Rounded.RemoveDone, "Mark as unread")
                            }
                        }
                    }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChapterRowItem(
    chapter: ChapterInfo,
    isRead: Boolean,
    hasIllustration: Boolean,
    isOffline: Boolean,
    isDownloading: Boolean,
    inSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .alpha(if (isRead && !isSelected && !inSelectionMode) 0.62f else 1f),
        shape = RoundedCornerShape(16.dp),
        border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        color = when {
            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            chapter.free -> MaterialTheme.colorScheme.surfaceContainerLow
            else -> MaterialTheme.colorScheme.surfaceContainerLowest
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (inSelectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (isSelected) "Selected" else "Not selected",
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (chapter.free) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
            ) {
                Text(
                    text = if (chapter.index == 0) "P" else "${chapter.index}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (chapter.free) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = chapter.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isRead) FontWeight.Normal else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (chapter.free) "Free" else "Premium · Open on site",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (chapter.free) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (hasIllustration) {
                        Icon(
                            Icons.Rounded.Image,
                            "Has illustration",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    if (chapter.views > 0) {
                        Text(
                            text = "${formatCompactCount(chapter.views)} views",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (isRead) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    "Read",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (!chapter.free) {
                Icon(
                    Icons.Rounded.Lock,
                    "Premium",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            } else if (isDownloading) {
                LoadingIndicator(modifier = Modifier.size(22.dp))
            } else if (isOffline) {
                Icon(
                    Icons.Rounded.DownloadDone,
                    "Saved offline",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                IconButton(onClick = onDownload, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Rounded.Download,
                        "Download offline",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun IllustrationGridCard(
    illustration: NovelIllustration,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .aspectRatio(0.75f)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            SubcomposeAsyncImage(
                model = illustration.imageUrl,
                contentDescription = illustration.chapterTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LoadingIndicator(modifier = Modifier.size(28.dp))
                    }
                },
                error = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Image,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(32.dp),
                        )
                    }
                },
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(76.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                StatusPill(
                    text = "Ch. ${illustration.chapterIndex}",
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                if (illustration.chapterTitle.isNotBlank()) {
                    Text(
                        text = illustration.chapterTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun IllustrationViewerDialog(
    illustrations: List<NovelIllustration>,
    initialPage: Int,
    chapters: List<ChapterInfo>,
    onOpenChapter: (Int) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShare: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = initialPage) { illustrations.size }
    val current = illustrations[pagerState.currentPage]
    val matchingChapter = remember(chapters, current.chapterIndex) {
        chapters.firstOrNull { it.index == current.chapterIndex }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val item = illustrations[page]
                var scale by remember(page) { mutableFloatStateOf(1f) }
                var offset by remember(page) { mutableStateOf(Offset.Zero) }
                val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                    val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                    scale = nextScale
                    offset = if (nextScale > 1f) offset + panChange else Offset.Zero
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.5f
                                    }
                                },
                            )
                        }
                        .then(
                            if (scale > 1f) Modifier.transformable(state = transformState) else Modifier,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    SubcomposeAsyncImage(
                        model = item.originalUrl ?: item.imageUrl,
                        contentDescription = item.chapterTitle,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y,
                            ),
                        loading = {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                LoadingIndicator(modifier = Modifier.size(44.dp))
                            }
                        },
                    )
                }
            }

            // Top overlay
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent),
                        ),
                    )
                    .padding(horizontal = 12.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "Close", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = current.chapterTitle.ifBlank { "Chapter ${current.chapterIndex}" },
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Ch. ${current.chapterIndex} · ${pagerState.currentPage + 1} / ${illustrations.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f),
                    )
                }
                IconButton(onClick = { onShare(current.originalUrl ?: current.imageUrl, current.chapterTitle) }) {
                    Icon(Icons.Rounded.Share, "Share", tint = Color.White)
                }
            }

            // Bottom expressive toolbar
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xCC1E1A24),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 28.dp, start = 16.dp, end = 16.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { onOpenChapter(current.chapterIndex) }) {
                        Icon(
                            if (matchingChapter?.free == false) Icons.Rounded.Lock else Icons.AutoMirrored.Rounded.MenuBook,
                            null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (matchingChapter?.free == false) Icons.Rounded.Lock.let { "Open Ch. ${current.chapterIndex}" } else "Open Ch. ${current.chapterIndex}",
                            color = Color.White,
                        )
                    }
                    IconButton(onClick = { onOpenInBrowser(current.originalUrl ?: current.imageUrl) }) {
                        Icon(Icons.Rounded.OpenInBrowser, "Open image in browser", tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun TagActionDialog(
    label: String,
    isGenre: Boolean,
    isBlacklisted: Boolean,
    onFilter: () -> Unit,
    onToggleBlacklist: () -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(label) },
        text = {
            Text(
                "Choose what to do with this ${if (isGenre) "genre" else "tag"} across Dreamy Reader.",
            )
        },
        confirmButton = {
            Button(onClick = onFilter) {
                Icon(Icons.Rounded.FilterList, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Filter by it")
            }
        },
        dismissButton = {
            FilledTonalButton(onClick = onToggleBlacklist) {
                Icon(Icons.Rounded.Block, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isBlacklisted) "Unblacklist" else "Blacklist")
            }
        },
    )
}
