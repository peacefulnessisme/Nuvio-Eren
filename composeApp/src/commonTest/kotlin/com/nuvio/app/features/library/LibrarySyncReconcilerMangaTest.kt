package com.nuvio.app.features.library

import com.nuvio.app.features.library.sync.LibraryDeltaEvent
import com.nuvio.app.features.library.sync.LibrarySyncKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LibrarySyncReconcilerMangaTest {

    @Test
    fun `snapshot preserves local manga and drops server manga`() {
        val localManga = libraryItem(id = "manga:42", type = "manga", savedAtEpochMs = 5L)
        val remoteMovie = libraryItem(id = "movie", type = "movie", savedAtEpochMs = 10L)
        val remoteManga = libraryItem(id = "manga:99", type = "manga", savedAtEpochMs = 20L)

        val result = reconcileLibrarySnapshot(
            serverItems = listOf(remoteMovie, remoteManga),
            localItemsByKey = mapOf(libraryItemKey(localManga.id, localManga.type) to localManga),
            pendingUpsertKeysByKey = emptyMap(),
            pendingDeleteKeysByKey = emptyMap(),
        )

        assertEquals(setOf("manga:42", "movie"), result.itemsByKey.keys)
        assertFalse(result.itemsByKey.containsKey(libraryItemKey("manga:99", "manga")))
        assertTrue(result.preservedLocalItems)
    }

    @Test
    fun `snapshot drops pending manga sync keys`() {
        val localManga = libraryItem(id = "manga:42", type = "manga", savedAtEpochMs = 5L)
        val pendingManga = LibrarySyncKey("manga:42", "manga")

        val result = reconcileLibrarySnapshot(
            serverItems = emptyList(),
            localItemsByKey = mapOf(libraryItemKey(localManga.id, localManga.type) to localManga),
            pendingUpsertKeysByKey = mapOf(libraryItemKey(localManga.id, localManga.type) to pendingManga),
            pendingDeleteKeysByKey = emptyMap(),
        )

        assertTrue(result.pendingUpsertKeysByKey.isEmpty())
        assertTrue(result.itemsByKey.containsKey(libraryItemKey(localManga.id, localManga.type)))
    }

    @Test
    fun `delta ignores manga events but advances cursor`() {
        val existing = libraryItem(id = "movie", type = "movie", savedAtEpochMs = 1L)
        val mangaEvent = LibraryDeltaEvent(
            eventId = 9L,
            operation = "upsert",
            item = libraryItem(id = "manga:42", type = "manga", savedAtEpochMs = 2L),
        )

        val result = reconcileLibraryDelta(
            events = listOf(mangaEvent),
            currentItemsByKey = mapOf(libraryItemKey(existing.id, existing.type) to existing),
            pendingUpsertKeysByKey = emptyMap(),
            pendingDeleteKeysByKey = emptyMap(),
            currentCursorEventId = 1L,
        )

        assertEquals(listOf("movie"), result.itemsByKey.values.map(LibraryItem::id))
        assertEquals(9L, result.cursorEventId)
    }

    private fun libraryItem(id: String, type: String, savedAtEpochMs: Long): LibraryItem =
        LibraryItem(
            id = id,
            type = type,
            name = id,
            savedAtEpochMs = savedAtEpochMs,
        )
}