package com.dreamyreader.app.ui.discover

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dreamyreader.app.data.BlacklistMode
import com.dreamyreader.app.data.BlacklistState
import com.dreamyreader.app.data.FilteredNovelItem
import com.dreamyreader.app.data.GLOBAL_SOURCE_ID
import com.dreamyreader.app.data.NovelSummary
import com.dreamyreader.app.data.SortOption
import com.dreamyreader.app.data.StatusFilter
import com.dreamyreader.app.data.TagFilterState
import com.dreamyreader.app.extensions.NovelSource
import com.dreamyreader.app.ui.components.DreamyCoverImage
import com.dreamyreader.app.ui.components.DreamyErrorState
import com.dreamyreader.app.ui.components.DreamyLoadingState
import com.dreamyreader.app.ui.components.NovelExpressiveCard
import com.dreamyreader.app.ui.components.StatusPill
import com.dreamyreader.app.ui.components.TriFilterState
import com.dreamyreader.app.ui.components.TriStateFilterChip
import com.dreamyreader.app.ui.components.formatCompactCount

@Composable
fun DiscoverScreen(
    sources: List<NovelSource>,
    activeSourceId: String,
    catalog: List<NovelSummary>,
    filteredItems: List<FilteredNovelItem>,
    featured: List<NovelSummary>,
    libraryKeys: Set<String>,
    query: String,
    filters: TagFilterState,
    blacklist: BlacklistState,
    blacklistedHiddenCount: Int,
    isLoading: Boolean,
    error: String?,
    onSelectSource: (String) -> Unit,
    onOpenExtensions: () -> Unit,
    onQueryChange: (String) -> Unit,
    onFiltersChange: (TagFilterState) -> Unit,
    onRefresh: () -> Unit,
    onNovelClick: (NovelSummary) -> Unit,
    onToggleLibrary: (NovelSummary) -> Unit,
    onBlacklistNovel: (NovelSummary) -> Unit,
    onOpenBlacklistManager: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showFilterSheet by remember { mutableStateOf(false) }
    var showSourceSheet by remember { mutableStateOf(false) }
    val isGlobalFeed = activeSourceId == GLOBAL_SOURCE_ID
    val activeSource = remember(sources, activeSourceId) {
        if (isGlobalFeed) null else sources.firstOrNull { it.id == activeSourceId }
    }
    val sourcesById = remember(sources) { sources.associateBy { it.id } }

    if (showSourceSheet) {
        SourceSwitcherBottomSheet(
            sources = sources,
            activeSourceId = activeSourceId,
            onSelect = { srcId ->
                showSourceSheet = false
                onSelectSource(srcId)
            },
            onManageExtensions = {
                showSourceSheet = false
                onOpenExtensions()
            },
            onDismiss = { showSourceSheet = false },
        )
    }

    val genreCounts = remember(catalog) {
        catalog.flatMap { it.genres }.groupingBy { it }.eachCount()
            .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
    }
    val tagCounts = remember(catalog) {
        catalog.flatMap { it.tags }.groupingBy { it }.eachCount()
            .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
    }

    if (showFilterSheet) {
        TagFilterBottomSheet(
            filters = filters,
            genreCounts = genreCounts,
            tagCounts = tagCounts,
            resultCount = filteredItems.size,
            onFiltersChange = onFiltersChange,
            onOpenBlacklistManager = {
                showFilterSheet = false
                onOpenBlacklistManager()
            },
            onDismiss = { showFilterSheet = false },
        )
    }

    when {
        !isGlobalFeed && activeSource == null -> {
            ChooseSourceWelcomeState(
                sources = sources,
                onSelectSource = onSelectSource,
                onOpenExtensions = onOpenExtensions,
                modifier = modifier,
            )
        }
        catalog.isEmpty() && isLoading -> DreamyLoadingState(
            if (isGlobalFeed) "Fetching all ${sources.size} sources…"
            else "Fetching ${activeSource?.name ?: "source"} catalog…",
            modifier,
        )
        catalog.isEmpty() && error != null -> DreamyErrorState(error, onRetry = onRefresh, modifier = modifier)
        else -> {
            val listState = rememberLazyListState()
            val scope = rememberCoroutineScope()
            val showScrollTop by remember {
                derivedStateOf { listState.firstVisibleItemIndex >= 4 }
            }
            Box(modifier = modifier.fillMaxSize()) {
                PullToRefreshBox(
                    isRefreshing = isLoading,
                    onRefresh = onRefresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 112.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                    // Header
                    item(key = "header") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Dreamy Reader",
                                        style = MaterialTheme.typography.headlineLarge,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                    Text(
                                        text = "${filteredItems.size} of ${catalog.size} stories" +
                                            (if (isGlobalFeed) " · ${sources.size} sources" else "") +
                                            if (blacklistedHiddenCount > 0 && blacklist.mode == BlacklistMode.HIDE) {
                                                " · $blacklistedHiddenCount hidden"
                                            } else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BadgedBox(
                                        badge = {
                                            if (blacklist.totalRuleCount > 0) {
                                                Badge(containerColor = MaterialTheme.colorScheme.error) {
                                                    Text("${blacklist.totalRuleCount}")
                                                }
                                            }
                                        },
                                    ) {
                                        FilledTonalIconButton(onClick = onOpenBlacklistManager) {
                                            Icon(Icons.Rounded.Block, contentDescription = "Blacklist")
                                        }
                                    }
                                    BadgedBox(
                                        badge = {
                                            if (filters.activeFilterCount > 0) {
                                                Badge {
                                                    Text("${filters.activeFilterCount}")
                                                }
                                            }
                                        },
                                    ) {
                                        FilledTonalIconButton(onClick = { showFilterSheet = true }) {
                                            Icon(Icons.Rounded.Tune, contentDescription = "Filters & tags")
                                        }
                                    }
                                }
                            }

                            // Home screen Source Switcher Pill
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable { showSourceSheet = true },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    ) {
                                        if (isGlobalFeed) {
                                            Icon(
                                                Icons.Rounded.Public,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        activeSource?.let { Color(it.metadata.iconColorArgb) }
                                                            ?: MaterialTheme.colorScheme.primary,
                                                    ),
                                            )
                                        }
                                        Text(
                                            text = if (isGlobalFeed) "All Sources" else (activeSource?.name ?: "Select source"),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Icon(Icons.Rounded.ArrowDropDown, "Switch source", Modifier.size(18.dp))
                                    }
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (!isGlobalFeed && sources.size > 1) {
                                        item(key = "sw_global") {
                                            AssistChip(
                                                onClick = { onSelectSource(GLOBAL_SOURCE_ID) },
                                                label = { Text("All", maxLines = 1) },
                                                leadingIcon = { Icon(Icons.Rounded.Public, null, Modifier.size(15.dp)) },
                                                shape = RoundedCornerShape(50),
                                            )
                                        }
                                    }
                                    items(sources, key = { "sw_${it.id}" }) { src ->
                                        val sel = !isGlobalFeed && src.id == activeSourceId
                                        if (!sel) {
                                            AssistChip(
                                                onClick = { onSelectSource(src.id) },
                                                label = { Text(src.name, maxLines = 1) },
                                                shape = RoundedCornerShape(50),
                                            )
                                        }
                                    }
                                }
                            }

                            // Non-blocking partial error banner (e.g. one source failed during Global refresh)
                            if (!error.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = error,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        TextButton(onClick = onRefresh) { Text("Retry") }
                                    }
                                }
                            }

                            // Expressive pill search bar
                            OutlinedTextField(
                                value = query,
                                onValueChange = onQueryChange,
                                placeholder = { Text("Search titles, authors, genres, or tags…") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (query.isNotEmpty()) {
                                        IconButton(onClick = { onQueryChange("") }) {
                                            Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(50),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    unfocusedBorderColor = Color.Transparent,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    // Featured Hero Carousel (shown when not actively searching/filtering)
                    if (featured.isNotEmpty() && query.isBlank() && filters.activeFilterCount == 0) {
                        item(key = "featured_label") {
                            Text(
                                text = "Trending now",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                            )
                        }
                        item(key = "featured_carousel") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(featured, key = { _, it -> "feat_${it.sourceId}::${it.slug}" }) { index, novel ->
                                    val srcMeta = if (isGlobalFeed) sourcesById[novel.sourceId]?.metadata else null
                                    FeaturedHeroCard(
                                        novel = novel,
                                        rank = index + 1,
                                        sourceLabel = srcMeta?.name,
                                        sourceColor = srcMeta?.let { Color(it.iconColorArgb) },
                                        onClick = { onNovelClick(novel) },
                                    )
                                }
                            }
                        }
                    }

                    // Sort chips row
                    item(key = "sort_row") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            items(SortOption.entries) { option ->
                                FilterChip(
                                    selected = filters.sortOption == option,
                                    onClick = { onFiltersChange(filters.copy(sortOption = option)) },
                                    label = { Text(option.label) },
                                    shape = RoundedCornerShape(50),
                                )
                            }
                            item {
                                AssistChip(
                                    onClick = { showFilterSheet = true },
                                    label = { Text("Tags (${genreCounts.size + tagCounts.size})") },
                                    leadingIcon = { Icon(Icons.Rounded.FilterList, null, Modifier.size(16.dp)) },
                                    shape = RoundedCornerShape(50),
                                )
                            }
                        }
                    }

                    // Active filter chips bar
                    if (filters.activeFilterCount > 0) {
                        item(key = "active_filters") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                item {
                                    TextButton(
                                        onClick = { onFiltersChange(filters.clearAll()) },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                    ) {
                                        Text("Reset")
                                    }
                                }
                                items(filters.includedGenres.toList()) { g ->
                                    TriStateFilterChip(
                                        label = g,
                                        state = TriFilterState.INCLUDE,
                                        onClick = { onFiltersChange(filters.copy(includedGenres = filters.includedGenres - g)) },
                                    )
                                }
                                items(filters.excludedGenres.toList()) { g ->
                                    TriStateFilterChip(
                                        label = g,
                                        state = TriFilterState.EXCLUDE,
                                        onClick = { onFiltersChange(filters.copy(excludedGenres = filters.excludedGenres - g)) },
                                    )
                                }
                                items(filters.includedTags.toList()) { t ->
                                    TriStateFilterChip(
                                        label = t,
                                        state = TriFilterState.INCLUDE,
                                        onClick = { onFiltersChange(filters.copy(includedTags = filters.includedTags - t)) },
                                    )
                                }
                                items(filters.excludedTags.toList()) { t ->
                                    TriStateFilterChip(
                                        label = t,
                                        state = TriFilterState.EXCLUDE,
                                        onClick = { onFiltersChange(filters.copy(excludedTags = filters.excludedTags - t)) },
                                    )
                                }
                                if (filters.statusFilter != StatusFilter.ALL) {
                                    item {
                                        TriStateFilterChip(
                                            label = filters.statusFilter.label,
                                            state = TriFilterState.INCLUDE,
                                            onClick = { onFiltersChange(filters.copy(statusFilter = StatusFilter.ALL)) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Empty search/filter state
                    if (filteredItems.isEmpty()) {
                        item(key = "empty_filtered") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 48.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(48.dp),
                                )
                                Text(
                                    "No matching stories",
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                Text(
                                    "Try clearing a few tags, relaxing your blacklist, or searching a broader term.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(onClick = {
                                        onQueryChange("")
                                        onFiltersChange(filters.clearAll())
                                    }) {
                                        Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Clear filters")
                                    }
                                    if (blacklist.totalRuleCount > 0) {
                                        FilledTonalButton(onClick = onOpenBlacklistManager) {
                                            Icon(Icons.Rounded.Block, null, Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Blacklist")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredItems, key = { "${it.novel.sourceId}::${it.novel.slug}" }) { item ->
                            val srcMeta = if (isGlobalFeed) sourcesById[item.novel.sourceId]?.metadata else null
                            NovelExpressiveCard(
                                item = item,
                                inLibrary = libraryKeys.contains("${item.novel.sourceId}::${item.novel.slug}"),
                                sourceLabel = srcMeta?.name,
                                sourceColor = srcMeta?.let { Color(it.iconColorArgb) },
                                onClick = { onNovelClick(item.novel) },
                                onToggleLibrary = { onToggleLibrary(item.novel) },
                                onBlacklistNovel = { onBlacklistNovel(item.novel) },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }
                }
                }
                AnimatedVisibility(
                    visible = showScrollTop,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 18.dp, bottom = 104.dp),
                ) {
                    FilledTonalIconButton(
                        onClick = { scope.launch { listState.animateScrollToItem(0) } },
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Scroll to top")
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturedHeroCard(
    novel: NovelSummary,
    rank: Int? = null,
    sourceLabel: String? = null,
    sourceColor: Color? = null,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .width(260.dp)
            .height(174.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(30.dp),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            DreamyCoverImage(
                url = novel.bestImageUrl,
                contentDescription = novel.title,
                cornerRadius = 30.dp,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Black.copy(alpha = 0.14f),
                                0.42f to Color.Black.copy(alpha = 0.34f),
                                1.0f to Color.Black.copy(alpha = 0.90f),
                            ),
                        ),
                    ),
            )
            if (rank != null) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.56f),
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp),
                ) {
                    Text(
                        text = "#$rank",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!sourceLabel.isNullOrBlank()) {
                    StatusPill(
                        text = sourceLabel,
                        containerColor = (sourceColor ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.92f),
                        contentColor = Color.White,
                    )
                }
                StatusPill(
                    text = if (novel.completed) "Completed" else "Ongoing",
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                if (novel.viewCount > 0) {
                    StatusPill(
                        text = "${formatCompactCount(novel.viewCount)} views",
                        containerColor = Color.Black.copy(alpha = 0.55f),
                        contentColor = Color.White,
                    )
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = novel.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        if (novel.latestFreeChapter > 0) {
                            append("${novel.latestFreeChapter} ch")
                            if (novel.genres.isNotEmpty()) append(" · ")
                        }
                        append(novel.genres.take(2).joinToString(" · "))
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.86f),
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TagFilterBottomSheet(
    filters: TagFilterState,
    genreCounts: List<Map.Entry<String, Int>>,
    tagCounts: List<Map.Entry<String, Int>>,
    resultCount: Int,
    onFiltersChange: (TagFilterState) -> Unit,
    onOpenBlacklistManager: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tagSearch by remember { mutableStateOf("") }
    var showAllTags by remember { mutableStateOf(false) }

    val visibleTags = remember(tagCounts, tagSearch, showAllTags) {
        val base = if (tagSearch.isBlank()) {
            tagCounts
        } else {
            val q = tagSearch.trim().lowercase()
            tagCounts.filter { it.key.lowercase().contains(q) }
        }
        if (showAllTags || tagSearch.isNotBlank()) base else base.take(40)
    }

    fun cycleGenre(genre: String) {
        val next = when {
            filters.includedGenres.contains(genre) -> filters.copy(
                includedGenres = filters.includedGenres - genre,
                excludedGenres = filters.excludedGenres + genre,
            )
            filters.excludedGenres.contains(genre) -> filters.copy(
                excludedGenres = filters.excludedGenres - genre,
            )
            else -> filters.copy(includedGenres = filters.includedGenres + genre)
        }
        onFiltersChange(next)
    }

    fun cycleTag(tag: String) {
        val next = when {
            filters.includedTags.contains(tag) -> filters.copy(
                includedTags = filters.includedTags - tag,
                excludedTags = filters.excludedTags + tag,
            )
            filters.excludedTags.contains(tag) -> filters.copy(
                excludedTags = filters.excludedTags - tag,
            )
            else -> filters.copy(includedTags = filters.includedTags + tag)
        }
        onFiltersChange(next)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Filter & Tags", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Tap once to include · Twice to exclude",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row {
                    TextButton(onClick = { onFiltersChange(filters.clearAll()) }) {
                        Text("Reset")
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, "Close")
                    }
                }
            }

            HorizontalDivider(Modifier.padding(top = 8.dp))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // Status
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Status", style = MaterialTheme.typography.titleMedium)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        StatusFilter.entries.forEachIndexed { index, status ->
                            SegmentedButton(
                                shape = SegmentedButtonDefaults.itemShape(index, StatusFilter.entries.size),
                                onClick = { onFiltersChange(filters.copy(statusFilter = status)) },
                                selected = filters.statusFilter == status,
                            ) {
                                Text(status.label)
                            }
                        }
                    }
                }

                // Toggles
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Match ALL selected tags (AND)", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = filters.matchAllTags,
                                onCheckedChange = { onFiltersChange(filters.copy(matchAllTags = it)) },
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("100% Free series only", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = filters.freeOnly,
                                onCheckedChange = { onFiltersChange(filters.copy(freeOnly = it)) },
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Dreamy Commissions only", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = filters.commissionOnly,
                                onCheckedChange = { onFiltersChange(filters.copy(commissionOnly = it)) },
                            )
                        }
                    }
                }

                // Minimum chapters slider
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Minimum chapters", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (filters.minChapters == 0) "Any" else "${filters.minChapters}+ ch",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = filters.minChapters.toFloat(),
                        onValueChange = { onFiltersChange(filters.copy(minChapters = (it.toInt() / 10) * 10)) },
                        valueRange = 0f..300f,
                        steps = 29,
                    )
                }

                // Genres
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Genres", style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for ((genre, count) in genreCounts) {
                            val state = when {
                                filters.includedGenres.contains(genre) -> TriFilterState.INCLUDE
                                filters.excludedGenres.contains(genre) -> TriFilterState.EXCLUDE
                                else -> TriFilterState.NEUTRAL
                            }
                            TriStateFilterChip(
                                label = genre,
                                count = count,
                                state = state,
                                onClick = { cycleGenre(genre) },
                            )
                        }
                    }
                }

                // Tags
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Tags (${tagCounts.size})", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = onOpenBlacklistManager) {
                            Icon(Icons.Rounded.Block, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Permanent blacklist")
                        }
                    }
                    OutlinedTextField(
                        value = tagSearch,
                        onValueChange = { tagSearch = it },
                        placeholder = { Text("Search tags (e.g. Fantasy, Regression)…") },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (tagSearch.isNotEmpty()) {
                                IconButton(onClick = { tagSearch = "" }) {
                                    Icon(Icons.Rounded.Clear, null, Modifier.size(18.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for ((tag, count) in visibleTags) {
                            val state = when {
                                filters.includedTags.contains(tag) -> TriFilterState.INCLUDE
                                filters.excludedTags.contains(tag) -> TriFilterState.EXCLUDE
                                else -> TriFilterState.NEUTRAL
                            }
                            TriStateFilterChip(
                                label = tag,
                                count = count,
                                state = state,
                                onClick = { cycleTag(tag) },
                            )
                        }
                    }
                    AnimatedVisibility(visible = tagSearch.isBlank() && tagCounts.size > 40) {
                        TextButton(onClick = { showAllTags = !showAllTags }) {
                            Text(if (showAllTags) "Show fewer tags" else "Show all ${tagCounts.size} tags")
                        }
                    }
                }
            }

            // Bottom apply bar
            Surface(
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) {
                        Text("Show $resultCount stories")
                    }
                }
            }
        }
    }
}

@Composable
private fun ChooseSourceWelcomeState(
    sources: List<NovelSource>,
    onSelectSource: (String) -> Unit,
    onOpenExtensions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "welcome_header") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(72.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Extension,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
                Text(
                    text = "Welcome to Dreamy Reader",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    text = "Choose a source below to start browsing. The app will remember your last active source automatically.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }

        item(key = "welcome_global") {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectSource(GLOBAL_SOURCE_ID) },
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Public, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text("All Sources (Global Feed)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = "Browse, search, and filter stories from all ${sources.size} installed sources together.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        items(sources, key = { "welcome_${it.id}" }) { source ->
            val meta = source.metadata
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.26f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectSource(source.id) },
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(meta.iconColorArgb)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = meta.name.take(2).uppercase(),
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(meta.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = meta.description.ifBlank { meta.baseUrl },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item(key = "welcome_store") {
            FilledTonalButton(
                onClick = onOpenExtensions,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Icon(Icons.Rounded.Storefront, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Browse Extension Store")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourceSwitcherBottomSheet(
    sources: List<NovelSource>,
    activeSourceId: String,
    onSelect: (String) -> Unit,
    onManageExtensions: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Switch Source", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Your last selected source is restored automatically when you reopen the app.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val globalSelected = activeSourceId == GLOBAL_SOURCE_ID
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (globalSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(GLOBAL_SOURCE_ID) },
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Public, null, tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("All Sources (Global Feed)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Unified feed from all ${sources.size} sources",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (globalSelected) {
                        Icon(Icons.Rounded.CheckCircle, "Active", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            sources.forEach { source ->
                val meta = source.metadata
                val selected = source.id == activeSourceId
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(source.id) },
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(meta.iconColorArgb)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = meta.name.take(2).uppercase(),
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(meta.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${meta.baseUrl} · v${meta.version}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (selected) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                "Active",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            FilledTonalButton(
                onClick = onManageExtensions,
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Storefront, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Extensions & Store")
            }
        }
    }
}
