package com.nuvio.app.features.manga

import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.WatchProgressClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.abs

const val MangaContinueWatchingType = "manga"
private const val MangaIdPrefix = "manga:"

@Serializable
data class MangaProgressEntry(
    val mangaId: Int,
    val title: String,
    val coverUrl: String? = null,
    val bannerUrl: String? = null,
    val lastChapterId: String? = null,
    val lastChapterNumber: Double? = null,
    val lastChapterNumberLabel: String = "1",
    val lastChapterTitle: String? = null,
    val currentPage: Int = 0,
    val totalPages: Int = 0,
    val updatedAtMs: Long = 0L,
    val readChapterKeys: Set<String> = emptySet(),
    val chapterProgress: Map<String, Float> = emptyMap(),
    val dismissedFromContinue: Boolean = false,
    val lastSourceId: Long? = null,
    val lastSourceName: String? = null,
    val lastSourceUrl: String? = null,
) {
    val progressFraction: Float
        get() = if (totalPages > 0) {
            ((currentPage + 1).toFloat() / totalPages.toFloat()).coerceIn(0f, 1f)
        } else {
            chapterProgress[chapterKey(lastChapterNumber, lastChapterNumberLabel)] ?: 0f
        }
}

object MangaProgressRepository {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private var loaded = false
    private val _state = MutableStateFlow<Map<Int, MangaProgressEntry>>(emptyMap())
    val state: StateFlow<Map<Int, MangaProgressEntry>> = _state.asStateFlow()

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        val raw = runCatching { MangaExtensionsStorage.loadProgress() }.getOrNull()
        if (!raw.isNullOrBlank()) {
            val decoded = runCatching { json.decodeFromString<Map<Int, MangaProgressEntry>>(raw) }.getOrNull()
            if (decoded != null) {
                _state.value = decoded
            }
        }
    }

    private fun update(transform: (Map<Int, MangaProgressEntry>) -> Map<Int, MangaProgressEntry>) {
        ensureLoaded()
        val next = transform(_state.value)
        _state.value = next
        runCatching { MangaExtensionsStorage.saveProgress(json.encodeToString(next)) }
    }

    fun entryFor(mangaId: Int): MangaProgressEntry? {
        ensureLoaded()
        return _state.value[mangaId]
    }

    fun isChapterRead(entry: MangaProgressEntry?, chapter: MangaChapterMeta): Boolean {
        if (entry == null) return false
        return chapterKey(chapter.number, chapter.numberLabel) in entry.readChapterKeys
    }

    fun chapterProgressFraction(entry: MangaProgressEntry?, chapter: MangaChapterMeta): Float {
        if (entry == null) return 0f
        return entry.chapterProgress[chapterKey(chapter.number, chapter.numberLabel)] ?: 0f
    }

    fun recordPageProgress(
        mangaId: Int,
        title: String,
        coverUrl: String?,
        bannerUrl: String?,
        chapterId: String,
        chapterNumber: Double?,
        chapterNumberLabel: String,
        chapterTitle: String?,
        currentPage: Int,
        totalPages: Int,
        sourceId: Long? = null,
        sourceName: String? = null,
        sourceMangaUrl: String? = null,
    ) {
        if (mangaId <= 0) return
        val key = chapterKey(chapterNumber, chapterNumberLabel)
        val fraction = if (totalPages > 0) {
            ((currentPage + 1).toFloat() / totalPages.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val completed = totalPages > 0 && currentPage + 1 >= totalPages
        val now = WatchProgressClock.nowEpochMs()
        update { map ->
            val prev = map[mangaId]
            val readKeys = if (completed) {
                prev?.readChapterKeys.orEmpty() + key
            } else {
                prev?.readChapterKeys.orEmpty()
            }
            val progressMap = prev?.chapterProgress.orEmpty().toMutableMap().apply {
                if (completed) remove(key) else if (fraction > 0f) put(key, fraction)
            }
            map + (
                mangaId to MangaProgressEntry(
                    mangaId = mangaId,
                    title = title.ifBlank { prev?.title.orEmpty() },
                    coverUrl = coverUrl ?: prev?.coverUrl,
                    bannerUrl = bannerUrl ?: prev?.bannerUrl,
                    lastChapterId = chapterId,
                    lastChapterNumber = chapterNumber,
                    lastChapterNumberLabel = chapterNumberLabel,
                    lastChapterTitle = chapterTitle?.takeIf { it.isNotBlank() } ?: prev?.lastChapterTitle,
                    currentPage = currentPage.coerceAtLeast(0),
                    totalPages = totalPages.coerceAtLeast(0),
                    updatedAtMs = now,
                    readChapterKeys = readKeys,
                    chapterProgress = progressMap,
                    dismissedFromContinue = false,
                    lastSourceId = sourceId ?: prev?.lastSourceId,
                    lastSourceName = sourceName?.takeIf { it.isNotBlank() } ?: prev?.lastSourceName,
                    lastSourceUrl = sourceMangaUrl?.trim()?.takeIf { it.isNotEmpty() }
                        ?: prev?.lastSourceUrl?.takeIf { sourceId == null || sourceId == prev.lastSourceId },
                )
                )
        }
    }

    fun toggleChapterRead(manga: MangaDetails, chapter: MangaChapterMeta) {
        val key = chapterKey(chapter.number, chapter.numberLabel)
        val now = WatchProgressClock.nowEpochMs()
        val cover = manga.coverImage.extraLarge ?: manga.coverImage.large
        update { map ->
            val prev = map[manga.id]
            val currentlyRead = prev?.readChapterKeys?.contains(key) == true
            val nextRead = if (currentlyRead) {
                prev.readChapterKeys - key
            } else {
                prev?.readChapterKeys.orEmpty() + key
            }
            val nextProgress = prev?.chapterProgress.orEmpty() - key
            map + (
                manga.id to (
                    prev ?: MangaProgressEntry(
                        mangaId = manga.id,
                        title = manga.title.userPreferred,
                        coverUrl = cover,
                        bannerUrl = manga.bannerImage,
                        lastChapterId = chapter.id,
                        lastChapterNumber = chapter.number,
                        lastChapterNumberLabel = chapter.numberLabel,
                        lastChapterTitle = chapter.title,
                    )
                    ).copy(
                    title = manga.title.userPreferred,
                    coverUrl = cover ?: prev?.coverUrl,
                    bannerUrl = manga.bannerImage ?: prev?.bannerUrl,
                    readChapterKeys = nextRead,
                    chapterProgress = nextProgress,
                    updatedAtMs = prev?.updatedAtMs ?: now,
                )
                )
        }
    }

    fun setChaptersRead(manga: MangaDetails, chapters: List<MangaChapterMeta>, read: Boolean) {
        if (chapters.isEmpty()) return
        val keys = chapters.map { chapterKey(it.number, it.numberLabel) }.toSet()
        val now = WatchProgressClock.nowEpochMs()
        val cover = manga.coverImage.extraLarge ?: manga.coverImage.large
        update { map ->
            val prev = map[manga.id]
            val nextRead = if (read) {
                prev?.readChapterKeys.orEmpty() + keys
            } else {
                prev?.readChapterKeys.orEmpty() - keys
            }
            val nextProgress = prev?.chapterProgress.orEmpty() - keys
            val first = chapters.first()
            map + (
                manga.id to (
                    prev ?: MangaProgressEntry(
                        mangaId = manga.id,
                        title = manga.title.userPreferred,
                        coverUrl = cover,
                        bannerUrl = manga.bannerImage,
                        lastChapterId = first.id,
                        lastChapterNumber = first.number,
                        lastChapterNumberLabel = first.numberLabel,
                        lastChapterTitle = first.title,
                    )
                    ).copy(
                    title = manga.title.userPreferred,
                    coverUrl = cover ?: prev?.coverUrl,
                    bannerUrl = manga.bannerImage ?: prev?.bannerUrl,
                    readChapterKeys = nextRead,
                    chapterProgress = nextProgress,
                    updatedAtMs = prev?.updatedAtMs ?: now,
                )
                )
        }
    }

    fun markCurrentChapterRead(mangaId: Int) {
        val now = WatchProgressClock.nowEpochMs()
        update { map ->
            val prev = map[mangaId] ?: return@update map
            val key = chapterKey(prev.lastChapterNumber, prev.lastChapterNumberLabel)
            val nextProgress = prev.chapterProgress - key
            map + (
                mangaId to prev.copy(
                    readChapterKeys = prev.readChapterKeys + key,
                    chapterProgress = nextProgress,
                    currentPage = prev.totalPages.coerceAtLeast(1) - 1,
                    updatedAtMs = now,
                    dismissedFromContinue = true,
                )
                )
        }
    }

    fun resetCurrentChapterProgress(mangaId: Int) {
        val now = WatchProgressClock.nowEpochMs()
        update { map ->
            val prev = map[mangaId] ?: return@update map
            val key = chapterKey(prev.lastChapterNumber, prev.lastChapterNumberLabel)
            map + (
                mangaId to prev.copy(
                    currentPage = 0,
                    chapterProgress = prev.chapterProgress - key,
                    readChapterKeys = prev.readChapterKeys - key,
                    updatedAtMs = now,
                    dismissedFromContinue = false,
                )
                )
        }
    }

    fun dismissFromContinue(mangaId: Int) {
        update { map ->
            val prev = map[mangaId] ?: return@update map
            map + (mangaId to prev.copy(dismissedFromContinue = true))
        }
    }

    fun toContinueWatchingItems(entries: Map<Int, MangaProgressEntry> = _state.value): List<ContinueWatchingItem> =
        entries.values
            .filter { !it.dismissedFromContinue && it.updatedAtMs > 0L }
            .sortedByDescending { it.updatedAtMs }
            .map { entry ->
                val chLabel = "CH ${entry.lastChapterNumberLabel}"
                val epTitle = entry.lastChapterTitle
                    ?.takeIf { it.isNotBlank() && !it.equals("Chapter ${entry.lastChapterNumberLabel}", ignoreCase = true) }
                ContinueWatchingItem(
                    parentMetaId = "$MangaIdPrefix${entry.mangaId}",
                    parentMetaType = MangaContinueWatchingType,
                    videoId = "$MangaIdPrefix${entry.mangaId}:${entry.lastChapterNumberLabel}",
                    title = entry.title,
                    subtitle = chLabel,
                    imageUrl = entry.bannerUrl ?: entry.coverUrl,
                    poster = entry.coverUrl,
                    background = entry.bannerUrl ?: entry.coverUrl,
                    episodeNumber = entry.lastChapterNumber?.toInt(),
                    episodeTitle = epTitle ?: chLabel,
                    episodeThumbnail = entry.bannerUrl ?: entry.coverUrl,
                    resumePositionMs = 0L,
                    resumeProgressFraction = entry.progressFraction,
                    durationMs = 0L,
                    progressFraction = entry.progressFraction.coerceIn(0.01f, 0.99f),
                    isWatched = chapterKey(entry.lastChapterNumber, entry.lastChapterNumberLabel) in entry.readChapterKeys,
                )
            }

    fun mangaIdFromItem(item: ContinueWatchingItem): Int? =
        if (item.parentMetaType.equals(MangaContinueWatchingType, ignoreCase = true)) {
            item.parentMetaId.removePrefix(MangaIdPrefix).toIntOrNull()
        } else {
            null
        }

    fun isMangaItem(item: ContinueWatchingItem): Boolean =
        item.parentMetaType.equals(MangaContinueWatchingType, ignoreCase = true)
}

internal fun chapterKey(number: Double?, label: String): String {
    if (number != null) {
        val rounded = number.toLong()
        return if (abs(number - rounded.toDouble()) < 0.0001) {
            rounded.toString()
        } else {
            number.toString()
        }
    }
    return label.trim().lowercase()
}
