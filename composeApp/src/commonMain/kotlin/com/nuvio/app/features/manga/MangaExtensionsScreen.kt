package com.nuvio.app.features.manga

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.NuvioBackButton
import com.nuvio.app.core.ui.NuvioScreen
import kotlinx.coroutines.CancellationException

@Composable
fun MangaExtensionsScreen(onBack: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val textColor = MaterialTheme.colorScheme.onBackground
    var repos by remember { mutableStateOf(MangaExtensionsRepository.repos()) }
    var input by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var language by rememberSaveable { mutableStateOf<String?>(null) }
    var extensions by remember { mutableStateOf<List<MangaExtension>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableStateOf(0) }

    LaunchedEffect(repos, retry) {
        loading = true
        failed = false
        val result = mutableListOf<MangaExtension>()
        repos.forEach { repo ->
            try {
                result += MangaExtensionsRepository.load(repo)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = true
            }
        }
        extensions = result.distinctBy { it.packageName }.sortedBy { it.name.lowercase() }
        loading = false
    }

    val languages = remember(extensions) { extensions.flatMap { it.languages }.distinct().sorted() }
    val shown = remember(extensions, query, language) {
        extensions.filter {
            it.name.contains(query.trim(), ignoreCase = true) && (language == null || language in it.languages)
        }
    }

    fun update(list: List<String>) {
        MangaExtensionsRepository.save(list)
        repos = MangaExtensionsRepository.repos()
    }

    NuvioScreen {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NuvioBackButton(onClick = onBack)
                Text("Manga Extensions", style = MaterialTheme.typography.titleLarge, color = textColor)
            }
        }
        item(key = "add") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("Repository URL") },
                )
                TextButton(
                    enabled = input.trim().startsWith("https://"),
                    onClick = {
                        update(repos + input.trim())
                        input = ""
                    },
                ) { Text("Add") }
            }
        }
        items(repos, key = { "repo-$it" }) { repo ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(repo, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = textColor)
                TextButton(onClick = { update(repos - repo) }) { Text("Remove") }
            }
        }
        if (loading) {
            item(key = "loading") { CircularProgressIndicator() }
        }
        if (failed) {
            item(key = "failed") {
                TextButton(onClick = { retry++ }) { Text("Couldn't load a repository. Retry") }
            }
        }
        if (extensions.isNotEmpty()) {
            item(key = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Search extensions") },
                )
            }
            item(key = "languages") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(languages) { code ->
                        FilterChip(
                            selected = language == code,
                            onClick = { language = if (language == code) null else code },
                            label = { Text(code) },
                        )
                    }
                }
            }
        }
        items(shown, key = { it.packageName }) { extension ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AsyncImage(model = extension.iconUrl, contentDescription = null, modifier = Modifier.size(40.dp))
                Column(Modifier.weight(1f)) {
                    Text(extension.name, style = MaterialTheme.typography.bodyLarge, color = textColor)
                    Text(
                        "${extension.version}  •  ${extension.languages.take(4).joinToString()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { runCatching { uriHandler.openUri(extension.apkUrl) } }) { Text("Download") }
            }
        }
    }
}
