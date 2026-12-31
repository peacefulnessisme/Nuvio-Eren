package com.nuvio.app.features.manga

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import com.nuvio.app.core.ui.NuvioScreen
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

    val isFiltering = query.isNotBlank() || genre != null || originFilter.isNotBlank() || sortFilter != "POPULARITY_DESC"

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

    val genreOptions = remember {
        buildList {
            add(NuvioDropdownOption(key = "", label = "All Genres"))
            addAll(Genres.map { NuvioDropdownOption(key = it, label = it) })
        }
    }

    NuvioScreen(modifier = modifier) {
        // Header matching Discover / Search
        item(key = "header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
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
                    modifier = Modifier.fillMaxWidth(),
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
                    .horizontalScroll(rememberScrollState()),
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
                        else -> FrostedCard {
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
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            item(key = "row-$title", contentType = "section-row") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
