package com.nuvio.app.features.manga

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** [chapters] is newest first, so the next chapter is the previous index. */
@Composable
fun MangaReader(sourceId: Long, chapters: List<SourceChapter>, start: Int, onClose: () -> Unit) {
    var index by remember { mutableStateOf(start.coerceIn(0, (chapters.size - 1).coerceAtLeast(0))) }
    if (chapters.isEmpty()) return
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        key(index) {
            ChapterReader(
                sourceId = sourceId,
                chapter = chapters[index],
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
    chapter: SourceChapter,
    onClose: () -> Unit,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
) {
    val settings = MangaReaderPreferences.settings
    val scope = rememberCoroutineScope()
    var count by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf(0) }
    var current by remember { mutableStateOf(0) }
    var menu by remember { mutableStateOf(true) }
    var options by remember { mutableStateOf(false) }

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

    LaunchedEffect(retry) {
        error = null
        try {
            count = MangaSources.pageCount(sourceId, chapter)
            if (count == 0) error = "No pages found"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: e.toString()
        }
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
    Box(Modifier.fillMaxSize().background(background)) {
        val message = error
        if (message != null) {
            TextButton(onClick = { retry++ }, modifier = Modifier.align(Alignment.Center)) { Text("$message. Retry") }
        } else if (count == 0) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        } else if (settings.mode == 2) {
            val list = rememberLazyListState(current)
            LaunchedEffect(list) {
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
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                TextButton(onClick = { onNext?.invoke() }, enabled = onNext != null) { Text("Next chapter") }
                            }
                        }
                    }
                }
            }
        } else {
            val pager = rememberPagerState(current) { count }
            var zoomed by remember { mutableStateOf(false) }
            val isRtl = settings.mode == 0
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

        val info = if (count > 0) "${chapter.name}  •  ${current + 1} / $count" else chapter.name
        if (menu) {
            Surface(Modifier.align(Alignment.TopCenter).fillMaxWidth(), color = Color.Black.copy(alpha = 0.8f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onClose) { Text("Back") }
                    Text(info, Modifier.weight(1f), color = Color.White, maxLines = 2)
                    TextButton(onClick = { options = true }) { Text("Settings") }
                }
            }
            Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), color = Color.Black.copy(alpha = 0.8f)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { onPrevious?.invoke() }, enabled = onPrevious != null) { Text("Previous chapter") }
                    TextButton(onClick = { onNext?.invoke() }, enabled = onNext != null) { Text("Next chapter") }
                }
            }
        } else if (settings.showInfo) {
            Text(
                info,
                Modifier.align(Alignment.TopCenter).background(Color.Black.copy(alpha = 0.6f)).padding(8.dp, 2.dp),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
    if (options) {
        Dialog(
            onDismissRequest = { options = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.82f),
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Reader Settings", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        TextButton(onClick = { options = false }) { Text("Done") }
                    }
                    HorizontalDivider()
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        MangaReaderSettingsControls(isTablet = false)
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
    var url by remember(page, sharpen) { mutableStateOf<String?>(null) }
    var failed by remember(page, sharpen) { mutableStateOf(false) }
    var retry by remember(page) { mutableStateOf(0) }
    LaunchedEffect(page, sharpen, retry) {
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
            TextButton(onClick = { retry++ }) { Text("Retry page ${page + 1}") }
        }
        else -> Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    }
}
