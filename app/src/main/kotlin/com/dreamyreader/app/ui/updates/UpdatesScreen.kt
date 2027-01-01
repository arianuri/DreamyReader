package com.dreamyreader.app.ui.updates

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dreamyreader.app.data.BlacklistMode
import com.dreamyreader.app.data.BlacklistState
import com.dreamyreader.app.data.NovelSummary
import com.dreamyreader.app.data.ScheduleEntry
import com.dreamyreader.app.data.UpdateRecord
import com.dreamyreader.app.ui.components.DreamyCoverImage
import com.dreamyreader.app.ui.components.StatusPill
import com.dreamyreader.app.ui.components.formatRelativeTime
import com.dreamyreader.app.ui.components.formatTimestamp
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun UpdatesScreen(
    updates: List<UpdateRecord>,
    catalog: List<NovelSummary>,
    schedules: List<ScheduleEntry>,
    librarySlugs: Set<String>,
    blacklist: BlacklistState,
    isChecking: Boolean,
    lastCheckMs: Long,
    onCheckUpdates: () -> Unit,
    onMarkAllRead: () -> Unit,
    onSendTestNotification: () -> Unit,
    onNovelClick: (String) -> Unit,
    onRefreshSchedules: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val todayName = remember {
        LocalDate.now().dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    }
    var selectedDay by remember { mutableStateOf(todayName) }
    val weekDays = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

    val recentReleases = remember(catalog, blacklist) {
        catalog
            .filter {
                blacklist.mode != BlacklistMode.HIDE || blacklist.matchReason(it) == null
            }
            .sortedByDescending { it.latestRelease ?: it.lastUpdatedAt ?: "" }
            .take(60)
    }

    val daySchedules = remember(schedules, selectedDay) {
        schedules.filter { (it.days[selectedDay] ?: 0) > 0 }
    }

    val unreadCount = updates.count { !it.isRead }

    PullToRefreshBox(
        isRefreshing = isChecking,
        onRefresh = {
            if (selectedTab == 2) onRefreshSchedules() else onCheckUpdates()
        },
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "updates_header") {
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
                            Text("Updates", style = MaterialTheme.typography.headlineLarge)
                            Text(
                                text = "Last checked: ${formatTimestamp(lastCheckMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FilledTonalButton(
                            onClick = onCheckUpdates,
                            enabled = !isChecking,
                            shape = RoundedCornerShape(50),
                        ) {
                            if (isChecking) {
                                LoadingIndicator(modifier = Modifier.size(18.dp))
                            } else {
                                Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Check")
                        }
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val tabs = listOf(
                            if (unreadCount > 0) "Alerts ($unreadCount)" else "Alerts",
                            "Recent",
                            "Schedule",
                        )
                        tabs.forEachIndexed { index, label ->
                            SegmentedButton(
                                selected = selectedTab == index,
                                onClick = {
                                    selectedTab = index
                                    if (index == 2 && schedules.isEmpty()) onRefreshSchedules()
                                },
                                shape = SegmentedButtonDefaults.itemShape(index, tabs.size),
                            ) {
                                Text(label, maxLines = 1)
                            }
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    if (updates.isNotEmpty() && unreadCount > 0) {
                        item(key = "mark_read_row") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(onClick = onMarkAllRead) {
                                    Icon(Icons.Rounded.DoneAll, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Mark all seen")
                                }
                            }
                        }
                    }
                    if (updates.isEmpty()) {
                        item(key = "no_alerts") {
                            Surface(
                                shape = RoundedCornerShape(28.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(60.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.NotificationsNone,
                                                null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(28.dp),
                                            )
                                        }
                                    }
                                    Text("All caught up!", style = MaterialTheme.typography.titleLarge)
                                    Text(
                                        "Add stories to your Library and enable notifications to get alerts whenever new free chapters drop across your sources.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(onClick = onCheckUpdates) {
                                            Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Check now")
                                        }
                                        TextButton(onClick = onSendTestNotification) {
                                            Icon(Icons.Rounded.NotificationsActive, null, Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Test alert")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(updates, key = { it.id }) { record ->
                            UpdateAlertCard(
                                record = record,
                                onClick = { onNovelClick(record.slug) },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }
                }

                1 -> {
                    items(recentReleases, key = { "rel_${it.slug}" }) { novel ->
                        RecentReleaseCard(
                            novel = novel,
                            inLibrary = librarySlugs.contains(novel.slug),
                            onClick = { onNovelClick(novel.slug) },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }

                2 -> {
                    item(key = "day_picker") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(weekDays) { day ->
                                FilterChip(
                                    selected = selectedDay == day,
                                    onClick = { selectedDay = day },
                                    label = { Text(if (day == todayName) "${day.take(3)} (Today)" else day.take(3)) },
                                    shape = RoundedCornerShape(50),
                                )
                            }
                        }
                    }
                    if (daySchedules.isEmpty()) {
                        item(key = "no_schedule") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.CalendarMonth,
                                    null,
                                    modifier = Modifier.size(44.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                )
                                Text("No releases scheduled for $selectedDay", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Only sources that publish release schedules appear here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                FilledTonalButton(onClick = onRefreshSchedules) {
                                    Text("Refresh schedule")
                                }
                            }
                        }
                    } else {
                        items(daySchedules, key = { "sch_${it.projectId}_$selectedDay" }) { entry ->
                            ScheduleCard(
                                entry = entry,
                                dayCount = entry.days[selectedDay] ?: entry.chaptersCount,
                                inLibrary = librarySlugs.contains(entry.slug),
                                onClick = { onNovelClick(entry.slug) },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateAlertCard(
    record: UpdateRecord,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (record.isRead) {
                MaterialTheme.colorScheme.surfaceContainerLowest
            } else {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DreamyCoverImage(
                url = record.coverUrl,
                contentDescription = record.novelTitle,
                cornerRadius = 14.dp,
                modifier = Modifier
                    .width(56.dp)
                    .aspectRatio(0.78f),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!record.isRead) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                    Text(
                        text = record.novelTitle,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(
                        text = "+${record.newChaptersCount} ch",
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                    if (record.isSimulated) {
                        StatusPill(
                            text = "Test",
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                    Text(
                        text = "Now ${if (record.newFreeChapters > 0) record.newFreeChapters else record.newTotalChapters} free ch · ${formatTimestamp(record.detectedAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentReleaseCard(
    novel: NovelSummary,
    inLibrary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DreamyCoverImage(
                url = novel.bestImageUrl,
                contentDescription = novel.title,
                cornerRadius = 14.dp,
                modifier = Modifier
                    .width(56.dp)
                    .aspectRatio(0.78f),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = novel.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (novel.latestFreeChapter > 0) {
                        StatusPill(
                            text = "${novel.latestFreeChapter} ch",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    if (inLibrary) {
                        StatusPill(
                            text = "In Library",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Text(
                        text = formatRelativeTime(novel.latestRelease),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ScheduleCard(
    entry: ScheduleEntry,
    dayCount: Int,
    inLibrary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DreamyCoverImage(
                url = entry.coverUrl,
                contentDescription = entry.title,
                cornerRadius = 14.dp,
                modifier = Modifier
                    .width(54.dp)
                    .aspectRatio(0.78f),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(
                        text = "$dayCount ch / day",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    if (inLibrary) {
                        StatusPill(
                            text = "Tracking",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
        }
    }
}
