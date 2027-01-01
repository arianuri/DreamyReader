package com.dreamyreader.app.ui.reader

import android.app.Activity
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dreamyreader.app.data.ChapterContent
import com.dreamyreader.app.data.ChapterInfo
import com.dreamyreader.app.data.DreamyRepository
import com.dreamyreader.app.data.LibraryEntry
import com.dreamyreader.app.data.ReaderFontFamily
import com.dreamyreader.app.data.ReaderSettings
import com.dreamyreader.app.data.ReaderTheme
import com.dreamyreader.app.extensions.DEFAULT_SOURCE_ID
import com.dreamyreader.app.ui.components.DreamyErrorState
import com.dreamyreader.app.ui.components.DreamyLoadingState
import com.dreamyreader.app.ui.components.StatusPill
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    slug: String,
    sourceId: String = DEFAULT_SOURCE_ID,
    initialChapterIndex: Int,
    repository: DreamyRepository,
    libraryEntry: LibraryEntry?,
    readerSettings: ReaderSettings,
    onUpdateReaderSettings: (ReaderSettings) -> Unit,
    onBack: () -> Unit,
    onOpenNovel: (String) -> Unit,
    onMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    var currentIndex by remember(slug, initialChapterIndex) { mutableIntStateOf(initialChapterIndex) }
    var retryTrigger by remember { mutableIntStateOf(0) }
    var chapter by remember(slug, currentIndex) { mutableStateOf<ChapterContent?>(null) }
    var chaptersList by remember(slug) { mutableStateOf<List<ChapterInfo>>(emptyList()) }
    var isLoading by remember(slug, currentIndex) { mutableStateOf(true) }
    var error by remember(slug, currentIndex) { mutableStateOf<String?>(null) }

    var chromeVisible by remember { mutableStateOf(true) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showChaptersSheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val bgColor = Color(readerSettings.theme.bgArgb)
    val fgColor = Color(readerSettings.theme.fgArgb)
    val surfaceColor = Color(readerSettings.theme.surfaceArgb)
    val mutedColor = Color(readerSettings.theme.mutedArgb)

    val fontFamily = when (readerSettings.fontFamily) {
        ReaderFontFamily.SERIF -> FontFamily.Serif
        ReaderFontFamily.SANS -> FontFamily.SansSerif
        ReaderFontFamily.MONO -> FontFamily.Monospace
    }

    val latestAutoAdvance by rememberUpdatedState(readerSettings.ttsAutoAdvanceChapter)
    val latestFreeNextRef = remember { mutableStateOf<com.dreamyreader.app.data.ChapterNavRef?>(null) }

    // Android built-in Text-to-Speech narrator
    val tts = remember(context) {
        TtsReaderController(
            context = context,
            onChapterFinished = {
                if (latestAutoAdvance) {
                    val next = latestFreeNextRef.value
                    if (next != null) {
                        currentIndex = next.index
                    }
                }
            },
        )
    }

    DisposableEffect(tts) {
        onDispose { tts.shutdown() }
    }

    LaunchedEffect(readerSettings.ttsSpeechRate, readerSettings.ttsPitch, readerSettings.ttsVoiceName) {
        tts.updateSettings(
            rate = readerSettings.ttsSpeechRate,
            pitch = readerSettings.ttsPitch,
            voiceName = readerSettings.ttsVoiceName,
        )
    }

    // Keep screen on handling
    DisposableEffect(readerSettings.keepScreenOn) {
        val window = (context as? Activity)?.window
        if (readerSettings.keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Load only free chapters for navigation & chapter sheet
    LaunchedEffect(sourceId, slug) {
        repository.getNovelDetail(slug, sourceId = sourceId).onSuccess { detail ->
            chaptersList = detail.chapters.filter { it.free }
        }
    }

    val freePrevRef = remember(chapter?.prevChapter, chaptersList) {
        chapter?.prevChapter?.takeIf { ref ->
            chaptersList.isEmpty() || chaptersList.any { it.index == ref.index }
        }
    }
    val freeNextRef = remember(chapter?.nextChapter, chaptersList) {
        chapter?.nextChapter?.takeIf { ref ->
            chaptersList.isEmpty() || chaptersList.any { it.index == ref.index }
        }
    }
    latestFreeNextRef.value = freeNextRef

    // Race-free chapter loader: runs directly inside LaunchedEffect so rapid
    // prev/next taps cancel stale requests automatically, and never awaits
    // LazyListState layout while isLoading is true.
    LaunchedEffect(sourceId, slug, currentIndex, retryTrigger) {
        isLoading = true
        error = null
        val result = repository.getChapter(slug, currentIndex, sourceId = sourceId)
        if (!isActive) return@LaunchedEffect
        result.fold(
            onSuccess = { loaded ->
                chapter = loaded
                if (loaded.free && loaded.hasAccess) {
                    repository.recordChapterReadAsync(slug, currentIndex, loaded.title, 0f, sourceId)
                    loaded.nextChapter?.let { next ->
                        if (chaptersList.isEmpty() || chaptersList.any { it.index == next.index }) {
                            repository.prefetchChapter(next.slug, next.index, sourceId)
                        }
                    }
                }
            },
            onFailure = { err ->
                error = err.message ?: "Failed to load chapter"
            },
        )
        isLoading = false
    }

    // Reset scroll position strictly AFTER the LazyColumn is composed for the loaded chapter.
    LaunchedEffect(chapter?.slug, chapter?.index, isLoading) {
        if (!isLoading && chapter != null && chapter!!.free && chapter!!.hasAccess) {
            listState.scrollToItem(0)
        }
    }

    val readProgress by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            if (total <= 1) 0f
            else {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                (lastVisible.toFloat() / (total - 1).toFloat()).coerceIn(0f, 1f)
            }
        }
    }

    val isBookmarked = libraryEntry?.bookmarkedChapters?.contains(currentIndex) == true

    val paragraphs by produceState(initialValue = emptyList<String>(), key1 = chapter?.content, key2 = sourceId) {
        val raw = chapter?.content.orEmpty()
        value = if (raw.isBlank()) {
            emptyList()
        } else {
            withContext(Dispatchers.Default) {
                repository.splitParagraphs(raw, sourceId)
            }
        }
    }

    // Feed paragraphs to TTS whenever chapter content finishes loading
    LaunchedEffect(paragraphs, chapter?.index) {
        if (paragraphs.isNotEmpty()) {
            tts.setChapterParagraphs(paragraphs, autoStartIfActive = true)
        }
    }

    // Keep the actively spoken paragraph scrolled into view
    LaunchedEffect(tts.currentParagraphIndex, tts.isActive) {
        if (tts.isActive && paragraphs.isNotEmpty() && !isLoading) {
            val targetItem = (tts.currentParagraphIndex + 1).coerceIn(0, paragraphs.size)
            listState.animateScrollToItem(targetItem)
        }
    }

    if (showSettingsSheet) {
        ReaderSettingsSheet(
            settings = readerSettings,
            availableVoices = tts.availableVoices,
            onChange = onUpdateReaderSettings,
            onDismiss = { showSettingsSheet = false },
        )
    }

    if (showChaptersSheet) {
        ModalBottomSheet(
            onDismissRequest = { showChaptersSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text(
                    "Chapters",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
                LazyColumn(
                    modifier = Modifier.height(420.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(chaptersList, key = { it.id }) { info ->
                        val active = info.index == currentIndex
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showChaptersSheet = false
                                    if (info.free) {
                                        currentIndex = info.index
                                    } else {
                                        uriHandler.openUri(repository.chapterWebUrl(slug, info.index, sourceId))
                                    }
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "${info.index}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = info.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (!info.free) {
                                    Icon(Icons.Rounded.Lock, "Premium", Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor),
    ) {
        when {
            isLoading -> DreamyLoadingState("Opening chapter $currentIndex…")
            error != null -> DreamyErrorState(error.orEmpty(), onRetry = { retryTrigger++ })
            chapter != null && (!chapter!!.free || !chapter!!.hasAccess) -> {
                // Respectful locked/premium chapter view
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = surfaceColor,
                        modifier = Modifier.size(72.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Lock, null, tint = fgColor, modifier = Modifier.size(34.dp))
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = chapter!!.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = fgColor,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "This chapter is locked or requires premium access on Dreamy Translations.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = mutedColor,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(22.dp))
                    Button(
                        onClick = { uriHandler.openUri(repository.chapterWebUrl(slug, currentIndex, sourceId)) },
                        shape = RoundedCornerShape(50),
                    ) {
                        Icon(Icons.Rounded.OpenInBrowser, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open on Dreamy Translations")
                    }
                    Spacer(Modifier.height(10.dp))
                    FilledTonalButton(onClick = onBack, shape = RoundedCornerShape(50)) {
                        Text("Back to chapters")
                    }
                }
            }
            chapter != null -> {
                val loaded = chapter!!
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { chromeVisible = !chromeVisible },
                    contentPadding = PaddingValues(
                        top = 96.dp,
                        bottom = 148.dp,
                        start = readerSettings.horizontalPaddingDp.dp,
                        end = readerSettings.horizontalPaddingDp.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(readerSettings.paragraphSpacingDp.dp),
                ) {
                    item(key = "ch_header") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = loaded.projectTitle.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = mutedColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (loaded.fromOfflineCache) {
                                    StatusPill(
                                        text = "Offline",
                                        containerColor = surfaceColor,
                                        contentColor = fgColor,
                                    )
                                }
                            }
                            Text(
                                text = loaded.title,
                                fontFamily = fontFamily,
                                fontSize = (readerSettings.fontSizeSp + 7f).sp,
                                lineHeight = ((readerSettings.fontSizeSp + 7f) * 1.28f).sp,
                                fontWeight = FontWeight.Bold,
                                color = fgColor,
                            )
                            Text(
                                text = "Chapter ${loaded.index}" +
                                    if (chaptersList.isNotEmpty()) " of ${chaptersList.size}" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = mutedColor,
                            )
                        }
                    }

                    items(paragraphs.size, key = { "p_$it" }) { i ->
                        val para = paragraphs[i]
                        val isSpoken = tts.isActive && tts.currentParagraphIndex == i
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSpoken) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                                    else Color.Transparent,
                                )
                                .then(
                                    if (tts.isActive) {
                                        Modifier.clickable { tts.playFrom(i) }
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(
                                    horizontal = if (isSpoken) 10.dp else 0.dp,
                                    vertical = if (isSpoken) 6.dp else 0.dp,
                                ),
                        ) {
                            Text(
                                text = para,
                                fontFamily = fontFamily,
                                fontSize = readerSettings.fontSizeSp.sp,
                                lineHeight = (readerSettings.fontSizeSp * readerSettings.lineHeightMultiplier).sp,
                                color = fgColor,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    // Chapter end navigation block
                    item(key = "ch_footer") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = surfaceColor,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            freePrevRef?.let { currentIndex = it.index }
                                        },
                                        enabled = freePrevRef != null,
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Previous")
                                    }
                                    Button(
                                        onClick = {
                                            freeNextRef?.let { currentIndex = it.index }
                                        },
                                        enabled = freeNextRef != null,
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Next")
                                        Spacer(Modifier.width(6.dp))
                                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(16.dp))
                                    }
                                }
                            }
                            if (loaded.recommended.isNotEmpty()) {
                                Text(
                                    "You might also like",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = fgColor,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                                loaded.recommended.take(4).forEach { rec ->
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = surfaceColor,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenNovel(rec.slug) },
                                    ) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text(
                                                rec.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = fgColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (rec.genres.isNotEmpty()) {
                                                Text(
                                                    rec.genres.take(3).joinToString(" · "),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = mutedColor,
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

        // Top translucent bar
        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Surface(
                color = surfaceColor.copy(alpha = 0.94f),
                contentColor = fgColor,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = chapter?.title ?: "Chapter $currentIndex",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = chapter?.projectTitle.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = mutedColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = {
                            if (paragraphs.isEmpty()) {
                                onMessage("Wait for chapter text to load")
                            } else if (tts.errorMessage != null) {
                                onMessage(tts.errorMessage!!)
                            } else if (!tts.isActive) {
                                val firstVis = (listState.firstVisibleItemIndex - 1).coerceAtLeast(0)
                                tts.playFrom(firstVis.coerceAtMost(paragraphs.lastIndex))
                            } else {
                                tts.togglePlayPause()
                            }
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.Headphones,
                                contentDescription = "Read aloud (TTS)",
                                tint = if (tts.isActive && tts.isPlaying) MaterialTheme.colorScheme.primary else fgColor,
                            )
                        }
                        IconButton(onClick = {
                            scope.launch {
                                repository.toggleBookmarkChapter(slug, currentIndex, sourceId)
                                onMessage(
                                    if (libraryEntry == null) "Add this story to your Library to bookmark chapters"
                                    else if (isBookmarked) "Bookmark removed"
                                    else "Bookmarked Chapter $currentIndex",
                                )
                            }
                        }) {
                            Icon(
                                if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                "Bookmark",
                            )
                        }
                        IconButton(onClick = {
                            uriHandler.openUri(repository.chapterWebUrl(slug, currentIndex, sourceId))
                        }) {
                            Icon(Icons.Rounded.OpenInBrowser, "Open on web")
                        }
                    }
                    LinearWavyProgressIndicator(
                        progress = { readProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 6.dp),
                    )
                }
            }
        }

        // Compact floating TTS Mini-Player when Read Aloud is active
        AnimatedVisibility(
            visible = tts.isActive && chapter != null,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(
                    bottom = if (chromeVisible) FloatingToolbarDefaults.ScreenOffset + 76.dp
                    else FloatingToolbarDefaults.ScreenOffset,
                    start = 16.dp,
                    end = 16.dp,
                ),
        ) {
            val speedSteps = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.96f),
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)),
                tonalElevation = 8.dp,
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    val ttsProgress = if (paragraphs.size <= 1) 0f
                    else (tts.currentParagraphIndex.toFloat() / (paragraphs.size - 1).toFloat()).coerceIn(0f, 1f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                            Text(
                                text = if (tts.isPlaying) "Reading aloud" else "Paused",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "¶ ${tts.currentParagraphIndex + 1} / ${paragraphs.size.coerceAtLeast(1)}",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable {
                                    val cur = readerSettings.ttsSpeechRate
                                    val next = speedSteps.firstOrNull { it > cur + 0.05f } ?: speedSteps.first()
                                    onUpdateReaderSettings(readerSettings.copy(ttsSpeechRate = next))
                                },
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.2g×", readerSettings.ttsSpeechRate),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            )
                        }
                        IconButton(onClick = { tts.skipPrev() }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.SkipPrevious, "Previous paragraph")
                        }
                        FilledIconButton(
                            onClick = { tts.togglePlayPause() },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                if (tts.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                if (tts.isPlaying) "Pause" else "Play",
                            )
                        }
                        IconButton(onClick = { tts.skipNext() }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.SkipNext, "Next paragraph")
                        }
                        IconButton(onClick = { tts.stop() }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Close, "Stop TTS")
                        }
                    }
                    LinearWavyProgressIndicator(
                        progress = { ttsProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                    )
                }
            }
        }

        // Material 3 Expressive HorizontalFloatingToolbar at bottom
        AnimatedVisibility(
            visible = chromeVisible && chapter != null,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = FloatingToolbarDefaults.ScreenOffset),
        ) {
            HorizontalFloatingToolbar(
                expanded = true,
                colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
            ) {
                IconButton(
                    onClick = { freePrevRef?.let { currentIndex = it.index } },
                    enabled = freePrevRef != null,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Previous chapter")
                }
                IconButton(onClick = { showChaptersSheet = true }) {
                    Icon(Icons.AutoMirrored.Rounded.MenuBook, "Chapters")
                }
                IconButton(onClick = { showSettingsSheet = true }) {
                    Icon(Icons.Rounded.TextFields, "Appearance")
                }
                IconButton(onClick = {
                    scope.launch {
                        repository.downloadChapter(slug, currentIndex, sourceId).onSuccess {
                            onMessage("Saved Ch. $currentIndex offline")
                        }.onFailure {
                            onMessage(it.message ?: "Unable to cache chapter")
                        }
                    }
                }) {
                    Icon(Icons.Rounded.OfflinePin, "Save offline")
                }
                IconButton(
                    onClick = { freeNextRef?.let { currentIndex = it.index } },
                    enabled = freeNextRef != null,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Next chapter")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderSettingsSheet(
    settings: ReaderSettings,
    availableVoices: List<TtsVoiceOption>,
    onChange: (ReaderSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Reader Appearance", style = MaterialTheme.typography.headlineSmall)

            // Themes
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Page Theme", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ReaderTheme.entries.forEach { theme ->
                        val selected = settings.theme == theme
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(theme.bgArgb))
                                .clickable { onChange(settings.copy(theme = theme)) }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                "Aa",
                                color = Color(theme.fgArgb),
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                theme.label.split(" ").first(),
                                color = Color(theme.mutedArgb),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Font family
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Font", style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ReaderFontFamily.entries.forEachIndexed { i, fam ->
                        SegmentedButton(
                            selected = settings.fontFamily == fam,
                            onClick = { onChange(settings.copy(fontFamily = fam)) },
                            shape = SegmentedButtonDefaults.itemShape(i, ReaderFontFamily.entries.size),
                        ) {
                            Text(fam.label)
                        }
                    }
                }
            }

            // Size slider
            SliderSettingRow(
                label = "Font size",
                valueLabel = "${settings.fontSizeSp.toInt()} sp",
                value = settings.fontSizeSp,
                range = 13f..28f,
                onValueChange = { onChange(settings.copy(fontSizeSp = it)) },
            )

            SliderSettingRow(
                label = "Line height",
                valueLabel = String.format("%.2fx", settings.lineHeightMultiplier),
                value = settings.lineHeightMultiplier,
                range = 1.25f..2.2f,
                onValueChange = { onChange(settings.copy(lineHeightMultiplier = it)) },
            )

            SliderSettingRow(
                label = "Paragraph spacing",
                valueLabel = "${settings.paragraphSpacingDp.toInt()} dp",
                value = settings.paragraphSpacingDp,
                range = 4f..28f,
                onValueChange = { onChange(settings.copy(paragraphSpacingDp = it)) },
            )

            SliderSettingRow(
                label = "Side margins",
                valueLabel = "${settings.horizontalPaddingDp.toInt()} dp",
                value = settings.horizontalPaddingDp,
                range = 10f..40f,
                onValueChange = { onChange(settings.copy(horizontalPaddingDp = it)) },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Keep screen awake while reading", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = settings.keepScreenOn,
                    onCheckedChange = { onChange(settings.copy(keepScreenOn = it)) },
                )
            }

            HorizontalDivider()

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Headphones, null, tint = MaterialTheme.colorScheme.primary)
                Text("Read Aloud (TTS)", style = MaterialTheme.typography.titleMedium)
            }

            SliderSettingRow(
                label = "Speech speed",
                valueLabel = String.format(Locale.US, "%.2fx", settings.ttsSpeechRate),
                value = settings.ttsSpeechRate,
                range = 0.5f..2.5f,
                onValueChange = { onChange(settings.copy(ttsSpeechRate = it)) },
            )

            SliderSettingRow(
                label = "Voice pitch",
                valueLabel = String.format(Locale.US, "%.2fx", settings.ttsPitch),
                value = settings.ttsPitch,
                range = 0.7f..1.5f,
                onValueChange = { onChange(settings.copy(ttsPitch = it)) },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Auto-advance to next free chapter", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = settings.ttsAutoAdvanceChapter,
                    onCheckedChange = { onChange(settings.copy(ttsAutoAdvanceChapter = it)) },
                )
            }

            if (availableVoices.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Voice", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = settings.ttsVoiceName == null,
                            onClick = { onChange(settings.copy(ttsVoiceName = null)) },
                            label = { Text("Default") },
                            shape = RoundedCornerShape(50),
                        )
                        availableVoices.forEach { voice ->
                            FilterChip(
                                selected = settings.ttsVoiceName == voice.name,
                                onClick = { onChange(settings.copy(ttsVoiceName = voice.name)) },
                                label = { Text(voice.label, maxLines = 1) },
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SliderSettingRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(valueLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}
