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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException

/** [chapters] is newest first, so the next chapter is the previous index. */
@Composable
fun MangaReader(sourceId: Long, chapters: List<SourceChapter>, start: Int, onClose: () -> Unit) {
    var index by remember { mutableStateOf(start) }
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
    var count by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf(0) }
    var current by remember { mutableStateOf(0) }
    var menu by remember { mutableStateOf(true) }
    var options by remember { mutableStateOf(false) }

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
                androidx.compose.runtime.snapshotFlow { list.firstVisibleItemIndex }
                    .collect { current = it.coerceAtMost(count - 1) }
            }
            BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { menu = !menu } }) {
                val width = maxWidth * (settings.zoom / 100f)
                Box(Modifier.horizontalScroll(rememberScrollState())) {
                    LazyColumn(Modifier.width(width), state = list) {
                        items(count) { page ->
                            Box(Modifier.fillMaxWidth().heightIn(min = 200.dp), contentAlignment = Alignment.Center) {
                                PageImage(sourceId, chapter, page, ContentScale.FillWidth, Modifier.fillMaxWidth())
                            }
                        }
                        item {
                            TextButton(onClick = { onNext?.invoke() }, enabled = onNext != null) { Text("Next chapter") }
                        }
                    }
                }
            }
        } else {
            val pager = rememberPagerState(current) { count }
            var zoomed by remember { mutableStateOf(false) }
            LaunchedEffect(pager.currentPage) {
                current = pager.currentPage
                zoomed = false
            }
            HorizontalPager(
                state = pager,
                reverseLayout = settings.mode == 0,
                userScrollEnabled = !zoomed,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val active = zoomed && page == pager.currentPage
                val scale = (settings.zoom / 100f) * (if (active) 2f else 1f)
                var offset by remember(scale) { mutableStateOf(Offset.Zero) }
                Box(
                    Modifier.fillMaxSize().clipToBounds()
                        .pointerInput(Unit) {
                            detectTapGestures(onDoubleTap = { zoomed = !zoomed }, onTap = { menu = !menu })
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
                            PageImage(sourceId, chapter, page, ContentScale.FillWidth, Modifier.fillMaxWidth())
                        }
                    } else {
                        val contentScale = when (settings.scale) {
                            2 -> ContentScale.Crop
                            3 -> ContentScale.FillBounds
                            else -> ContentScale.Fit
                        }
                        PageImage(sourceId, chapter, page, contentScale, Modifier.fillMaxSize().then(transform))
                    }
                }
            }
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
                Row(horizontalArrangement = Arrangement.SpaceBetween) {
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
        Dialog(onDismissRequest = { options = false }) {
            Surface(shape = MaterialTheme.shapes.large) {
                Column(Modifier.verticalScroll(rememberScrollState())) { MangaReaderSettingsControls(isTablet = false) }
            }
        }
    }
}

@Composable
private fun PageImage(sourceId: Long, chapter: SourceChapter, page: Int, scale: ContentScale, modifier: Modifier) {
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
        url != null -> AsyncImage(model = url, contentDescription = null, modifier = modifier, contentScale = scale)
        failed -> Box(modifier, contentAlignment = Alignment.Center) {
            TextButton(onClick = { retry++ }) { Text("Retry page ${page + 1}") }
        }
        else -> Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    }
}
