package com.nuvio.app.features.manga

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
    "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports", "Supernatural", "Thriller",
)

@Composable
fun MangaScreen(
    modifier: Modifier = Modifier,
    onMangaClick: (Manga) -> Unit = {},
    onExtensionsClick: () -> Unit = {},
) {
    var query by rememberSaveable { mutableStateOf("") }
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
        item(key = "search", contentType = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Search manga") },
            )
        }
        item(key = "genres", contentType = "genres") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Genres, key = { "genre-$it" }) { name ->
                    FilterChip(
                        selected = genre == name,
                        onClick = { genre = if (genre == name) null else name },
                        label = { Text(name) },
                    )
                }
            }
        }
        if ((loading && rows.isEmpty()) || failed || (rows.isEmpty() && !loading)) {
            item(key = "status", contentType = "status") {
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
            item(key = "title-$title", contentType = "section-title") {
                Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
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
