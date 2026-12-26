package com.nuvio.app.features.manga

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.TextButton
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
import com.nuvio.app.core.ui.NuvioPosterCard
import com.nuvio.app.core.ui.NuvioScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private val Genres = listOf(
    "Action", "Adventure", "Comedy", "Drama", "Fantasy", "Horror", "Mystery",
    "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports", "Supernatural", "Thriller",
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

    LaunchedEffect(query, genre, retry) {
        failed = false
        try {
            if (query.isBlank() && genre == null) {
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
                rows = listOf("Results" to MangaRepository.search(query, genre))
                    .filter { it.second.isNotEmpty() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (rows.isEmpty()) failed = true
        }
        loading = false
    }

    NuvioScreen(modifier = modifier) {
        // Header matching Discover / Search screenshots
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

        // Expandable frosted glass search pill matching Screenshot 4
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

        // Frosted genre filter pills
        item(key = "genres", contentType = "genres") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                item(key = "genre-all") {
                    FrostedFilterPill(
                        label = "All Genres",
                        selected = genre == null,
                        onClick = { genre = null },
                    )
                }
                items(Genres, key = { "genre-$it" }) { name ->
                    FrostedFilterPill(
                        label = name,
                        selected = genre == name,
                        onClick = { genre = if (genre == name) null else name },
                    )
                }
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
                            onClick = { onMangaClick(item) },
                        )
                    }
                }
            }
        }
    }
}
