package com.nuvio.app.features.manga

import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.library.LibraryItem
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watched.watchedItemKeys

const val MangaContentType = "manga"

private const val MangaIdentityPrefix = "manga:"
private const val MangaSourceMarker = ":source:"

/**
 * The source-local half of a manga identity. A source id without a manga URL (or a URL without
 * a source id) is not a valid binding and must stay on the canonical AniList identity.
 */
data class MangaSourceBinding(
    val sourceId: Long,
    val sourceMangaUrl: String,
)

/**
 * Stable, title-independent identity for a manga.
 *
 * Unbound entries are keyed by their canonical AniList manga id. Once a user has selected/resolved
 * a specific Mihon extension and source-local manga URL, the entry keeps the canonical id for
 * reading state while encoding the exact source pair for reopening.
 */
data class MangaIdentity(
    val mangaId: Int,
    val sourceBinding: MangaSourceBinding? = null,
) {
    val isSourceBound: Boolean
        get() = sourceBinding != null

    /** Identity used for library persistence and navigation. */
    val libraryItemId: String
        get() = encodeMangaIdentity(this)

    /** Canonical identity used for manga-level read state so source binding changes never lose it. */
    val canonicalItemId: String
        get() = canonicalMangaIdentityId(mangaId)

    fun withSourceBinding(binding: MangaSourceBinding?): MangaIdentity =
        copy(sourceBinding = binding)
}

fun validMangaSourceBinding(sourceId: Long?, sourceUrl: String?): MangaSourceBinding? {
    if (sourceId == null || sourceId <= 0L) return null
    val url = sourceUrl?.trim().orEmpty()
    if (url.isEmpty()) return null
    return MangaSourceBinding(sourceId = sourceId, sourceMangaUrl = url)
}

fun canonicalMangaIdentityId(mangaId: Int): String = "$MangaIdentityPrefix$mangaId"

fun encodeMangaIdentity(identity: MangaIdentity): String {
    if (identity.mangaId <= 0) return ""
    val binding = identity.sourceBinding
        ?.let { validMangaSourceBinding(it.sourceId, it.sourceMangaUrl) }
    return if (binding == null) {
        canonicalMangaIdentityId(identity.mangaId)
    } else {
        "$MangaIdentityPrefix${identity.mangaId}$MangaSourceMarker${binding.sourceId}:${binding.sourceMangaUrl}"
    }
}

/**
 * Parses both canonical and source-bound manga ids. Malformed/partial source bindings fall back to
 * the canonical AniList identity rather than being treated as a source-local unique id.
 */
fun parseMangaIdentity(rawId: String): MangaIdentity? {
    val trimmed = rawId.trim()
    if (!trimmed.startsWith(MangaIdentityPrefix)) return null
    val rest = trimmed.removePrefix(MangaIdentityPrefix)
    val markerIndex = rest.indexOf(MangaSourceMarker)
    val mangaIdText = if (markerIndex >= 0) rest.substring(0, markerIndex) else rest
    val mangaId = mangaIdText.toIntOrNull()?.takeIf { it > 0 } ?: return null
    if (markerIndex >= 0) {
        val tail = rest.substring(markerIndex + MangaSourceMarker.length)
        val separator = tail.indexOf(':')
        if (separator > 0) {
            val sourceId = tail.substring(0, separator).toLongOrNull()
            val url = tail.substring(separator + 1)
            validMangaSourceBinding(sourceId, url)?.let { binding ->
                return MangaIdentity(mangaId = mangaId, sourceBinding = binding)
            }
        }
    }
    return MangaIdentity(mangaId = mangaId)
}

/**
 * True for any manga-shaped content: a manga type, or any id encoded by [parseMangaIdentity]
 * (canonical or source-bound). This is intentionally independent of the item's declared type so
 * composite manga ids cannot leak back out through a non-manga type.
 */
fun isMangaContent(type: String?, id: String?): Boolean =
    type?.trim()?.equals(MangaContentType, ignoreCase = true) == true ||
        (id != null && parseMangaIdentity(id) != null)

/**
 * Resolves an identity from a persisted item id/type. Plain numeric ids for manga are normalized to
 * the canonical `manga:<id>` form; non-manga ids never resolve unless they use the manga codec.
 */
fun mangaIdentityForId(rawId: String, type: String = MangaContentType): MangaIdentity? {
    parseMangaIdentity(rawId)?.let { return it }
    if (!type.trim().equals(MangaContentType, ignoreCase = true)) return null
    val numericId = rawId.trim().toIntOrNull()?.takeIf { it > 0 } ?: return null
    return MangaIdentity(mangaId = numericId)
}

fun MangaIdentity.forSourceBinding(binding: MangaSourceBinding?): MangaIdentity =
    copy(sourceBinding = validMangaSourceBinding(binding?.sourceId, binding?.sourceMangaUrl))

val LibraryItem.isManga: Boolean
    get() = type.trim().equals(MangaContentType, ignoreCase = true) || parseMangaIdentity(id) != null

val LibraryItem.mangaIdentity: MangaIdentity?
    get() = mangaIdentityForId(id, type)

fun MetaPreview.toMangaIdentity(): MangaIdentity? = mangaIdentityForId(id, type)

fun MangaProgressEntry.sourceBinding(): MangaSourceBinding? =
    validMangaSourceBinding(lastSourceId, lastSourceUrl)

fun MangaProgressEntry.mangaIdentity(): MangaIdentity =
    MangaIdentity(mangaId = mangaId, sourceBinding = sourceBinding())

fun MangaDetails.mangaIdentity(sourceBinding: MangaSourceBinding? = null): MangaIdentity =
    MangaIdentity(mangaId = id, sourceBinding = sourceBinding)

fun MangaDetails.toLibraryItem(
    identity: MangaIdentity = mangaIdentity(),
    savedAtEpochMs: Long,
    status: com.nuvio.app.features.tracking.TrackingListStatus? = null,
): LibraryItem {
    val cover = coverImage.extraLarge ?: coverImage.large
    val displayTitle = title.english?.takeIf { it.isNotBlank() }
        ?: title.userPreferred.takeIf { it.isNotBlank() }
        ?: title.romaji.orEmpty()
    return LibraryItem(
        id = identity.libraryItemId,
        type = MangaContentType,
        name = displayTitle,
        poster = cover,
        banner = bannerImage ?: cover,
        logo = null,
        description = description,
        releaseInfo = startDate?.year?.toString(),
        genres = genres,
        savedAtEpochMs = savedAtEpochMs,
        status = status,
    )
}

fun MangaIdentity.readWatchedItem(
    name: String,
    poster: String?,
    markedAtEpochMs: Long = 0L,
): WatchedItem =
    WatchedItem(
        id = canonicalItemId,
        type = MangaContentType,
        name = name,
        poster = poster,
        markedAtEpochMs = markedAtEpochMs,
    )

fun isMangaRead(
    identity: MangaIdentity,
    watchedKeys: Set<String>,
): Boolean =
    watchedItemKeys(type = MangaContentType, id = identity.canonicalItemId).any(watchedKeys::contains)

/**
 * Shared read/watched action for the manga detail eye button and poster action sheet. It only
 * updates the manga-level watched flag and never touches library status or chapter progress.
 */
fun toggleMangaRead(
    identity: MangaIdentity,
    name: String,
    poster: String?,
) {
    WatchedRepository.toggleWatched(
        identity.readWatchedItem(name = name, poster = poster, markedAtEpochMs = 0L),
    )
}
