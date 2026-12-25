package com.nuvio.app.features.manga

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.NuvioBackButton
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
            startIndex = readerMatch.chapterIndex,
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
        } catch (_: Exception) {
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
    val backdropUrl = chapter.thumbnailUrl ?: manga.bannerImage ?: manga.coverImage.extraLarge ?: manga.coverImage.large
    val codeLabel = listOfNotNull(chapter.volumeLabel, "CH ${chapter.numberLabel}").joinToString(" ")
    val bgColor = Color(0xFF141517)

    Box(Modifier.fillMaxSize().background(bgColor)) {
        // Blurred / faded chapter cover header matching Nuvio StreamScreen
        Box(Modifier.fillMaxWidth().height(250.dp)) {
            if (backdropUrl != null) {
                AsyncImage(
                    model = backdropUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alpha = 0.45f,
                )
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.25f),
                            bgColor.copy(alpha = 0.72f),
                            bgColor,
                        ),
                    ),
                ),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = topPadding + 10.dp,
                bottom = 32.dp,
                start = 16.dp,
                end = 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "top-back") {
                NuvioBackButton(onClick = onClose)
            }

            item(key = "title-block") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 6.dp)) {
                    Text(
                        text = codeLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.78f),
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = chapter.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = manga.title.userPreferred,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!chapter.description.isNullOrBlank()) {
                        Text(
                            text = chapter.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.6f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }

            item(key = "source-chips") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item(key = "refresh") {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier.size(38.dp).clickable { reload++ },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = "Refresh",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                    item(key = "all") {
                        SourceFilterChip(
                            label = "All",
                            selected = selectedSourceId == null,
                            onClick = { selectedSourceId = null },
                        )
                    }
                    items(allSources, key = { "chip-${it.id}" }) { src ->
                        SourceFilterChip(
                            label = src.name,
                            selected = selectedSourceId == src.id,
                            onClick = { selectedSourceId = if (selectedSourceId == src.id) null else src.id },
                        )
                    }
                }
            }

            val best = filtered.firstOrNull() ?: matches.firstOrNull()
            if (best != null) {
                item(key = "best-match") {
                    Button(
                        onClick = { activeReader = best },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black,
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(22.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "Read best match",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.Black,
                                )
                                Text(
                                    text = "${best.source.name} • ${best.source.language.uppercase()} • ${best.chapter.name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.Black.copy(alpha = 0.7f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "count-label") {
                val status = if (loading) "Searching trusted Mihon extensions..." else "${filtered.size} OF ${matches.size} SOURCES"
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = status,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.6f),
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

            item(key = "filter-input") {
                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    singleLine = true,
                    placeholder = { Text("Filter sources", color = Color.White.copy(alpha = 0.45f)) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.55f),
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.White.copy(alpha = 0.4f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = Color.White.copy(alpha = 0.06f),
                        unfocusedContainerColor = Color.White.copy(alpha = 0.04f),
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
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.06f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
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
                                color = Color.White.copy(alpha = 0.7f),
                                textAlign = TextAlign.Center,
                            )
                            TextButton(onClick = onExtensionsClick) {
                                Text("Open Mihon Extensions", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            } else if (filtered.isEmpty()) {
                item(key = "empty") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.06f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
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
private fun SourceFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) Color.White else Color.White.copy(alpha = 0.14f),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) Color.Black else Color.White,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun ChapterSourceCard(
    match: ChapterSourceMatch,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (match.exactMatch) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = "${match.source.name} | ${match.source.language.uppercase()}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "Title : ${match.manga.title}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Chapter : ${match.chapter.name}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Extension : ${match.extensionName}  •  ${match.chapters.size} chapters",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                SourcePillBadge(match.source.language.uppercase())
                SourcePillBadge(if (match.exactMatch) "Exact match" else "Fallback")
            }
        }

        // Right-side extension badge mirroring NoT logo placement in StreamScreen
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.width(64.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.14f)),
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
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SourcePillBadge(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color.Black.copy(alpha = 0.4f),
        modifier = Modifier.border(0.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(6.dp)),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            maxLines = 1,
        )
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
    // Many Mihon sources return chapters newest-first; pick the smallest chapter number when looking for Ch. 1.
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
