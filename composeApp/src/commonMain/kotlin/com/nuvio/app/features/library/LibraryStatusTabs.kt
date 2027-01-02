package com.nuvio.app.features.library

import com.nuvio.app.features.manga.MangaContentType
import com.nuvio.app.features.manga.isManga
import com.nuvio.app.features.tracking.TrackingLibraryTab
import com.nuvio.app.features.tracking.TrackingLibraryTabKind
import com.nuvio.app.features.tracking.TrackingListStatus
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.library_manga_completed
import nuvio.composeapp.generated.resources.library_manga_dropped
import nuvio.composeapp.generated.resources.library_manga_on_hold
import nuvio.composeapp.generated.resources.library_manga_plan_to_read
import nuvio.composeapp.generated.resources.library_manga_reading
import nuvio.composeapp.generated.resources.library_status_completed
import nuvio.composeapp.generated.resources.library_status_dropped
import nuvio.composeapp.generated.resources.library_status_on_hold
import nuvio.composeapp.generated.resources.library_status_plan_to_watch
import nuvio.composeapp.generated.resources.library_status_watching
import org.jetbrains.compose.resources.StringResource

internal const val LOCAL_LIBRARY_ALL_KEY = "local:all"
private const val LOCAL_LIBRARY_STATUS_GROUP = "local:status"
private const val LOCAL_MANGA_STATUS_GROUP = "local:manga:status"

internal val LibrarySeriesTypes = setOf("series", "tv", "show", "tvshow", "anime")

private val SeriesOnlyStatuses = setOf(TrackingListStatus.WATCHING, TrackingListStatus.ON_HOLD)

internal val TrackingListStatus.titleResource: StringResource
    get() = when (this) {
        TrackingListStatus.WATCHING -> Res.string.library_status_watching
        TrackingListStatus.PLAN_TO_WATCH -> Res.string.library_status_plan_to_watch
        TrackingListStatus.ON_HOLD -> Res.string.library_status_on_hold
        TrackingListStatus.COMPLETED -> Res.string.library_status_completed
        TrackingListStatus.DROPPED -> Res.string.library_status_dropped
    }

internal fun TrackingListStatus.localizedTitle(): String =
    localizedStringOrDefault(
        resource = titleResource,
        fallback = when (this) {
            TrackingListStatus.WATCHING -> "Watching"
            TrackingListStatus.PLAN_TO_WATCH -> "Plan to Watch"
            TrackingListStatus.ON_HOLD -> "On Hold"
            TrackingListStatus.COMPLETED -> "Completed"
            TrackingListStatus.DROPPED -> "Dropped"
        },
    )

internal fun TrackingListStatus.mangaTitleResource: StringResource
    get() = when (this) {
        TrackingListStatus.WATCHING -> Res.string.library_manga_reading
        TrackingListStatus.PLAN_TO_WATCH -> Res.string.library_manga_plan_to_read
        TrackingListStatus.ON_HOLD -> Res.string.library_manga_on_hold
        TrackingListStatus.COMPLETED -> Res.string.library_manga_completed
        TrackingListStatus.DROPPED -> Res.string.library_manga_dropped
    }

internal fun TrackingListStatus.localizedMangaTitle(): String =
    localizedStringOrDefault(
        resource = mangaTitleResource,
        fallback = when (this) {
            TrackingListStatus.WATCHING -> "Reading • Manga"
            TrackingListStatus.PLAN_TO_WATCH -> "Plan to Read • Manga"
            TrackingListStatus.ON_HOLD -> "On Hold • Manga"
            TrackingListStatus.COMPLETED -> "Completed • Manga"
            TrackingListStatus.DROPPED -> "Dropped • Manga"
        },
    )

internal fun localLibraryStatusKey(status: TrackingListStatus): String =
    "$LOCAL_LIBRARY_STATUS_GROUP:${status.wireValue}"

internal fun isLocalLibraryStatusKey(key: String): Boolean =
    TrackingListStatus.entries.any { status -> localLibraryStatusKey(status) == key }

internal fun localMangaStatusKey(status: TrackingListStatus): String =
    "$LOCAL_MANGA_STATUS_GROUP:${status.wireValue}"

internal fun isLocalMangaStatusKey(key: String): Boolean =
    TrackingListStatus.entries.any { status -> localMangaStatusKey(status) == key }

internal fun isLocalMangaStatusKeyForItem(item: LibraryItem, key: String): Boolean =
    item.isManga && isLocalMangaStatusKey(key)

internal fun localMangaStatusTabs(): List<TrackingLibraryTab> =
    TrackingListStatus.entries.map { status ->
        TrackingLibraryTab(
            key = localMangaStatusKey(status),
            title = status.localizedMangaTitle(),
            providerId = null,
            kind = if (status == TrackingListStatus.PLAN_TO_WATCH) {
                TrackingLibraryTabKind.WATCHLIST
            } else {
                TrackingLibraryTabKind.STATUS
            },
            selectionGroup = LOCAL_MANGA_STATUS_GROUP,
            supportedContentTypes = setOf(MangaContentType),
        )
    }

internal fun localMangaLibraryMembership(status: TrackingListStatus?): Map<String, Boolean> =
    TrackingListStatus.entries.associateTo(linkedMapOf()) { entry ->
        localMangaStatusKey(entry) to (entry == status)
    }

internal fun selectedLocalMangaLibraryStatus(membership: Map<String, Boolean>): TrackingListStatus? =
    TrackingListStatus.entries.firstOrNull { status -> membership[localMangaStatusKey(status)] == true }

internal fun localLibraryStatusTabs(): List<TrackingLibraryTab> =
    TrackingListStatus.entries.map { status ->
        TrackingLibraryTab(
            key = localLibraryStatusKey(status),
            title = status.localizedTitle(),
            providerId = null,
            kind = if (status == TrackingListStatus.PLAN_TO_WATCH) {
                TrackingLibraryTabKind.WATCHLIST
            } else {
                TrackingLibraryTabKind.STATUS
            },
            selectionGroup = LOCAL_LIBRARY_STATUS_GROUP,
            supportedContentTypes = LibrarySeriesTypes.takeIf { status in SeriesOnlyStatuses },
        )
    }

internal fun localLibraryMembership(status: TrackingListStatus?): Map<String, Boolean> =
    TrackingListStatus.entries.associateTo(linkedMapOf()) { entry ->
        localLibraryStatusKey(entry) to (entry == status)
    }

internal fun selectedLocalLibraryStatus(membership: Map<String, Boolean>): TrackingListStatus? =
    TrackingListStatus.entries.firstOrNull { status -> membership[localLibraryStatusKey(status)] == true }
        ?: selectedLocalMangaLibraryStatus(membership)

internal fun localLibraryStatusSections(items: List<LibraryItem>): List<LibrarySection> =
    TrackingListStatus.entries.mapNotNull { status ->
        items.filter { item -> !item.isManga && item.effectiveStatus == status }
            .takeIf { statusItems -> statusItems.isNotEmpty() }
            ?.let { statusItems ->
                LibrarySection(
                    type = localLibraryStatusKey(status),
                    displayTitle = status.localizedTitle(),
                    items = statusItems,
                )
            }
    }

internal fun localMangaStatusSections(items: List<LibraryItem>): List<LibrarySection> =
    TrackingListStatus.entries.mapNotNull { status ->
        items.filter { item -> item.isManga && item.effectiveStatus == status }
            .takeIf { statusItems -> statusItems.isNotEmpty() }
            ?.let { statusItems ->
                LibrarySection(
                    type = localMangaStatusKey(status),
                    displayTitle = status.localizedMangaTitle(),
                    items = statusItems,
                )
            }
    }

internal fun localLibrarySections(items: List<LibraryItem>): List<LibrarySection> =
    localLibraryStatusSections(items) + localMangaStatusSections(items)
