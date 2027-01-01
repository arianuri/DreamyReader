package com.dreamyreader.app.extensions

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dreamyreader.app.extensions.remote.compareSemVer
import com.dreamyreader.app.extensions.store.DEFAULT_STORE_MANIFEST_URL
import com.dreamyreader.app.extensions.store.GITHUB_RELEASES_URL
import com.dreamyreader.app.extensions.store.GITHUB_REPO_URL
import com.dreamyreader.app.extensions.store.StoreExtensionEntry
import com.dreamyreader.app.ui.components.StatusPill

private const val EXTENSION_TEMPLATE = """class MySiteSource(
    private val okHttpClient: OkHttpClient,
) : NovelSource {
    override val metadata = SourceMetadata(
        id = "my_site",
        name = "My Novel Site",
        baseUrl = "https://example.com",
        version = "1.0.0",
        language = "en",
        capabilities = SourceCapabilities(
            supportsSchedules = false,
            supportsIllustrations = false,
        ),
    )

    override suspend fun fetchCatalog(): List<NovelSummary> = TODO()
    override suspend fun fetchNovelDetail(slug: String): NovelDetail = TODO()
    override suspend fun fetchChapter(slug: String, index: Int): ChapterContent = TODO()
}"""

@Composable
fun ExtensionsScreen(
    sources: List<NovelSource>,
    activeSourceId: String,
    enabledSourceIds: Set<String>,
    remoteExtensionIds: Set<String>,
    updatingExtensionIds: Set<String>,
    storeExtensions: List<StoreExtensionEntry>,
    storeRepos: List<String>,
    isStoreLoading: Boolean,
    storeError: String?,
    onSelectActive: (String) -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit,
    onInstallOrUpdate: (StoreExtensionEntry) -> Unit,
    onRevertOrRemove: (String) -> Unit,
    onRefreshStore: () -> Unit,
    onAddStoreRepo: (String) -> Unit,
    onRemoveStoreRepo: (String) -> Unit,
    onMessage: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddRepoDialog by remember { mutableStateOf(false) }
    var newRepoUrl by remember { mutableStateOf("") }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 1 && storeExtensions.isEmpty() && !isStoreLoading) {
            onRefreshStore()
        }
    }

    if (showAddRepoDialog) {
        AlertDialog(
            onDismissRequest = { showAddRepoDialog = false },
            title = { Text("Add Extension Repo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter a raw HTTPS URL pointing to a GitHub-hosted extensions/index.json manifest.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = newRepoUrl,
                        onValueChange = { newRepoUrl = it },
                        placeholder = { Text("https://raw.githubusercontent.com/...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = newRepoUrl.trim()
                    if (trimmed.startsWith("https://")) {
                        onAddStoreRepo(trimmed)
                        newRepoUrl = ""
                        showAddRepoDialog = false
                    } else {
                        onMessage("Please enter a valid https:// manifest URL")
                    }
                }) {
                    Text("Add Repo")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddRepoDialog = false }) { Text("Cancel") }
            },
        )
    }

    val builtinById = remember(sources) { sources.associateBy { it.id } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Extensions") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                },
                actions = {
                    if (selectedTab == 1) {
                        IconButton(onClick = { showAddRepoDialog = true }) {
                            Icon(Icons.Rounded.Add, "Add repository")
                        }
                        IconButton(onClick = onRefreshStore, enabled = !isStoreLoading) {
                            Icon(Icons.Rounded.Refresh, "Refresh store")
                        }
                    } else {
                        IconButton(onClick = { uriHandler.openUri(GITHUB_REPO_URL) }) {
                            Icon(Icons.Rounded.OpenInBrowser, "Open GitHub repo")
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "ext_tabs") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        icon = { Icon(Icons.Rounded.Extension, null, Modifier.size(18.dp)) },
                    ) {
                        Text("Installed (${sources.size})")
                    }
                    SegmentedButton(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        icon = { Icon(Icons.Rounded.Storefront, null, Modifier.size(18.dp)) },
                    ) {
                        Text(
                            if (storeExtensions.isNotEmpty()) "Store (${storeExtensions.size})" else "Store",
                        )
                    }
                }
            }

            if (selectedTab == 0) {
                items(sources, key = { it.id }) { source ->
                    val meta = source.metadata
                    val isActive = source.id == activeSourceId
                    val isEnabled = enabledSourceIds.contains(source.id) || isActive

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = if (isActive) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectActive(source.id) },
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(14.dp))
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(meta.name, style = MaterialTheme.typography.titleMedium)
                                        if (isActive) {
                                            Icon(
                                                Icons.Rounded.CheckCircle,
                                                "Active",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${meta.baseUrl} · v${meta.version} · ${meta.language.uppercase()}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Switch(
                                    checked = isEnabled,
                                    enabled = !isActive || sources.size > 1,
                                    onCheckedChange = { checked ->
                                        if (!checked && isActive) {
                                            onMessage("Switch active source before disabling ${meta.name}")
                                        } else {
                                            onToggleEnabled(source.id, checked)
                                        }
                                    },
                                )
                            }
                            if (meta.description.isNotBlank()) {
                                Text(
                                    text = meta.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (isActive) {
                                    StatusPill("Active", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
                                }
                                if (remoteExtensionIds.contains(source.id)) {
                                    StatusPill("OTA Updated", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                                }
                                if (meta.capabilities.supportsSchedules) {
                                    StatusPill("Schedule", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (meta.capabilities.supportsIllustrations) {
                                    StatusPill("Illustrations", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (meta.capabilities.supportsThemeColors) {
                                    StatusPill("Story Accents", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (meta.capabilities.supportsFreeOnlyUpdates) {
                                    StatusPill("Free-only Alerts", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (remoteExtensionIds.contains(source.id)) {
                                    TextButton(
                                        onClick = { onRevertOrRemove(source.id) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    ) {
                                        Text("Reset/Remove", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "dev_guide") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.Code, null, tint = MaterialTheme.colorScheme.primary)
                                Text("Add a new site extension", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                "Add a declarative JSON config (json_api, html_ssr, or nextjs_rsc) to extensions/sites/ and register it in extensions/index.json — zero APK rebuild needed.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("NovelSource Template", EXTENSION_TEMPLATE))
                                        onMessage("Copied NovelSource Kotlin template!")
                                    },
                                    shape = RoundedCornerShape(50),
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy template")
                                }
                                FilledTonalButton(
                                    onClick = { uriHandler.openUri(GITHUB_REPO_URL) },
                                    shape = RoundedCornerShape(50),
                                ) {
                                    Icon(Icons.Rounded.OpenInBrowser, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("GitHub")
                                }
                            }
                        }
                    }
                }
            } else {
                // Store Tab (GitHub-hosted extensions/index.json)
                item(key = "store_repos_banner") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("GitHub Extension Store", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                if (isStoreLoading) {
                                    LoadingIndicator(Modifier.size(22.dp))
                                }
                            }
                            Text(
                                "Catalog hosted on github.com/arianuri/DreamyReader. Add extra GitHub raw index.json URLs with +.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            storeRepos.forEach { repoUrl ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = repoUrl.removePrefix("https://"),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (repoUrl != DEFAULT_STORE_MANIFEST_URL) {
                                        IconButton(
                                            onClick = { onRemoveStoreRepo(repoUrl) },
                                            modifier = Modifier.size(26.dp),
                                        ) {
                                            Icon(Icons.Rounded.Close, "Remove repo", Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (storeError != null && storeExtensions.isEmpty()) {
                    item(key = "store_error") {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("Couldn’t refresh store", style = MaterialTheme.typography.titleSmall)
                                Text(storeError, style = MaterialTheme.typography.bodySmall)
                                FilledTonalButton(onClick = onRefreshStore) { Text("Retry") }
                            }
                        }
                    }
                }

                items(storeExtensions, key = { "store_${it.id}" }) { entry ->
                    val localSource = builtinById[entry.id]
                    val isInstalled = localSource != null
                    val isEnabled = enabledSourceIds.contains(entry.id)
                    val isActive = entry.id == activeSourceId
                    val isUpdating = updatingExtensionIds.contains(entry.id)
                    val hasUpdate = localSource != null && compareSemVer(entry.version, localSource.metadata.version) > 0
                    val hasSchema = !entry.schemaUrl.isNullOrBlank()
                    val badgeColor = remember(entry.iconColor) {
                        try {
                            Color(android.graphics.Color.parseColor(entry.iconColor))
                        } catch (_: Exception) {
                            Color(0xFF6342D2)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(badgeColor),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = entry.name.take(2).uppercase(),
                                        color = Color.White,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "v${entry.version} · ${entry.language.uppercase()} · by ${entry.author.ifBlank { "community" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (isUpdating) {
                                    LoadingIndicator(Modifier.size(28.dp))
                                } else if (hasUpdate && hasSchema) {
                                    Button(
                                        onClick = { onInstallOrUpdate(entry) },
                                        shape = RoundedCornerShape(50),
                                    ) {
                                        Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Update")
                                    }
                                } else if (hasUpdate) {
                                    FilledTonalButton(
                                        onClick = { uriHandler.openUri(entry.releaseUrl ?: GITHUB_RELEASES_URL) },
                                        shape = RoundedCornerShape(50),
                                    ) {
                                        Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("App Update")
                                    }
                                } else if (isInstalled && isEnabled) {
                                    FilledTonalButton(
                                        onClick = {
                                            onSelectActive(entry.id)
                                            selectedTab = 0
                                        },
                                        enabled = !isActive,
                                        shape = RoundedCornerShape(50),
                                    ) {
                                        Text(if (isActive) "Active" else "Use")
                                    }
                                } else if (isInstalled) {
                                    Button(
                                        onClick = {
                                            onToggleEnabled(entry.id, true)
                                            onMessage("Enabled ${entry.name}")
                                        },
                                        shape = RoundedCornerShape(50),
                                    ) {
                                        Text("Enable")
                                    }
                                } else if (hasSchema) {
                                    Button(
                                        onClick = { onInstallOrUpdate(entry) },
                                        shape = RoundedCornerShape(50),
                                    ) {
                                        Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Install")
                                    }
                                } else {
                                    FilledTonalButton(
                                        onClick = { uriHandler.openUri(entry.releaseUrl ?: entry.sourceUrl ?: GITHUB_RELEASES_URL) },
                                        shape = RoundedCornerShape(50),
                                    ) {
                                        Icon(Icons.Rounded.OpenInBrowser, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Get")
                                    }
                                }
                            }
                            if (entry.description.isNotBlank()) {
                                Text(
                                    text = entry.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (entry.capabilities.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    entry.capabilities.forEach { cap ->
                                        StatusPill(
                                            text = cap.replace('_', ' ').replaceFirstChar { it.uppercase() },
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
