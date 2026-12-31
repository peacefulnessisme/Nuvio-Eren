package com.nuvio.app.features.manga

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.core.ui.nuvio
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
    val cardColor = MaterialTheme.nuvio.colors.surface
    val cardBorder = Color.White.copy(alpha = 0.08f)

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
        stickyHeader {
            NuvioScreenHeader(
                title = "Mihon Extensions",
                onBack = onBack,
            )
        }

        // ADD REPOSITORY card matching Plugins screen layout
        item(key = "add-repo-header", contentType = "section-header") {
            Text(
                text = "ADD REPOSITORY",
                style = MaterialTheme.typography.labelMedium,
                color = secondaryColor,
                modifier = Modifier.padding(top = 6.dp, start = 4.dp),
            )
        }

        item(key = "add", contentType = "input") {
            val canAdd = input.trim().startsWith("https://") || input.trim().startsWith("http://")
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cardColor,
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        placeholder = {
                            Text(
                                "Repository URL (e.g. Keiyoushi)",
                                color = Color.White.copy(alpha = 0.45f),
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.White.copy(alpha = 0.5f),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedContainerColor = Color.Black.copy(alpha = 0.25f),
                            unfocusedContainerColor = Color.Black.copy(alpha = 0.25f),
                            cursorColor = Color.White,
                        ),
                    )
                    Button(
                        onClick = {
                            if (canAdd) {
                                updateRepos(repos + input.trim())
                                input = ""
                            }
                        },
                        enabled = canAdd,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black,
                            disabledContainerColor = Color.White.copy(alpha = 0.35f),
                            disabledContentColor = Color.Black.copy(alpha = 0.55f),
                        ),
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                    ) {
                        Text("Add Extension Repository", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // INSTALLED REPOSITORIES section matching Plugins screen
        if (repos.isNotEmpty()) {
            item(key = "repos-header", contentType = "section-header") {
                Text(
                    text = "INSTALLED REPOSITORIES (${repos.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = secondaryColor,
                    modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                )
            }

            items(repos, key = { "repo-$it" }, contentType = { "repo" }) { repo ->
                val displayName = remember(repo) {
                    repo.substringAfter("://").substringBefore("/").ifBlank { repo }
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardColor,
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = textColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = repo,
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { updateRepos(repos - repo) }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Remove repository",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }

        // Search + Filters
        item(key = "filters-header", contentType = "section-header") {
            Text(
                text = "EXTENSIONS",
                style = MaterialTheme.typography.labelMedium,
                color = secondaryColor,
                modifier = Modifier.padding(top = 8.dp, start = 4.dp),
            )
        }

        item(key = "search", contentType = "input") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                placeholder = {
                    Text(
                        "Search ${availableByNsfw.size + installedByNsfw.size} extensions",
                        color = Color.White.copy(alpha = 0.45f),
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.White.copy(alpha = 0.5f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = cardColor,
                    unfocusedContainerColor = cardColor,
                    cursorColor = Color.White,
                ),
            )
        }

        item(key = "filters", contentType = "filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "hide-nsfw") {
                    ExtensionFilterChip(
                        label = if (hideNsfw) "Hide NSFW" else "Show NSFW",
                        selected = hideNsfw,
                        onClick = ::toggleHideNsfw,
                    )
                }
                if (languages.isNotEmpty()) {
                    item(key = "lang-filter-all") {
                        ExtensionFilterChip(
                            label = "All",
                            selected = language == null,
                            onClick = { language = null },
                        )
                    }
                    items(languages, key = { "lang-code-$it" }) { code ->
                        ExtensionFilterChip(
                            label = if (code.equals("all", ignoreCase = true)) "Multi" else code,
                            selected = language == code,
                            onClick = { language = if (language == code) null else code },
                        )
                    }
                }
            }
        }

        // INSTALLED EXTENSIONS cards matching Plugins provider cards
        item(key = "installed-header", contentType = "section-header") {
            Text(
                text = "INSTALLED (${shownInstalled.size})",
                style = MaterialTheme.typography.labelMedium,
                color = secondaryColor,
                modifier = Modifier.padding(top = 6.dp, start = 4.dp),
            )
        }

        if (shownInstalled.isEmpty()) {
            item(key = "installed-empty", contentType = "empty") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardColor,
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier.fillMaxWidth(),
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
            items(
                items = shownInstalled,
                key = { info -> "installed-${info.packageName}" },
                contentType = { "installed-card" },
            ) { info ->
                val repoExt = repoByPackage[info.packageName]
                val langs = info.languages.ifEmpty { repoExt?.languages.orEmpty() }
                val isNsfw = info.nsfw || (repoExt?.nsfw == true)
                val ver = info.version.ifBlank { repoExt?.version.orEmpty() }
                val statusText = when {
                    !info.trusted -> "Untrusted"
                    info.error != null -> info.error
                    info.sources.isNotEmpty() -> "Trusted • ${info.sources.size} source${if (info.sources.size == 1) "" else "s"}"
                    else -> "Trusted"
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardColor,
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (repoExt?.iconUrl != null) {
                                AsyncImage(
                                    model = repoExt.iconUrl,
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF1F3A2C)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Extension,
                                        contentDescription = null,
                                        tint = Color(0xFF4ADE80),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = info.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = textColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (info.error != null) MaterialTheme.colorScheme.error else secondaryColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (ver.isNotBlank()) MetaTagChip(ver)
                            langs.take(3).forEach { MetaTagChip(it) }
                            if (isNsfw) MetaTagChip("18+")
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (!info.trusted) {
                                Button(
                                    onClick = {
                                        MangaSources.trust(info.packageName)
                                        installedReload++
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = Color.Black,
                                    ),
                                    modifier = Modifier.weight(1f).height(42.dp),
                                ) { Text("Trust", fontWeight = FontWeight.SemiBold) }
                            }
                            Button(
                                onClick = { MangaSources.uninstall(info.packageName) },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                                    contentColor = MaterialTheme.colorScheme.error,
                                ),
                                modifier = Modifier.weight(1f).height(42.dp),
                            ) { Text("Uninstall", fontWeight = FontWeight.SemiBold) }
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
            items(
                items = visibleAvailable,
                key = { ext -> "avail-${ext.packageName}" },
                contentType = { "available-card" },
            ) { extension ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardColor,
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AsyncImage(
                                model = extension.iconUrl,
                                contentDescription = null,
                                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)),
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = extension.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = textColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = extension.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = secondaryColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (extension.version.isNotBlank()) MetaTagChip(extension.version)
                            extension.languages.take(3).forEach { MetaTagChip(it) }
                            if (extension.nsfw) MetaTagChip("18+")
                        }

                        Button(
                            onClick = { runCatching { uriHandler.openUri(extension.apkUrl) } },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black,
                            ),
                            modifier = Modifier.fillMaxWidth().height(42.dp),
                        ) {
                            Text("Install / Download", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (remainingCount > 0) {
                item(key = "load-more", contentType = "action") {
                    Button(
                        onClick = { visibleLimit += PAGE_INCREMENT },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cardColor,
                            contentColor = Color.White,
                        ),
                        border = BorderStroke(1.dp, cardBorder),
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    ) {
                        Text("Show more ($remainingCount remaining)")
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

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun ExtensionFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Surface(
        onClick = onClick,
        shape = shape,
        color = if (selected) Color.White else MaterialTheme.nuvio.colors.surface,
        border = if (selected) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.Black else Color.White.copy(alpha = 0.88f),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun MetaTagChip(label: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color.White.copy(alpha = 0.08f),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.78f),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            maxLines = 1,
        )
    }
}
