package com.dreamyreader.app.ui.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dreamyreader.app.data.LibraryCategory
import com.dreamyreader.app.data.LibraryEntry
import com.dreamyreader.app.extensions.NovelSource
import com.dreamyreader.app.ui.components.DreamyCoverImage
import com.dreamyreader.app.ui.components.StatusPill
import com.dreamyreader.app.ui.components.formatRelativeTime

private enum class LibraryFilterTab(val label: String) {
    ALL("All"),
    UPDATES("Updates"),
    READING("Reading"),
    PLAN("Plan"),
    COMPLETED("Done"),
    ON_HOLD("On Hold"),
}

@Composable
fun LibraryScreen(
    library: List<LibraryEntry>,
    isCheckingUpdates: Boolean,
    onCheckUpdates: () -> Unit,
    onNovelClick: (LibraryEntry) -> Unit,
    onResumeChapter: (LibraryEntry, Int) -> Unit,
    onToggleNotify: (LibraryEntry) -> Unit,
    onChangeCategory: (LibraryEntry, LibraryCategory) -> Unit,
    onRemove: (LibraryEntry) -> Unit,
    onBrowseClick: () -> Unit,
    sourcesById: Map<String, NovelSource> = emptyMap(),
    modifier: Modifier = Modifier,
) {
    var selectedFilter by remember { mutableStateOf(LibraryFilterTab.ALL) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val totalUnread = remember(library) { library.sumOf { it.unreadUpdateCount } }
    val continueReading = remember(library) {
        library.filter { it.lastReadChapterIndex != null }
            .maxByOrNull { it.lastReadAt }
    }

    val displayed = remember(library, selectedFilter, searchQuery) {
        val base = when (selectedFilter) {
            LibraryFilterTab.ALL -> library
            LibraryFilterTab.UPDATES -> library.filter { it.unreadUpdateCount > 0 }
            LibraryFilterTab.READING -> library.filter { it.category == LibraryCategory.READING }
            LibraryFilterTab.PLAN -> library.filter { it.category == LibraryCategory.PLAN_TO_READ }
            LibraryFilterTab.COMPLETED -> library.filter { it.category == LibraryCategory.COMPLETED }
            LibraryFilterTab.ON_HOLD -> library.filter { it.category == LibraryCategory.ON_HOLD }
        }
        val q = searchQuery.trim().lowercase()
        val searched = if (q.isEmpty()) base else base.filter {
            it.title.lowercase().contains(q) || it.author.lowercase().contains(q)
        }
        searched.sortedWith(
            compareByDescending<LibraryEntry> { it.unreadUpdateCount > 0 }
                .thenByDescending { it.lastReadAt }
                .thenByDescending { it.addedAt },
        )
    }

    PullToRefreshBox(
        isRefreshing = isCheckingUpdates,
        onRefresh = onCheckUpdates,
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "lib_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Library", style = MaterialTheme.typography.headlineLarge)
                            Text(
                                text = "${library.size} saved" +
                                    if (totalUnread > 0) " · $totalUnread new chapter${if (totalUnread == 1) "" else "s"}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (totalUnread > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (library.isNotEmpty()) {
                                FilledTonalIconButton(
                                    onClick = {
                                        showSearch = !showSearch
                                        if (!showSearch) searchQuery = ""
                                    },
                                ) {
                                    Icon(
                                        if (showSearch) Icons.Rounded.Clear else Icons.Rounded.Search,
                                        contentDescription = "Search library",
                                    )
                                }
                            }
                            FilledTonalButton(
                                onClick = onCheckUpdates,
                                enabled = !isCheckingUpdates && library.isNotEmpty(),
                                shape = RoundedCornerShape(50),
                            ) {
                                if (isCheckingUpdates) {
                                    LoadingIndicator(modifier = Modifier.size(18.dp))
                                } else {
                                    Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Check")
                            }
                        }
                    }

                    AnimatedVisibility(visible = showSearch && library.isNotEmpty()) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search your library…") },
                            leadingIcon = { Icon(Icons.Rounded.Search, null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Rounded.Clear, "Clear")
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

                    // Expressive stats row
                    if (library.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            StatTile(
                                value = "${library.size}",
                                label = "Stories",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            StatTile(
                                value = "$totalUnread",
                                label = "New Ch.",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            StatTile(
                                value = "${library.count { it.notifyUpdates }}",
                                label = "Alerts On",
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // Continue reading spotlight
            if (continueReading != null && selectedFilter == LibraryFilterTab.ALL && searchQuery.isBlank()) {
                val srcMeta = sourcesById[continueReading.sourceId]?.metadata
                item(key = "continue_card") {
                    ContinueReadingCard(
                        entry = continueReading,
                        sourceLabel = srcMeta?.name,
                        onResume = {
                            onResumeChapter(continueReading, continueReading.lastReadChapterIndex ?: 0)
                        },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }

            if (library.isEmpty()) {
                item(key = "lib_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp, vertical = 56.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(72.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.AutoStories,
                                    null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        }
                        Text("Your library is empty", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "Save stories from Discover to track reading progress, download free chapters offline, and get notified when new chapters release.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = onBrowseClick,
                            shape = RoundedCornerShape(50),
                        ) {
                            Text("Explore stories")
                        }
                    }
                }
            } else {
                item(key = "lib_filter_chips") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(LibraryFilterTab.entries) { tab ->
                            val count = when (tab) {
                                LibraryFilterTab.ALL -> library.size
                                LibraryFilterTab.UPDATES -> library.count { it.unreadUpdateCount > 0 }
                                LibraryFilterTab.READING -> library.count { it.category == LibraryCategory.READING }
                                LibraryFilterTab.PLAN -> library.count { it.category == LibraryCategory.PLAN_TO_READ }
                                LibraryFilterTab.COMPLETED -> library.count { it.category == LibraryCategory.COMPLETED }
                                LibraryFilterTab.ON_HOLD -> library.count { it.category == LibraryCategory.ON_HOLD }
                            }
                            FilterChip(
                                selected = selectedFilter == tab,
                                onClick = { selectedFilter = tab },
                                label = { Text("${tab.label} ($count)") },
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                }

                if (displayed.isEmpty()) {
                    item(key = "lib_tab_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 36.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = if (searchQuery.isNotBlank()) "No library matches for \"$searchQuery\""
                                else "No stories in ${selectedFilter.label}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            FilledTonalButton(
                                onClick = {
                                    selectedFilter = LibraryFilterTab.ALL
                                    searchQuery = ""
                                },
                                shape = RoundedCornerShape(50),
                            ) {
                                Text("Show all")
                            }
                        }
                    }
                } else {
                    items(displayed, key = { "${it.sourceId}::${it.slug}" }) { entry ->
                        val srcMeta = sourcesById[entry.sourceId]?.metadata
                        LibraryEntryCard(
                            entry = entry,
                            sourceLabel = srcMeta?.name,
                            sourceColor = srcMeta?.let { Color(it.iconColorArgb) },
                            onClick = { onNovelClick(entry) },
                            onResume = {
                                onResumeChapter(entry, (entry.lastReadChapterIndex ?: 0))
                            },
                            onToggleNotify = { onToggleNotify(entry) },
                            onChangeCategory = { cat -> onChangeCategory(entry, cat) },
                            onRemove = { onRemove(entry) },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    value: String,
    label: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun ContinueReadingCard(
    entry: LibraryEntry,
    sourceLabel: String? = null,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val totalFree = entry.lastKnownFreeChapters.takeIf { it > 0 } ?: entry.lastKnownTotalChapters
    val progress = if (totalFree > 0) {
        (entry.readChapters.size.toFloat() / totalFree.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onResume),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DreamyCoverImage(
                url = entry.bestImageUrl,
                contentDescription = entry.title,
                cornerRadius = 16.dp,
                modifier = Modifier
                    .width(58.dp)
                    .aspectRatio(0.78f),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (!sourceLabel.isNullOrBlank()) "CONTINUE · ${sourceLabel.uppercase()}" else "CONTINUE READING",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Ch. ${entry.lastReadChapterIndex ?: 0} of $totalFree",
                    style = MaterialTheme.typography.bodySmall,
                )
                LinearWavyProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume")
                }
            }
        }
    }
}

@Composable
private fun LibraryEntryCard(
    entry: LibraryEntry,
    sourceLabel: String? = null,
    sourceColor: Color? = null,
    onClick: () -> Unit,
    onResume: () -> Unit,
    onToggleNotify: () -> Unit,
    onChangeCategory: (LibraryCategory) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val totalFree = entry.lastKnownFreeChapters.takeIf { it > 0 } ?: entry.lastKnownTotalChapters
    val progress = if (totalFree > 0) {
        (entry.readChapters.size.toFloat() / totalFree.toFloat()).coerceIn(0f, 1f)
    } else 0f

    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f),
                shape = RoundedCornerShape(26.dp),
            )
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DreamyCoverImage(
                url = entry.bestImageUrl,
                contentDescription = entry.title,
                cornerRadius = 16.dp,
                modifier = Modifier
                    .width(72.dp)
                    .aspectRatio(0.76f),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onToggleNotify, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = if (entry.notifyUpdates) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                            contentDescription = "Toggle update notifications",
                            tint = if (entry.notifyUpdates) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.MoreVert, "More", Modifier.size(18.dp))
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text("Continue reading") },
                                leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                                onClick = {
                                    menuExpanded = false
                                    onResume()
                                },
                            )
                            LibraryCategory.entries.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text("Move to ${cat.label}") },
                                    leadingIcon = { Icon(Icons.Rounded.Category, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onChangeCategory(cat)
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Remove from library") },
                                leadingIcon = { Icon(Icons.Rounded.BookmarkRemove, null) },
                                onClick = {
                                    menuExpanded = false
                                    onRemove()
                                },
                            )
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (!sourceLabel.isNullOrBlank()) {
                        StatusPill(
                            text = sourceLabel,
                            containerColor = (sourceColor ?: MaterialTheme.colorScheme.secondary).copy(alpha = 0.16f),
                            contentColor = sourceColor ?: MaterialTheme.colorScheme.secondary,
                        )
                    }
                    if (entry.unreadUpdateCount > 0) {
                        StatusPill(
                            text = "+${entry.unreadUpdateCount} new",
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    StatusPill(
                        text = entry.category.label,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val rel = formatRelativeTime(entry.latestReleaseIso)
                    if (rel.isNotEmpty()) {
                        Text(rel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LinearWavyProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${entry.readChapters.size}/$totalFree",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
