package com.nuvio.app.features.manga

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.NuvioPosterCard
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.details.components.ExpandableDescription
import kotlinx.coroutines.CancellationException
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.anilist_logo
import nuvio.composeapp.generated.resources.rating_mal
import org.jetbrains.compose.resources.painterResource

@Composable
fun MangaDetailsScreen(
    mangaId: Int,
    onBack: () -> Unit,
    onMangaClick: (Manga) -> Unit,
    onExtensionsClick: () -> Unit = {},
) {
    var retry by remember(mangaId) { mutableStateOf(0) }
    var manga by remember(mangaId) { mutableStateOf<MangaDetails?>(null) }
    var richMeta by remember(mangaId) { mutableStateOf<MangaRichMetadata?>(null) }
    var loadingMeta by remember(mangaId) { mutableStateOf(false) }
    var failed by remember(mangaId) { mutableStateOf(false) }
    var activeChapter by remember(mangaId) { mutableStateOf<MangaChapterMeta?>(null) }

    LaunchedEffect(mangaId, retry) {
        failed = false
        try {
            val loaded = MangaRepository.details(mangaId)
            manga = loaded
            loadingMeta = true
            richMeta = MangaMetadataService.load(loaded)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (manga == null) failed = true
        } finally {
            loadingMeta = false
        }
    }

    val details = manga
    val selectedForSources = activeChapter
    if (details != null && selectedForSources != null) {
        MangaChapterSourcesScreen(
            manga = details,
            chapter = selectedForSources,
            onClose = { activeChapter = null },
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
                onOpenChapterSources = { activeChapter = it },
                onRefresh = { retry++ },
                onExtensionsClick = onExtensionsClick,
            )
        }
    }
}

@Composable
private fun MangaDetailsContent(
    manga: MangaDetails,
    richMeta: MangaRichMetadata?,
    loadingMeta: Boolean,
    onBack: () -> Unit,
    onMangaClick: (Manga) -> Unit,
    onOpenChapterSources: (MangaChapterMeta) -> Unit,
    onRefresh: () -> Unit,
    onExtensionsClick: () -> Unit,
) {
    val side = MaterialTheme.nuvio.spacing.screenHorizontal
    val background = MaterialTheme.nuvio.colors.background
    val textColor = Color.White
    val secondaryColor = Color.White.copy(alpha = 0.68f)
    val cover = manga.coverImage.extraLarge ?: manga.coverImage.large
    val heroImage = manga.bannerImage ?: cover
    val description = remember(manga.id) { manga.description.orEmpty().toPlainText() }

    val volumes = remember(richMeta) { richMeta?.volumes.orEmpty() }
    val allChapters = remember(richMeta) { richMeta?.chapters.orEmpty() }
    val logoUrl = richMeta?.logoUrl?.takeIf { it.isNotBlank() }
    var logoLoadError by remember(manga.id, logoUrl) { mutableStateOf(false) }

    var chapterQuery by remember(manga.id) { mutableStateOf("") }
    var descending by remember(manga.id) { mutableStateOf(false) }
    var showGoToDialog by remember(manga.id) { mutableStateOf(false) }
    var goToInput by remember(manga.id) { mutableStateOf("") }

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

    val metaPieces = buildList {
        val volCount = manga.volumes ?: volumes.size.takeIf { it > 1 }
        if (volCount != null && volCount > 0) add("$volCount ${if (volCount == 1) "Volume" else "Volumes"}")
        val chCount = manga.chapters ?: allChapters.size.takeIf { it > 0 }
        if (chCount != null && chCount > 0) add("$chCount Ch.")
        manga.startDate?.year?.let { add(it.toString()) }
    }

    val writers = manga.staff?.edges.orEmpty()
        .filter { edge ->
            val role = edge.role.orEmpty()
            (role.startsWith("Story") || role.startsWith("Art")) && "Assistant" !in role
        }
        .mapNotNull { it.node.name.full }
        .distinct()

    val characters = manga.characters?.nodes.orEmpty()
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
    val showStickyTitle by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 280 }
    }
    val topPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val firstChapter = allChapters.firstOrNull() ?: MangaChapterMeta(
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

    MangaGlassBackdropContainer(
        background = {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().background(background),
                contentPadding = PaddingValues(bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Full-bleed hero with official title logo (matching DetailHero)
                item(key = "hero") {
                    Box(Modifier.fillMaxWidth().height(340.dp)) {
                        if (heroImage != null) {
                            AsyncImage(
                                model = heroImage,
                                contentDescription = manga.title.userPreferred,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                        Box(
                            Modifier.fillMaxSize().background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.2f),
                                        Color.Transparent,
                                        background.copy(alpha = 0.65f),
                                        background,
                                    ),
                                ),
                            ),
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = side, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (logoUrl != null && !logoLoadError) {
                                AsyncImage(
                                    model = logoUrl,
                                    contentDescription = manga.title.userPreferred,
                                    modifier = Modifier
                                        .fillMaxWidth(0.72f)
                                        .height(82.dp),
                                    alignment = Alignment.CenterStart,
                                    contentScale = ContentScale.Fit,
                                    onError = { logoLoadError = true },
                                )
                            } else {
                                Text(
                                    text = manga.title.userPreferred,
                                    style = MaterialTheme.typography.displaySmall,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    color = textColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }

                        if (ratings.isNotEmpty() || loadingMeta) {
                            MangaRatingsRow(ratings = ratings, loading = loadingMeta && ratings.size <= 1)
                        }
                    }
                }
            }

            // Genres + Writers + Description + Read button matching Screenshots 3 & 4
            item(key = "info-and-actions") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = side),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (manga.genres.isNotEmpty()) {
                        Text(
                            text = manga.genres.joinToString("  •  "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = secondaryColor,
                        )
                    }
                    if (writers.isNotEmpty()) {
                        Row {
                            Text(
                                text = "Author:  ",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = secondaryColor,
                            )
                            Text(
                                text = writers.joinToString(", "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = textColor,
                            )
                        }
                    }
                    if (description.isNotBlank()) {
                        ExpandableDescription(
                            text = description,
                            collapsedMaxLines = 3,
                            color = textColor.copy(alpha = 0.92f),
                        )
                    }

                    Spacer(Modifier.height(4.dp))

                    // Primary white pill "Read" button (replaces "Play")
                    Button(
                        onClick = { onOpenChapterSources(firstChapter) },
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
                        val label = if (firstChapter.volumeLabel != null) {
                            "Read ${firstChapter.volumeLabel} C${firstChapter.numberLabel}"
                        } else {
                            "Read Ch. ${firstChapter.numberLabel}"
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black,
                        )
                    }

                    // Circular frosted-glass action buttons matching Screenshot 3
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FrostedCircleButton(
                            icon = Icons.Rounded.Extension,
                            contentDescription = "Extensions",
                            size = 48.dp,
                            iconSize = 21.dp,
                            onClick = onExtensionsClick,
                        )
                        FrostedCircleButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "Refresh",
                            size = 48.dp,
                            iconSize = 21.dp,
                            onClick = onRefresh,
                        )
                    }
                }
            }

            // Characters row matching Screenshot 3 "Cast"
            if (characters.isNotEmpty()) {
                item(key = "cast") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Cast",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = textColor,
                            modifier = Modifier.padding(horizontal = side),
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = side),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(characters, key = { it.id }) { person ->
                                Column(
                                    modifier = Modifier.width(82.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    val imageUrl = person.image?.large
                                    val initials = person.name.full.orEmpty()
                                        .split(" ")
                                        .filter { it.isNotBlank() }
                                        .take(2)
                                        .joinToString("") { it.first().uppercase() }
                                        .ifBlank { "?" }
                                    Box(
                                        modifier = Modifier
                                            .size(72.dp)
                                            .frostedGlass(CircleShape, fill = MangaGlass.GlassFill, strongBorder = true),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (!imageUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = imageUrl,
                                                contentDescription = person.name.full,
                                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                                                contentScale = ContentScale.Crop,
                                            )
                                        } else {
                                            Text(
                                                text = initials,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = Color.White.copy(alpha = 0.85f),
                                            )
                                        }
                                    }
                                    Text(
                                        text = person.name.full.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = textColor,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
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

            // Chapter cards matching Screenshot 1 Episode cards
            if (filteredChapters.isEmpty() && loadingMeta) {
                item(key = "chapters-loading") {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White)
                    }
                }
            } else {
                items(
                    items = filteredChapters,
                    key = { "ch-${it.id}-${it.volumeKey}-${it.numberLabel}" },
                ) { chapter ->
                    MangaChapterCard(
                        chapter = chapter,
                        fallbackCover = cover,
                        modifier = Modifier.padding(horizontal = side),
                        onClick = { onOpenChapterSources(chapter) },
                    )
                }
            }

            // Manga Details key-value section matching Screenshot 2 "Movie Details"
            val factRows = buildList {
                manga.status?.takeIf { it.isNotBlank() }?.let { add("Status" to it.toLabel()) }
                manga.startDate?.year?.let { add("Release Year" to it.toString()) }
                manga.format?.takeIf { it.isNotBlank() }?.let { add("Format" to it.toLabel()) }
                val chTotal = manga.chapters ?: allChapters.size.takeIf { it > 0 }
                chTotal?.let { add("Chapters" to it.toString()) }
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

            // Related & Recommended rails using NuvioPosterCard (inherits Depth Effect)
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
                                        onClick = { onMangaClick(it) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        },
        overlay = {
            // Sticky top bar appearing smoothly on scroll with real liquid glass
            AnimatedVisibility(
                visible = showStickyTitle,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .frostedGlass(
                            shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                            fill = MangaGlass.GlassFillStrong,
                            strongBorder = false,
                            blurRadius = 18.dp,
                        )
                        .padding(top = topPadding)
                        .height(56.dp)
                        .padding(horizontal = 56.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = manga.title.userPreferred,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            FrostedBackButton(
                onClick = onBack,
                modifier = Modifier
                    .padding(top = topPadding)
                    .padding(12.dp),
            )
        },
    )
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
internal fun MangaChapterCard(
    chapter: MangaChapterMeta,
    fallbackCover: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    val thumbUrl = chapter.thumbnailUrl?.takeIf { it.isNotBlank() } ?: fallbackCover?.takeIf { it.isNotBlank() }
    val badgeText = listOfNotNull(chapter.volumeLabel, "CH ${chapter.numberLabel}").joinToString(" ")
    Row(
        modifier = modifier
            .fillMaxWidth()
            .frostedGlass(shape = shape, fill = MangaGlass.GlassFill)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Episode-style chapter image thumbnail
        Box(
            modifier = Modifier
                .width(108.dp)
                .height(68.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
        ) {
            if (thumbUrl != null) {
                AsyncImage(
                    model = thumbUrl,
                    contentDescription = chapter.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)),
                        ),
                    ),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Text(
                    text = badgeText,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = chapter.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                chapter.releaseDate?.takeIf { it.isNotBlank() }?.let { date ->
                    Text(
                        text = date,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.60f),
                        maxLines = 1,
                    )
                }
                chapter.rating?.let { MangaRatingBadge(it) }
            }
            if (!chapter.description.isNullOrBlank()) {
                Text(
                    text = chapter.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.70f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Box(
            modifier = Modifier
                .size(34.dp)
                .frostedGlass(CircleShape, fill = MangaGlass.GlassFillSubtle, blurRadius = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                contentDescription = "Read",
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.size(16.dp),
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
