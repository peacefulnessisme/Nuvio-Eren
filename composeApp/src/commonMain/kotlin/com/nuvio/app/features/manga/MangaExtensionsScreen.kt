package com.nuvio.app.features.manga

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.NuvioBackButton
import com.nuvio.app.core.ui.NuvioScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val INITIAL_PAGE_SIZE = 60
private const val PAGE_INCREMENT = 60

@Composable
fun MangaExtensionsScreen(onBack: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val textColor = MaterialTheme.colorScheme.onBackground
    val secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant

    var repos by remember { mutableStateOf(MangaExtensionsRepository.repos()) }
    var input by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var language by rememberSaveable { mutableStateOf<String?>(null) }
    var hideNsfw by rememberSaveable { mutableStateOf(MangaExtensionsRepository.hideNsfw()) }

    var installed by remember { mutableStateOf<List<MangaExtensionInfo>>(emptyList()) }
    var installedReload by remember { mutableStateOf(0) }

    var extensions by remember { mutableStateOf<List<MangaExtension>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf(0) }
    var visibleLimit by remember(query, language, hideNsfw, repos) { mutableStateOf(INITIAL_PAGE_SIZE) }

    // Refresh installed extensions whenever the user returns from system install/uninstall dialogs.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                installedReload++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(installedReload) {
        installed = try {
            MangaSources.extensions(includeNsfw = true)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            emptyList()
        }
    }

    LaunchedEffect(repos, retry) {
        if (repos.isEmpty()) {
            extensions = emptyList()
            errorMessage = null
            loading = false
            return@LaunchedEffect
        }
        loading = true
        errorMessage = null
        val forceRefresh = retry > 0
        val collected = mutableListOf<MangaExtension>()
        var lastErr: String? = null
        for (repo in repos) {
            try {
                collected += MangaExtensionsRepository.load(repo, forceRefresh = forceRefresh)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                lastErr = e.message?.take(120) ?: "Couldn't load a repository"
            }
        }
        extensions = try {
            withContext(Dispatchers.Default) {
                collected.distinctBy { it.packageName }
                    .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            collected.distinctBy { it.packageName }
        }
        errorMessage = lastErr
        loading = false
    }

    val repoByPackage = remember(extensions) { extensions.associateBy { it.packageName } }
    val installedPackages = remember(installed) { installed.mapTo(mutableSetOf()) { it.packageName } }

    val availableByNsfw = remember(extensions, installedPackages, hideNsfw) {
        extensions.filter { ext ->
            ext.packageName !in installedPackages && (!hideNsfw || !ext.nsfw)
        }
    }

    val installedByNsfw = remember(installed, repoByPackage, hideNsfw) {
        installed.filter { info ->
            val nsfw = info.nsfw || (repoByPackage[info.packageName]?.nsfw == true)
            !hideNsfw || !nsfw
        }
    }

    val languages = remember(installedByNsfw, availableByNsfw, repoByPackage) {
        val fromInstalled = installedByNsfw.flatMap { info ->
            info.languages.ifEmpty { repoByPackage[info.packageName]?.languages.orEmpty() }
        }
        val fromAvailable = availableByNsfw.flatMap { it.languages }
        (fromInstalled + fromAvailable).filter { it.isNotBlank() }.distinct().sorted()
    }

    LaunchedEffect(languages, language) {
        if (language != null && language !in languages) {
            language = null
        }
    }

    val normalizedQuery = query.trim()

    val shownInstalled = remember(installedByNsfw, repoByPackage, normalizedQuery, language) {
        installedByNsfw.filter { info ->
            val repoExt = repoByPackage[info.packageName]
            val langs = info.languages.ifEmpty { repoExt?.languages.orEmpty() }
            val matchesQuery = normalizedQuery.isEmpty() || info.name.contains(normalizedQuery, ignoreCase = true)
            val matchesLang = language == null || language in langs
            matchesQuery && matchesLang
        }
    }

    val allShownAvailable = remember(availableByNsfw, normalizedQuery, language) {
        availableByNsfw.filter { ext ->
            val matchesQuery = normalizedQuery.isEmpty() ||
                ext.name.contains(normalizedQuery, ignoreCase = true) ||
                ext.packageName.contains(normalizedQuery, ignoreCase = true)
            val matchesLang = language == null || language in ext.languages
            matchesQuery && matchesLang
        }
    }

    val visibleAvailable = remember(allShownAvailable, visibleLimit) {
        allShownAvailable.take(visibleLimit)
    }
    val remainingCount = (allShownAvailable.size - visibleAvailable.size).coerceAtLeast(0)

    fun updateRepos(list: List<String>) {
        MangaExtensionsRepository.save(list)
        repos = MangaExtensionsRepository.repos()
    }

    fun toggleHideNsfw() {
        val next = !hideNsfw
        hideNsfw = next
        MangaExtensionsRepository.setHideNsfw(next)
    }

    NuvioScreen {
        item(key = "header", contentType = "header") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FrostedBackButton(onClick = onBack, size = 42.dp)
                Text(
                    "Mihon Extensions",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
        }

        item(key = "add", contentType = "input") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    placeholder = { Text("Repository URL (e.g. Keiyoushi)", color = Color.White.copy(alpha = 0.45f)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.White.copy(alpha = 0.72f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = MangaGlass.GlassFill,
                        unfocusedContainerColor = MangaGlass.GlassFillSubtle,
                        cursorColor = Color.White,
                    ),
                )
                val canAdd = input.trim().startsWith("https://") || input.trim().startsWith("http://")
                FrostedFilterPill(
                    label = "Add",
                    selected = canAdd,
                    onClick = {
                        if (canAdd) {
                            updateRepos(repos + input.trim())
                            input = ""
                        }
                    },
                )
            }
        }

        items(repos, key = { "repo-$it" }, contentType = { "repo" }) { repo ->
            Row(
                Modifier.fillMaxWidth()
                    .frostedGlass(RoundedCornerShape(14.dp), fill = MangaGlass.GlassFillSubtle)
                    .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    repo,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = secondaryColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                TextButton(onClick = { updateRepos(repos - repo) }) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        item(key = "search", contentType = "input") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                placeholder = { Text("Search ${availableByNsfw.size + installedByNsfw.size} extensions", color = Color.White.copy(alpha = 0.45f)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.White.copy(alpha = 0.72f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = MangaGlass.GlassFill,
                    unfocusedContainerColor = MangaGlass.GlassFillSubtle,
                    cursorColor = Color.White,
                ),
            )
        }

        item(key = "filters", contentType = "filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "hide-nsfw") {
                    FrostedFilterPill(
                        label = if (hideNsfw) "Hide NSFW" else "Show NSFW",
                        selected = hideNsfw,
                        onClick = ::toggleHideNsfw,
                    )
                }
                if (languages.isNotEmpty()) {
                    item(key = "lang-filter-all") {
                        FrostedFilterPill(
                            label = "All",
                            selected = language == null,
                            onClick = { language = null },
                        )
                    }
                    items(languages, key = { "lang-code-$it" }) { code ->
                        FrostedFilterPill(
                            label = if (code.equals("all", ignoreCase = true)) "Multi" else code,
                            selected = language == code,
                            onClick = { language = if (language == code) null else code },
                        )
                    }
                }
            }
        }

        item(key = "installed-header", contentType = "section-header") {
            Text(
                text = "INSTALLED (${shownInstalled.size})",
                style = MaterialTheme.typography.labelMedium,
                color = secondaryColor,
                modifier = Modifier.padding(top = 8.dp, start = 4.dp),
            )
        }

        if (shownInstalled.isEmpty()) {
            item(key = "installed-empty", contentType = "empty") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth().frostedGlass(RoundedCornerShape(16.dp), fill = MangaGlass.GlassFillSubtle),
                ) {
                    Text(
                        text = if (installed.isEmpty()) "No extensions installed on this device" else "No installed extensions match filters",
                        style = MaterialTheme.typography.bodyMedium,
                        color = secondaryColor,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            itemsIndexed(
                items = shownInstalled,
                key = { _, info -> "installed-${info.packageName}" },
                contentType = { _, _ -> "installed-row" },
            ) { index, info ->
                val isFirst = index == 0
                val isLast = index == shownInstalled.lastIndex
                val shape = RoundedCornerShape(
                    topStart = if (isFirst) 16.dp else 0.dp,
                    topEnd = if (isFirst) 16.dp else 0.dp,
                    bottomStart = if (isLast) 16.dp else 0.dp,
                    bottomEnd = if (isLast) 16.dp else 0.dp,
                )
                val repoExt = repoByPackage[info.packageName]
                val langs = info.languages.ifEmpty { repoExt?.languages.orEmpty() }
                val isNsfw = info.nsfw || (repoExt?.nsfw == true)
                val metaParts = buildList {
                    val ver = info.version.ifBlank { repoExt?.version.orEmpty() }
                    if (ver.isNotBlank()) add(ver)
                    if (langs.isNotEmpty()) add(langs.take(4).joinToString())
                    if (isNsfw) add("18+")
                }
                val statusText = when {
                    !info.trusted -> "Untrusted"
                    info.error != null -> info.error
                    info.sources.isNotEmpty() -> "Trusted • ${info.sources.size} source${if (info.sources.size == 1) "" else "s"}"
                    else -> "Trusted"
                }

                Surface(
                    shape = shape,
                    color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth().frostedGlass(shape, fill = MangaGlass.GlassFillSubtle),
                ) {
                    Column {
                        if (!isFirst) {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (repoExt?.iconUrl != null) {
                                AsyncImage(
                                    model = repoExt.iconUrl,
                                    contentDescription = null,
                                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = info.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = textColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (metaParts.isNotEmpty()) {
                                    Text(
                                        text = metaParts.joinToString("  •  "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = secondaryColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (info.error != null) MaterialTheme.colorScheme.error else secondaryColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!info.trusted) {
                                    TextButton(
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        onClick = {
                                            MangaSources.trust(info.packageName)
                                            installedReload++
                                        },
                                    ) { Text("Trust", color = Color.White) }
                                }
                                TextButton(
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    onClick = { MangaSources.uninstall(info.packageName) },
                                ) { Text("Uninstall", color = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }
        }

        if (loading) {
            item(key = "loading", contentType = "loading") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                    Text("Loading repositories...", style = MaterialTheme.typography.bodySmall, color = secondaryColor)
                }
            }
        }
        errorMessage?.let { msg ->
            item(key = "failed", contentType = "error") {
                TextButton(onClick = { retry++ }) {
                    Text("$msg — Retry", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        if (repos.isNotEmpty() || allShownAvailable.isNotEmpty()) {
            item(key = "available-header", contentType = "section-header") {
                Text(
                    text = "AVAILABLE (${allShownAvailable.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = secondaryColor,
                    modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                )
            }
        }

        if (visibleAvailable.isNotEmpty()) {
            itemsIndexed(
                items = visibleAvailable,
                key = { _, ext -> "avail-${ext.packageName}" },
                contentType = { _, _ -> "available-row" },
            ) { index, extension ->
                val isFirst = index == 0
                val isLast = index == visibleAvailable.lastIndex && remainingCount == 0
                val shape = RoundedCornerShape(
                    topStart = if (isFirst) 16.dp else 0.dp,
                    topEnd = if (isFirst) 16.dp else 0.dp,
                    bottomStart = if (isLast) 16.dp else 0.dp,
                    bottomEnd = if (isLast) 16.dp else 0.dp,
                )
                val metaParts = buildList {
                    if (extension.version.isNotBlank()) add(extension.version)
                    if (extension.languages.isNotEmpty()) add(extension.languages.take(4).joinToString())
                    if (extension.nsfw) add("18+")
                }
                Surface(
                    shape = shape,
                    color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth().frostedGlass(shape, fill = MangaGlass.GlassFillSubtle),
                ) {
                    Column {
                        if (!isFirst) {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AsyncImage(
                                model = extension.iconUrl,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = extension.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = textColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = metaParts.joinToString("  •  "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = secondaryColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(onClick = { runCatching { uriHandler.openUri(extension.apkUrl) } }) {
                                Text("Download", color = Color.White)
                            }
                        }
                    }
                }
            }

            if (remainingCount > 0) {
                item(key = "load-more", contentType = "action") {
                    val shape = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
                    Surface(
                        shape = shape,
                        color = Color.Transparent,
                        modifier = Modifier.fillMaxWidth().frostedGlass(shape, fill = MangaGlass.GlassFillSubtle),
                    ) {
                        Column {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                            TextButton(
                                onClick = { visibleLimit += PAGE_INCREMENT },
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            ) {
                                Text("Show more ($remainingCount remaining)", color = Color.White)
                            }
                        }
                    }
                }
            }
        } else if (!loading && repos.isNotEmpty()) {
            item(key = "available-empty", contentType = "empty") {
                Text(
                    text = "No available extensions match filters",
                    style = MaterialTheme.typography.bodyMedium,
                    color = secondaryColor,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}
