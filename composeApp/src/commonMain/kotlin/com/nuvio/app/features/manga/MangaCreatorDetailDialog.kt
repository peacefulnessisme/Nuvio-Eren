package com.nuvio.app.features.manga

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.NuvioPosterCard
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioSafeBottomPadding
import com.nuvio.app.features.details.MetaPerson
import com.nuvio.app.features.details.components.ExpandableDescription
import kotlinx.coroutines.CancellationException

/**
 * Full-screen Creator / Staff detail page matching Nuvio's PersonDetailScreen design:
 * circular photo, name, birth/age/hometown/known-for metadata, bio, and horizontal
 * Popular, Latest, and Top Rated manga catalogs fetched from AniList GraphQL.
 */
@Composable
internal fun MangaCreatorDetailDialog(
    person: MetaPerson,
    onDismiss: () -> Unit,
    onMangaClick: (Manga) -> Unit,
) {
    val side = MaterialTheme.nuvio.spacing.screenHorizontal
    val background = MaterialTheme.colorScheme.background
    val accent = MaterialTheme.colorScheme.primary
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    var loading by remember(person.name) { mutableStateOf(true) }
    var profile by remember(person.name) { mutableStateOf<MangaStaffProfile?>(null) }

    LaunchedEffect(person.name) {
        loading = true
        profile = try {
            MangaRepository.staffProfile(person.name)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        loading = false
    }

    val displayName = profile?.name ?: person.name
    val photoUrl = profile?.imageUrl ?: person.photo
    val bio = remember(profile?.description) { profile?.description?.toCreatorPlainText()?.takeIf { it.isNotBlank() } }
    val birthLine = remember(profile) {
        val p = profile ?: return@remember null
        val monthNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val date = when {
            p.birthYear != null && p.birthMonth in 1..12 && p.birthDay != null ->
                "${monthNames[p.birthMonth!! - 1]} ${p.birthDay}, ${p.birthYear}"
            p.birthYear != null -> "${p.birthYear}"
            else -> null
        }
        when {
            date != null && p.age != null -> "Born $date (age ${p.age})"
            date != null -> "Born $date"
            p.age != null -> "Age ${p.age}"
            else -> null
        }
    }
    val knownFor = profile?.occupations?.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: person.role

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(background),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to accent.copy(alpha = 0.16f),
                            0.25f to accent.copy(alpha = 0.05f),
                            0.5f to Color.Transparent,
                        ),
                    ),
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = topInset + 48.dp,
                    bottom = nuvioSafeBottomPadding(32.dp),
                ),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                item(key = "hero") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = side),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (!photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = photoUrl,
                                contentDescription = displayName,
                                modifier = Modifier
                                    .size(148.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.08f)),
                                contentScale = ContentScale.Crop,
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(148.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = displayName.take(2).uppercase(),
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White.copy(alpha = 0.72f),
                                )
                            }
                        }

                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            birthLine?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.72f),
                                )
                            }
                            profile?.homeTown?.takeIf { it.isNotBlank() }?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.72f),
                                )
                            }
                            knownFor?.takeIf { it.isNotBlank() }?.let {
                                Text(
                                    text = "Known for: $it",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.72f),
                                )
                            }
                        }

                        if (!bio.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            ExpandableDescription(
                                text = bio,
                                collapsedMaxLines = 5,
                                color = Color.White.copy(alpha = 0.85f),
                            )
                        }
                    }
                }

                if (loading) {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = Color.White)
                        }
                    }
                } else {
                    val catalogs = listOf(
                        "Popular" to profile?.popularManga.orEmpty(),
                        "Latest" to profile?.latestManga.orEmpty(),
                        "Top Rated" to profile?.topRatedManga.orEmpty(),
                    ).filter { it.second.isNotEmpty() }

                    catalogs.forEach { (title, list) ->
                        item(key = "catalog-$title") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(
                                    modifier = Modifier.padding(horizontal = side),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(width = 44.dp, height = 3.dp)
                                            .background(Color.White),
                                    )
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = side),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(list, key = { "$title-${it.id}" }) { manga ->
                                        NuvioPosterCard(
                                            title = manga.title.userPreferred,
                                            imageUrl = manga.coverImage.extraLarge ?: manga.coverImage.large,
                                            detailLine = manga.startDate?.year?.toString(),
                                            onClick = {
                                                onDismiss()
                                                onMangaClick(manga)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = topInset + 4.dp, start = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                )
            }
        }
    }
}

private fun String.toCreatorPlainText(): String =
    replace(Regex("__+"), "")
        .replace(Regex("\\*+"), "")
        .replace(Regex("~!([\\s\\S]*?)!~"), "$1")
        .replace(Regex("\\s*<br\\s*/?>\\s*", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace(Regex("\\[(.*?)\\]\\(.*?\\)"), "$1")
        .replace("&quot;", "\"")
        .replace("&#039;", "'")
        .replace("&amp;", "&")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
