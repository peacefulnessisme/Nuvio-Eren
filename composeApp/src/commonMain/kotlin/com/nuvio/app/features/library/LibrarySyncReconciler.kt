package com.nuvio.app.features.library

import com.nuvio.app.features.library.sync.LibraryDeltaEvent
import com.nuvio.app.features.library.sync.LibrarySyncKey

internal data class LibrarySnapshotReconciliation(
    val itemsByKey: MutableMap<String, LibraryItem>,
    val pendingUpsertKeysByKey: MutableMap<String, LibrarySyncKey>,
    val pendingDeleteKeysByKey: MutableMap<String, LibrarySyncKey>,
    val preservedLocalItems: Boolean,
)

internal data class LibraryDeltaReconciliation(
    val itemsByKey: MutableMap<String, LibraryItem>,
    val changed: Boolean,
    val cursorEventId: Long,
)

internal fun reconcileLibrarySnapshot(
    serverItems: Collection<LibraryItem>,
    localItemsByKey: Map<String, LibraryItem>,
    pendingUpsertKeysByKey: Map<String, LibrarySyncKey>,
    pendingDeleteKeysByKey: Map<String, LibrarySyncKey>,
): LibrarySnapshotReconciliation {
    val pendingUpserts = pendingUpsertKeysByKey.filterValues(::isSyncableLibrarySyncKey).toMutableMap()
    val pendingDeletes = pendingDeleteKeysByKey.filterValues(::isSyncableLibrarySyncKey).toMutableMap()

    val localOnlyItems = localItemsByKey.filterValues { item ->
        isLocalOnlySyncTarget(item.id, item.type)
    }
    val syncableLocalItems = localItemsByKey.filterNot { (_, item) ->
        isLocalOnlySyncTarget(item.id, item.type)
    }

    val serverItemsByKey = serverItems
        .filterNot { item -> isLocalOnlySyncTarget(item.id, item.type) }
        .associateTo(mutableMapOf()) { item ->
            val key = libraryItemKey(item.id, item.type)
            key to item.withPreservedLocalStatus(syncableLocalItems[key])
        }
    pendingDeletes.keys.forEach(serverItemsByKey::remove)
    pendingUpserts.keys.forEach { key ->
        val localItem = localItemsByKey[key] ?: return@forEach
        if (isLocalOnlySyncTarget(localItem.id, localItem.type)) return@forEach
        serverItemsByKey[key] = localItem.withNewerStatusFrom(serverItemsByKey[key])
    }

    val itemsByKey = mutableMapOf<String, LibraryItem>()
    itemsByKey.putAll(localOnlyItems)
    itemsByKey.putAll(serverItemsByKey)
    pendingUpserts.keys.forEach { key ->
        val localItem = localItemsByKey[key] ?: return@forEach
        if (isLocalOnlySyncTarget(localItem.id, localItem.type)) return@forEach
        itemsByKey[key] = localItem.withNewerStatusFrom(itemsByKey[key])
    }
    pendingDeletes.keys.forEach(itemsByKey::remove)

    return LibrarySnapshotReconciliation(
        itemsByKey = itemsByKey,
        pendingUpsertKeysByKey = pendingUpserts,
        pendingDeleteKeysByKey = pendingDeletes,
        preservedLocalItems = localOnlyItems.isNotEmpty() ||
            pendingUpserts.isNotEmpty() ||
            pendingDeletes.isNotEmpty(),
    )
}

internal fun reconcileLibraryDelta(
    events: Collection<LibraryDeltaEvent>,
    currentItemsByKey: Map<String, LibraryItem>,
    pendingUpsertKeysByKey: Map<String, LibrarySyncKey>,
    pendingDeleteKeysByKey: Map<String, LibrarySyncKey>,
    currentCursorEventId: Long,
): LibraryDeltaReconciliation {
    val pendingUpserts = pendingUpsertKeysByKey.filterValues(::isSyncableLibrarySyncKey).toMutableMap()
    val pendingDeletes = pendingDeleteKeysByKey.filterValues(::isSyncableLibrarySyncKey).toMutableMap()
    val items = currentItemsByKey.toMutableMap()

    events.sortedBy(LibraryDeltaEvent::eventId).forEach { event ->
        if (isLocalOnlySyncTarget(event.item.id, event.item.type)) return@forEach
        val key = libraryItemKey(event.item.id, event.item.type)
        val operation = event.operation.trim().lowercase()
        if (key in pendingDeletes) return@forEach
        if (key in pendingUpserts) {
            if (operation == "upsert") items[key]?.let { item -> items[key] = item.withNewerStatusFrom(event.item) }
            return@forEach
        }

        when (operation) {
            "upsert" -> items[key] = event.item.withPreservedLocalStatus(items[key])
            "delete" -> items.remove(key)
        }
    }

    return LibraryDeltaReconciliation(
        itemsByKey = items,
        changed = items != currentItemsByKey,
        cursorEventId = maxOf(
            currentCursorEventId,
            events.maxOfOrNull(LibraryDeltaEvent::eventId) ?: currentCursorEventId,
        ),
    )
}

private fun LibraryItem.withPreservedLocalStatus(localItem: LibraryItem?): LibraryItem =
    if (status == null && localItem?.status != null) {
        copy(status = localItem.status, statusUpdatedAt = localItem.statusUpdatedAt)
    } else {
        this
    }

private fun LibraryItem.withNewerStatusFrom(remoteItem: LibraryItem?): LibraryItem {
    val remoteStatus = remoteItem?.status ?: return this
    return if (remoteItem.statusUpdatedAt > statusUpdatedAt) {
        copy(status = remoteStatus, statusUpdatedAt = remoteItem.statusUpdatedAt)
    } else {
        this
    }
}