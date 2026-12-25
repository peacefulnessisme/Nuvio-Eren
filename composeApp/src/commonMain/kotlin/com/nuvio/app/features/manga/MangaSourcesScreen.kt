package com.nuvio.app.features.manga

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioBackButton
import com.nuvio.app.core.ui.NuvioPosterCard
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.PlatformBackHandler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
fun MangaSourcesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    var source by remember { mutableStateOf<MangaSourceInfo?>(null) }
    var manga by remember { mutableStateOf<SourceManga?>(null) }
    var query by remember { mutableStateOf("") }
    var extensions by remember { mutableStateOf<List<MangaExtensionInfo>>(emptyList()) }
    var results by remember { mutableStateOf<List<SourceManga>>(emptyList()) }
    var chapters by remember { mutableStateOf<List<SourceChapter>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var reading by remember { mutableStateOf<Int?>(null) }

    val goBack = {
        when {
            manga != null -> manga = null
            source != null -> source = null
            else -> onBack()
        }
    }
    PlatformBackHandler(enabled = true, onBack = goBack)

    suspend fun load(block: suspend () -> Unit) {
        loading = true
        error = null
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: e.toString()
        }
        loading = false
    }

    LaunchedEffect(reload) { load { extensions = MangaSources.extensions() } }
    LaunchedEffect(source, query) {
        val current = source ?: return@LaunchedEffect
        results = emptyList()
        delay(500)
        load { results = MangaSources.search(current.id, query) }
    }
    LaunchedEffect(manga) {
        val current = source ?: return@LaunchedEffect
        val selected = manga ?: return@LaunchedEffect
        chapters = emptyList()
        load { chapters = MangaSources.chapters(current.id, selected) }
    }

    val textColor = MaterialTheme.colorScheme.onBackground

    val readingSource = source
    reading?.let { start ->
        if (readingSource != null && start in chapters.indices) {
            MangaReader(readingSource.id, chapters, start, onClose = { reading = null })
        }
    }

    NuvioScreen(modifier = modifier) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NuvioBackButton(onClick = goBack)
                Text(
                    manga?.title ?: source?.name ?: "Sources",
                    style = MaterialTheme.typography.titleLarge,
                    color = textColor,
                )
            }
        }
        if (source != null && manga == null) {
            item(key = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Search this source") },
                )
            }
        }
        if (loading) item(key = "loading") { CircularProgressIndicator() }
        error?.let { message -> item(key = "error") { Text(message, color = MaterialTheme.colorScheme.error) } }

        when {
            source == null -> {
                if (!loading && extensions.isEmpty()) {
                    item(key = "empty") { Text("No extensions installed", color = textColor) }
                }
                extensions.forEach { extension ->
                    if (!extension.trusted) {
                        item(key = extension.packageName) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(extension.name, Modifier.weight(1f), color = textColor)
                                TextButton(onClick = {
                                    MangaSources.trust(extension.packageName)
                                    reload++
                                }) { Text("Trust") }
                            }
                        }
                    } else if (extension.error != null) {
                        item(key = extension.packageName) {
                            Text("${extension.name}: ${extension.error}", color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        extension.sources.forEach { info ->
                            item(key = "source-${info.id}") {
                                Text(
                                    "${info.name}  (${info.language})",
                                    modifier = Modifier.fillMaxWidth()
                                        .clickable {
                                            query = ""
                                            source = info
                                        }
                                        .padding(vertical = 12.dp),
                                    color = textColor,
                                )
                            }
                        }
                    }
                }
            }
            manga == null -> {
                results.distinctBy { it.url }.chunked(3).forEachIndexed { index, row ->
                    item(key = "row-$index") {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach {
                                NuvioPosterCard(
                                    title = it.title,
                                    imageUrl = it.thumbnail,
                                    modifier = Modifier.weight(1f),
                                    onClick = { manga = it },
                                )
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            else -> {
                chapters.forEachIndexed { index, chapter ->
                    item(key = "chapter-$index") {
                        Text(
                            chapter.name,
                            Modifier.fillMaxWidth().clickable { reading = index }.padding(vertical = 10.dp),
                            color = textColor,
                        )
                    }
                }
            }
        }
    }
}
