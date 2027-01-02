package com.nuvio.app.features.manga

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.PlaylistAddCheckCircle
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.ArtworkBackdrop
import com.nuvio.app.core.ui.NuvioBottomSheetActionRow
import com.nuvio.app.core.ui.NuvioBottomSheetDivider
import com.nuvio.app.core.ui.NuvioCardDepthSurface
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.core.ui.NuvioPosterCard
import com.nuvio.app.core.ui.NuvioProgressBar
import com.nuvio.app.core.ui.NuvioWatchedBadge
import com.nuvio.app.core.ui.dismissNuvioBottomSheet
import com.nuvio.app.core.ui.glass.LocalLiquidGlassBackdrop
import com.nuvio.app.core.ui.glass.ambientLiquidGlass
import com.nuvio.app.core.ui.glass.isLiquidGlassSupported
import com.nuvio.app.core.ui.glass.nuvioBackdropSource
import com.nuvio.app.core.ui.glass.rememberNuvioBackdrop
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioCardDepth
import com.nuvio.app.core.ui.nuvioHorizontalScrollBleed
import com.nuvio.app.core.ui.nuvioSafeBottomPadding
import com.nuvio.app.core.ui.rememberArtworkBackdrop
import com.nuvio.app.core.ui.rememberArtworkDominantColor
import com.nuvio.app.core.ui.dominantBackdropBlendColor
import com.nuvio.app.core.ui.rememberPosterCardStyleUiState
import com.nuvio.app.features.details.MetaEpisodeCardStyle
import com.nuvio.app.features.details.MetaPerson
import com.nuvio.app.features.details.MetaScreenBackgroundMode
import com.nuvio.app.features.details.MetaScreenSettingsRepository
import com.nuvio.app.features.details.components.DetailCastSection
import com.nuvio.app.features.details.components.DetailIconActionRow
import com.nuvio.app.features.details.components.DetailSecondaryAction
import com.nuvio.app.features.details.components.ExpandableDescription
import com.nuvio.app.features.details.components.libraryActionPainter
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.PendingTrackingMembershipRemoval
import com.nuvio.app.features.library.TrackingMembershipRemovalConfirmationHost
import com.nuvio.app.features.library.executeTrackingMembershipOperation
import com.nuvio.app.features.library.showTrackingMembershipRewriteFeedback
import com.nuvio.app.features.tracking.TrackingLibraryTab
import com.nuvio.app.features.tracking.TrackingMembershipApplyResult
import com.nuvio.app.features.tracking.TrackingProviderId
import com.nuvio.app.features.tracking.toggleTrackingLibraryMembership
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.core.ui.TrackingListPickerDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.anilist_logo
import nuvio.composeapp.generated.resources.rating_mal
import nuvio.composeapp.generated.resources.tracking_lists_update_failed
import nuvio.composeapp.generated.resources.trakt_lists_load_failed
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private data class ActiveChapterLaunch(
    val chapter: MangaChapterMeta,
    val initialPage: Int = 0,
    val preferredSourceBinding: MangaSourceBinding? = null,
)

@Composable
fun MangaDetailsScreen(
    mangaId: Int,
    onBack: () -> Unit,
    onMangaClick: (Manga) -> Unit,
    onExtensionsClick: () -> Unit = {},
    onDownloadClick: (() -> Unit)? = null,
    autoResume: Boolean = false,
    sourceBinding: MangaSourceBinding? = null,
) {
    var retry by remember(mangaId) { mutableStateOf(0) }
    var manga by remember(mangaId) { mutableStateOf<MangaDetails?>(null) }
    var richMeta by remember(mangaId) { mutableStateOf<MangaRichMetadata?>(null) }
    var loadingMeta by remember(mangaId) { mutableStateOf(false) }
    var failed by remember(mangaId) { mutableStateOf(false) }
    var activeLaunch by remember(mangaId) { mutableStateOf<ActiveChapterLaunch?>(null) }
    var didAutoResume by remember(mangaId, autoResume) { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        MangaProgressRepository.ensureLoaded()
        MetaScreenSettingsRepository.ensureLoaded()
    }

    LaunchedEffect(mangaId, retry) {
        failed = false
        try {
            val loaded = MangaRepository.details(mangaId)
            manga = loaded
            loadingMeta = true
            richMeta = MangaMetadataService.load(loaded, forceRefresh = retry > 0)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (manga == null) failed = true
        } finally {
            loadingMeta = false
        }
    }

    // Continue Watching auto-resume: open reader immediately using last source, chapter, and page.
    LaunchedEffect(autoResume, manga?.id, didAutoResume) {
        val details = manga ?: return@LaunchedEffect
        if (!autoResume || didAutoResume) return@LaunchedEffect
        didAutoResume = true
        val progress = MangaProgressRepository.entryFor(mangaId)
        val resumeChapter = if (progress != null) {
            MangaChapterMeta(
                id = progress.lastChapterId ?: "resume-${progress.lastChapterNumberLabel}",
                number = progress.lastChapterNumber,
                numberLabel = progress.lastChapterNumberLabel,
                volumeKey = "all",
                volumeLabel = null,
                title = progress.lastChapterTitle ?: "Chapter ${progress.lastChapterNumberLabel}",
                releaseDate = details.startDate?.year?.toString(),
                description = null,
                thumbnailUrl = details.coverImage.extraLarge ?: details.coverImage.large,
            )
        } else {
            MangaChapterMeta(
                id = "fallback-1",
                number = 1.0,
                numberLabel = "1",
                volumeKey = "all",
                volumeLabel = null,
                title = "Chapter 1",
                releaseDate = details.startDate?.year?.toString(),
                description = null,
                thumbnailUrl = details.coverImage.extraLarge ?: details.coverImage.large,
            )
        }
        val key = chapterKey(resumeChapter.number, resumeChapter.numberLabel)
        val isCompleted = progress != null && key in progress.readChapterKeys
        val effectiveBinding = sourceBinding?.let { validMangaSourceBinding(it.sourceId, it.sourceMangaUrl) }
            ?: progress?.sourceBinding()
        activeLaunch = ActiveChapterLaunch(
            chapter = resumeChapter,
            initialPage = if (isCompleted) 0 else (progress?.currentPage ?: 0),
            preferredSourceBinding = effectiveBinding,
        )
    }

    val details = manga
    val launch = activeLaunch
    if (details != null && launch != null) {
        MangaAutoReaderHost(
            manga = details,
            chapter = launch.chapter,
            initialPage = launch.initialPage,
            preferredSourceId = launch.preferredSourceBinding?.sourceId,
            sourceBinding = launch.preferredSourceBinding,
            onClose = { activeLaunch = null },
            onExtensionsClick = onExtensionsClick,
        )
        return
    }

    Box(Modifier.fillMaxSize().background(MangaGlass.SurfaceDark)) {
        if (details == null) {
            Box(Modifier.align(Alignment.Center)) {
                if (failed) {
                    FrostedFilterPill(
                        label = "Couldn't load manga • Retry",
                        selected = true,
                        onClick = { retry++ },
                    )
                } else {
                    CircularProgressIndicator(color = Color.White)
                }
            }
            FrostedBackButton(
                onClick = onBack,
                modifier = Modifier
                    .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
                    .padding(12.dp),
            )
        } else {
            MangaDetailsContent(
                manga = details,
                richMeta = richMeta,
                loadingMeta = loadingMeta,
                onBack = onBack,
                onMangaClick = onMangaClick,
                onLaunchChapter = { chapter, startPage, preferredSourceBinding ->
                    activeLaunch = ActiveChapterLaunch(
                        chapter = chapter,
                        initialPage = startPage,
                        preferredSourceBinding = preferredSourceBinding,
                    )
                },
                onRefresh = { retry++ },
                onExtensionsClick = onExtensionsClick,
                onDownloadClick = onDownloadClick,
                sourceBinding = sourceBinding,
            )
        }
    }
}

private const val MANGA_HERO_BLEND_FADE_IN_FRACTION = 0.42f
private val MANGA_HERO_BLEND_FADE_OUT = 200.dp
private const val MANGA_HERO_BLEND_PEAK_ALPHA = 0.96f

/**
 * Mirrors MetaDetailsScreen.detailHeroBlendBrush: a single smooth bump that is transparent
 * above the hero, peaks at [MANGA_HERO_BLEND_PEAK_ALPHA] on the hero's bottom edge, and
 * fades back to transparent over [MANGA_HERO_BLEND_FADE_OUT] below, so neither end of the
 * blend band shows an edge.
 */
private fun mangaHeroBlendBrush(color: Color, peakFraction: Float): Brush {
    val peak = peakFraction.coerceIn(0.01f, 0.99f)
    val steps = 12
    fun ease(t: Float) = t * t * t * (t * (t * 6f - 15f) + 10f)
    val rampIn = Array(steps) { index ->
        val t = index / steps.toFloat()
        (t * peak) to color.copy(alpha = MANGA_HERO_BLEND_PEAK_ALPHA * ease(t))
    }
    val rampOut = Array(steps + 1) { index ->
        val t = index / steps.toFloat()
        (peak + t * (1f - peak)) to color.copy(alpha = MANGA_HERO_BLEND_PEAK_ALPHA * (1f - ease(t)))
    }
    return Brush.verticalGradient(colorStops = rampIn + rampOut)
}

@Composable
private fun MangaDetailsContent(
    manga: MangaDetails,
    richMeta: MangaRichMetadata?,
    loadingMeta: Boolean,
    onBack: () -> Unit,
    onMangaClick: (Manga) -> Unit,
    onLaunchChapter: (MangaChapterMeta, Int, MangaSourceBinding?) -> Unit,
    onRefresh: () -> Unit,
    onExtensionsClick: () -> Unit,
    onDownloadClick: (() -> Unit)? = null,
    sourceBinding: MangaSourceBinding? = null,
) {
    val side = MaterialTheme.nuvio.spacing.screenHorizontal
    val scope = rememberCoroutineScope()
    val trackingListsUpdateFailedMessage = stringResource(Res.string.tracking_lists_update_failed)
    val traktListsLoadFailedMessage = stringResource(Res.string.trakt_lists_load_failed)
    val background = MaterialTheme.nuvio.colors.background
    val textColor = Color.White
    val secondaryColor = Color.White.copy(alpha = 0.68f)
    val cover = manga.coverImage.extraLarge ?: manga.coverImage.large
    val heroImage = manga.bannerImage ?: cover
    val description = remember(manga.id) { manga.description.orEmpty().toPlainText() }

    val progressMap by MangaProgressRepository.state.collectAsState()
    val progressEntry = progressMap[manga.id]
    val metaSettings by MetaScreenSettingsRepository.uiState.collectAsState()
    var chapterForActions by remember(manga.id) { mutableStateOf<MangaChapterMeta?>(null) }
    var selectedCreator by remember(manga.id) { mutableStateOf<MetaPerson?>(null) }
    val libraryUiState by LibraryRepository.uiState.collectAsState()
    val watchedUiState by WatchedRepository.uiState.collectAsState()
    LaunchedEffect(Unit) {
        LibraryRepository.ensureLoaded()
        WatchedRepository.ensureLoaded()
    }
    val effectiveSourceBinding = remember(sourceBinding, progressEntry?.lastSourceId, progressEntry?.lastSourceUrl) {
        sourceBinding?.let { validMangaSourceBinding(it.sourceId, it.sourceMangaUrl) }
            ?: progressEntry?.sourceBinding()
    }
    val browserScope = rememberCoroutineScope()
    val browser = remember(manga.id) {
        MangaSourceBrowser(
            gateway = MangaSourcesGateway(),
            scope = browserScope,
            manga = manga,
            cover = cover,
            includeNsfw = !MangaExtensionsRepository.hideNsfw(),
        )
    }
    val chaptersState by browser.chapters.collectAsState()
    val explicitSourceActive = chaptersState !is MangaSourceChaptersState.Idle
    val loadedSourceChapters = chaptersState as? MangaSourceChaptersState.Loaded
    val metadataChapters = remember(richMeta) { richMeta?.chapters.orEmpty() }
    val allChapters = if (explicitSourceActive) {
        loadedSourceChapters?.let { loaded ->
            val selection = loaded.selection
            loaded.chapters.map { chapter -> chapter.toMangaChapterMeta(selection) }
        }.orEmpty()
    } else {
        metadataChapters
    }
    val animeProgress = richMeta?.animeProgress
    val matchedChapter = remember(
        allChapters,
        animeProgress?.chapterNumber,
        animeProgress?.chapterNumberLabel,
    ) {
        animeProgress?.let { progress ->
            allChapters.firstOrNull { ch ->
                (ch.number != null && kotlin.math.abs(ch.number - progress.chapterNumber) < 0.001) ||
                    ch.numberLabel.equals(progress.chapterNumberLabel, ignoreCase = true)
            }
        }
    }
    val launchBinding = when (val state = chaptersState) {
        is MangaSourceChaptersState.Loaded -> state.selection.binding
        is MangaSourceChaptersState.Empty -> state.selection.binding
        is MangaSourceChaptersState.Error -> state.selection.binding
        is MangaSourceChaptersState.Restoring -> state.binding
        is MangaSourceChaptersState.Unavailable -> state.binding
        else -> effectiveSourceBinding
    }

    LaunchedEffect(manga.id, cover, effectiveSourceBinding) {
        browser.updateManga(manga, cover)
        val binding = effectiveSourceBinding
        if (binding != null) browser.restore(binding) else browser.clear()
    }
    val mangaIdentity = remember(manga.id, effectiveSourceBinding) {
        MangaIdentity(mangaId = manga.id, sourceBinding = effectiveSourceBinding)
    }
    val mangaDisplayName = manga.title.english?.takeIf { it.isNotBlank() }
        ?: manga.title.userPreferred.takeIf { it.isNotBlank() }
        ?: manga.title.romaji.orEmpty()
    val mangaCover = manga.coverImage.extraLarge ?: manga.coverImage.large
    val isLibrarySaved = remember(libraryUiState, mangaIdentity) {
        LibraryRepository.isSaved(mangaIdentity.libraryItemId, MangaContentType)
    }
    val isMangaReadFlag = remember(watchedUiState.watchedKeys, mangaIdentity) {
        isMangaRead(mangaIdentity, watchedUiState.watchedKeys)
    }
    var showLibraryPicker by remember(manga.id) { mutableStateOf(false) }
    var pickerTabs by remember(manga.id) { mutableStateOf<List<TrackingLibraryTab>>(emptyList()) }
    var pickerMembership by remember(manga.id) { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var pickerPending by remember(manga.id) { mutableStateOf(false) }
    var pickerError by remember(manga.id) { mutableStateOf<String?>(null) }
    var pendingTrackingRemoval by remember(manga.id) { mutableStateOf<PendingTrackingMembershipRemoval?>(null) }
    val openLibraryPicker: () -> Unit = {
        val item = manga.toLibraryItem(identity = mangaIdentity, savedAtEpochMs = 0L)
        pickerTabs = LibraryRepository.libraryListTabs(item)
        pickerMembership = pickerTabs.associate { tab -> tab.key to false }
        pickerPending = true
        pickerError = null
        showLibraryPicker = true
        scope.launch {
            runCatching {
                val snapshot = LibraryRepository.getMembershipSnapshot(item)
                val tabs = LibraryRepository.libraryListTabs(item)
                pickerTabs = tabs
                pickerMembership = tabs.associate { tab -> tab.key to (snapshot[tab.key] == true) }
            }.onFailure { error ->
                pickerError = error.message ?: traktListsLoadFailedMessage
            }
            pickerPending = false
        }
    }

    val volumes = remember(richMeta) { richMeta?.volumes.orEmpty() }
    val logoUrl = richMeta?.logoUrl?.takeIf { it.isNotBlank() }
    var logoLoadError by remember(manga.id, logoUrl) { mutableStateOf(false) }

    var chapterQuery by remember(manga.id) { mutableStateOf("") }
    var descending by remember(manga.id) { mutableStateOf(false) }
    var showGoToDialog by remember(manga.id) { mutableStateOf(false) }
    var goToInput by remember(manga.id) { mutableStateOf("") }
    var showSourcePicker by remember(manga.id) { mutableStateOf(false) }

    val filteredChapters = remember(allChapters, chapterQuery, descending) {
        val q = chapterQuery.trim()
        val list = if (q.isEmpty()) {
            allChapters
        } else {
            allChapters.filter { ch ->
                ch.title.contains(q, ignoreCase = true) ||
                    ch.numberLabel.contains(q, ignoreCase = true) ||
                    ch.description.orEmpty().contains(q, ignoreCase = true)
            }
        }
        if (descending) list.reversed() else list
    }

    val ratings = remember(richMeta, manga.averageScore) {
        richMeta?.ratings?.takeIf { it.isNotEmpty() } ?: buildList {
            manga.averageScore?.takeIf { it > 0 }?.let { score ->
                add(MangaExternalRating(MangaRatingProvider.ANILIST, "AniList", "$score%"))
            }
        }
    }

    val resolvedChapterCount = if (explicitSourceActive) {
        allChapters.size
    } else {
        listOfNotNull(
            allChapters.size.takeIf { it > 0 },
            manga.chapters?.takeIf { it > 0 },
        ).maxOrNull()
    }

    val metaPieces = buildList {
        val volCount = manga.volumes ?: volumes.size.takeIf { it > 1 }
        if (volCount != null && volCount > 0) add("$volCount ${if (volCount == 1) "Volume" else "Volumes"}")
        if (resolvedChapterCount != null && resolvedChapterCount > 0) add("$resolvedChapterCount Ch.")
        manga.startDate?.year?.let { add(it.toString()) }
    }

    val writers = manga.staff?.edges.orEmpty()
        .filter { edge ->
            val role = edge.role.orEmpty()
            (role.startsWith("Story") || role.startsWith("Art")) && "Assistant" !in role
        }
        .mapNotNull { it.node.name.full }
        .distinct()

    val creators = remember(manga.staff) {
        manga.staff?.edges.orEmpty()
            .filter { !it.node.name.full.isNullOrBlank() }
            .groupBy { it.node.id }
            .mapNotNull { (_, edges) ->
                val person = edges.first().node
                val name = person.name.full?.trim().orEmpty()
                if (name.isBlank()) return@mapNotNull null
                val roleLabel = edges.mapNotNull { it.role?.trim()?.takeIf(String::isNotEmpty) }
                    .distinct()
                    .joinToString(" • ")
                    .ifBlank { null }
                MetaPerson(
                    name = name,
                    role = roleLabel,
                    photo = person.image?.large,
                )
            }
    }
    val related = manga.relations?.nodes.orEmpty()
        .filter { it.type == "MANGA" && !it.isAdult }
        .distinctBy { it.id }
        .map { it.toManga() }
    val recommended = manga.recommendations?.nodes.orEmpty()
        .mapNotNull { it.mediaRecommendation }
        .filter { it.type == "MANGA" && !it.isAdult }
        .distinctBy { it.id }
        .map { it.toManga() }

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    var outerBoxTopPx by remember { mutableFloatStateOf(0f) }
    var heroBottomPx by remember { mutableFloatStateOf(0f) }
    val topPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val fallbackFirstChapter = remember(manga.id, volumes, description, cover) {
        MangaChapterMeta(
            id = "fallback-1",
            number = 1.0,
            numberLabel = "1",
            volumeKey = volumes.firstOrNull()?.key ?: "all",
            volumeLabel = volumes.firstOrNull()?.takeIf { it.key != "all" }?.let { "V${it.key}" },
            title = "Chapter 1",
            releaseDate = manga.startDate?.year?.toString(),
            description = description.take(160).takeIf { it.isNotBlank() },
            thumbnailUrl = cover,
        )
    }

    // Dynamic Reading Button State: Read Ch. 1 / Resume Ch. X / Next Up • Ch. X
    val readingAction = remember(allChapters, progressEntry, fallbackFirstChapter) {
        val sorted = allChapters
        if (progressEntry == null || (progressEntry.lastChapterId == null && progressEntry.readChapterKeys.isEmpty())) {
            val ch = sorted.firstOrNull() ?: fallbackFirstChapter
            Triple("Read Ch. ${ch.numberLabel}", ch, 0)
        } else {
            val lastKey = chapterKey(progressEntry.lastChapterNumber, progressEntry.lastChapterNumberLabel)
            val lastIdx = sorted.indexOfFirst { ch ->
                chapterKey(ch.number, ch.numberLabel) == lastKey ||
                    (progressEntry.lastChapterNumber != null && ch.number != null &&
                        kotlin.math.abs(ch.number - progressEntry.lastChapterNumber) < 0.001)
            }
            val lastCompleted = lastKey in progressEntry.readChapterKeys
            val hasUnfinishedLast = !lastCompleted && (
                progressEntry.currentPage > 0 ||
                    (progressEntry.chapterProgress[lastKey] ?: 0f) > 0f ||
                    progressEntry.lastChapterId != null
                )
            when {
                hasUnfinishedLast -> {
                    val ch = if (lastIdx >= 0) {
                        sorted[lastIdx]
                    } else {
                        MangaChapterMeta(
                            id = progressEntry.lastChapterId ?: "resume-${progressEntry.lastChapterNumberLabel}",
                            number = progressEntry.lastChapterNumber,
                            numberLabel = progressEntry.lastChapterNumberLabel,
                            volumeKey = "all",
                            volumeLabel = null,
                            title = progressEntry.lastChapterTitle ?: "Chapter ${progressEntry.lastChapterNumberLabel}",
                            releaseDate = manga.startDate?.year?.toString(),
                            description = null,
                            thumbnailUrl = cover,
                        )
                    }
                    Triple("Resume Ch. ${ch.numberLabel}", ch, progressEntry.currentPage.coerceAtLeast(0))
                }
                else -> {
                    val nextUnread = if (lastIdx >= 0 && lastIdx + 1 < sorted.size) {
                        sorted.subList(lastIdx + 1, sorted.size)
                            .firstOrNull { !MangaProgressRepository.isChapterRead(progressEntry, it) }
                    } else {
                        null
                    } ?: sorted.firstOrNull { !MangaProgressRepository.isChapterRead(progressEntry, it) }
                    val ch = nextUnread ?: sorted.firstOrNull() ?: fallbackFirstChapter
                    if (progressEntry.readChapterKeys.isNotEmpty() && nextUnread != null) {
                        Triple("Next Up • Ch. ${ch.numberLabel}", ch, 0)
                    } else {
                        Triple("Read Ch. ${ch.numberLabel}", ch, 0)
                    }
                }
            }
        }
    }
    val (readingButtonLabelBase, readingButtonChapter, readingButtonPage) = readingAction
    val sourceNoChapters = explicitSourceActive && allChapters.isEmpty()
    val readingButtonLabel = if (sourceNoChapters) "No chapters available" else readingButtonLabelBase

    if (showGoToDialog) {
        AlertDialog(
            onDismissRequest = { showGoToDialog = false },
            containerColor = Color(0xEC121216),
            titleContentColor = Color.White,
            textContentColor = Color.White,
            title = { Text("Go to chapter") },
            text = {
                OutlinedTextField(
                    value = goToInput,
                    onValueChange = { goToInput = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    placeholder = { Text("Chapter number (e.g. 12)", color = Color.White.copy(alpha = 0.45f)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.White.copy(alpha = 0.65f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = MangaGlass.GlassFill,
                        unfocusedContainerColor = MangaGlass.GlassFillSubtle,
                        cursorColor = Color.White,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = goToInput.trim()
                        if (target.isNotEmpty()) {
                            chapterQuery = target
                        }
                        goToInput = ""
                        showGoToDialog = false
                    },
                ) { Text("Go", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showGoToDialog = false }) { Text("Cancel", color = Color.White.copy(alpha = 0.72f)) }
            },
        )
    }

    // Mirrors the original phone detail page background composition
    // (MetaDetailsScreen.kt) for every Background Mode.
    val backgroundMode = metaSettings.backgroundMode
    val backdropUrl = heroImage
    val cinematicBackground = backgroundMode == MetaScreenBackgroundMode.Cinematic &&
        !backdropUrl.isNullOrBlank()
    val dominantColorEnabled = backgroundMode == MetaScreenBackgroundMode.DominantColor &&
        !backdropUrl.isNullOrBlank()
    val cinematicArtworkBackdrop = rememberNuvioBackdrop()
    val cinematicBackdrop = rememberArtworkBackdrop(
        imageUrl = backdropUrl.takeIf { cinematicBackground },
        enabled = cinematicBackground,
    )
    val extractedDominantColor = rememberArtworkDominantColor(
        url = backdropUrl,
        enabled = dominantColorEnabled,
    )
    val dominantBackdropTargetColor = if (dominantColorEnabled && extractedDominantColor != null) {
        dominantBackdropBlendColor(extractedDominantColor, MaterialTheme.colorScheme.background)
    } else {
        MaterialTheme.colorScheme.background
    }
    val dominantBackdropColor by animateColorAsState(
        targetValue = dominantBackdropTargetColor,
        animationSpec = tween(
            durationMillis = 320,
            easing = LinearOutSlowInEasing,
        ),
        label = "manga_dominant_backdrop_color",
    )
    val heroGradientColor = dominantBackdropColor.takeIf { dominantColorEnabled }
        ?: MaterialTheme.colorScheme.background
    val cinematicGlassEnabled = backgroundMode == MetaScreenBackgroundMode.Cinematic

    Box(
        Modifier.fillMaxSize()
            .background(background)
            .onGloballyPositioned { coords ->
                outerBoxTopPx = coords.localToRoot(Offset.Zero).y
            },
    ) {
        when (backgroundMode) {
            MetaScreenBackgroundMode.Cinematic -> if (cinematicBackground) {
                // Mirrors the original detail page cinematic background
                // (MetaDetailsScreen.kt, MetaScreenBackgroundMode.Cinematic branch).
                ArtworkBackdrop(
                    image = cinematicBackdrop,
                    modifier = Modifier.nuvioBackdropSource(cinematicArtworkBackdrop),
                    scrim = SolidColor(MaterialTheme.colorScheme.background.copy(alpha = 0.36f)),
                )
            }
            MetaScreenBackgroundMode.DominantColor -> Box(
                Modifier.fillMaxSize().background(dominantBackdropColor),
            )
            MetaScreenBackgroundMode.Normal -> Unit
        }
        if (backgroundMode.usesBackdropBackground) {
            // Mirrors the original detail page hero-blend overlay
            // (MetaDetailsScreen.kt: detailHeroBlendBrush / DETAIL_HERO_BLEND_FADE_OUT):
            // peaks at 0.96 alpha on the hero bottom edge and fades out over 200dp, so
            // the hero fade does not end in a hard step against the backdrop/content.
            val blendColor = dominantBackdropColor.takeIf { dominantColorEnabled }
                ?: MaterialTheme.colorScheme.background
            val fadeInDp = 420.dp * MANGA_HERO_BLEND_FADE_IN_FRACTION
            val fadeOutDp = MANGA_HERO_BLEND_FADE_OUT
            val bandHeightDp = fadeInDp + fadeOutDp
            val fadeInPx = with(density) { fadeInDp.toPx() }
            val bandHeightPx = with(density) { bandHeightDp.toPx() }
            val blendBottomPx = heroBottomPx - outerBoxTopPx
            val blendBrush = remember(blendColor, fadeInPx, bandHeightPx) {
                mangaHeroBlendBrush(blendColor, fadeInPx / bandHeightPx)
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(bandHeightDp)
                    .graphicsLayer {
                        translationY = blendBottomPx - fadeInPx
                    }
                    .background(blendBrush),
            )
        }
        CompositionLocalProvider(
            LocalLiquidGlassBackdrop provides if (cinematicGlassEnabled) cinematicArtworkBackdrop else null,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (backgroundMode == MetaScreenBackgroundMode.Normal) Modifier.background(background) else Modifier),
                contentPadding = PaddingValues(bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Full-bleed hero with poster + official title logo + meta + ratings (matching Vagabond reference)
                item(key = "hero") {
                    Box(
                        Modifier.fillMaxWidth().height(420.dp)
                            .onGloballyPositioned { coords ->
                                heroBottomPx = coords.localToRoot(Offset(0f, coords.size.height.toFloat())).y
                            },
                    ) {
                        if (heroImage != null) {
                            AsyncImage(
                                model = heroImage,
                                contentDescription = manga.title.userPreferred,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.TopCenter,
                            )
                        }
                        // Manga top scrim (preserved).
                        Box(
                            Modifier.fillMaxSize().background(
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0f to Color.Black.copy(alpha = 0.28f),
                                        1f / 3f to Color.Transparent,
                                    ),
                                ),
                            ),
                        )
                        // Original phone hero fade: bottom-aligned 320dp with the original
                        // stops, ending exactly at the hero bottom edge in the page color
                        // (MaterialTheme.colorScheme.background, or the dominant blend in
                        // Dominant Color mode) so the hero and body compose seamlessly.
                        Box(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(320.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.00f to Color.Transparent,
                                            0.16f to heroGradientColor.copy(alpha = 0.04f),
                                            0.32f to heroGradientColor.copy(alpha = 0.14f),
                                            0.50f to heroGradientColor.copy(alpha = 0.34f),
                                            0.68f to heroGradientColor.copy(alpha = 0.62f),
                                            0.84f to heroGradientColor.copy(alpha = 0.84f),
                                            1.00f to heroGradientColor,
                                        ),
                                    ),
                                ),
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = side, vertical = 14.dp),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            if (cover != null) {
                                AsyncImage(
                                    model = cover,
                                    contentDescription = manga.title.userPreferred,
                                    modifier = Modifier
                                        .width(106.dp)
                                        .height(158.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (logoUrl != null && !logoLoadError) {
                                    AsyncImage(
                                        model = logoUrl,
                                        contentDescription = manga.title.userPreferred,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(64.dp),
                                        alignment = Alignment.CenterStart,
                                        contentScale = ContentScale.Fit,
                                        onError = { logoLoadError = true },
                                    )
                                } else {
                                    Text(
                                        text = manga.title.userPreferred,
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold,
                                        color = textColor,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                ) {
                                    metaPieces.forEach { piece ->
                                        Text(
                                            text = piece,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = textColor,
                                        )
                                    }
                                    manga.format?.let { format ->
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color.Transparent,
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                                        ) {
                                            Text(
                                                text = format.toLabel().uppercase(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = secondaryColor,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }

                                if (ratings.isNotEmpty() || loadingMeta) {
                                    MangaRatingsRow(ratings = ratings, loading = loadingMeta && ratings.size <= 1)
                                }

                                if (manga.genres.isNotEmpty()) {
                                    Text(
                                        text = manga.genres.take(4).joinToString("  •  "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = secondaryColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (writers.isNotEmpty()) {
                                    Row {
                                        Text(
                                            text = "Author: ",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = secondaryColor,
                                        )
                                        Text(
                                            text = writers.joinToString(", "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = textColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

            // Description + Read button matching reference layout
            item(key = "info-and-actions") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = side),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (description.isNotBlank()) {
                        ExpandableDescription(
                            text = description,
                            collapsedMaxLines = 3,
                            color = textColor.copy(alpha = 0.92f),
                        )
                    }

                    Spacer(Modifier.height(4.dp))

                    // Primary white pill Reading button: Read Ch. 1 / Resume Ch. X / Next Up • Ch. X
                    Button(
                        onClick = {
                            if (!sourceNoChapters) {
                                onLaunchChapter(
                                    readingButtonChapter,
                                    readingButtonPage,
                                    launchBinding,
                                )
                            }
                        },
                        enabled = !sourceNoChapters,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black,
                        ),
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = readingButtonLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black,
                        )
                    }

                    // Circular action buttons reusing the original Nuvio DetailIconAction styling/behavior
                    val mangaActions = buildList {
                        add(
                            DetailSecondaryAction(
                                label = if (isLibrarySaved) "Manage library lists" else "Save to library",
                                icon = libraryActionPainter(isLibrarySaved),
                                iconSize = if (isLibrarySaved) 24.dp else 22.dp,
                                isActive = isLibrarySaved,
                                onClick = openLibraryPicker,
                            ),
                        )
                        add(
                            DetailSecondaryAction(
                                label = if (isMangaReadFlag) "Mark as unread" else "Mark as read",
                                icon = rememberVectorPainter(
                                    if (isMangaReadFlag) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                ),
                                iconSize = 24.dp,
                                isActive = isMangaReadFlag,
                                onClick = {
                                    toggleMangaRead(
                                        identity = mangaIdentity,
                                        name = mangaDisplayName,
                                        poster = mangaCover,
                                    )
                                },
                            ),
                        )
                        add(
                            DetailSecondaryAction(
                                label = "Sources",
                                icon = rememberVectorPainter(Icons.Rounded.Extension),
                                iconSize = 24.dp,
                                onClick = { showSourcePicker = true },
                            ),
                        )
                        if (onDownloadClick != null) {
                            add(
                                DetailSecondaryAction(
                                    label = "Download chapters",
                                    icon = rememberVectorPainter(Icons.Rounded.Download),
                                    iconSize = 24.dp,
                                    onClick = onDownloadClick,
                                ),
                            )
                        }
                        add(
                            DetailSecondaryAction(
                                label = "Refresh",
                                icon = rememberVectorPainter(Icons.Rounded.Refresh),
                                iconSize = 24.dp,
                                onClick = {
                                    if (chaptersState !is MangaSourceChaptersState.Idle) {
                                        browser.refresh()
                                    } else {
                                        onRefresh()
                                    }
                                },
                            ),
                        )
                    }
                    DetailIconActionRow(
                        actions = mangaActions,
                        preferredSize = 52.dp,
                        preferredSpacing = 16.dp,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
            }

            // Anime-to-Manga Reading Progress Panel ("Where the Anime Left Off")
            if (animeProgress != null) {
                // With an explicit source, never fabricate a chapter that the source does not list.
                if (!explicitSourceActive || matchedChapter != null) {
                    item(key = "anime-left-off") {
                        val targetChapter = matchedChapter ?: MangaChapterMeta(
                            id = "anime-end-${animeProgress.chapterNumberLabel}",
                            number = animeProgress.chapterNumber,
                            numberLabel = animeProgress.chapterNumberLabel,
                            volumeKey = "all",
                            volumeLabel = null,
                            title = "Chapter ${animeProgress.chapterNumberLabel}",
                            releaseDate = animeProgress.animeYear?.toString(),
                            description = null,
                            thumbnailUrl = cover,
                        )
                        WhereAnimeLeftOffPanel(
                            progress = animeProgress,
                            chapterTitle = matchedChapter?.title?.takeIf {
                                it.isNotBlank() && !it.equals("Chapter ${animeProgress.chapterNumberLabel}", ignoreCase = true)
                            },
                            onClick = { onLaunchChapter(targetChapter, 0, launchBinding) },
                            modifier = Modifier.padding(horizontal = side),
                        )
                    }
                }
            }

            // Creators row reusing Nuvio's DetailCastSection (replaces Characters)
            if (creators.isNotEmpty()) {
                item(key = "creators") {
                    DetailCastSection(
                        cast = creators,
                        title = "Creators",
                        horizontalScrollPadding = side,
                        allowClickWithoutTmdbId = true,
                        onCastClick = { person, _ -> selectedCreator = person },
                        modifier = Modifier.padding(horizontal = side),
                    )
                }
            }

            // Chapters header (Volumes carousel and Show All button removed as requested)
            item(key = "chapters-header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = side),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Chapters:",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = textColor,
                    )
                }
            }

            // Search + Go to + Sort bar with liquid glass styling
            item(key = "chapter-controls") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = side),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = chapterQuery,
                            onValueChange = { chapterQuery = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            placeholder = {
                                Text("Search title or number", color = Color.White.copy(alpha = 0.45f), maxLines = 1)
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.55f))
                            },
                            trailingIcon = if (chapterQuery.isNotEmpty()) {
                                {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Clear",
                                        tint = Color.White.copy(alpha = 0.65f),
                                        modifier = Modifier.clickable { chapterQuery = "" },
                                    )
                                }
                            } else {
                                null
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
                        Box(
                            modifier = Modifier
                                .height(52.dp)
                                .frostedGlass(RoundedCornerShape(12.dp), fill = MangaGlass.GlassFillSubtle)
                                .clickable { showGoToDialog = true }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Go to", style = MaterialTheme.typography.labelLarge, color = textColor)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .height(52.dp)
                                .frostedGlass(RoundedCornerShape(12.dp), fill = MangaGlass.GlassFillSubtle)
                                .clickable { descending = !descending }
                                .padding(horizontal = 12.dp),
                        ) {
                            Icon(Icons.Rounded.SwapVert, contentDescription = null, tint = textColor, modifier = Modifier.size(16.dp))
                            Text("Sort", style = MaterialTheme.typography.labelLarge, color = textColor)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (chapterQuery.isBlank()) {
                                "${allChapters.size} chapters"
                            } else {
                                "${filteredChapters.size} of ${allChapters.size} chapters"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryColor,
                        )
                        Text(
                            text = if (descending) "Chapter: last to first" else "Chapter: first to last",
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryColor,
                        )
                    }
                }
            }

            item(key = "source-status") {
                SourceStatusRow(
                    state = chaptersState,
                    chapterCount = allChapters.size,
                    onChangeSource = { showSourcePicker = true },
                    onRetry = { browser.refresh() },
                )
            }

            // Chapter cards supporting Nuvio's Episode Cards display mode (Horizontal & List)
            if (filteredChapters.isEmpty()) {
                item(key = "chapters-state") {
                    ChapterListState(
                        state = chaptersState,
                        isLoadingMeta = loadingMeta,
                        onChooseSource = { showSourcePicker = true },
                        onRetry = { browser.refresh() },
                    )
                }
            } else if (metaSettings.episodeCardStyle == MetaEpisodeCardStyle.Horizontal) {
                item(key = "chapters-horizontal-row") {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val maxWidthDp = maxWidth.value
                        val cardWidth = when {
                            maxWidthDp >= 1300f -> 420.dp
                            maxWidthDp >= 1000f -> 384.dp
                            maxWidthDp >= 760f -> 340.dp
                            else -> 296.dp
                        }
                        val cardHeight = when {
                            maxWidthDp >= 1300f -> 256.dp
                            maxWidthDp >= 1000f -> 236.dp
                            maxWidthDp >= 760f -> 212.dp
                            else -> 184.dp
                        }
                        val itemSpacing = when {
                            maxWidthDp >= 1300f -> 18.dp
                            maxWidthDp >= 1000f -> 16.dp
                            maxWidthDp >= 760f -> 14.dp
                            else -> 12.dp
                        }
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .nuvioHorizontalScrollBleed(side),
                            contentPadding = PaddingValues(horizontal = side),
                            horizontalArrangement = Arrangement.spacedBy(itemSpacing),
                        ) {
                            items(
                                items = filteredChapters,
                                key = { "ch-h-${it.id}-${it.volumeKey}-${it.numberLabel}" },
                            ) { chapter ->
                                val isRead = MangaProgressRepository.isChapterRead(progressEntry, chapter)
                                val chProgress = MangaProgressRepository.chapterProgressFraction(progressEntry, chapter)
                                MangaChapterHorizontalCard(
                                    chapter = chapter,
                                    fallbackCover = cover,
                                    isRead = isRead,
                                    progressFraction = chProgress,
                                    cardWidth = cardWidth,
                                    cardHeight = cardHeight,
                                    onClick = {
                                        val startPage = if (
                                            progressEntry != null &&
                                            !isRead &&
                                            chapterKey(progressEntry.lastChapterNumber, progressEntry.lastChapterNumberLabel) ==
                                                chapterKey(chapter.number, chapter.numberLabel)
                                        ) {
                                            progressEntry.currentPage.coerceAtLeast(0)
                                        } else {
                                            0
                                        }
                                        onLaunchChapter(chapter, startPage, launchBinding)
                                    },
                                    onLongPress = { chapterForActions = chapter },
                                )
                            }
                        }
                    }
                }
            } else {
                items(
                    items = filteredChapters,
                    key = { "ch-${it.id}-${it.volumeKey}-${it.numberLabel}" },
                ) { chapter ->
                    val isRead = MangaProgressRepository.isChapterRead(progressEntry, chapter)
                    val chProgress = MangaProgressRepository.chapterProgressFraction(progressEntry, chapter)
                    MangaChapterCard(
                        chapter = chapter,
                        fallbackCover = cover,
                        isRead = isRead,
                        progressFraction = chProgress,
                        modifier = Modifier.padding(horizontal = side),
                        onClick = {
                            val startPage = if (
                                progressEntry != null &&
                                !isRead &&
                                chapterKey(progressEntry.lastChapterNumber, progressEntry.lastChapterNumberLabel) ==
                                    chapterKey(chapter.number, chapter.numberLabel)
                            ) {
                                progressEntry.currentPage.coerceAtLeast(0)
                            } else {
                                0
                            }
                            onLaunchChapter(chapter, startPage, launchBinding)
                        },
                        onLongPress = { chapterForActions = chapter },
                    )
                }
            }

            // Manga Details key-value section matching Movie/TV Details
            val factRows = buildList {
                manga.status?.takeIf { it.isNotBlank() }?.let { add("Status" to it.toLabel()) }
                manga.startDate?.year?.let { add("Release Year" to it.toString()) }
                manga.format?.takeIf { it.isNotBlank() }?.let { add("Format" to it.toLabel()) }
                resolvedChapterCount?.let { add("Chapters" to it.toString()) }
                val volTotal = manga.volumes ?: volumes.size.takeIf { it > 1 }
                volTotal?.let { add("Volumes" to it.toString()) }
                manga.averageScore?.takeIf { it > 0 }?.let { add("AniList Score" to "$it%") }
            }
            if (factRows.isNotEmpty()) {
                item(key = "manga-details-table") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = side, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Manga Details",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = textColor,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        factRows.forEachIndexed { idx, (label, value) ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(label, style = MaterialTheme.typography.bodyMedium, color = secondaryColor)
                                Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = textColor)
                            }
                            if (idx < factRows.lastIndex) {
                                androidx.compose.material3.HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                            }
                        }
                    }
                }
            }

            // Related & Recommended rails using NuvioPosterCard (inherits Depth Effect & Hide Labels)
            listOf("Related" to related, "Recommended" to recommended).forEach { (title, list) ->
                if (list.isNotEmpty()) {
                    item(key = "rail-$title") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = textColor,
                                modifier = Modifier.padding(horizontal = side),
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = side),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(list, key = { it.id }) {
                                    NuvioPosterCard(
                                        title = it.title.userPreferred,
                                        imageUrl = it.coverImage.extraLarge ?: it.coverImage.large,
                                        detailLine = it.startDate?.year?.toString(),
                                        onClick = { onMangaClick(it) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }
        FrostedBackButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = topPadding)
                .padding(12.dp),
        )
    }

    val selectedActionChapter = chapterForActions
    if (selectedActionChapter != null) {
        val chapterIdx = allChapters.indexOfFirst { it.id == selectedActionChapter.id }
        val previousChapters = if (chapterIdx > 0) allChapters.subList(0, chapterIdx) else emptyList()
        val isChapterRead = MangaProgressRepository.isChapterRead(progressEntry, selectedActionChapter)
        val arePreviousRead = previousChapters.isNotEmpty() &&
            previousChapters.all { MangaProgressRepository.isChapterRead(progressEntry, it) }
        val areAllRead = allChapters.isNotEmpty() &&
            allChapters.all { MangaProgressRepository.isChapterRead(progressEntry, it) }
        MangaChapterActionSheet(
            chapter = selectedActionChapter,
            mangaTitle = manga.title.userPreferred,
            isRead = isChapterRead,
            canMarkPrevious = previousChapters.isNotEmpty(),
            arePreviousRead = arePreviousRead,
            areAllRead = areAllRead,
            onDismiss = { chapterForActions = null },
            onToggleRead = { MangaProgressRepository.toggleChapterRead(manga, selectedActionChapter) },
            onTogglePreviousRead = {
                MangaProgressRepository.setChaptersRead(manga, previousChapters, read = !arePreviousRead)
            },
            onToggleAllRead = {
                MangaProgressRepository.setChaptersRead(manga, allChapters, read = !areAllRead)
            },
        )
    }

    val creatorToShow = selectedCreator
    if (creatorToShow != null) {
        MangaCreatorDetailDialog(
            person = creatorToShow,
            onDismiss = { selectedCreator = null },
            onMangaClick = onMangaClick,
        )
    }

    TrackingListPickerDialog(
        visible = showLibraryPicker,
        preferredProviderId = null,
        title = mangaDisplayName,
        tabs = pickerTabs,
        membership = pickerMembership,
        isPending = pickerPending,
        errorMessage = pickerError,
        onToggle = { listKey ->
            pickerMembership = toggleTrackingLibraryMembership(
                tabs = pickerTabs,
                membership = pickerMembership,
                key = listKey,
            )
        },
        onDismiss = {
            if (!pickerPending) {
                showLibraryPicker = false
                pickerError = null
            }
        },
        onSave = {
            scope.launch {
                pickerPending = true
                pickerError = null
                val item = manga.toLibraryItem(identity = mangaIdentity, savedAtEpochMs = 0L)
                val desiredMembership = pickerMembership.toMap()
                val applyMembership: suspend (Set<TrackingProviderId>) -> TrackingMembershipApplyResult =
                    { confirmedProviders ->
                        LibraryRepository.applyMembershipChanges(
                            item = item,
                            desiredMembership = desiredMembership,
                            confirmedRemovalProviders = confirmedProviders,
                        )
                    }
                val completeMembershipUpdate: suspend (TrackingMembershipApplyResult) -> Unit = { result ->
                    showTrackingMembershipRewriteFeedback(result)
                    showLibraryPicker = false
                    pickerError = null
                }
                executeTrackingMembershipOperation(
                    operation = { applyMembership(emptySet()) },
                    onSuccess = { result ->
                        if (result.requiresRemovalConfirmation) {
                            pendingTrackingRemoval = PendingTrackingMembershipRemoval(
                                itemTitle = item.name,
                                confirmations = result.requiredRemovalConfirmations,
                                retry = applyMembership,
                                onApplied = completeMembershipUpdate,
                                onFailure = { error ->
                                    pickerError = error.message ?: trackingListsUpdateFailedMessage
                                },
                            )
                        } else {
                            completeMembershipUpdate(result)
                        }
                    },
                    onFailure = { error ->
                        pickerError = error.message ?: trackingListsUpdateFailedMessage
                    },
                )
                pickerPending = false
            }
        },
    )

    TrackingMembershipRemovalConfirmationHost(
        pending = pendingTrackingRemoval,
        onPendingChange = { pendingTrackingRemoval = it },
    )

    if (showSourcePicker) {
        MangaSourcePicker(
            browser = browser,
            backdropUrl = heroImage,
            onDismiss = { showSourcePicker = false },
            onExtensionsClick = onExtensionsClick,
        )
    }
}

@Composable
private fun MangaRatingsRow(
    ratings: List<MangaExternalRating>,
    loading: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ratings.forEach { rating ->
            MangaRatingBadge(rating)
        }
        if (loading) {
            CircularProgressIndicator(
                color = Color.White.copy(alpha = 0.6f),
                strokeWidth = 2.dp,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun MangaRatingBadge(rating: MangaExternalRating) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        when (rating.provider) {
            MangaRatingProvider.ANILIST -> {
                Image(
                    painter = painterResource(Res.drawable.anilist_logo),
                    contentDescription = "AniList",
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = rating.valueText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF02A9FF),
                )
            }
            MangaRatingProvider.MAL -> {
                Image(
                    painter = painterResource(Res.drawable.rating_mal),
                    contentDescription = "MyAnimeList",
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = rating.valueText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF6B9EFF),
                )
            }
            MangaRatingProvider.MANGADEX -> {
                PillRatingLogo("MD", Color(0xFFFF6740))
                Text(
                    text = rating.valueText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFF8664),
                )
            }
            MangaRatingProvider.KITSU -> {
                PillRatingLogo("KT", Color(0xFFFD755C))
                Text(
                    text = rating.valueText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFF9680),
                )
            }
            MangaRatingProvider.MANGAUPDATES -> {
                PillRatingLogo("MU", Color(0xFFF5A623))
                Text(
                    text = rating.valueText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFFC04D),
                )
            }
        }
    }
}

@Composable
private fun PillRatingLogo(shortLabel: String, bg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 4.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = shortLabel,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
        )
    }
}

@Composable
private fun WhereAnimeLeftOffPanel(
    progress: AnimeAdaptationProgress,
    chapterTitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    val glassActive = isLiquidGlassSupported()
    val chapterLine = buildString {
        append("Chapter ${progress.chapterNumberLabel}")
        if (!chapterTitle.isNullOrBlank()) {
            append(" • ")
            append(chapterTitle)
        }
    }
    val subtitleLine = buildString {
        append(progress.animeTitle)
        progress.animeYear?.let { append(" ($it)") }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (glassActive) {
                    Modifier.ambientLiquidGlass(
                        shape = shape,
                        tint = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        fallback = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        blurRadius = 18.dp,
                    )
                } else {
                    Modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f), shape)
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "Where the Anime Left Off",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitleLine,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = chapterLine,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "Open chapter",
            tint = Color.White.copy(alpha = 0.72f),
            modifier = Modifier.size(22.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MangaChapterHorizontalCard(
    chapter: MangaChapterMeta,
    fallbackCover: String?,
    cardWidth: androidx.compose.ui.unit.Dp,
    cardHeight: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isRead: Boolean = false,
    progressFraction: Float = 0f,
    onLongPress: (() -> Unit)? = null,
) {
    val cornerRadius = rememberPosterCardStyleUiState().cornerRadiusDp.dp
    val cardShape = RoundedCornerShape(cornerRadius)
    val glassActive = isLiquidGlassSupported()
    val thumbUrl = chapter.thumbnailUrl?.takeIf { it.isNotBlank() } ?: fallbackCover?.takeIf { it.isNotBlank() }
    val badgeText = listOfNotNull(chapter.volumeLabel, "CH ${chapter.numberLabel}").joinToString(" ")
    val showProgress = progressFraction > 0f && !isRead

    Box(
        modifier = modifier
            .width(cardWidth)
            .height(cardHeight)
            .clip(cardShape)
            .then(
                if (glassActive) {
                    Modifier.ambientLiquidGlass(
                        shape = cardShape,
                        tint = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        fallback = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        blurRadius = 18.dp,
                    )
                } else {
                    Modifier.background(MaterialTheme.colorScheme.surfaceVariant, cardShape)
                },
            )
            .nuvioCardDepth(
                shape = cardShape,
                surface = NuvioCardDepthSurface.EpisodeCards,
                fallbackBorderAlpha = 0.12f,
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongPress,
            ),
    ) {
        if (thumbUrl != null) {
            AsyncImage(
                model = thumbUrl,
                contentDescription = chapter.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.42f to Color.Transparent,
                        0.56f to Color.Black.copy(alpha = 0.20f),
                        0.70f to Color.Black.copy(alpha = 0.45f),
                        0.84f to Color.Black.copy(alpha = 0.68f),
                        1f to Color.Black.copy(alpha = 0.92f),
                    ),
                ),
        )

        // Top-left chapter badge matching EpisodeCodeBadge
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Color.Black.copy(alpha = 0.85f))
                .padding(horizontal = 7.dp, vertical = 3.dp),
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.sp,
                ),
                color = Color.White.copy(alpha = 0.92f),
                maxLines = 1,
            )
        }

        // Top-right read badge matching NuvioWatchedBadge (visual indicator only; long press card to toggle)
        if (isRead) {
            NuvioWatchedBadge(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(
                    start = 12.dp,
                    end = 12.dp,
                    bottom = if (showProgress) 16.dp else 12.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = chapter.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 18.sp,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!chapter.releaseDate.isNullOrBlank() || chapter.rating != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    chapter.releaseDate?.takeIf { it.isNotBlank() }?.let { date ->
                        Text(
                            text = date,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = Color.White.copy(alpha = 0.76f),
                            maxLines = 1,
                        )
                    }
                    chapter.rating?.let { MangaRatingBadge(it) }
                }
            }
            if (!chapter.description.isNullOrBlank()) {
                Text(
                    text = chapter.description,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    ),
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (showProgress) {
            NuvioProgressBar(
                progress = progressFraction,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                height = 3.dp,
                trackColor = Color.White.copy(alpha = 0.25f),
                fillColor = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MangaChapterCard(
    chapter: MangaChapterMeta,
    fallbackCover: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isRead: Boolean = false,
    progressFraction: Float = 0f,
    useEpisodeCardStyle: Boolean = true,
    onLongPress: (() -> Unit)? = null,
) {
    val cornerRadius = rememberPosterCardStyleUiState().cornerRadiusDp.dp
    val cardShape = RoundedCornerShape(cornerRadius)
    val glassActive = isLiquidGlassSupported()
    val thumbUrl = chapter.thumbnailUrl?.takeIf { it.isNotBlank() } ?: fallbackCover?.takeIf { it.isNotBlank() }
    val badgeText = listOfNotNull(chapter.volumeLabel, "CH ${chapter.numberLabel}").joinToString(" ")
    val imageWidth = 120.dp
    val cardHeight = 120.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(cardHeight)
            .clip(cardShape)
            .then(
                if (useEpisodeCardStyle) {
                    Modifier.chapterGlass(cardShape)
                } else {
                    Modifier
                        .then(
                            if (glassActive) {
                                Modifier.chapterGlass(cardShape, rim = false)
                            } else {
                                Modifier.background(MaterialTheme.colorScheme.surfaceVariant, cardShape)
                            },
                        )
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.1f),
                            shape = cardShape,
                        )
                },
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongPress,
            ),
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            // Flush-left edge-to-edge thumbnail matching EpisodeListCard, with depth effect on image only
            val thumbShape = RoundedCornerShape(topStart = cornerRadius, bottomStart = cornerRadius)
            Box(
                modifier = Modifier
                    .width(imageWidth)
                    .fillMaxHeight()
                    .clip(thumbShape)
                    .nuvioCardDepth(
                        shape = thumbShape,
                        surface = NuvioCardDepthSurface.EpisodeCards,
                        fallbackBorderAlpha = 0.1f,
                    ),
            ) {
                if (thumbUrl != null) {
                    AsyncImage(
                        model = thumbUrl,
                        contentDescription = chapter.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface),
                    )
                }

                // Top-left chapter code pill matching EpisodeCodeBadge
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 8.dp, top = 8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.85f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.sp,
                        ),
                        color = Color.White.copy(alpha = 0.9f),
                        maxLines = 1,
                    )
                }

                // Top-right read badge matching NuvioWatchedBadge (visual indicator only; long press card to toggle)
                if (isRead) {
                    NuvioWatchedBadge(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = chapter.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 18.sp,
                        letterSpacing = 0.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (!chapter.releaseDate.isNullOrBlank() || chapter.rating != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        chapter.releaseDate?.takeIf { it.isNotBlank() }?.let { date ->
                            Text(
                                text = date,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        chapter.rating?.let { MangaRatingBadge(it) }
                    }
                }

                if (!chapter.description.isNullOrBlank()) {
                    Text(
                        text = chapter.description,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (progressFraction > 0f && !isRead) {
            NuvioProgressBar(
                progress = progressFraction,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .width(imageWidth - 24.dp)
                    .padding(start = 12.dp, bottom = 10.dp),
                height = 5.dp,
                trackColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f),
                fillColor = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun SourceStatusRow(
    state: MangaSourceChaptersState,
    chapterCount: Int,
    onChangeSource: () -> Unit,
    onRetry: () -> Unit,
) {
    val selection = when (state) {
        is MangaSourceChaptersState.Loading -> state.selection
        is MangaSourceChaptersState.Loaded -> state.selection
        is MangaSourceChaptersState.Empty -> state.selection
        is MangaSourceChaptersState.Error -> state.selection
        else -> null
    }
    val restoring = state as? MangaSourceChaptersState.Restoring
    val unavailable = state as? MangaSourceChaptersState.Unavailable
    val isBusy = state is MangaSourceChaptersState.Loading || restoring != null
    val statusText = when (state) {
        is MangaSourceChaptersState.Loading -> "Loading chapters…"
        is MangaSourceChaptersState.Empty -> "No chapters found in this source"
        is MangaSourceChaptersState.Error -> state.message
        is MangaSourceChaptersState.Unavailable -> state.message
        is MangaSourceChaptersState.Restoring -> "Restoring chapters…"
        is MangaSourceChaptersState.Loaded -> "$chapterCount chapters"
        MangaSourceChaptersState.Idle ->
            "Showing metadata chapters. Choose a source for that source's exact list."
    }
    val titleText = when {
        restoring != null -> "Restoring saved source"
        unavailable != null -> "Saved source unavailable"
        selection == null -> "Metadata chapters"
        else -> "${selection.source.name} • ${selection.manga.title}"
    }
    val showChangeSource = state !is MangaSourceChaptersState.Error &&
        state !is MangaSourceChaptersState.Unavailable &&
        state !is MangaSourceChaptersState.Restoring &&
        state !is MangaSourceChaptersState.Loading
    val showRetry = state is MangaSourceChaptersState.Error ||
        state is MangaSourceChaptersState.Unavailable

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MaterialTheme.nuvio.spacing.screenHorizontal)
            .chapterGlass(RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = if (selection == null && restoring == null && unavailable == null) {
                    "Chapters"
                } else {
                    "Current source"
                },
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.62f),
            )
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.7f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        when {
            isBusy -> CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp),
            )
            showRetry -> FrostedFilterPill(label = "Retry", selected = false, onClick = onRetry)
            else -> FrostedFilterPill(
                label = "Change source",
                selected = false,
                onClick = onChangeSource,
            )
        }
    }
}

@Composable
private fun ChapterListState(
    state: MangaSourceChaptersState,
    isLoadingMeta: Boolean,
    onChooseSource: () -> Unit,
    onRetry: () -> Unit,
) {
    val restoring = state as? MangaSourceChaptersState.Restoring
    val isSourceLoading = state is MangaSourceChaptersState.Loading || restoring != null
    val message = when (state) {
        MangaSourceChaptersState.Idle -> if (isLoadingMeta) "Loading chapters…" else "No chapters to display."
        is MangaSourceChaptersState.Loading -> "Loading chapters…"
        is MangaSourceChaptersState.Restoring -> "Restoring saved source…"
        is MangaSourceChaptersState.Loaded -> "This source has no chapters to display."
        is MangaSourceChaptersState.Empty -> "This source has no chapters."
        is MangaSourceChaptersState.Error -> state.message
        is MangaSourceChaptersState.Unavailable -> state.message
    }
    val showSpinner = isSourceLoading || (state == MangaSourceChaptersState.Idle && isLoadingMeta)
    val showRetry = state is MangaSourceChaptersState.Error ||
        state is MangaSourceChaptersState.Unavailable
    val showChooseSource = state == MangaSourceChaptersState.Idle ||
        state is MangaSourceChaptersState.Empty ||
        state is MangaSourceChaptersState.Loaded ||
        state is MangaSourceChaptersState.Error ||
        state is MangaSourceChaptersState.Unavailable

    FrostedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = if (state == MangaSourceChaptersState.Idle) "Chapters" else "Source chapters",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f),
                textAlign = TextAlign.Center,
            )
            if (showSpinner) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
            }
            if (showRetry || showChooseSource) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (showRetry) {
                        FrostedFilterPill(label = "Retry", selected = false, onClick = onRetry)
                    }
                    if (showChooseSource) {
                        FrostedFilterPill(
                            label = "Change source",
                            selected = false,
                            onClick = onChooseSource,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MangaChapterActionSheet(
    chapter: MangaChapterMeta,
    mangaTitle: String,
    isRead: Boolean,
    canMarkPrevious: Boolean,
    arePreviousRead: Boolean,
    areAllRead: Boolean,
    onDismiss: () -> Unit,
    onToggleRead: () -> Unit,
    onTogglePreviousRead: () -> Unit,
    onToggleAllRead: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()

    NuvioModalBottomSheet(
        onDismissRequest = {
            coroutineScope.launch {
                dismissNuvioBottomSheet(sheetState = sheetState, onDismiss = onDismiss)
            }
        },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = nuvioSafeBottomPadding(16.dp)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = chapter.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        if (chapter.volumeLabel != null) {
                            append(chapter.volumeLabel)
                            append(" ")
                        }
                        append("CH ${chapter.numberLabel} • $mangaTitle")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            NuvioBottomSheetDivider()
            NuvioBottomSheetActionRow(
                icon = Icons.Default.CheckCircle,
                title = if (isRead) "Mark as unread" else "Mark as read",
                onClick = {
                    onToggleRead()
                    coroutineScope.launch {
                        dismissNuvioBottomSheet(sheetState = sheetState, onDismiss = onDismiss)
                    }
                },
            )
            if (canMarkPrevious) {
                NuvioBottomSheetActionRow(
                    icon = Icons.Default.DoneAll,
                    title = if (arePreviousRead) "Mark previous as unread" else "Mark previous as read",
                    onClick = {
                        onTogglePreviousRead()
                        coroutineScope.launch {
                            dismissNuvioBottomSheet(sheetState = sheetState, onDismiss = onDismiss)
                        }
                    },
                )
            }
            NuvioBottomSheetActionRow(
                icon = Icons.Default.PlaylistAddCheckCircle,
                title = if (areAllRead) "Mark all chapters as unread" else "Mark all chapters as read",
                onClick = {
                    onToggleAllRead()
                    coroutineScope.launch {
                        dismissNuvioBottomSheet(sheetState = sheetState, onDismiss = onDismiss)
                    }
                },
            )
        }
    }
}

private fun String.toLabel() =
    split('_').joinToString(" ") { word -> word.lowercase().replaceFirstChar { it.uppercase() } }

private fun String.toPlainText() =
    replace(Regex("\\s*<br\\s*/?>\\s*", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&quot;", "\"")
        .replace("&#039;", "'")
        .replace("&mdash;", "—")
        .replace("&amp;", "&")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
