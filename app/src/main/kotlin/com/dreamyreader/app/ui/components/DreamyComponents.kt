package com.dreamyreader.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.dreamyreader.app.data.FilteredNovelItem
import com.dreamyreader.app.data.NovelSummary
import com.dreamyreader.app.ui.theme.IncludeGreenContainerDark
import com.dreamyreader.app.ui.theme.IncludeGreenContainerLight
import com.dreamyreader.app.ui.theme.IncludeGreenDark
import com.dreamyreader.app.ui.theme.IncludeGreenLight
import java.time.Instant
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class TriFilterState { NEUTRAL, INCLUDE, EXCLUDE }

fun formatCompactCount(count: Long): String = when {
    count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
    count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
    else -> count.toString()
}

fun formatRelativeTime(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    return try {
        val instant = Instant.parse(iso)
        val now = Instant.now()
        val diff = Duration.between(instant, now)
        when {
            diff.isNegative -> "Soon"
            diff.toMinutes() < 1 -> "Just now"
            diff.toMinutes() < 60 -> "${diff.toMinutes()}m ago"
            diff.toHours() < 24 -> "${diff.toHours()}h ago"
            diff.toDays() < 7 -> "${diff.toDays()}d ago"
            diff.toDays() < 30 -> "${diff.toDays() / 7}w ago"
            else -> DateTimeFormatter.ofPattern("MMM d, yyyy")
                .withZone(ZoneId.systemDefault())
                .format(instant)
        }
    } catch (_: Exception) {
        ""
    }
}

fun formatTimestamp(ms: Long): String {
    if (ms <= 0L) return "Never"
    val instant = Instant.ofEpochMilli(ms)
    val diff = Duration.between(instant, Instant.now())
    return when {
        diff.toMinutes() < 1 -> "Just now"
        diff.toMinutes() < 60 -> "${diff.toMinutes()} min ago"
        diff.toHours() < 24 -> "${diff.toHours()} hr ago"
        else -> DateTimeFormatter.ofPattern("MMM d, h:mm a")
            .withZone(ZoneId.systemDefault())
            .format(instant)
    }
}

@Composable
fun DreamyCoverImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .border(
                width = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                shape = shape,
            )
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    ),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (!url.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.AutoStories,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.35f),
                            modifier = Modifier.size(28.dp),
                        )
                    }
                },
                error = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.AutoStories,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.size(30.dp),
                        )
                    }
                },
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.AutoStories,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.5f),
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            maxLines = 1,
        )
    }
}

/**
 * Tri-state expressive filter chip: Neutral → Include → Exclude → Neutral.
 */
@Composable
fun TriStateFilterChip(
    label: String,
    count: Int? = null,
    state: TriFilterState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val targetBg = when (state) {
        TriFilterState.NEUTRAL -> MaterialTheme.colorScheme.surfaceContainerHigh
        TriFilterState.INCLUDE -> if (isDark) IncludeGreenContainerDark else IncludeGreenContainerLight
        TriFilterState.EXCLUDE -> MaterialTheme.colorScheme.errorContainer
    }
    val targetFg = when (state) {
        TriFilterState.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
        TriFilterState.INCLUDE -> if (isDark) IncludeGreenDark else IncludeGreenLight
        TriFilterState.EXCLUDE -> MaterialTheme.colorScheme.onErrorContainer
    }
    val bg by animateColorAsState(targetBg, label = "chipBg")
    val fg by animateColorAsState(targetFg, label = "chipFg")

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(if (state == TriFilterState.NEUTRAL) 14.dp else 50.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(if (state == TriFilterState.NEUTRAL) 14.dp else 50.dp),
        color = bg,
        contentColor = fg,
        border = if (state == TriFilterState.NEUTRAL) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        } else {
            null
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            when (state) {
                TriFilterState.INCLUDE -> Icon(Icons.Rounded.Check, null, Modifier.size(15.dp))
                TriFilterState.EXCLUDE -> Icon(Icons.Rounded.Close, null, Modifier.size(15.dp))
                TriFilterState.NEUTRAL -> Unit
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
            if (count != null) {
                Text(
                    text = "$count",
                    style = MaterialTheme.typography.labelSmall,
                    color = fg.copy(alpha = 0.72f),
                )
            }
        }
    }
}

@Composable
fun NovelExpressiveCard(
    item: FilteredNovelItem,
    inLibrary: Boolean,
    onClick: () -> Unit,
    onToggleLibrary: () -> Unit,
    onBlacklistNovel: () -> Unit,
    sourceLabel: String? = null,
    sourceColor: Color? = null,
    modifier: Modifier = Modifier,
) {
    val novel = item.novel
    val isBlurred = item.blacklistReason != null
    var menuExpanded by remember { mutableStateOf(false) }

    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isBlurred) 0.14f else 0.24f),
                shape = RoundedCornerShape(26.dp),
            )
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (isBlurred) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = if (isBlurred) 0.dp else 1.dp),
    ) {
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
                    .alpha(if (isBlurred) 0.42f else 1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box {
                    DreamyCoverImage(
                        url = novel.bestImageUrl,
                        contentDescription = novel.title,
                        cornerRadius = 18.dp,
                        modifier = Modifier
                            .width(88.dp)
                            .aspectRatio(0.76f)
                            .then(if (isBlurred) Modifier.blur(12.dp) else Modifier),
                    )
                    if (novel.dreamyCommission) {
                        Box(
                            modifier = Modifier
                                .padding(6.dp)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.tertiaryContainer)
                                .align(Alignment.TopStart),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Star,
                                contentDescription = "Commission",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Text(
                            text = novel.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 2.dp),
                        )
                        IconButton(
                            onClick = onToggleLibrary,
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = if (inLibrary) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                                contentDescription = if (inLibrary) "Remove from library" else "Add to library",
                                modifier = Modifier.size(19.dp),
                                tint = if (inLibrary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.MoreVert,
                                    contentDescription = "More actions",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (inLibrary) "Remove from library" else "Add to library") },
                                    leadingIcon = {
                                        Icon(
                                            if (inLibrary) Icons.Rounded.BookmarkAdded else Icons.Rounded.Add,
                                            null,
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onToggleLibrary()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Blacklist this story") },
                                    leadingIcon = { Icon(Icons.Rounded.Block, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onBlacklistNovel()
                                    },
                                )
                            }
                        }
                    }

                    if (novel.author.isNotBlank()) {
                        Text(
                            text = novel.author,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    // Compact status/chapter badges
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
                        StatusPill(
                            text = if (novel.completed) "Done" else "Ongoing",
                            containerColor = if (novel.completed) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            contentColor = if (novel.completed) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                        )
                        if (novel.latestFreeChapter > 0) {
                            StatusPill(
                                text = "${novel.latestFreeChapter} ch",
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else if (novel.viewCount > 0) {
                            StatusPill(
                                text = "${formatCompactCount(novel.viewCount)} views",
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (inLibrary) {
                            StatusPill(
                                text = "Saved",
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                        val rel = formatRelativeTime(novel.latestRelease)
                        if (rel.isNotEmpty()) {
                            Text(
                                text = rel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }

                    if (novel.shortSynopsis.isNotBlank()) {
                        Text(
                            text = novel.shortSynopsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (novel.genres.isNotEmpty()) {
                        Text(
                            text = novel.genres.take(4).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (isBlurred) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 16.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.VisibilityOff, null, Modifier.size(16.dp))
                        Text(
                            text = "Blacklisted · ${item.blacklistReason}",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DreamyLoadingState(
    message: String = "Loading dreamy stories…",
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LoadingIndicator(modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(14.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun DreamyErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.size(64.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.ErrorOutline,
                    null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Couldn’t load Dreamy Translations",
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onRetry) {
            Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Try Again")
        }
    }
}
