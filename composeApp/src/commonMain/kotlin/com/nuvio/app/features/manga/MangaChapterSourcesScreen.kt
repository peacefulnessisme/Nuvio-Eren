package com.nuvio.app.features.manga

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.PlatformBackHandler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope

private data class ChapterSourceMatch(
    val extensionName: String,
    val source: MangaSourceInfo,
    val manga: SourceManga,
    val chapters: List<SourceChapter>,
    val chapterIndex: Int,
    val exactMatch: Boolean,
) {
    val chapter: SourceChapter get() = chapters[chapterIndex]
}

@Composable
fun MangaChapterSourcesScreen(
    manga: MangaDetails,
    chapter: MangaChapterMeta,
    onClose: () -> Unit,
    onExtensionsClick: () -> Unit,
) {
    var reload by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var noTrustedExtensions by remember { mutableStateOf(false) }
    var allSources by remember { mutableStateOf<List<MangaSourceInfo>>(emptyList()) }
    var matches by remember { mutableStateOf<List<ChapterSourceMatch>>(emptyList()) }
    var failedCount by remember { mutableStateOf(0) }
    var selectedSourceId by remember { mutableStateOf<Long?>(null) }
    var filterQuery by remember { mutableStateOf("") }
    var activeReader by remember { mutableStateOf<ChapterSourceMatch?>(null) }

    val readerMatch = activeReader
    if (readerMatch != null) {
        MangaReader(
            sourceId = readerMatch.source.id,
            chapters = readerMatch.chapters,
            start = readerMatch.chapterIndex,
            onClose = { activeReader = null },
        )
        return
    }

    PlatformBackHandler(enabled = true, onBack = onClose)

    LaunchedEffect(manga.id, chapter.id, reload) {
        loading = true
        matches = emptyList()
        failedCount = 0
        noTrustedExtensions = false
        val includeNsfw = !MangaExtensionsRepository.hideNsfw()
        val extensions = try {
            MangaSources.extensions(includeNsfw = includeNsfw).filter { it.trusted && it.error == null }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            emptyList()
        }
        val flatSources = extensions.flatMap { ext -> ext.sources.map { ext.name to it } }
        allSources = flatSources.map { it.second }
        if (flatSources.isEmpty()) {
            noTrustedExtensions = true
            loading = false
            return@LaunchedEffect
        }

        val queries = listOfNotNull(
            manga.title.english?.takeIf { it.isNotBlank() },
            manga.title.userPreferred.takeIf { it.isNotBlank() },
            manga.title.romaji?.takeIf { it.isNotBlank() },
        ).distinct()

        val found = mutableListOf<ChapterSourceMatch>()
        var failures = 0
        supervisorScope {
            val jobs = flatSources.map { (extName, src) ->
                async {
                    try {
                        val searchResults = findBestMangaInSource(src.id, queries)
                        if (searchResults != null) {
                            val sourceChapters = MangaSources.chapters(src.id, searchResults)
                            if (sourceChapters.isNotEmpty()) {
                                val (idx, exact) = pickChapterIndex(sourceChapters, chapter.number)
                                ChapterSourceMatch(
                                    extensionName = extName,
                                    source = src,
                                    manga = searchResults,
                                    chapters = sourceChapters,
                                    chapterIndex = idx,
                                    exactMatch = exact,
                                )
                            } else {
                                null
                            }
                        } else {
                            null
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failures++
                        null
                    }
                }
            }
            jobs.forEach { job ->
                job.await()?.let { found += it }
            }
        }
        matches = found.sortedWith(
            compareByDescending<ChapterSourceMatch> { it.exactMatch }
                .thenBy { it.source.name.lowercase() },
        )
        failedCount = failures
        loading = false
    }

    val filtered = remember(matches, selectedSourceId, filterQuery) {
        val q = filterQuery.trim()
        matches.filter { m ->
            val srcOk = selectedSourceId == null || m.source.id == selectedSourceId
            val qOk = q.isEmpty() ||
                m.source.name.contains(q, ignoreCase = true) ||
                m.extensionName.contains(q, ignoreCase = true) ||
                m.manga.title.contains(q, ignoreCase = true) ||
                m.chapter.name.contains(q, ignoreCase = true)
            srcOk && qOk
        }
    }

    val topPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val backdropUrl = manga.bannerImage ?: manga.coverImage.extraLarge ?: manga.coverImage.large
    val codeLabel = listOfNotNull(chapter.volumeLabel, "CH ${chapter.numberLabel}").joinToString(" ")

    // Full-screen blurred frosted backdrop matching Screenshot 6
    AmbientBackdrop(imageUrl = backdropUrl, blurRadius = 42.dp, topAlpha = 0.58f) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = topPadding + 10.dp,
                bottom = 36.dp,
                start = 16.dp,
                end = 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Centered title with circular frosted Back button matching Screenshot 6
            item(key = "top-bar") {
                Box(Modifier.fillMaxWidth()) {
                    FrostedBackButton(onClick = onClose, modifier = Modifier.align(Alignment.CenterStart))
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(horizontal = 52.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = manga.title.userPreferred,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "$codeLabel • ${chapter.title}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            // Refresh circle + All white pill + source frosted pills
            item(key = "source-chips") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 6.dp),
                ) {
                    item(key = "refresh") {
                        FrostedCircleButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "Refresh",
                            size = 38.dp,
                            iconSize = 18.dp,
                            onClick = { reload++ },
                        )
                    }
                    item(key = "all") {
                        FrostedFilterPill(
                            label = "All",
                            selected = selectedSourceId == null,
                            onClick = { selectedSourceId = null },
                        )
                    }
                    items(allSources, key = { "chip-${it.id}" }) { src ->
                        FrostedFilterPill(
                            label = src.name,
                            selected = selectedSourceId == src.id,
                            onClick = { selectedSourceId = if (selectedSourceId == src.id) null else src.id },
                        )
                    }
                }
            }

            // Full-width crisp white "Read best match" card matching Screenshot 6 "Play best for this device"
            val best = filtered.firstOrNull() ?: matches.firstOrNull()
            if (best != null) {
                item(key = "best-match") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        modifier = Modifier.fillMaxWidth().clickable { activeReader = best },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.08f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                    contentDescription = null,
                                    tint = Color.Black,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "Read best match",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.Black,
                                )
                                Text(
                                    text = "${best.source.name} • ${best.chapter.name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.Black.copy(alpha = 0.68f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "count-label") {
                val status = if (loading) "SEARCHING TRUSTED EXTENSIONS..." else "${filtered.size} OF ${matches.size} SOURCES"
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = status,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.62f),
                        letterSpacing = 0.8.sp,
                    )
                    if (failedCount > 0 && !loading) {
                        Text(
                            text = "$failedCount failed",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            // Frosted "Filter sources" field matching Screenshot 6 "Filter streams"
            item(key = "filter-input") {
                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    singleLine = true,
                    placeholder = { Text("Filter sources", color = Color.White.copy(alpha = 0.48f)) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.55f),
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.White.copy(alpha = 0.52f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = MangaGlass.GlassFill,
                        unfocusedContainerColor = MangaGlass.GlassFillSubtle,
                        cursorColor = Color.White,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (loading) {
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White)
                    }
                }
            } else if (noTrustedExtensions) {
                item(key = "no-ext") {
                    FrostedCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "No trusted Mihon extensions yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "Install and trust a Mihon extension in Content & Discovery → Mihon Extensions to read this manga.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f),
                                textAlign = TextAlign.Center,
                            )
                            FrostedFilterPill(
                                label = "Open Mihon Extensions",
                                selected = true,
                                onClick = onExtensionsClick,
                            )
                        }
                    }
                }
            } else if (filtered.isEmpty()) {
                item(key = "empty") {
                    FrostedCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "No matching chapters found",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                            )
                            TextButton(onClick = { reload++ }) {
                                Text("Retry", color = Color.White)
                            }
                        }
                    }
                }
            } else {
                items(
                    items = filtered,
                    key = { "${it.source.id}-${it.chapter.url}" },
                ) { item ->
                    ChapterSourceCard(
                        match = item,
                        onClick = { activeReader = item },
                    )
                }
            }
        }
    }
}

@Composable
private fun ChapterSourceCard(
    match: ChapterSourceMatch,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .frostedGlass(shape = shape, fill = MangaGlass.GlassFill, strongBorder = match.exactMatch)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (match.exactMatch) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = "${match.source.name} • ${match.source.language.uppercase()}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                // White "Best match" pill matching Screenshot 6
                if (match.exactMatch) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White,
                    ) {
                        Text(
                            text = "Best match",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Text(
                text = match.chapter.name,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.88f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${match.extensionName}  •  ${match.chapters.size} chapters",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Right-side extension icon & label matching Screenshot 6
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.width(62.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .frostedGlass(RoundedCornerShape(12.dp), fill = Color.White.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                if (!match.manga.thumbnail.isNullOrBlank()) {
                    AsyncImage(
                        model = match.manga.thumbnail,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Text(
                        text = match.source.name.take(2).uppercase(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }
            Text(
                text = match.source.name,
                fontSize = 10.sp,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private suspend fun findBestMangaInSource(sourceId: Long, queries: List<String>): SourceManga? {
    for (q in queries) {
        val results = MangaSources.search(sourceId, q)
        if (results.isEmpty()) continue
        val target = normalizeTitle(q)
        val exact = results.firstOrNull { normalizeTitle(it.title) == target }
        if (exact != null) return exact
        val partial = results.firstOrNull {
            val n = normalizeTitle(it.title)
            n.contains(target) || target.contains(n)
        }
        if (partial != null) return partial
        return results.first()
    }
    return null
}

internal fun pickChapterIndex(chapters: List<SourceChapter>, targetNumber: Double?): Pair<Int, Boolean> {
    if (chapters.isEmpty()) return 0 to false
    if (targetNumber != null) {
        chapters.forEachIndexed { idx, ch ->
            val num = extractChapterNumber(ch.name)
            if (num != null && kotlin.math.abs(num - targetNumber) < 0.01) {
                return idx to true
            }
        }
    }
    val withNumbers = chapters.mapIndexedNotNull { idx, ch -> extractChapterNumber(ch.name)?.let { idx to it } }
    if (withNumbers.isNotEmpty() && (targetNumber == null || targetNumber <= 1.0)) {
        return withNumbers.minBy { it.second }.first to false
    }
    return chapters.lastIndex to false
}

internal fun extractChapterNumber(name: String): Double? {
    val patterns = listOf(
        Regex("""(?:chapter|ch\.?|الفصل|فصل|#)\s*(\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE),
        Regex("""^\s*(\d+(?:\.\d+)?)\b"""),
        Regex("""(\d+(?:\.\d+)?)"""),
    )
    for (pattern in patterns) {
        val match = pattern.find(name)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        if (match != null) return match
    }
    return null
}

private fun normalizeTitle(value: String): String =
    value.lowercase().replace(Regex("[^a-z0-9\u0600-\u06FF]+"), " ").trim()
