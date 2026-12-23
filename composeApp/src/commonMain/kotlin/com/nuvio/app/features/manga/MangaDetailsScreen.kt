package com.nuvio.app.features.manga

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.NuvioBackButton
import com.nuvio.app.core.ui.NuvioPosterCard
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.details.components.DetailSection
import com.nuvio.app.features.details.components.ExpandableDescription
import kotlinx.coroutines.CancellationException

@Composable
fun MangaDetailsScreen(mangaId: Int, onBack: () -> Unit, onMangaClick: (Manga) -> Unit) {
    var retry by remember(mangaId) { mutableStateOf(0) }
    var manga by remember(mangaId) { mutableStateOf<MangaDetails?>(null) }
    var failed by remember(mangaId) { mutableStateOf(false) }

    LaunchedEffect(mangaId, retry) {
        failed = false
        try {
            manga = MangaRepository.details(mangaId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background)) {
        val details = manga
        if (details == null) {
            Box(Modifier.align(Alignment.Center)) {
                if (failed) {
                    TextButton(onClick = { retry++ }) { Text("Couldn't load manga. Retry") }
                } else {
                    CircularProgressIndicator()
                }
            }
        } else {
            MangaDetailsContent(details, onMangaClick)
        }
        NuvioBackButton(
            onClick = onBack,
            modifier = Modifier
                .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
                .padding(12.dp),
        )
    }
}

@Composable
private fun MangaDetailsContent(manga: MangaDetails, onMangaClick: (Manga) -> Unit) {
    val side = MaterialTheme.nuvio.spacing.screenHorizontal
    val background = MaterialTheme.nuvio.colors.background
    val textColor = MaterialTheme.colorScheme.onBackground
    val cover = manga.coverImage.extraLarge ?: manga.coverImage.large
    val description = remember(manga.id) { manga.description.orEmpty().toPlainText() }
    val info = listOfNotNull(
        manga.format?.toLabel(),
        manga.startDate?.year?.toString(),
        manga.status?.toLabel(),
        manga.averageScore?.let { "★ ${it / 10}.${it % 10}" },
    ).joinToString("  •  ")
    val facts = listOfNotNull(
        manga.chapters?.let { "Chapters: $it" },
        manga.volumes?.let { "Volumes: $it" },
    ) + manga.staff?.edges.orEmpty()
        .filter { edge ->
            val role = edge.role.orEmpty()
            (role.startsWith("Story") || role.startsWith("Art")) && "Assistant" !in role
        }
        .mapNotNull { edge -> edge.node.name.full?.let { "${edge.role}: $it" } }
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

    NuvioScreen(horizontalPadding = 0.dp, topPadding = 0.dp) {
        item(key = "hero") {
            Box(Modifier.fillMaxWidth().height(380.dp)) {
                AsyncImage(
                    model = manga.bannerImage ?: cover,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(listOf(Color.Transparent, background.copy(alpha = 0.55f), background)),
                    ),
                )
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = side),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NuvioPosterCard(title = manga.title.userPreferred, imageUrl = cover, showTitleBelow = false)
                    Text(
                        manga.title.userPreferred,
                        style = MaterialTheme.typography.headlineSmall,
                        color = textColor,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(info, style = MaterialTheme.typography.bodyMedium, color = textColor)
                }
            }
        }
        if (manga.genres.isNotEmpty()) {
            item(key = "genres") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = side),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(manga.genres) { SuggestionChip(onClick = {}, label = { Text(it) }) }
                }
            }
        }
        if (description.isNotBlank()) {
            item(key = "description") {
                ExpandableDescription(
                    text = description,
                    collapsedMaxLines = 5,
                    modifier = Modifier.padding(horizontal = side),
                    color = textColor,
                )
            }
        }
        if (facts.isNotEmpty()) {
            item(key = "facts") {
                DetailSection(title = "Details", modifier = Modifier.padding(horizontal = side)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        facts.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = textColor) }
                    }
                }
            }
        }
        if (characters.isNotEmpty()) {
            item(key = "characters") {
                DetailSection(title = "Characters", modifier = Modifier.padding(horizontal = side)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(characters) { person ->
                            Column(Modifier.width(84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                AsyncImage(
                                    model = person.image?.large,
                                    contentDescription = person.name.full,
                                    modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(CircleShape),
                                    contentScale = ContentScale.Crop,
                                )
                                Text(
                                    person.name.full.orEmpty(),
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
        listOf("Related" to related, "Recommended" to recommended).forEach { (title, list) ->
            if (list.isNotEmpty()) {
                item(key = title) {
                    DetailSection(title = title, modifier = Modifier.padding(horizontal = side)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
