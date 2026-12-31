package com.nuvio.app.features.manga

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.NuvioBackButton
import com.nuvio.app.core.ui.NuvioPosterCard
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.nuvio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
fun MangaSourcesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    var source by remember { mutableStateOf<MangaSourceInfo?>(null) }
    var manga by remember { mutableStateOf<SourceManga?>(null) }
    var query by remember { mutableStateOf("") }
    var chapterQuery by remember { mutableStateOf("") }
    var descending by remember { mutableStateOf(false) }
    var extensions by remember { mutableStateOf<List<MangaExtensionInfo>>(emptyList()) }
    var results by remember { mutableStateOf<List<SourceManga>>(emptyList()) }
    var chapters by remember { mutableStateOf<List<SourceChapter>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var reading by remember { mutableStateOf<Int?>(null) }

    val goBack = {
        when {
            manga != null -> {
                manga = null
                chapterQuery = ""
            }
            source != null -> source = null
            else -> onBack()
        }
    }
    PlatformBackHandler(enabled = true, onBack = goBack)

    suspend fun load(block: suspend () -> Unit) {
        loading = true
        error = null
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: e.toString()
        }
        loading = false
    }

    LaunchedEffect(reload) {
        load { extensions = MangaSources.extensions(includeNsfw = !MangaExtensionsRepository.hideNsfw()) }
    }
    LaunchedEffect(source, query) {
        val current = source ?: return@LaunchedEffect
        results = emptyList()
        delay(500)
        load { results = MangaSources.search(current.id, query) }
    }
    LaunchedEffect(manga) {
        val current = source ?: return@LaunchedEffect
        val selected = manga ?: return@LaunchedEffect
        chapters = emptyList()
        load { chapters = MangaSources.chapters(current.id, selected) }
    }

    val textColor = MaterialTheme.colorScheme.onBackground

    val readingSource = source
    reading?.let { start ->
        if (readingSource != null && start in chapters.indices) {
            MangaReader(readingSource.id, chapters, start, onClose = { reading = null })
            return
        }
    }

    val selectedManga = manga
    val selectedSource = source
    if (selectedManga != null && selectedSource != null) {
        SourceMangaDetailsContent(
            source = selectedSource,
            manga = selectedManga,
            chapters = chapters,
            loading = loading,
            error = error,
            chapterQuery = chapterQuery,
            onChapterQueryChange = { chapterQuery = it },
            descending = descending,
            onToggleSort = { descending = !descending },
            onBack = goBack,
            onReadIndex = { idx -> reading = idx },
            modifier = modifier,
        )
        return
    }

    NuvioScreen(modifier = modifier) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FrostedBackButton(onClick = goBack, size = 42.dp)
                Text(
                    source?.name ?: "Sources",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
        }
        if (source != null) {
            item(key = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    placeholder = { Text("Search this source", color = Color.White.copy(alpha = 0.45f)) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.60f))
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.White.copy(alpha = 0.68f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = MangaGlass.GlassFill,
                        unfocusedContainerColor = MangaGlass.GlassFillSubtle,
                        cursorColor = Color.White,
                    ),
                )
            }
        }
        if (loading) item(key = "loading") { CircularProgressIndicator(color = Color.White) }
        error?.let { message -> item(key = "error") { Text(message, color = MaterialTheme.colorScheme.error) } }

        when {
            source == null -> {
                if (!loading && extensions.isEmpty()) {
                    item(key = "empty") { Text("No extensions installed", color = textColor) }
                }
                extensions.forEach { extension ->
                    if (!extension.trusted) {
                        item(key = extension.packageName) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(extension.name, Modifier.weight(1f), color = textColor)
                                TextButton(onClick = {
                                    MangaSources.trust(extension.packageName)
                                    reload++
                                }) { Text("Trust") }
                            }
                        }
                    } else if (extension.error != null) {
                        item(key = extension.packageName) {
                            Text("${extension.name}: ${extension.error}", color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        extension.sources.forEach { info ->
                            item(key = "source-${info.id}") {
                                Text(
                                    "${info.name}  (${info.language})",
                                    modifier = Modifier.fillMaxWidth()
                                        .clickable {
                                            query = ""
                                            source = info
                                        }
                                        .padding(vertical = 12.dp),
                                    color = textColor,
                                )
                            }
                        }
                    }
                }
            }
            else -> {
                results.distinctBy { it.url }.chunked(3).forEachIndexed { index, row ->
                    item(key = "row-$index") {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach {
                                NuvioPosterCard(
                                    title = it.title,
                                    imageUrl = it.thumbnail,
                                    modifier = Modifier.weight(1f),
                                    onClick = { manga = it },
                                )
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceMangaDetailsContent(
    source: MangaSourceInfo,
    manga: SourceManga,
    chapters: List<SourceChapter>,
    loading: Boolean,
    error: String?,
    chapterQuery: String,
    onChapterQueryChange: (String) -> Unit,
    descending: Boolean,
    onToggleSort: () -> Unit,
    onBack: () -> Unit,
    onReadIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val background = MaterialTheme.nuvio.colors.background
    val side = MaterialTheme.nuvio.spacing.screenHorizontal
    val topPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val secondaryColor = Color.White.copy(alpha = 0.68f)

    val indexedChapters = remember(chapters) {
        chapters.mapIndexed { idx, ch -> idx to ch }
    }
    val shown = remember(indexedChapters, chapterQuery, descending) {
        val q = chapterQuery.trim()
        val filtered = if (q.isEmpty()) {
            indexedChapters
        } else {
            indexedChapters.filter { it.second.name.contains(q, ignoreCase = true) }
        }
        if (descending) filtered.reversed() else filtered
    }
    val firstIndex = remember(chapters) { pickChapterIndex(chapters, 1.0).first }

    Box(modifier.fillMaxSize().background(background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "hero") {
                Box(Modifier.fillMaxWidth().height(300.dp)) {
                    if (!manga.thumbnail.isNullOrBlank()) {
                        AsyncImage(
                            model = manga.thumbnail,
                            contentDescription = manga.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    }
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.25f), background.copy(alpha = 0.68f), background),
                            ),
                        ),
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = side, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = manga.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = source.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = secondaryColor,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.Transparent,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.38f)),
                            ) {
                                Text(
                                    text = source.language.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                            if (chapters.isNotEmpty()) {
                                Text(
                                    text = "${chapters.size} chapters",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = secondaryColor,
                                )
                            }
                        }
                    }
                }
            }

            if (chapters.isNotEmpty()) {
                item(key = "read-button") {
                    Button(
                        onClick = { onReadIndex(firstIndex) },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = side).height(52.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Read",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black,
                        )
                    }
                }

                item(key = "controls") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = side),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = chapterQuery,
                            onValueChange = onChapterQueryChange,
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            placeholder = { Text("Search chapter", color = Color.White.copy(alpha = 0.45f)) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.55f))
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.White.copy(alpha = 0.55f),
                                unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedContainerColor = MangaGlass.GlassFill,
                                unfocusedContainerColor = MangaGlass.GlassFillSubtle,
                                cursorColor = Color.White,
                            ),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .height(52.dp)
                                .frostedGlass(RoundedCornerShape(12.dp), fill = MangaGlass.GlassFillSubtle)
                                .clickable(onClick = onToggleSort)
                                .padding(horizontal = 12.dp),
                        ) {
                            Icon(Icons.Rounded.SwapVert, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Text("Sort", style = MaterialTheme.typography.labelLarge, color = Color.White)
                        }
                    }
                }
            }

            if (loading) {
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White)
                    }
                }
            }
            error?.let { message ->
                item(key = "error") {
                    Text(message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = side))
                }
            }

            itemsIndexed(shown, key = { _, pair -> "src-ch-${pair.first}-${pair.second.url}" }) { _, (originalIndex, ch) ->
                val chNum = extractChapterNumber(ch.name)
                val badgeNum = chNum?.let {
                    if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString()
                } ?: "${chapters.size - originalIndex}"
                val meta = MangaChapterMeta(
                    id = ch.url,
                    number = chNum,
                    numberLabel = badgeNum,
                    volumeKey = "all",
                    volumeLabel = null,
                    title = ch.name,
                    releaseDate = source.name,
                    description = null,
                    thumbnailUrl = manga.thumbnail,
                )
                MangaChapterCard(
                    chapter = meta,
                    fallbackCover = manga.thumbnail,
                    modifier = Modifier.padding(horizontal = side),
                    onClick = { onReadIndex(originalIndex) },
                )
            }
        }

        FrostedBackButton(
            onClick = onBack,
            modifier = Modifier
                .padding(top = topPadding)
                .padding(12.dp),
        )
    }
}
