package com.dreamyreader.app.ui.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.dreamyreader.app.data.AppSettings
import com.dreamyreader.app.data.AppThemeMode
import com.dreamyreader.app.data.BlacklistState
import com.dreamyreader.app.data.UpdateNotificationHelper
import com.dreamyreader.app.ui.components.formatTimestamp
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: AppSettings,
    blacklist: BlacklistState,
    activeSourceName: String,
    activeSourceUrl: String,
    extensionCount: Int,
    offlineCacheBytes: Long,
    onUpdateSettings: (AppSettings) -> Unit,
    onOpenBlacklist: () -> Unit,
    onOpenExtensions: () -> Unit,
    onSendTestNotification: () -> Unit,
    onClearCache: () -> Unit,
    onExportBackup: () -> String,
    onImportBackup: (String) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var showImportDialog by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onMessage("Story update notifications enabled!")
            onSendTestNotification()
        } else {
            onMessage("Notification permission denied — enable it in system settings")
        }
    }

    val cacheLabel = remember(offlineCacheBytes) {
        when {
            offlineCacheBytes < 1024 -> "$offlineCacheBytes B"
            offlineCacheBytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", offlineCacheBytes / 1024.0)
            else -> String.format(Locale.US, "%.2f MB", offlineCacheBytes / (1024.0 * 1024.0))
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Library Backup") },
            text = {
                OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    placeholder = { Text("Paste Dreamy Reader backup JSON here…") },
                    minLines = 5,
                    maxLines = 9,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (importText.isNotBlank()) {
                        onImportBackup(importText)
                        importText = ""
                    }
                    showImportDialog = false
                }) {
                    Text("Import")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "title") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Settings", style = MaterialTheme.typography.headlineLarge)
                Text(
                    "Personalize your reading experience",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Extensions entry card
        item(key = "extensions_entry") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenExtensions),
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(Icons.Rounded.Extension, null, Modifier.size(28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Extensions & Sources", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Active: $activeSourceName · $extensionCount installed",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                }
            }
        }

        // Blacklist entry card
        item(key = "blacklist_entry") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenBlacklist),
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(Icons.Rounded.Block, null, Modifier.size(28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Blacklist & Content Filters", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${blacklist.totalRuleCount} rules · Mode: ${blacklist.mode.label}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                }
            }
        }

        // Notifications section
        item(key = "notifications") {
            SettingsCard(
                title = "Story Update Notifications",
                icon = Icons.Rounded.NotificationsActive,
            ) {
                SettingsSwitchRow(
                    title = "Background update checks",
                    subtitle = "Last check: ${formatTimestamp(settings.lastUpdateCheckMs)}",
                    checked = settings.notificationsEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings(settings.copy(notificationsEnabled = enabled))
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !UpdateNotificationHelper.canPostNotifications(context)
                        ) {
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                )
                SettingsSwitchRow(
                    title = "Wi-Fi only checks",
                    subtitle = "Avoid mobile data when checking library updates",
                    checked = settings.wifiOnlyChecks,
                    onCheckedChange = { onUpdateSettings(settings.copy(wifiOnlyChecks = it)) },
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Check interval", style = MaterialTheme.typography.bodyMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf(1, 3, 6, 12, 24)) { hrs ->
                            FilterChip(
                                selected = settings.checkIntervalHours == hrs,
                                onClick = { onUpdateSettings(settings.copy(checkIntervalHours = hrs)) },
                                label = { Text("${hrs}h") },
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                }
                FilledTonalButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !UpdateNotificationHelper.canPostNotifications(context)
                        ) {
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onSendTestNotification()
                        }
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.NotificationsActive, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Send Test Notification")
                }
            }
        }

        // Appearance section
        item(key = "appearance") {
            SettingsCard(title = "Appearance", icon = Icons.Rounded.Palette) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    AppThemeMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = settings.themeMode == mode,
                            onClick = { onUpdateSettings(settings.copy(themeMode = mode)) },
                            shape = SegmentedButtonDefaults.itemShape(idx, AppThemeMode.entries.size),
                        ) {
                            Text(mode.label)
                        }
                    }
                }
                SettingsSwitchRow(
                    title = "Material You dynamic color",
                    subtitle = "Match colors to your wallpaper (Android 12+)",
                    checked = settings.dynamicColor,
                    onCheckedChange = { onUpdateSettings(settings.copy(dynamicColor = it)) },
                )
                SettingsSwitchRow(
                    title = "Per-story adaptive accents",
                    subtitle = "Tint novel pages using each story's color palette",
                    checked = settings.useNovelAccent,
                    onCheckedChange = { onUpdateSettings(settings.copy(useNovelAccent = it)) },
                )
            }
        }

        // Storage & Backup
        item(key = "storage") {
            SettingsCard(title = "Offline Cache & Backup", icon = Icons.Rounded.Storage) {
                SettingsSwitchRow(
                    title = "Auto-cache read chapters",
                    subtitle = "Save free chapters for instant offline rereading",
                    checked = settings.autoCacheReadChapters,
                    onCheckedChange = { onUpdateSettings(settings.copy(autoCacheReadChapters = it)) },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Offline chapters cache", style = MaterialTheme.typography.bodyMedium)
                        Text(cacheLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onClearCache) {
                        Icon(Icons.Rounded.DeleteOutline, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear")
                    }
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            val json = onExportBackup()
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_TEXT, json)
                                putExtra(Intent.EXTRA_SUBJECT, "Dreamy Reader Backup")
                            }
                            context.startActivity(Intent.createChooser(send, "Export Library & Blacklist"))
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.FileUpload, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export")
                    }
                    FilledTonalButton(
                        onClick = { showImportDialog = true },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.FileDownload, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import")
                    }
                }
            }
        }

        // About
        item(key = "about") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { uriHandler.openUri(activeSourceUrl) },
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Rounded.OpenInBrowser, null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(activeSourceName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Modular extension reader · $activeSourceUrl",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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

        item(key = "version_footer") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
                ) {
                    Text(
                        text = "Dreamy Reader v1.7.0",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
