package com.nuvio.app.features.manga

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import com.nuvio.app.core.ui.DisintegrationRequest
import com.nuvio.app.core.ui.NuvioDropdownChip
import com.nuvio.app.core.ui.NuvioDropdownOption
import com.nuvio.app.core.ui.NuvioPosterCard
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioSafeBottomPadding
import com.nuvio.app.core.ui.rememberPosterCardStyleUiState
import com.nuvio.app.features.details.MetaExternalRating
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.components.HomeContinueWatchingSection
import com.nuvio.app.features.home.components.HomeContinueWatchingSectionBottomPadding
import com.nuvio.app.features.home.components.HomeHeroSection
import com.nuvio.app.features.home.components.homeSectionHorizontalPaddingForWidth
import com.nuvio.app.features.home.components.rememberContinueWatchingLayout
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesRepository
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
    onMangaLongClick: (Manga) -> Unit = {},
    onExtensionsClick: () -> Unit = {},
    onContinueWatchingClick: ((ContinueWatchingItem) -> Unit)? = null,
    onContinueWatchingLongPress: ((ContinueWatchingItem) -> Unit)? = null,
    continueWatchingDisintegrationRequest: DisintegrationRequest<String>? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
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
    var searchResults by remember { mutableStateOf<List<Manga>>(emptyList()) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchFailed by remember { mutableStateOf(false) }
    var heroLogos by remember { mutableStateOf<Map<Int, String?>>(MangaMetadataService.cachedHeroLogos()) }
    var didSnapHeroToTop by remember { mutableStateOf(false) }

    val homeSettings by HomeCatalogSettingsRepository.uiState.collectAsState()
    val continueWatchingPreferences by ContinueWatchingPreferencesRepository.uiState.collectAsState()
    val mangaProgressMap by MangaProgressRepository.state.collectAsState()
    val watchProgressUiState by WatchProgressRepository.uiState.collectAsState()
    val continueWatchingItems = remember(mangaProgressMap) {
        MangaProgressRepository.toContinueWatchingItems(mangaProgressMap)
    }
    val continueWatchingListState = rememberLazyListState()
    val listState = rememberLazyListState()
    val isFiltering = genre != null || originFilter.isNotBlank() || sortFilter != "POPULARITY_DESC"

    LaunchedEffect(Unit) {
        HomeCatalogSettingsRepository.ensureLoaded()
        ContinueWatchingPreferencesRepository.ensureLoaded()
        MangaProgressRepository.ensureLoaded()
    }

    // Load Manga home rows progressively for fast initial render
    LaunchedEffect(retry) {
        failed = false
        try {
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
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (rows.isEmpty()) failed = true
        }
        loading = false
    }

    // Load dedicated search/filter grid results
    LaunchedEffect(searchOpen, query, genre, originFilter, sortFilter, retry) {
        if (!searchOpen && !isFiltering) return@LaunchedEffect
        searchFailed = false
        if (query.isBlank() && !isFiltering && rows.isNotEmpty()) {
            searchResults = rows.flatMap { it.second }.distinctBy { it.id }
            searchLoading = false
            return@LaunchedEffect
        }
        try {
            searchLoading = true
            if (query.isNotBlank()) delay(300)
            searchResults = MangaRepository.search(
                query = query,
                genre = genre,
                sort = sortFilter,
                countryOfOrigin = originFilter.ifBlank { null },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            searchFailed = true
        }
        searchLoading = false
    }

    val featuredHeroManga = remember(rows) {
        val pool = rows.flatMap { it.second }.distinctBy { it.id }
        val withBanner = pool.filter { !it.bannerImage.isNullOrBlank() }
        val chosen = if (withBanner.size >= 4) withBanner else pool
        chosen.take(MANGA_HERO_LIMIT)
    }

    // Resolve official title logos concurrently in the background without blocking hero rendering
    LaunchedEffect(featuredHeroManga) {
        if (featuredHeroManga.isEmpty()) return@LaunchedEffect
        val missing = featuredHeroManga.filter { !heroLogos.containsKey(it.id) }
        if (missing.isEmpty()) return@LaunchedEffect
        coroutineScope {
            missing.map { item ->
                async {
                    item.id to MangaMetadataService.fetchHeroLogoUrl(item)
                }
            }.awaitAll().toMap().let { resolved ->
                if (resolved.isNotEmpty()) {
                    heroLogos = heroLogos + resolved
                }
            }
        }
    }

    val heroMangaById = remember(featuredHeroManga) {
        featuredHeroManga.associateBy { it.id.toString() }
    }
    val heroPreviews = remember(featuredHeroManga, heroLogos) {
        featuredHeroManga.map { it.toHeroMetaPreview(heroLogos[it.id]) }
    }

    // Ensure the Manga tab always opens right at the top showing the Hero Banner immediately
    LaunchedEffect(heroPreviews.isNotEmpty(), searchOpen) {
        if (heroPreviews.isNotEmpty() && !searchOpen && !didSnapHeroToTop) {
            listState.scrollToItem(0)
            didSnapHeroToTop = true
        }
    }

    val genreOptions = remember {
        buildList {
            add(NuvioDropdownOption(key = "", label = "All Genres"))
            addAll(Genres.map { NuvioDropdownOption(key = it, label = it) })
        }
    }

    val side = MaterialTheme.nuvio.spacing.screenHorizontal
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    if (searchOpen) {
        PlatformBackHandler(enabled = true) {
            query = ""
            searchOpen = false
        }
        MangaDedicatedSearchView(
            modifier = modifier,
            query = query,
            onQueryChange = { query = it },
            originFilter = originFilter,
            onOriginFilterChange = { originFilter = it },
            sortFilter = sortFilter,
            onSortFilterChange = { sortFilter = it },
            genre = genre,
            onGenreChange = { genre = it },
            genreOptions = genreOptions,
            results = searchResults,
            loading = searchLoading,
            failed = searchFailed,
            onRetry = { retry++ },
            onClose = {
                query = ""
                searchOpen = false
            },
            onMangaClick = onMangaClick,
            onMangaLongClick = onMangaLongClick,
        )
        return
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val viewportHeight = maxHeight
        val sectionPadding = homeSectionHorizontalPaddingForWidth(maxWidth.value)
        val posterCardStyle = rememberPosterCardStyleUiState()
        val continueWatchingLayout = rememberContinueWatchingLayout(maxWidth.value, posterCardStyle)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = if (heroPreviews.isNotEmpty()) 0.dp else statusBarTop + 12.dp,
                bottom = nuvioSafeBottomPadding(100.dp),
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (heroPreviews.isNotEmpty()) {
                item(key = "manga-hero", contentType = "hero") {
                    HomeHeroSection(
                        items = heroPreviews,
                        viewportHeight = viewportHeight * 1.18f,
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

            if (continueWatchingPreferences.isVisible && continueWatchingItems.isNotEmpty()) {
                item(key = "manga-continue-watching", contentType = "continue-watching") {
                    HomeContinueWatchingSection(
                        items = continueWatchingItems,
                        dataSourceKey = watchProgressUiState.source,
                        style = continueWatchingPreferences.style,
                        useEpisodeThumbnails = continueWatchingPreferences.useEpisodeThumbnails,
                        blurNextUp = continueWatchingPreferences.blurNextUp,
                        modifier = Modifier.padding(bottom = HomeContinueWatchingSectionBottomPadding),
                        sectionPadding = sectionPadding,
                        layout = continueWatchingLayout,
                        listState = continueWatchingListState,
                        onItemClick = onContinueWatchingClick,
                        onItemLongPress = onContinueWatchingLongPress,
                        disintegrationRequest = continueWatchingDisintegrationRequest,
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
                                imageUrl = item.coverImage.extraLarge ?: item.coverImage.large,
                                detailLine = item.startDate?.year?.toString(),
                                onClick = { onMangaClick(item) },
                                onLongClick = { onMangaLongClick(item) },
                            )
                        }
                    }
                }
            }
        }

        // Clean white-only search icon overlaid at the top-right corner of the Hero Banner
        IconButton(
            onClick = { searchOpen = true },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = statusBarTop + 6.dp, end = 8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "Search manga",
                tint = Color.White,
            )
        }
    }
}

@Composable
private fun MangaDedicatedSearchView(
    modifier: Modifier,
    query: String,
    onQueryChange: (String) -> Unit,
    originFilter: String,
    onOriginFilterChange: (String) -> Unit,
    sortFilter: String,
    onSortFilterChange: (String) -> Unit,
    genre: String?,
    onGenreChange: (String?) -> Unit,
    genreOptions: List<NuvioDropdownOption>,
    results: List<Manga>,
    loading: Boolean,
    failed: Boolean,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    onMangaClick: (Manga) -> Unit,
    onMangaLongClick: (Manga) -> Unit = {},
) {
    val side = MaterialTheme.nuvio.spacing.screenHorizontal
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val typeLabel = TypeOptions.firstOrNull { it.key == originFilter }?.label ?: "All Manga"

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.nuvio.colors.background),
        contentPadding = PaddingValues(
            start = side,
            end = side,
            top = statusBarTop + 12.dp,
            bottom = nuvioSafeBottomPadding(100.dp),
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "search-header", span = { GridItemSpan(3) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Search",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close search",
                        tint = Color.White,
                    )
                }
            }
        }

        item(key = "search-input", span = { GridItemSpan(3) }) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                placeholder = { Text("Search manga, manhwa...", color = Color.White.copy(alpha = 0.50f)) },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.65f))
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { onQueryChange("") }) {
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

        item(key = "search-filters", span = { GridItemSpan(3) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NuvioDropdownChip(
                        title = "Select Type",
                        label = typeLabel,
                        selectedKey = originFilter,
                        options = TypeOptions,
                        onSelected = { onOriginFilterChange(it.key) },
                    )
                    NuvioDropdownChip(
                        title = "Select Catalog",
                        label = SortOptions.firstOrNull { it.key == sortFilter }?.label ?: "Popular",
                        selectedKey = sortFilter,
                        options = SortOptions,
                        onSelected = { onSortFilterChange(it.key) },
                    )
                    NuvioDropdownChip(
                        title = "Select Genre",
                        label = genre ?: "All Genres",
                        selectedKey = genre ?: "",
                        options = genreOptions,
                        onSelected = { option -> onGenreChange(option.key.ifBlank { null }) },
                    )
                }
                Text(
                    text = "AniList • $typeLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.65f),
                )
            }
        }

        if (loading) {
            item(key = "search-loading", span = { GridItemSpan(3) }) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White)
                }
            }
        } else if (failed) {
            item(key = "search-failed", span = { GridItemSpan(3) }) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    FrostedFilterPill(
                        label = "Couldn't load results • Retry",
                        selected = false,
                        onClick = onRetry,
                    )
                }
            }
        } else if (results.isEmpty()) {
            item(key = "search-empty", span = { GridItemSpan(3) }) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No manga found",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                }
            }
        } else {
            items(results, key = { "grid-${it.id}" }, contentType = { "poster-grid" }) { item ->
                NuvioPosterCard(
                    title = item.title.userPreferred,
                    imageUrl = item.coverImage.extraLarge ?: item.coverImage.large,
                    detailLine = item.startDate?.year?.toString(),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onMangaClick(item) },
                    onLongClick = { onMangaLongClick(item) },
                )
            }
        }
    }
}

internal fun Manga.toHeroMetaPreview(logoUrl: String? = null): MetaPreview {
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
        logo = logoUrl,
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
