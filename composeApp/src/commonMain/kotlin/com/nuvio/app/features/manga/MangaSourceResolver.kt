package com.nuvio.app.features.manga

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.PlatformBackHandler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope

data class MangaResolvedSourceMatch(
    val extensionName: String,
    val source: MangaSourceInfo,
    val manga: SourceManga,
    val chapters: List<SourceChapter>,
    val chapterIndex: Int,
) {
    val chapter: SourceChapter get() = chapters[chapterIndex]
}

sealed interface ExactMangaSourceResult {
    data class Found(val match: MangaResolvedSourceMatch) : ExactMangaSourceResult
    data object SourceMissing : ExactMangaSourceResult
    data object MangaUnavailable : ExactMangaSourceResult
}

object MangaSourceResolver {
    /**
     * Reopens the exact source binding stored with a manga entry. It never title-searches another
     * source; when the stored source is missing/disabled or cannot load the stored manga the
     * caller must show a recoverable error or an explicit source-selection fallback.
     */
    suspend fun resolveExactBoundSource(
        manga: MangaDetails,
        binding: MangaSourceBinding,
        targetChapterNumber: Double?,
    ): ExactMangaSourceResult {
        val includeNsfw = !MangaExtensionsRepository.hideNsfw()
        val extensions = try {
            MangaSources.extensions(includeNsfw = includeNsfw)
                .filter { it.trusted && it.error == null }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            emptyList()
        }
        val flatSources = extensions.flatMap { ext -> ext.sources.map { ext.name to it } }
        val sourcePair = flatSources.firstOrNull { (_, source) -> source.id == binding.sourceId }
            ?: return ExactMangaSourceResult.SourceMissing
        val (extensionName, source) = sourcePair
        val sourceManga = SourceManga(
            url = binding.sourceMangaUrl,
            title = manga.title.userPreferred,
            thumbnail = manga.coverImage.extraLarge ?: manga.coverImage.large,
        )
        return try {
            val sourceChapters = MangaSources.chapters(source.id, sourceManga)
            if (sourceChapters.isEmpty()) {
                ExactMangaSourceResult.MangaUnavailable
            } else {
                val (idx, _) = pickChapterIndex(sourceChapters, targetChapterNumber)
                ExactMangaSourceResult.Found(
                    MangaResolvedSourceMatch(
                        extensionName = extensionName,
                        source = source,
                        manga = sourceManga,
                        chapters = sourceChapters,
                        chapterIndex = idx,
                    ),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            ExactMangaSourceResult.MangaUnavailable
        }
    }

    /**
     * Resolves all working trusted sources for [manga], prioritizing [preferredSourceId]
     * so Continue Watching resumes on the last-used source first.
     */
    suspend fun resolveSources(
        manga: MangaDetails,
        targetChapterNumber: Double?,
        preferredSourceId: Long? = null,
        onMatchFound: ((MangaResolvedSourceMatch) -> Unit)? = null,
    ): Pair<List<MangaResolvedSourceMatch>, Boolean> {
        val includeNsfw = !MangaExtensionsRepository.hideNsfw()
        val extensions = try {
            MangaSources.extensions(includeNsfw = includeNsfw)
                .filter { it.trusted && it.error == null }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            emptyList()
        }
        val flatSources = extensions.flatMap { ext -> ext.sources.map { ext.name to it } }
        if (flatSources.isEmpty()) {
            return emptyList<MangaResolvedSourceMatch>() to true
        }

        val queries = listOfNotNull(
            manga.title.english?.takeIf { it.isNotBlank() },
            manga.title.userPreferred.takeIf { it.isNotBlank() },
            manga.title.romaji?.takeIf { it.isNotBlank() },
            manga.title.native?.takeIf { it.isNotBlank() },
        ).distinct()
        if (queries.isEmpty()) {
            return emptyList<MangaResolvedSourceMatch>() to false
        }

        val found = mutableListOf<MangaResolvedSourceMatch>()
        val orderedSources = if (preferredSourceId != null) {
            val preferred = flatSources.filter { it.second.id == preferredSourceId }
            val rest = flatSources.filter { it.second.id != preferredSourceId }
            preferred + rest
        } else {
            flatSources
        }

        supervisorScope {
            val jobs = orderedSources.map { (extName, src) ->
                async {
                    try {
                        val foundManga = findBestMangaInSource(src.id, queries) ?: return@async null
                        val sourceChapters = MangaSources.chapters(src.id, foundManga)
                        if (sourceChapters.isEmpty()) return@async null
                        val (idx, _) = pickChapterIndex(sourceChapters, targetChapterNumber)
                        MangaResolvedSourceMatch(
                            extensionName = extName,
                            source = src,
                            manga = foundManga,
                            chapters = sourceChapters,
                            chapterIndex = idx,
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        null
                    }
                }
            }
            jobs.forEach { job ->
                val match = job.await()
                if (match != null) {
                    found += match
                    onMatchFound?.invoke(match)
                }
            }
        }

        val sorted = sortMatches(found, targetChapterNumber, preferredSourceId)
        return sorted to false
    }

    internal fun sortMatches(
        matches: List<MangaResolvedSourceMatch>,
        targetChapterNumber: Double?,
        preferredSourceId: Long?,
    ): List<MangaResolvedSourceMatch> = matches.sortedWith(
        compareByDescending<MangaResolvedSourceMatch> { it.source.id == preferredSourceId }
            .thenByDescending { match ->
                val chNum = match.chapter.number ?: extractChapterNumber(match.chapter.name)
                targetChapterNumber != null && chNum != null && kotlin.math.abs(chNum - targetChapterNumber) < 0.01
            }
            .thenByDescending { it.chapters.size }
            .thenBy { it.source.name.lowercase() },
    )
}

/**
 * Automatically resolves and selects the best working manga source and launches [MangaReader]
 * directly without showing a separate source selection screen.
 */
@Composable
fun MangaAutoReaderHost(
    manga: MangaDetails,
    chapter: MangaChapterMeta,
    initialPage: Int = 0,
    preferredSourceId: Long? = null,
    sourceBinding: MangaSourceBinding? = null,
    onClose: () -> Unit,
    onExtensionsClick: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var reload by remember(manga.id, chapter.id) { mutableStateOf(0) }
    var resolving by remember(manga.id, chapter.id) { mutableStateOf(true) }
    var noTrustedExtensions by remember(manga.id, chapter.id) { mutableStateOf(false) }
    var allFailed by remember(manga.id, chapter.id) { mutableStateOf(false) }
    var boundFailure by remember(manga.id, chapter.id) { mutableStateOf<ExactMangaSourceResult?>(null) }
    var allowOtherSourcesSearch by remember(manga.id, chapter.id) { mutableStateOf(false) }
    val discoveredSources = remember(manga.id, chapter.id) { mutableStateListOf<MangaResolvedSourceMatch>() }
    val failedSourceIds = remember(manga.id, chapter.id) { mutableSetOf<Long>() }
    var activeMatch by remember(manga.id, chapter.id) { mutableStateOf<MangaResolvedSourceMatch?>(null) }
    var activeStartIndex by remember(manga.id, chapter.id) { mutableStateOf(0) }
    var activeStartPage by remember(manga.id, chapter.id) { mutableStateOf(initialPage.coerceAtLeast(0)) }

    PlatformBackHandler(enabled = true, onBack = onClose)

    LaunchedEffect(manga.id, chapter.id, reload) {
        resolving = true
        noTrustedExtensions = false
        allFailed = false
        boundFailure = null
        discoveredSources.clear()
        failedSourceIds.clear()
        activeMatch = null

        val targetNum = chapter.number
        val exactBinding = sourceBinding?.let { validMangaSourceBinding(it.sourceId, it.sourceMangaUrl) }
        if (exactBinding != null && !allowOtherSourcesSearch) {
            when (val exact = MangaSourceResolver.resolveExactBoundSource(manga, exactBinding, targetNum)) {
                is ExactMangaSourceResult.Found -> {
                    val exactMatch = if (chapter.sourceChapterUrl.isNullOrBlank()) {
                        exact.match
                    } else {
                        val exactIndex = exact.match.chapters.indexOfFirst { it.url == chapter.sourceChapterUrl }
                        if (exactIndex >= 0) exact.match.copy(chapterIndex = exactIndex) else exact.match
                    }
                    discoveredSources.add(exactMatch)
                    activeMatch = exactMatch
                    activeStartIndex = exactMatch.chapterIndex
                    activeStartPage = initialPage.coerceAtLeast(0)
                    resolving = false
                    return@LaunchedEffect
                }
                ExactMangaSourceResult.SourceMissing,
                ExactMangaSourceResult.MangaUnavailable,
                -> {
                    boundFailure = exact
                    resolving = false
                    return@LaunchedEffect
                }
            }
        }

        val (sorted, noExt) = MangaSourceResolver.resolveSources(
            manga = manga,
            targetChapterNumber = targetNum,
            preferredSourceId = preferredSourceId ?: exactBinding?.sourceId,
            onMatchFound = { match ->
                if (discoveredSources.none { it.source.id == match.source.id }) {
                    discoveredSources.add(match)
                }
                // Start reading immediately on the preferred source (if found) without waiting for slower sources.
                if (activeMatch == null && preferredSourceId != null && match.source.id == preferredSourceId) {
                    activeMatch = match
                    activeStartIndex = match.chapterIndex
                    activeStartPage = initialPage.coerceAtLeast(0)
                    resolving = false
                }
            },
        )

        if (noExt) {
            noTrustedExtensions = true
            resolving = false
            return@LaunchedEffect
        }

        if (sorted.isEmpty()) {
            allFailed = true
            resolving = false
            return@LaunchedEffect
        }

        // Keep full sorted list for in-reader switching.
        discoveredSources.clear()
        discoveredSources.addAll(sorted)

        if (activeMatch == null) {
            // Try candidates in priority order and verify the first one actually has pages.
            var picked: MangaResolvedSourceMatch? = null
            for (candidate in sorted) {
                if (candidate.source.id in failedSourceIds) continue
                val count = try {
                    MangaSources.pageCount(candidate.source.id, candidate.chapter)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    0
                }
                if (count > 0) {
                    picked = candidate
                    break
                } else {
                    failedSourceIds.add(candidate.source.id)
                }
            }
            if (picked != null) {
                activeMatch = picked
                activeStartIndex = picked.chapterIndex
                activeStartPage = initialPage.coerceAtLeast(0)
            } else {
                // Fall back to the top candidate so the reader can still attempt/retry.
                activeMatch = sorted.first()
                activeStartIndex = sorted.first().chapterIndex
                activeStartPage = initialPage.coerceAtLeast(0)
            }
        }
        resolving = false
    }

    val currentMatch = activeMatch
    if (currentMatch != null) {
        MangaReader(
            sourceId = currentMatch.source.id,
            sourceName = currentMatch.source.name,
            sourceMangaUrl = currentMatch.manga.url,
            chapters = currentMatch.chapters,
            start = activeStartIndex,
            onClose = onClose,
            manga = manga,
            initialChapterMeta = chapter,
            initialPage = activeStartPage,
            availableSources = discoveredSources.toList(),
            onSwitchSource = { newSource, currentChapterNumber, currentPage ->
                val (newIdx, _) = pickChapterIndex(newSource.chapters, currentChapterNumber)
                activeMatch = newSource
                activeStartIndex = newIdx
                activeStartPage = currentPage.coerceAtLeast(0)
            },
            onSourceFailed = { failedId, currentChapterNumber, currentPage ->
                failedSourceIds.add(failedId)
                val next = discoveredSources.firstOrNull { it.source.id !in failedSourceIds }
                if (next != null) {
                    scope.launch {
                        val (newIdx, _) = pickChapterIndex(next.chapters, currentChapterNumber)
                        activeMatch = next
                        activeStartIndex = newIdx
                        activeStartPage = currentPage.coerceAtLeast(0)
                    }
                }
            },
        )
        return
    }

    val topPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val backdropUrl = manga.bannerImage ?: manga.coverImage.extraLarge ?: manga.coverImage.large
    val codeLabel = listOfNotNull(chapter.volumeLabel, "CH ${chapter.numberLabel}").joinToString(" ")

    AmbientBackdrop(imageUrl = backdropUrl, blurRadius = 42.dp, topAlpha = 0.65f) {
        Box(modifier = Modifier.fillMaxSize()) {
            FrostedBackButton(
                onClick = onClose,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = topPadding + 10.dp, start = 14.dp),
            )

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    resolving -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            CircularProgressIndicator(color = Color.White)
                            Text(
                                text = "Loading $codeLabel...",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "Finding the best available source automatically",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    noTrustedExtensions -> {
                        FrostedCard {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(22.dp),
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
                                Spacer(Modifier.height(2.dp))
                                FrostedFilterPill(
                                    label = "Open Mihon Extensions",
                                    selected = true,
                                    onClick = onExtensionsClick,
                                )
                            }
                        }
                    }
                    boundFailure != null -> {
                        val missingSource = boundFailure == ExactMangaSourceResult.SourceMissing
                        FrostedCard {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(22.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = if (missingSource) {
                                        "Saved manga source is missing or disabled"
                                    } else {
                                        "Saved manga could not be loaded from its source"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = if (missingSource) {
                                        "Re-enable the saved extension or explicitly search your other trusted sources."
                                    } else {
                                        "The saved source did not return this manga. Retry, or explicitly search other sources."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.72f),
                                    textAlign = TextAlign.Center,
                                )
                                FrostedFilterPill(
                                    label = "Retry",
                                    selected = true,
                                    onClick = { reload++ },
                                )
                                FrostedFilterPill(
                                    label = "Search other sources",
                                    selected = false,
                                    onClick = {
                                        allowOtherSourcesSearch = true
                                        reload++
                                    },
                                )
                                if (missingSource) {
                                    FrostedFilterPill(
                                        label = "Open Mihon Extensions",
                                        selected = false,
                                        onClick = onExtensionsClick,
                                    )
                                }
                            }
                        }
                    }
                    allFailed -> {
                        FrostedCard {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(22.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "No working source found for $codeLabel",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = "None of your trusted extensions returned this chapter.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.72f),
                                    textAlign = TextAlign.Center,
                                )
                                FrostedFilterPill(
                                    label = "Retry",
                                    selected = true,
                                    onClick = { reload++ },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
