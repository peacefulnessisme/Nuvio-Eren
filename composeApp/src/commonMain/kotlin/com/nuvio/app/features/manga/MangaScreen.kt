package com.nuvio.app.features.manga

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioPosterCard
import com.nuvio.app.core.ui.NuvioScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private val Genres = listOf(
    "Action", "Adventure", "Comedy", "Drama", "Fantasy", "Horror", "Mystery",
    "Romance", "Sci-Fi", "Slice of Life", "Sports", "Supernatural", "Thriller",
)

private val Sections = listOf(
    "trending" to "Trending Manga",
    "popular" to "Popular Manga",
    "updated" to "Recently Updated",
    "latest" to "Latest Releases",
)

@Composable
fun MangaScreen(modifier: Modifier = Modifier, onMangaClick: (Manga) -> Unit = {}, onExtensionsClick: () -> Unit = {}) {
    var showSources by rememberSaveable { mutableStateOf(false) }
    if (showSources) {
        MangaSourcesScreen(onBack = { showSources = false }, modifier = modifier)
        return
    }
    var query by rememberSaveable { mutableStateOf("") }
    var genre by rememberSaveable { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf<List<Pair<String, List<Manga>>>>(emptyList()) }

    LaunchedEffect(query, genre, retry) {
        loading = true
        failed = false
        rows = emptyList()
        try {
            rows = if (query.isBlank() && genre == null) {
                val home = MangaRepository.home()
                Sections.map { (key, title) -> title to home[key].orEmpty() }
            } else {
                delay(400)
                listOf("Results" to MangaRepository.search(query, genre))
            }.filter { it.second.isNotEmpty() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
        loading = false
    }

    NuvioScreen(modifier = modifier) {
        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Search manga") },
            )
        }
        item(key = "extensions") {
            Row {
                TextButton(onClick = onExtensionsClick) { Text("Extensions") }
                TextButton(onClick = { showSources = true }) { Text("Sources") }
            }
        }
        item(key = "genres") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Genres) { name ->
                    FilterChip(
                        selected = genre == name,
                        onClick = { genre = if (genre == name) null else name },
                        label = { Text(name) },
                    )
                }
            }
        }
        if (loading || failed || rows.isEmpty()) {
            item(key = "status") {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    when {
                        loading -> CircularProgressIndicator()
                        failed -> TextButton(onClick = { retry++ }) { Text("Couldn't load manga. Retry") }
                        else -> Text("No manga found", color = MaterialTheme.colorScheme.onBackground)
                    }
                }
            }
        }
        rows.forEach { (title, manga) ->
            item(key = "title-$title") {
                Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
            }
            item(key = "row-$title") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(manga, key = { it.id }) {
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
