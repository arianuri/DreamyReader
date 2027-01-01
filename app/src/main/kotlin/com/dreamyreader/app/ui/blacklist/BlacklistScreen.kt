package com.dreamyreader.app.ui.blacklist

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dreamyreader.app.data.BlacklistMode
import com.dreamyreader.app.data.BlacklistState
import com.dreamyreader.app.data.NovelSummary

@Composable
fun BlacklistScreen(
    catalog: List<NovelSummary>,
    blacklist: BlacklistState,
    hiddenCount: Int,
    onBack: () -> Unit,
    onSetMode: (BlacklistMode) -> Unit,
    onToggleTag: (String) -> Unit,
    onToggleGenre: (String) -> Unit,
    onToggleAuthor: (String) -> Unit,
    onToggleNovel: (String) -> Unit,
    onClearAll: () -> Unit,
) {
    var search by remember { mutableStateOf("") }
    var customAuthor by remember { mutableStateOf("") }

    val allGenres = remember(catalog) {
        catalog.flatMap { it.genres }.distinct().sorted()
    }
    val allTags = remember(catalog) {
        catalog.flatMap { it.tags }.groupingBy { it }.eachCount()
            .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }
    }
    val quickPresets = listOf("Adult", "Smut", "Sexual Content", "Nudity", "Gore", "Torture", "Mind Break", "Tragedy")

    val matchingTags = remember(allTags, search) {
        if (search.isBlank()) allTags.take(36)
        else {
            val q = search.trim().lowercase()
            allTags.filter { it.lowercase().contains(q) }.take(50)
        }
    }

    val titleBySlug = remember(catalog) { catalog.associate { it.slug to it.title } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Blacklist & Content Filter") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                },
                actions = {
                    if (blacklist.totalRuleCount > 0) {
                        TextButton(onClick = onClearAll) {
                            Icon(Icons.Rounded.DeleteSweep, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear")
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
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Live impact banner
            item(key = "impact") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = if (hiddenCount > 0) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = if (hiddenCount > 0) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.VisibilityOff, null, Modifier.size(28.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "$hiddenCount of ${catalog.size} stories filtered",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "${blacklist.totalRuleCount} active rule${if (blacklist.totalRuleCount == 1) "" else "s"} applied to Discover & Recent Updates.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            // Mode selector
            item(key = "mode") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Blacklist behavior", style = MaterialTheme.typography.titleMedium)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        BlacklistMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = blacklist.mode == mode,
                                onClick = { onSetMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, BlacklistMode.entries.size),
                            ) {
                                Text(mode.label, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Active rules summary
            if (blacklist.totalRuleCount > 0) {
                item(key = "active") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Active rules", style = MaterialTheme.typography.titleMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            blacklist.genres.sorted().forEach { g ->
                                InputChip(
                                    selected = true,
                                    onClick = { onToggleGenre(g) },
                                    label = { Text("Genre: $g") },
                                    trailingIcon = { Icon(Icons.Rounded.Close, "Remove", Modifier.size(15.dp)) },
                                )
                            }
                            blacklist.tags.sorted().forEach { t ->
                                InputChip(
                                    selected = true,
                                    onClick = { onToggleTag(t) },
                                    label = { Text(t) },
                                    trailingIcon = { Icon(Icons.Rounded.Close, "Remove", Modifier.size(15.dp)) },
                                )
                            }
                            blacklist.authors.sorted().forEach { a ->
                                InputChip(
                                    selected = true,
                                    onClick = { onToggleAuthor(a) },
                                    label = { Text("Author: $a") },
                                    trailingIcon = { Icon(Icons.Rounded.Close, "Remove", Modifier.size(15.dp)) },
                                )
                            }
                            blacklist.novelSlugs.sorted().forEach { slug ->
                                InputChip(
                                    selected = true,
                                    onClick = { onToggleNovel(slug) },
                                    label = { Text(titleBySlug[slug] ?: slug) },
                                    trailingIcon = { Icon(Icons.Rounded.Close, "Remove", Modifier.size(15.dp)) },
                                )
                            }
                        }
                    }
                }
            }

            // Quick content presets
            item(key = "presets") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Quick toggles", style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        quickPresets.forEach { preset ->
                            val isGenre = allGenres.any { it.equals(preset, true) }
                            val active = if (isGenre) {
                                blacklist.genres.any { it.equals(preset, true) }
                            } else {
                                blacklist.tags.any { it.equals(preset, true) }
                            }
                            FilterChip(
                                selected = active,
                                onClick = {
                                    if (isGenre) onToggleGenre(preset) else onToggleTag(preset)
                                },
                                label = { Text(preset) },
                                leadingIcon = if (active) {
                                    { Icon(Icons.Rounded.Block, null, Modifier.size(15.dp)) }
                                } else null,
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                }
            }

            // Block an author
            item(key = "author_add") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Blacklist an author", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = customAuthor,
                            onValueChange = { customAuthor = it },
                            placeholder = { Text("Enter exact author name") },
                            singleLine = true,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f),
                        )
                        FilledTonalIconButton(
                            onClick = {
                                val trimmed = customAuthor.trim()
                                if (trimmed.isNotEmpty()) {
                                    onToggleAuthor(trimmed)
                                    customAuthor = ""
                                }
                            },
                            modifier = Modifier.size(50.dp),
                        ) {
                            Icon(Icons.Rounded.Add, "Add author")
                        }
                    }
                }
            }

            // Genres selector
            item(key = "genres") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Genres", style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        allGenres.forEach { genre ->
                            val active = blacklist.genres.contains(genre)
                            FilterChip(
                                selected = active,
                                onClick = { onToggleGenre(genre) },
                                label = { Text(genre) },
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                }
            }

            // Tags picker
            item(key = "tags") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Tags", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Search tags to blacklist…") },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, Modifier.size(18.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        matchingTags.forEach { tag ->
                            val active = blacklist.tags.contains(tag)
                            FilterChip(
                                selected = active,
                                onClick = { onToggleTag(tag) },
                                label = { Text(tag) },
                                shape = RoundedCornerShape(14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
