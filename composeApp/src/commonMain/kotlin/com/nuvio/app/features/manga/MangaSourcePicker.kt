package com.nuvio.app.features.manga

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.PlatformBackHandler

@Composable
fun MangaSourcePicker(
    browser: MangaSourceBrowser,
    backdropUrl: String?,
    onDismiss: () -> Unit,
    onExtensionsClick: () -> Unit,
) {
    val catalog by browser.catalog.collectAsState()
    val chaptersState by browser.chapters.collectAsState()
    var query by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        browser.loadCatalog(force = true)
    }

    PlatformBackHandler(enabled = true, onBack = onDismiss)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        AmbientBackdrop(
            imageUrl = backdropUrl,
            blurRadius = 36.dp,
            topAlpha = 0.62f,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Switch source",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Text(
                                text = "Choose an installed source and manga result",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.68f),
                            )
                        }
                        FrostedCircleButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = "Close",
                            size = 38.dp,
                            iconSize = 18.dp,
                            onClick = onDismiss,
                        )
                    }

                    SourceCurrentRow(
                        state = chaptersState,
                        chapterCount = (chaptersState as? MangaSourceChaptersState.Loaded)?.chapters?.size,
                    )

                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = {
                            Text("Filter sources or manga", color = Color.White.copy(alpha = 0.48f))
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.55f),
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.White.copy(alpha = 0.52f),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedContainerColor = MangaGlass.GlassFill,
                            unfocusedContainerColor = MangaGlass.GlassFillSubtle,
                            cursorColor = Color.White,
                        ),
                    )

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        when (val state = catalog) {
                            MangaSourceCatalogState.Idle -> {
                                item(key = "catalog-idle") {
                                    CatalogLoadingCard()
                                }
                            }

                            is MangaSourceCatalogState.Loading -> {
                                val previous = state.previous
                                if (previous != null && previous.isNotEmpty()) {
                                    item(key = "catalog-updating") {
                                        Text(
                                            text = "Updating sources…",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White.copy(alpha = 0.65f),
                                        )
                                    }
                                    CatalogEntries(
                                        entries = previous,
                                        query = query,
                                        onSelect = { entry, manga ->
                                            browser.select(entry.extensionName, entry.source, manga)
                                            onDismiss()
                                        },
                                        onRetry = { browser.loadCatalog(force = true) },
                                    )
                                } else {
                                    item(key = "catalog-loading") {
                                        CatalogLoadingCard()
                                    }
                                }
                            }

                            is MangaSourceCatalogState.Ready -> {
                                if (state.error != null && state.entries.isEmpty()) {
                                    item(key = "catalog-error") {
                                        CatalogErrorCard(
                                            message = state.error ?: "Couldn't load sources",
                                            onRetry = { browser.loadCatalog(force = true) },
                                            onExtensionsClick = onExtensionsClick,
                                        )
                                    }
                                } else {
                                    CatalogEntries(
                                        entries = state.entries,
                                        query = query,
                                        onSelect = { entry, manga ->
                                            browser.select(entry.extensionName, entry.source, manga)
                                            onDismiss()
                                        },
                                        onRetry = { browser.loadCatalog(force = true) },
                                    )
                                    if (state.entries.isNotEmpty()) {
                                        item(key = "catalog-footer") {
                                            Text(
                                                text = "${state.searchedSources} sources searched • " +
                                                    "${state.entries.count { it.candidates.isNotEmpty() }} with matches",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.55f),
                                                modifier = Modifier.padding(top = 4.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private sealed interface CatalogRow {
    data class Header(val entry: MangaSourceCatalogEntry) : CatalogRow
    data class Candidate(val entry: MangaSourceCatalogEntry, val manga: SourceManga) : CatalogRow
    data class EmptySource(val entry: MangaSourceCatalogEntry) : CatalogRow
}

private fun catalogRows(entries: List<MangaSourceCatalogEntry>): List<CatalogRow> = entries.flatMap { entry ->
    if (entry.candidates.isEmpty()) {
        listOf(CatalogRow.EmptySource(entry))
    } else {
        listOf(CatalogRow.Header(entry)) +
            entry.candidates.map { manga -> CatalogRow.Candidate(entry, manga) }
    }
}

private fun LazyListScope.CatalogEntries(
    entries: List<MangaSourceCatalogEntry>,
    query: String,
    onSelect: (MangaSourceCatalogEntry, SourceManga) -> Unit,
    onRetry: () -> Unit,
) {
    val trimmed = query.trim()
    val filtered = entries.filter { entry ->
        trimmed.isEmpty() ||
            entry.source.name.contains(trimmed, ignoreCase = true) ||
            entry.extensionName.contains(trimmed, ignoreCase = true) ||
            entry.candidates.any { it.title.contains(trimmed, ignoreCase = true) }
    }

    if (filtered.isEmpty()) {
        item(key = "catalog-filter-empty") {
            CatalogEmptyCard(
                message = if (trimmed.isEmpty()) {
                    "No installed sources to show"
                } else {
                    "No sources or manga match “$trimmed”"
                },
                onRetry = null,
                onExtensionsClick = null,
            )
        }
        return
    }

    val rows = catalogRows(filtered)
    items(
        items = rows,
        key = { row ->
            when (row) {
                is CatalogRow.Header -> "header-${row.entry.source.id}"
                is CatalogRow.Candidate ->
                    "candidate-${row.entry.source.id}:${row.manga.url.ifBlank { row.manga.title }}"
                is CatalogRow.EmptySource -> "empty-${row.entry.source.id}"
            }
        },
    ) { row ->
        when (row) {
            is CatalogRow.Header -> SourceHeader(row.entry)
            is CatalogRow.Candidate -> SourceCandidateRow(
                entry = row.entry,
                manga = row.manga,
                onClick = { onSelect(row.entry, row.manga) },
            )
            is CatalogRow.EmptySource -> SourceEmptyRow(row.entry, onRetry = onRetry)
        }
    }
}

@Composable
private fun SourceCurrentRow(
    state: MangaSourceChaptersState,
    chapterCount: Int?,
) {
    val shape = RoundedCornerShape(14.dp)
    val selection: MangaSourceSelection? = when (state) {
        is MangaSourceChaptersState.Loading -> state.selection
        is MangaSourceChaptersState.Loaded -> state.selection
        is MangaSourceChaptersState.Empty -> state.selection
        is MangaSourceChaptersState.Error -> state.selection
        else -> null
    }
    val unavailable = state as? MangaSourceChaptersState.Unavailable
    val restoring = state as? MangaSourceChaptersState.Restoring

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .chapterGlass(shape)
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
                text = when {
                    restoring != null -> "Restoring saved source"
                    unavailable != null -> "Saved source unavailable"
                    selection == null -> "Current source"
                    else -> "Current source"
                },
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.62f),
            )
            Text(
                text = when {
                    restoring != null -> "Restoring chapters for “${restoring.mangaTitle}”"
                    unavailable != null -> "Choose another source to continue"
                    selection == null -> "Metadata chapters"
                    else -> "${selection.source.name} • ${selection.manga.title}"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = when {
                    restoring != null -> "Loading chapters…"
                    unavailable != null -> unavailable.message
                    selection == null -> "Choose a source to load that source's chapters."
                    state is MangaSourceChaptersState.Loading -> "Loading chapters…"
                    state is MangaSourceChaptersState.Empty -> "No chapters found in this source"
                    state is MangaSourceChaptersState.Error -> (state as MangaSourceChaptersState.Error).message
                    else -> chapterCount?.let { "$it chapters" } ?: "No chapters loaded"
                },
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.7f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SourceHeader(entry: MangaSourceCatalogEntry) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .frostedGlass(
                shape = RoundedCornerShape(12.dp),
                fill = MangaGlass.GlassFillSubtle,
                blurRadius = 12.dp,
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = "${entry.source.name} • ${entry.source.language.uppercase()}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entry.extensionName,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = if (entry.candidates.isEmpty()) "No match" else "${entry.candidates.size}",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.7f),
        )
    }
}

@Composable
private fun SourceCandidateRow(
    entry: MangaSourceCatalogEntry,
    manga: SourceManga,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val thumb = manga.thumbnail?.takeIf { it.isNotBlank() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .chapterGlass(shape)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (thumb != null) {
                AsyncImage(
                    model = thumb,
                    contentDescription = manga.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Text(
                    text = manga.title.take(2).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = manga.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entry.extensionName,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = "Select",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun SourceEmptyRow(
    entry: MangaSourceCatalogEntry,
    onRetry: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .frostedGlass(
                shape = RoundedCornerShape(14.dp),
                fill = MangaGlass.GlassFillSubtle,
                blurRadius = 12.dp,
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = if (entry.failed) {
                    "Couldn't load ${entry.source.name}"
                } else {
                    "No matching manga in ${entry.source.name}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.failed) {
                Text(
                    text = "Check the extension, then retry.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.55f),
                )
            }
        }
        if (entry.failed) {
            FrostedFilterPill(label = "Retry", selected = false, onClick = onRetry)
        }
    }
}

@Composable
private fun CatalogLoadingCard() {
    FrostedCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(color = Color.White)
            Text(
                text = "Searching installed sources…",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun CatalogErrorCard(
    message: String,
    onRetry: () -> Unit,
    onExtensionsClick: () -> Unit,
) {
    FrostedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Couldn't load sources",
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FrostedFilterPill(
                    label = "Retry",
                    selected = false,
                    onClick = onRetry,
                )
                FrostedFilterPill(
                    label = "Open Mihon Extensions",
                    selected = false,
                    onClick = onExtensionsClick,
                )
            }
        }
    }
}

@Composable
private fun CatalogEmptyCard(
    message: String,
    onRetry: (() -> Unit)?,
    onExtensionsClick: (() -> Unit)?,
) {
    FrostedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "No manga results",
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                onRetry?.let {
                    FrostedFilterPill(label = "Retry", selected = false, onClick = it)
                }
                onExtensionsClick?.let {
                    FrostedFilterPill(
                        label = "Open Mihon Extensions",
                        selected = false,
                        onClick = it,
                    )
                }
            }
        }
    }
}