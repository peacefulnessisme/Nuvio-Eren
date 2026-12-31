package com.nuvio.app.features.manga

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioDropdownChip
import com.nuvio.app.core.ui.NuvioDropdownOption
import com.nuvio.app.core.ui.NuvioPosterCard
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioSafeBottomPadding
import com.nuvio.app.features.details.MetaExternalRating
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.components.HomeHeroSection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private val Genres = listOf(
    "Action", "Adventure", "Comedy", "Drama", "Fantasy", "Horror", "Mystery",
    "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports", "Supernatural", "Thriller",
)

private val TypeOptions = listOf(
    NuvioDropdownOption(key = "", label = "All Manga"),
    NuvioDropdownOption(key = "JP", label = "Manga"),
    NuvioDropdownOption(key = "KR", label = "Manhwa"),
    NuvioDropdownOption(key = "CN", label = "Manhua"),
)

private val SortOptions = listOf(
    NuvioDropdownOption(key = "POPULARITY_DESC", label = "Popular"),
    NuvioDropdownOption(key = "TRENDING_DESC", label = "Trending"),
    NuvioDropdownOption(key = "SCORE_DESC", label = "Top Rated"),
    NuvioDropdownOption(key = "FAVOURITES_DESC", label = "Most Favorited"),
    NuvioDropdownOption(key = "UPDATED_AT_DESC", label = "Recently Updated"),
    NuvioDropdownOption(key = "START_DATE_DESC", label = "Latest Releases"),
)

private const val MANGA_HERO_LIMIT = 10

@Composable
fun MangaScreen(
    modifier: Modifier = Modifier,
    onMangaClick: (Manga) -> Unit = {},
    onExtensionsClick: () -> Unit = {},
) {
    var query by rememberSaveable { mutableStateOf("") }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var genre by rememberSaveable { mutableStateOf<String?>(null) }
    var originFilter by rememberSaveable { mutableStateOf("") }
    var sortFilter by rememberSaveable { mutableStateOf("POPULARITY_DESC") }
    var retry by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(MangaRepository.cachedHome().isEmpty()) }
    var failed by remember { mutableStateOf(false) }
    var rows by remember {
        mutableStateOf<List<Pair<String, List<Manga>>>>(
            MangaRepository.cachedHome().let { cached ->
                MangaRepository.Catalogs.mapNotNull { cat ->
                    cached[cat.key]?.takeIf { it.isNotEmpty() }?.let { cat.title to it }
                }
            },
        )
    }

    val homeSettings by HomeCatalogSettingsRepository.uiState.collectAsState()
    val listState = rememberLazyListState()
    val isFiltering = query.isNotBlank() || genre != null || originFilter.isNotBlank() || sortFilter != "POPULARITY_DESC"

    LaunchedEffect(Unit) {
        HomeCatalogSettingsRepository.ensureLoaded()
    }

    LaunchedEffect(query, genre, originFilter, sortFilter, retry) {
        failed = false
        try {
            if (!isFiltering) {
                if (rows.isEmpty()) loading = true
                MangaRepository.homeProgressive { homeMap ->
                    val nextRows = MangaRepository.Catalogs.mapNotNull { cat ->
                        homeMap[cat.key]?.takeIf { it.isNotEmpty() }?.let { cat.title to it }
                    }
                    if (nextRows.isNotEmpty()) {
                        rows = nextRows
                        loading = false
                    }
                }
            } else {
                loading = true
                rows = emptyList()
                delay(350)
                rows = listOf(
                    "Results" to MangaRepository.search(
                        query = query,
                        genre = genre,
                        sort = sortFilter,
                        countryOfOrigin = originFilter.ifBlank { null },
                    ),
                ).filter { it.second.isNotEmpty() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (rows.isEmpty()) failed = true
        }
        loading = false
    }

    val featuredHeroManga = remember(rows, isFiltering) {
        if (isFiltering) {
            emptyList()
        } else {
            val pool = rows.flatMap { it.second }.distinctBy { it.id }
            val withBanner = pool.filter { !it.bannerImage.isNullOrBlank() }
            val chosen = if (withBanner.size >= 4) withBanner else pool
            chosen.take(MANGA_HERO_LIMIT)
        }
    }
    val heroMangaById = remember(featuredHeroManga) {
        featuredHeroManga.associateBy { it.id.toString() }
    }
    val heroPreviews = remember(featuredHeroManga) {
        featuredHeroManga.map { it.toHeroMetaPreview() }
    }

    val genreOptions = remember {
        buildList {
            add(NuvioDropdownOption(key = "", label = "All Genres"))
            addAll(Genres.map { NuvioDropdownOption(key = it, label = it) })
        }
    }

    val side = MaterialTheme.nuvio.spacing.screenHorizontal
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val viewportHeight = maxHeight
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = if (heroPreviews.isNotEmpty()) 0.dp else statusBarTop + 12.dp,
                bottom = nuvioSafeBottomPadding(100.dp),
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Dynamic Hero Banner reusing Nuvio's existing HomeHeroSection carousel
            if (heroPreviews.isNotEmpty()) {
                item(key = "manga-hero", contentType = "hero") {
                    HomeHeroSection(
                        items = heroPreviews,
                        viewportHeight = viewportHeight,
                        heroStyle = homeSettings.heroStyle,
                        listState = listState,
                        trailerPlaybackEnabled = false,
                        showImdbRating = false,
                        showMdbListRatings = true,
                        onItemClick = { preview ->
                            heroMangaById[preview.id]?.let(onMangaClick)
                        },
                    )
                }
            }

            // Header matching Discover / Search
            item(key = "header", contentType = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = side)
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (searchExpanded) "Search" else "Manga",
                        style = MaterialTheme.typography.headlineLarge,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    FrostedCircleButton(
                        icon = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = if (searchExpanded) "Close search" else "Search manga",
                        size = 42.dp,
                        iconSize = 20.dp,
                        onClick = {
                            if (searchExpanded) {
                                query = ""
                                searchExpanded = false
                            } else {
                                searchExpanded = true
                            }
                        },
                    )
                }
            }

            // Expandable search bar matching Nuvio Search styling
            item(key = "search", contentType = "search") {
                AnimatedVisibility(
                    visible = searchExpanded || query.isNotBlank(),
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = side),
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        placeholder = { Text("Search manga, manhwa...", color = Color.White.copy(alpha = 0.50f)) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.65f))
                        },
                        trailingIcon = if (query.isNotEmpty()) {
                            {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = Color.White.copy(alpha = 0.72f))
                                }
                            }
                        } else {
                            null
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.White.copy(alpha = 0.85f),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedContainerColor = MangaGlass.GlassFill,
                            unfocusedContainerColor = MangaGlass.GlassFill,
                            cursorColor = Color.White,
                        ),
                    )
                }
            }

            // Dropdown filter row identical to Movies & TV Shows DiscoverFilterRow
            item(key = "filters", contentType = "filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = side),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NuvioDropdownChip(
                        title = "Select Type",
                        label = TypeOptions.firstOrNull { it.key == originFilter }?.label ?: "All Manga",
                        selectedKey = originFilter,
                        options = TypeOptions,
                        onSelected = { originFilter = it.key },
                    )
                    NuvioDropdownChip(
                        title = "Select Catalog",
                        label = SortOptions.firstOrNull { it.key == sortFilter }?.label ?: "Popular",
                        selectedKey = sortFilter,
                        options = SortOptions,
                        onSelected = { sortFilter = it.key },
                    )
                    NuvioDropdownChip(
                        title = "Select Genre",
                        label = genre ?: "All Genres",
                        selectedKey = genre ?: "",
                        options = genreOptions,
                        onSelected = { option -> genre = option.key.ifBlank { null } },
                    )
                }
            }

            if ((loading && rows.isEmpty()) || failed || (rows.isEmpty() && !loading)) {
                item(key = "status", contentType = "status") {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        when {
                            loading -> CircularProgressIndicator(color = Color.White)
                            failed -> FrostedFilterPill(
                                label = "Couldn't load manga • Retry",
                                selected = false,
                                onClick = { retry++ },
                            )
                            else -> FrostedCard(modifier = Modifier.padding(horizontal = side)) {
                                Text(
                                    text = "No manga found",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.8f),
                                    modifier = Modifier.padding(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            rows.forEach { (title, manga) ->
                item(key = "title-$title", contentType = "section-title") {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = side).padding(top = 6.dp),
                    )
                }
                item(key = "row-$title", contentType = "section-row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = side),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(manga, key = { "${title}-${it.id}" }, contentType = { "poster" }) { item ->
                            NuvioPosterCard(
                                title = item.title.userPreferred,
                                imageUrl = item.coverImage.large ?: item.coverImage.extraLarge,
                                detailLine = item.startDate?.year?.toString(),
                                onClick = { onMangaClick(item) },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun Manga.toHeroMetaPreview(): MetaPreview {
    val displayTitle = title.english?.takeIf { it.isNotBlank() }
        ?: title.userPreferred.takeIf { it.isNotBlank() }
        ?: title.romaji.orEmpty()
    val heroStatus = when (status?.uppercase()) {
        "RELEASING" -> "Ongoing"
        "FINISHED" -> "Completed"
        "NOT_YET_RELEASED" -> "Upcoming"
        "HIATUS" -> "Hiatus"
        "CANCELLED" -> "Cancelled"
        else -> status
    }
    val realRatings = buildList {
        averageScore?.takeIf { it > 0 }?.let { score ->
            add(MetaExternalRating(source = "anilist", value = score.toDouble()))
        }
    }
    return MetaPreview(
        id = id.toString(),
        type = "manga",
        name = displayTitle,
        poster = coverImage.extraLarge ?: coverImage.large,
        banner = bannerImage ?: coverImage.extraLarge ?: coverImage.large,
        description = description?.toHeroPlainText()?.takeIf { it.isNotBlank() },
        releaseInfo = startDate?.year?.toString(),
        genres = genres,
        status = heroStatus,
        externalRatings = realRatings,
    )
}

private fun String.toHeroPlainText(): String =
    replace(Regex("\\s*<br\\s*/?>\\s*", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("<[^>]+>"), "")
        .replace("&quot;", "\"")
        .replace("&#039;", "'")
        .replace("&mdash;", "—")
        .replace("&amp;", "&")
        .replace(Regex("\\s+"), " ")
        .trim()
