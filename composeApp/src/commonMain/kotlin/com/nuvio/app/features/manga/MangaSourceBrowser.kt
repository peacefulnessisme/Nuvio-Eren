package com.nuvio.app.features.manga

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope

data class MangaSourceSelection(
    val extensionName: String,
    val source: MangaSourceInfo,
    val manga: SourceManga,
) {
    val binding: MangaSourceBinding
        get() = MangaSourceBinding(source.id, manga.url)
}

data class MangaSourceCatalogEntry(
    val extensionName: String,
    val source: MangaSourceInfo,
    val candidates: List<SourceManga>,
    val failed: Boolean = false,
)

sealed interface MangaSourceCatalogState {
    data object Idle : MangaSourceCatalogState

    data class Loading(val previous: List<MangaSourceCatalogEntry>? = null) : MangaSourceCatalogState

    data class Ready(
        val entries: List<MangaSourceCatalogEntry>,
        val error: String? = null,
        val searchedSources: Int = 0,
        val noMatchSources: Int = 0,
    ) : MangaSourceCatalogState
}

sealed interface MangaSourceChaptersState {
    data object Idle : MangaSourceChaptersState

    /** Resolving the exact source bound to the manga/progress before its chapters can load. */
    data class Restoring(
        val binding: MangaSourceBinding,
        val mangaTitle: String,
    ) : MangaSourceChaptersState

    data class Loading(val selection: MangaSourceSelection) : MangaSourceChaptersState

    data class Loaded(
        val selection: MangaSourceSelection,
        val chapters: List<SourceChapter>,
    ) : MangaSourceChaptersState

    data class Empty(val selection: MangaSourceSelection) : MangaSourceChaptersState

    data class Error(val selection: MangaSourceSelection, val message: String) : MangaSourceChaptersState

    data class Unavailable(
        val binding: MangaSourceBinding,
        val mangaTitle: String,
        val message: String,
    ) : MangaSourceChaptersState
}

interface MangaSourceGateway {
    suspend fun extensions(includeNsfw: Boolean): List<MangaExtensionInfo>
    suspend fun search(sourceId: Long, query: String): List<SourceManga>
    suspend fun chapters(sourceId: Long, manga: SourceManga): List<SourceChapter>
}

class MangaSourcesGateway : MangaSourceGateway {
    override suspend fun extensions(includeNsfw: Boolean): List<MangaExtensionInfo> =
        MangaSources.extensions(includeNsfw)

    override suspend fun search(sourceId: Long, query: String): List<SourceManga> =
        MangaSources.search(sourceId, query)

    override suspend fun chapters(sourceId: Long, manga: SourceManga): List<SourceChapter> =
        MangaSources.chapters(sourceId, manga)
}

fun mangaSearchQueries(manga: MangaDetails): List<String> = listOfNotNull(
    manga.title.english?.takeIf { it.isNotBlank() },
    manga.title.userPreferred.takeIf { it.isNotBlank() },
    manga.title.romaji?.takeIf { it.isNotBlank() },
    manga.title.native?.takeIf { it.isNotBlank() },
).distinct()

fun normalizeMangaTitle(value: String): String =
    value.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

private fun mangaTitleScore(title: String, queries: List<String>): Int {
    val normalized = normalizeMangaTitle(title)
    if (normalized.isBlank()) return 0
    return queries.map(::normalizeMangaTitle).maxOfOrNull { query ->
        when {
            query.isBlank() -> 0
            normalized == query -> 1000
            normalized.startsWith(query) || query.startsWith(normalized) -> 800
            normalized.contains(query) || query.contains(normalized) -> 600
            else -> 0
        }
    } ?: 0
}

/**
 * Returns every distinct search result, ranked by title confidence. Callers must require an
 * explicit selection; this function deliberately never binds a result on its own.
 */
fun rankMangaCandidates(raw: List<SourceManga>, queries: List<String>): List<SourceManga> {
    if (raw.isEmpty()) return emptyList()
    val byKey = LinkedHashMap<String, Pair<SourceManga, Int>>()
    raw.forEach { manga ->
        val key = manga.url.ifBlank { "title:${normalizeMangaTitle(manga.title)}" }
        val score = mangaTitleScore(manga.title, queries)
        val existing = byKey[key]
        if (existing == null || score > existing.second) {
            byKey[key] = manga to score
        }
    }
    return byKey.values
        .sortedWith(
            compareByDescending<Pair<SourceManga, Int>> { it.second }
                .thenBy { it.first.title },
        )
        .take(100)
        .map { it.first }
}

internal fun sourceChapterIdentityKey(chapter: SourceChapter): String {
    if (chapter.url.isNotBlank()) return "url:${chapter.url}"
    return buildString {
        append(chapter.name).append('\u001F')
        append(chapter.number).append('\u001F')
        append(chapter.volume.orEmpty()).append('\u001F')
        append(chapter.scanlator.orEmpty())
    }
}

/**
 * Concatenates chapter pages in source order and removes exact duplicates. It intentionally does
 * not reorder chapters: the source API's ordering is the reading order, and distinct versions
 * (different URLs/scanlators/volumes) remain separate entries.
 */
fun mergeChapterPages(pages: List<List<SourceChapter>>): List<SourceChapter> {
    val merged = LinkedHashMap<String, SourceChapter>()
    pages.flatten().forEach { chapter ->
        val key = sourceChapterIdentityKey(chapter)
        if (!merged.containsKey(key)) {
            merged[key] = chapter
        }
    }
    return merged.values.toList()
}

internal fun SourceChapter.toMangaChapterMeta(selection: MangaSourceSelection): MangaChapterMeta {
    val number = number
    val numberLabel = if (number != null) {
        MangaMetadataService.formatChapterNumber(number)
    } else {
        name.trim().ifBlank { "Chapter" }
    }
    val volume = volume?.takeIf { it.isNotBlank() }
    return MangaChapterMeta(
        id = "src-${selection.source.id}-${sourceChapterIdentityKey(this)}",
        number = number,
        numberLabel = numberLabel,
        volumeKey = volume ?: "all",
        volumeLabel = volume?.let { "V$it" },
        title = name.trim().ifBlank { "Chapter $numberLabel" },
        releaseDate = MangaMetadataService.formatUploadDate(dateUpload),
        description = null,
        thumbnailUrl = thumbnailUrl,
        sourceChapterUrl = url,
    )
}

class MangaSourceBrowser(
    private val gateway: MangaSourceGateway,
    private val scope: kotlinx.coroutines.CoroutineScope,
    private var manga: MangaDetails,
    private var cover: String?,
    private val includeNsfw: Boolean = !MangaExtensionsRepository.hideNsfw(),
) {
    private val _catalog = MutableStateFlow<MangaSourceCatalogState>(MangaSourceCatalogState.Idle)
    val catalog: StateFlow<MangaSourceCatalogState> = _catalog.asStateFlow()

    private val _chapters = MutableStateFlow<MangaSourceChaptersState>(MangaSourceChaptersState.Idle)
    val chapters: StateFlow<MangaSourceChaptersState> = _chapters.asStateFlow()

    private var catalogJob: Job? = null
    private var catalogVersion = 0L
    private var chapterJob: Job? = null
    private var chapterVersion = 0L

    fun updateManga(manga: MangaDetails, cover: String?) {
        this.manga = manga
        this.cover = cover
    }

    val activeSelection: MangaSourceSelection?
        get() = when (val state = _chapters.value) {
            is MangaSourceChaptersState.Loading -> state.selection
            is MangaSourceChaptersState.Loaded -> state.selection
            is MangaSourceChaptersState.Empty -> state.selection
            is MangaSourceChaptersState.Error -> state.selection
            else -> null
        }

    val activeChapters: List<SourceChapter>?
        get() = when (val state = _chapters.value) {
            is MangaSourceChaptersState.Loaded -> state.chapters
            else -> null
        }

    val hasExplicitSelection: Boolean
        get() = _chapters.value !is MangaSourceChaptersState.Idle

    fun loadCatalog(force: Boolean = false) {
        val current = _catalog.value
        if (!force && current is MangaSourceCatalogState.Ready) return
        val version = ++catalogVersion
        catalogJob?.cancel()
        _catalog.value = MangaSourceCatalogState.Loading(
            previous = when (current) {
                is MangaSourceCatalogState.Loading -> current.previous
                is MangaSourceCatalogState.Ready -> current.entries
                else -> null
            },
        )
        catalogJob = scope.launch {
            try {
                val extensions = try {
                    gateway.extensions(includeNsfw)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    if (version == catalogVersion) {
                        _catalog.value = MangaSourceCatalogState.Ready(
                            entries = emptyList(),
                            error = e.message ?: "Couldn't load sources",
                        )
                    }
                    return@launch
                }
                val trusted = extensions.filter { it.trusted && it.error == null }
                val flatSources = trusted.flatMap { extension ->
                    extension.sources.map { source -> extension.name to source }
                }
                if (flatSources.isEmpty()) {
                    if (version == catalogVersion) {
                        _catalog.value = MangaSourceCatalogState.Ready(
                            entries = emptyList(),
                            error = if (extensions.isEmpty()) {
                                "No trusted Mihon extensions found"
                            } else {
                                "No available sources in trusted extensions"
                            },
                            searchedSources = 0,
                            noMatchSources = 0,
                        )
                    }
                    return@launch
                }

                val queries = mangaSearchQueries(manga)
                val entries = supervisorScope {
                    flatSources.map { (extensionName, source) ->
                        async {
                            try {
                                val raw = mutableListOf<SourceManga>()
                                var failed = true
                                queries.forEach { query ->
                                    try {
                                        raw.addAll(gateway.search(source.id, query))
                                        failed = false
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Throwable) {
                                        // Try the remaining title queries before giving up on this source.
                                    }
                                }
                                MangaSourceCatalogEntry(
                                    extensionName = extensionName,
                                    source = source,
                                    candidates = rankMangaCandidates(raw, queries),
                                    failed = failed && raw.isEmpty(),
                                )
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Throwable) {
                                MangaSourceCatalogEntry(
                                    extensionName = extensionName,
                                    source = source,
                                    candidates = emptyList(),
                                    failed = true,
                                )
                            }
                        }
                    }.awaitAll()
                }
                if (version != catalogVersion) return@launch
                _catalog.value = MangaSourceCatalogState.Ready(
                    entries = entries,
                    error = null,
                    searchedSources = flatSources.size,
                    noMatchSources = entries.count { !it.failed && it.candidates.isEmpty() },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (version == catalogVersion) {
                    _catalog.value = MangaSourceCatalogState.Ready(
                        entries = emptyList(),
                        error = e.message ?: "Couldn't load sources",
                    )
                }
            }
        }
    }

    fun select(extensionName: String, source: MangaSourceInfo, manga: SourceManga) {
        startChapters(MangaSourceSelection(extensionName, source, manga))
    }

    fun refresh() {
        when (val state = _chapters.value) {
            MangaSourceChaptersState.Idle -> loadCatalog()
            is MangaSourceChaptersState.Restoring -> restore(state.binding)
            is MangaSourceChaptersState.Loading -> Unit
            is MangaSourceChaptersState.Loaded -> startChapters(state.selection)
            is MangaSourceChaptersState.Empty -> startChapters(state.selection)
            is MangaSourceChaptersState.Error -> startChapters(state.selection)
            is MangaSourceChaptersState.Unavailable -> restore(state.binding)
        }
    }

    fun retry() = refresh()

    fun clear() {
        chapterVersion++
        chapterJob?.cancel()
        _chapters.value = MangaSourceChaptersState.Idle
    }

    fun restore(binding: MangaSourceBinding) {
        val title = manga.title.english?.takeIf { it.isNotBlank() }
            ?: manga.title.userPreferred.takeIf { it.isNotBlank() }
            ?: manga.title.romaji.orEmpty()
        val placeholder = MangaSourceSelection(
            extensionName = "Saved source",
            source = MangaSourceInfo(binding.sourceId, "Saved source", ""),
            manga = SourceManga(url = binding.sourceMangaUrl, title = title, thumbnail = cover),
        )
        var currentSelection = placeholder
        val version = ++chapterVersion
        chapterJob?.cancel()
        _chapters.value = MangaSourceChaptersState.Restoring(binding, title)
        chapterJob = scope.launch {
            try {
                val extensions = try {
                    gateway.extensions(includeNsfw)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    if (version == chapterVersion) {
                        _chapters.value = MangaSourceChaptersState.Error(
                            selection = currentSelection,
                            message = e.message ?: "Couldn't load sources",
                        )
                    }
                    return@launch
                }
                val sourcePair = extensions.filter { it.trusted && it.error == null }
                    .flatMap { extension -> extension.sources.map { extension.name to it } }
                    .firstOrNull { (_, source) -> source.id == binding.sourceId }
                if (sourcePair == null) {
                    if (version == chapterVersion) {
                        _chapters.value = MangaSourceChaptersState.Unavailable(
                            binding = binding,
                            mangaTitle = title,
                            message = "The saved source is not installed or disabled.",
                        )
                    }
                    return@launch
                }
                val (extensionName, source) = sourcePair
                val selection = MangaSourceSelection(
                    extensionName = extensionName,
                    source = source,
                    manga = SourceManga(
                        url = binding.sourceMangaUrl,
                        title = title,
                        thumbnail = cover,
                    ),
                )
                currentSelection = selection
                val chapters = mergeChapterPages(
                    listOf(gateway.chapters(source.id, selection.manga)),
                )
                if (version == chapterVersion) {
                    _chapters.value = if (chapters.isEmpty()) {
                        MangaSourceChaptersState.Empty(selection)
                    } else {
                        MangaSourceChaptersState.Loaded(selection, chapters)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (version == chapterVersion) {
                    _chapters.value = MangaSourceChaptersState.Error(
                        selection = currentSelection,
                        message = e.message ?: "Couldn't load chapters",
                    )
                }
            }
        }
    }

    private fun startChapters(selection: MangaSourceSelection) {
        val version = ++chapterVersion
        chapterJob?.cancel()
        _chapters.value = MangaSourceChaptersState.Loading(selection)
        chapterJob = scope.launch { runChapterLoad(selection, version) }
    }

    private suspend fun runChapterLoad(
        selection: MangaSourceSelection,
        version: Long,
    ) {
        try {
            val chapters = mergeChapterPages(
                listOf(gateway.chapters(selection.source.id, selection.manga)),
            )
            if (version != chapterVersion) return
            _chapters.value = if (chapters.isEmpty()) {
                MangaSourceChaptersState.Empty(selection)
            } else {
                MangaSourceChaptersState.Loaded(selection, chapters)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (version == chapterVersion) {
                _chapters.value = MangaSourceChaptersState.Error(
                    selection = selection,
                    message = e.message ?: "Couldn't load chapters",
                )
            }
        }
    }
}