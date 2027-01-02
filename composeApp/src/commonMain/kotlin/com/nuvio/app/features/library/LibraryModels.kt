package com.nuvio.app.features.library

import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.PosterShape
import com.nuvio.app.features.manga.MangaContentType
import com.nuvio.app.features.manga.MangaIdentity
import com.nuvio.app.features.manga.encodeMangaIdentity
import com.nuvio.app.features.manga.isManga
import com.nuvio.app.features.manga.mangaIdentity
import com.nuvio.app.features.manga.mangaIdentityForId
import com.nuvio.app.features.manga.parseMangaIdentity
import com.nuvio.app.features.library.sync.LibrarySyncKey
import com.nuvio.app.features.tracking.TrackingAttributedItem
import com.nuvio.app.features.tracking.TrackingListStatus
import kotlinx.serialization.Serializable

@Serializable
data class LibraryItem(
    val id: String,
    val type: String,
    val name: String,
    val poster: String? = null,
    val banner: String? = null,
    val logo: String? = null,
    val description: String? = null,
    val releaseInfo: String? = null,
    val imdbRating: String? = null,
    val genres: List<String> = emptyList(),
    val posterShape: PosterShape = PosterShape.Poster,
    val addonBaseUrl: String? = null,
    val listKeys: Set<String> = emptySet(),
    val traktRank: Int? = null,
    val listRanks: Map<String, Int> = emptyMap(),
    val imdbId: String? = null,
    val tmdbId: Int? = null,
    val traktId: Int? = null,
    /** Original media category from the tracking provider (e.g. "anime").
     *  Used for UI filtering while [type] stays as "movie"/"series" for meta addon compatibility. */
    val mediaCategory: String? = null,
    val rawPosterUrl: String? = null,
    val landscapePoster: String? = null,
    override val trackingProviderId: String? = null,
    override val trackingProviderItemId: String? = null,
    override val trackingSourceUrl: String? = null,
    val savedAtEpochMs: Long,
    val status: TrackingListStatus? = null,
    val statusUpdatedAt: Long = 0L,
) : TrackingAttributedItem {
    override val trackingContentId: String
        get() = id

    val effectiveStatus: TrackingListStatus
        get() = status ?: TrackingListStatus.PLAN_TO_WATCH
}

data class LibraryStatusChange(
    val contentId: String,
    val contentType: String,
    val status: TrackingListStatus,
    val statusUpdatedAt: Long,
)

data class LibrarySection(
    val type: String,
    val displayTitle: String,
    val items: List<LibraryItem>,
)

internal fun librarySectionItemKey(sectionType: String, item: LibraryItem): String =
    "$sectionType|${item.type}|${item.id}"

enum class LibrarySourceMode {
    LOCAL,
    TRAKT,
    SIMKL,
    MDBLIST,
    ANILIST,
    WETRAKR,
    PUBLICMETADB,
}

data class LibraryUiState(
    val sourceMode: LibrarySourceMode = LibrarySourceMode.LOCAL,
    val items: List<LibraryItem> = emptyList(),
    val sections: List<LibrarySection> = emptyList(),
    val isLoaded: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

fun MetaDetails.toLibraryItem(savedAtEpochMs: Long): LibraryItem =
    normalizeLibraryItem(
        LibraryItem(
            id = id,
            type = type,
            name = name,
            poster = poster,
            banner = background,
            logo = logo,
            description = description,
            releaseInfo = releaseInfo,
            imdbRating = imdbRating,
            genres = genres,
            posterShape = PosterShape.Poster,
            imdbId = id.takeIf { it.startsWith("tt") },
            savedAtEpochMs = savedAtEpochMs,
        ),
    )

fun MetaPreview.toLibraryItem(savedAtEpochMs: Long): LibraryItem =
    normalizeLibraryItem(
        LibraryItem(
            id = id,
            type = type,
            name = name,
            poster = poster,
            banner = banner,
            logo = logo,
            description = description,
            releaseInfo = releaseInfo,
            imdbRating = imdbRating,
            genres = genres,
            posterShape = posterShape,
            imdbId = id.takeIf { it.startsWith("tt") },
            savedAtEpochMs = savedAtEpochMs,
        ),
    )

/**
 * Normalizes a manga item to its canonical or source-bound library id and the `manga` type.
 * Plain numeric manga ids become `manga:<id>`; composite manga ids arriving with another type
 * (e.g. legacy server payloads) become the matching manga type. Non-manga items are unchanged.
 */
internal fun normalizeLibraryItem(item: LibraryItem): LibraryItem {
    val identity = mangaIdentityForId(item.id, item.type) ?: return item
    if (item.id == identity.libraryItemId && item.type == MangaContentType) return item
    return item.copy(id = identity.libraryItemId, type = MangaContentType)
}

internal fun normalizeLibraryItems(items: Collection<LibraryItem>): List<LibraryItem> {
    val byKey = LinkedHashMap<String, LibraryItem>()
    items.forEach { raw ->
        val item = normalizeLibraryItem(raw)
        val key = libraryItemKey(item.id, item.type)
        val existing = byKey[key]
        byKey[key] = if (existing == null) item else mergeLibraryItems(existing, item)
    }
    return byKey.values.toList()
}

private fun mergeLibraryItems(existing: LibraryItem, incoming: LibraryItem): LibraryItem {
    val chosen = if (incoming.savedAtEpochMs >= existing.savedAtEpochMs) incoming else existing
    val fallback = if (chosen === incoming) existing else incoming
    return chosen.copy(
        status = chosen.status ?: fallback.status,
        statusUpdatedAt = chosen.statusUpdatedAt.takeIf { it != 0L } ?: fallback.statusUpdatedAt,
    )
}

internal fun isSyncableLibrarySyncKey(key: LibrarySyncKey): Boolean =
    !isLocalOnlySyncTarget(key.contentId, key.contentType)

internal val LibraryItem.isLocalOnlyLibraryItem: Boolean
    get() = isManga || parseMangaIdentity(id) != null

internal fun LibraryItem.sharedMangaIdentity(): MangaIdentity? = mangaIdentity

fun LibraryItem.toMetaPreview(): MetaPreview =
    MetaPreview(
        id = id,
        type = type,
        name = name,
        poster = poster,
        banner = banner,
        logo = logo,
        posterShape = posterShape,
        description = description,
        releaseInfo = releaseInfo,
        imdbRating = imdbRating,
        genres = genres,
        rawPosterUrl = rawPosterUrl,
        landscapePoster = landscapePoster,
    )
