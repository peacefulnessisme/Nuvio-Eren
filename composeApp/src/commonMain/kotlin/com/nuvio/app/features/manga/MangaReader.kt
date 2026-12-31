package com.nuvio.app.features.manga

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** [chapters] is newest first, so the next chapter is the previous index. */
@Composable
fun MangaReader(
    sourceId: Long,
    chapters: List<SourceChapter>,
    start: Int,
    onClose: () -> Unit,
    manga: MangaDetails? = null,
    initialChapterMeta: MangaChapterMeta? = null,
    initialPage: Int = 0,
    sourceName: String? = null,
    availableSources: List<MangaResolvedSourceMatch> = emptyList(),
    onSwitchSource: ((MangaResolvedSourceMatch, Double?, Int) -> Unit)? = null,
    onSourceFailed: ((Long, Double?, Int) -> Unit)? = null,
) {
    var index by remember(sourceId, chapters, start) {
        mutableStateOf(start.coerceIn(0, (chapters.size - 1).coerceAtLeast(0)))
    }
    if (chapters.isEmpty()) return
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        key(sourceId, index) {
            ChapterReader(
                sourceId = sourceId,
                sourceName = sourceName,
                chapter = chapters[index],
                startPage = if (index == start) initialPage else 0,
                manga = manga,
                chapterMeta = if (index == start) initialChapterMeta else null,
                availableSources = availableSources,
                onSwitchSource = onSwitchSource,
                onSourceFailed = onSourceFailed,
                onClose = onClose,
                onPrevious = if (index < chapters.lastIndex) ({ index++ }) else null,
                onNext = if (index > 0) ({ index-- }) else null,
            )
        }
    }
}

@Composable
private fun ChapterReader(
    sourceId: Long,
    sourceName: String? = null,
    chapter: SourceChapter,
    startPage: Int = 0,
    manga: MangaDetails? = null,
    chapterMeta: MangaChapterMeta? = null,
    availableSources: List<MangaResolvedSourceMatch> = emptyList(),
    onSwitchSource: ((MangaResolvedSourceMatch, Double?, Int) -> Unit)? = null,
    onSourceFailed: ((Long, Double?, Int) -> Unit)? = null,
    onClose: () -> Unit,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
) {
    val settings = MangaReaderPreferences.settings
    val scope = rememberCoroutineScope()
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var count by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf(0) }
    var current by remember { mutableStateOf(startPage.coerceAtLeast(0)) }
    var menu by remember { mutableStateOf(true) }
    var options by remember { mutableStateOf(false) }
    var showSourcePicker by remember { mutableStateOf(false) }
    var didAutoFallback by remember(sourceId, chapter.url) { mutableStateOf(false) }

    val currentChapterNumber = remember(chapter, chapterMeta) {
        chapter.number ?: extractChapterNumber(chapter.name) ?: chapterMeta?.number
    }

    // Page jumper callback updated by active reader layout (pager or vertical list)
    var jumpToPage by remember { mutableStateOf<(Int) -> Unit>({}) }

    val colorFilter = remember(settings.colorFilter) {
        when (settings.colorFilter) {
            1 -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
            2 -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        0.393f, 0.769f, 0.189f, 0f, 0f,
                        0.349f, 0.686f, 0.168f, 0f, 0f,
                        0.272f, 0.534f, 0.131f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
            else -> null
        }
    }

    LaunchedEffect(sourceId, chapter.url, retry) {
        error = null
        try {
            count = MangaSources.pageCount(sourceId, chapter)
            if (count == 0) {
                error = "No pages found"
                if (!didAutoFallback && onSourceFailed != null && availableSources.size > 1) {
                    didAutoFallback = true
                    onSourceFailed(sourceId, currentChapterNumber, current)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: e.toString()
            if (!didAutoFallback && onSourceFailed != null && availableSources.size > 1) {
                didAutoFallback = true
                onSourceFailed(sourceId, currentChapterNumber, current)
            }
        }
    }

    // Persist reading progress so Continue Reading stays synced on Home.
    LaunchedEffect(current, count, manga?.id, chapter.url, sourceId) {
        if (manga == null || count <= 0) return@LaunchedEffect
        val chNumber = currentChapterNumber
        val chLabel = when {
            chNumber != null -> {
                val rounded = chNumber.toLong()
                if (kotlin.math.abs(chNumber - rounded.toDouble()) < 0.0001) rounded.toString() else chNumber.toString()
            }
            chapterMeta != null -> chapterMeta.numberLabel
            else -> "1"
        }
        MangaProgressRepository.recordPageProgress(
            mangaId = manga.id,
            title = manga.title.userPreferred,
            coverUrl = manga.coverImage.extraLarge ?: manga.coverImage.large,
            bannerUrl = manga.bannerImage,
            chapterId = chapterMeta?.id ?: chapter.url,
            chapterNumber = chNumber,
            chapterNumberLabel = chLabel,
            chapterTitle = chapter.name.ifBlank { chapterMeta?.title },
            currentPage = current.coerceIn(0, (count - 1).coerceAtLeast(0)),
            totalPages = count,
            sourceId = sourceId,
            sourceName = sourceName,
        )
    }

    // Background page preloading for instant page turns
    val sharpenLevel = if (settings.sharpen) settings.strength else 0
    LaunchedEffect(current, count, settings.preloadPages, sharpenLevel) {
        if (count == 0 || settings.preloadPages <= 0) return@LaunchedEffect
        val end = (current + settings.preloadPages).coerceAtMost(count - 1)
        for (p in (current + 1)..end) {
            try {
                MangaSources.pageImage(sourceId, chapter, p, sharpenLevel)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Best-effort preload; visible page will retry on demand.
            }
        }
    }

    val background = listOf(Color.Black, Color.DarkGray, Color.White)[settings.background.coerceIn(0, 2)]
    Box(modifier = Modifier.fillMaxSize()) {
    MangaGlassBackdropContainer(
        modifier = Modifier.background(background),
        background = {
            val message = error
            if (message != null) {
            FrostedFilterPill(
                label = "$message • Retry",
                selected = true,
                onClick = { retry++ },
                modifier = Modifier.align(Alignment.Center),
            )
        } else if (count == 0) {
            CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
        } else if (settings.mode == 2) {
            val list = rememberLazyListState(current)
            LaunchedEffect(list) {
                jumpToPage = { target ->
                    scope.launch { list.scrollToItem(target.coerceIn(0, (count - 1).coerceAtLeast(0))) }
                }
                snapshotFlow { list.firstVisibleItemIndex }
                    .collect { current = it.coerceAtMost(count - 1) }
            }
            BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { menu = !menu } }) {
                val width = maxWidth * (settings.zoom / 100f)
                Box(Modifier.horizontalScroll(rememberScrollState())) {
                    LazyColumn(
                        modifier = Modifier.width(width),
                        state = list,
                        verticalArrangement = Arrangement.spacedBy(if (settings.pageGap) 8.dp else 0.dp),
                    ) {
                        items(count, key = { "page-$it" }) { page ->
                            Box(Modifier.fillMaxWidth().heightIn(min = 200.dp), contentAlignment = Alignment.Center) {
                                PageImage(sourceId, chapter, page, ContentScale.FillWidth, colorFilter, Modifier.fillMaxWidth())
                            }
                        }
                        item(key = "next-ch") {
                            Box(
                                Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                FrostedFilterPill(
                                    label = if (onNext != null) "Next Chapter →" else "End of Chapters",
                                    selected = onNext != null,
                                    onClick = { onNext?.invoke() },
                                )
                            }
                        }
                    }
                }
            }
        } else {
            val pager = rememberPagerState(current) { count }
            var zoomed by remember { mutableStateOf(false) }
            val isRtl = settings.mode == 0
            LaunchedEffect(pager) {
                jumpToPage = { target ->
                    scope.launch { pager.animateScrollToPage(target.coerceIn(0, (count - 1).coerceAtLeast(0))) }
                }
            }
            LaunchedEffect(pager.currentPage) {
                current = pager.currentPage
                zoomed = false
            }
            HorizontalPager(
                state = pager,
                reverseLayout = isRtl,
                userScrollEnabled = !zoomed,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val active = zoomed && page == pager.currentPage
                val doubleTapFactor = (settings.doubleTapZoom.coerceIn(150, 300)) / 100f
                val scale = (settings.zoom / 100f) * (if (active) doubleTapFactor else 1f)
                var offset by remember(scale) { mutableStateOf(Offset.Zero) }
                Box(
                    Modifier.fillMaxSize().clipToBounds()
                        .pointerInput(settings.tapZones, isRtl, count, pager.currentPage) {
                            detectTapGestures(
                                onDoubleTap = { zoomed = !zoomed },
                                onTap = { tapOffset ->
                                    if (!settings.tapZones || zoomed) {
                                        menu = !menu
                                    } else {
                                        val third = size.width / 3f
                                        when {
                                            tapOffset.x < third -> {
                                                val target = if (isRtl) pager.currentPage + 1 else pager.currentPage - 1
                                                if (target in 0 until count) {
                                                    scope.launch { pager.animateScrollToPage(target) }
                                                }
                                            }
                                            tapOffset.x > third * 2f -> {
                                                val target = if (isRtl) pager.currentPage - 1 else pager.currentPage + 1
                                                if (target in 0 until count) {
                                                    scope.launch { pager.animateScrollToPage(target) }
                                                }
                                            }
                                            else -> menu = !menu
                                        }
                                    }
                                },
                            )
                        }
                        .then(
                            if (scale > 1f) {
                                Modifier.pointerInput(scale) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        val x = size.width * (scale - 1f) / 2f
                                        val y = size.height * (scale - 1f) / 2f
                                        offset = Offset(
                                            (offset.x + drag.x).coerceIn(-x, x),
                                            (offset.y + drag.y).coerceIn(-y, y),
                                        )
                                    }
                                }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    val transform = Modifier.graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
                    if (settings.scale == 1) {
                        Column(
                            Modifier.fillMaxSize().then(transform).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            PageImage(sourceId, chapter, page, ContentScale.FillWidth, colorFilter, Modifier.fillMaxWidth())
                        }
                    } else {
                        val contentScale = when (settings.scale) {
                            2 -> ContentScale.Crop
                            3 -> ContentScale.FillBounds
                            else -> ContentScale.Fit
                        }
                        PageImage(sourceId, chapter, page, contentScale, colorFilter, Modifier.fillMaxSize().then(transform))
                    }
                }
            }
        }

        // Cross-platform night dimming overlay (zero permission crashes)
        if (settings.brightnessDim > 0) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = (settings.brightnessDim / 100f).coerceIn(0f, 0.7f))),
            )
        }
        },
        overlay = {

        // Floating top frosted glass controls (separated circles + pill — NO solid glued black bar)
        AnimatedVisibility(
            visible = menu,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = topInset + 10.dp, start = 14.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FrostedCircleButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    size = 44.dp,
                    iconSize = 20.dp,
                    onClick = onClose,
                )

                // Floating chapter title pill in center
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .frostedGlass(shape = RoundedCornerShape(50), fill = MangaGlass.GlassFillStrong, strongBorder = true)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = chapter.name,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // In-reader source switcher button (no leaving reader or separate screen)
                if (availableSources.isNotEmpty() && onSwitchSource != null) {
                    FrostedCircleButton(
                        icon = Icons.Rounded.Layers,
                        contentDescription = "Switch source",
                        size = 44.dp,
                        iconSize = 20.dp,
                        onClick = { showSourcePicker = true },
                    )
                }

                // Quick reading-mode cycle circle button
                FrostedCircleButton(
                    icon = if (settings.mode == 2) Icons.Rounded.SwapVert else Icons.Rounded.SwapHoriz,
                    contentDescription = "Switch reading mode",
                    size = 44.dp,
                    iconSize = 20.dp,
                    onClick = {
                        val nextMode = (settings.mode + 1) % 3
                        MangaReaderPreferences.settings = settings.copy(mode = nextMode)
                    },
                )

                // Reader settings circle button
                FrostedCircleButton(
                    icon = Icons.Rounded.Tune,
                    contentDescription = "Reader settings",
                    size = 44.dp,
                    iconSize = 20.dp,
                    onClick = { options = true },
                )
            }
        }

        // Floating bottom frosted glass controls (separate circles + page scrubber pill)
        AnimatedVisibility(
            visible = menu,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = bottomInset + 14.dp, start = 14.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FrostedCircleButton(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous chapter",
                    size = 48.dp,
                    iconSize = 24.dp,
                    enabled = onPrevious != null,
                    onClick = { onPrevious?.invoke() },
                )

                // Center floating page scrubber pill
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .frostedGlass(shape = RoundedCornerShape(50), fill = MangaGlass.GlassFillStrong, strongBorder = true)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (count > 1) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "${current + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Slider(
                                value = current.toFloat(),
                                onValueChange = { jumpToPage(it.toInt()) },
                                valueRange = 0f..(count - 1).toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color.White,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "$count",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.72f),
                            )
                        }
                    } else {
                        Text(
                            text = if (count == 1) "1 / 1" else chapter.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                        )
                    }
                }

                FrostedCircleButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Next chapter",
                    size = 48.dp,
                    iconSize = 24.dp,
                    enabled = onNext != null,
                    onClick = { onNext?.invoke() },
                )
            }
        }

        // Compact floating frosted page pill when controls are hidden
        if (!menu && settings.showInfo && count > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottomInset + 12.dp)
                    .frostedGlass(shape = RoundedCornerShape(50), fill = MangaGlass.GlassFill, blurRadius = 12.dp)
                    .padding(horizontal = 14.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "${current + 1} / $count",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
        }
        },
    )

    if (options) {
        Dialog(
            onDismissRequest = { options = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(onClick = { options = false }),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .heightIn(max = 680.dp)
                        .clickable(enabled = false, onClick = {})
                        .frostedGlass(
                            shape = RoundedCornerShape(28.dp),
                            fill = MangaGlass.GlassFillStrong,
                            strongBorder = true,
                            blurRadius = 24.dp,
                        ),
                ) {
                    Column(modifier = Modifier.padding(bottom = 12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 14.dp, top = 16.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Reader Settings",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            FrostedCircleButton(
                                icon = Icons.Rounded.Close,
                                contentDescription = "Close",
                                size = 38.dp,
                                iconSize = 18.dp,
                                onClick = { options = false },
                            )
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            MangaReaderSettingsControls(isTablet = false)
                        }
                    }
                }
            }
        }
    }

    if (showSourcePicker && onSwitchSource != null) {
        Dialog(
            onDismissRequest = { showSourcePicker = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .heightIn(max = 520.dp)
                    .frostedGlass(
                        RoundedCornerShape(28.dp),
                        fill = MangaGlass.GlassFillStrong,
                        strongBorder = true,
                        blurRadius = 22.dp,
                    ),
            ) {
                Column(modifier = Modifier.padding(bottom = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, top = 16.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Switch Source",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Text(
                                text = "${availableSources.size} available sources",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.65f),
                            )
                        }
                        FrostedCircleButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = "Close",
                            size = 38.dp,
                            iconSize = 18.dp,
                            onClick = { showSourcePicker = false },
                        )
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(availableSources, key = { it.source.id }) { candidate ->
                            val isActive = candidate.source.id == sourceId
                            val shape = RoundedCornerShape(16.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .frostedGlass(
                                        shape = shape,
                                        fill = if (isActive) Color.White.copy(alpha = 0.22f) else MangaGlass.GlassFill,
                                        strongBorder = isActive,
                                    )
                                    .clickable {
                                        showSourcePicker = false
                                        if (!isActive) {
                                            onSwitchSource(candidate, currentChapterNumber, current)
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "${candidate.source.name} • ${candidate.source.language.uppercase()}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${candidate.extensionName} • ${candidate.chapters.size} chapters",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.68f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (isActive) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Active source",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp),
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

@Composable
private fun PageImage(
    sourceId: Long,
    chapter: SourceChapter,
    page: Int,
    scale: ContentScale,
    colorFilter: ColorFilter?,
    modifier: Modifier,
) {
    val settings = MangaReaderPreferences.settings
    val sharpen = if (settings.sharpen) settings.strength else 0
    var url by remember(sourceId, page, sharpen) { mutableStateOf<String?>(null) }
    var failed by remember(sourceId, page, sharpen) { mutableStateOf(false) }
    var retry by remember(sourceId, page) { mutableStateOf(0) }
    LaunchedEffect(sourceId, page, sharpen, retry) {
        failed = false
        try {
            url = MangaSources.pageImage(sourceId, chapter, page, sharpen)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
    }
    when {
        url != null -> AsyncImage(
            model = url,
            contentDescription = null,
            modifier = modifier,
            contentScale = scale,
            colorFilter = colorFilter,
        )
        failed -> Box(modifier, contentAlignment = Alignment.Center) {
            FrostedFilterPill(label = "Retry page ${page + 1}", selected = false, onClick = { retry++ })
        }
        else -> Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White) }
    }
}
