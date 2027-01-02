package com.nuvio.app.features.library

import com.nuvio.app.features.library.sync.LibrarySyncKey
import com.nuvio.app.features.manga.MangaContentType
import com.nuvio.app.features.manga.canonicalMangaIdentityId
import com.nuvio.app.features.manga.mangaIdentityForId
import com.nuvio.app.features.tracking.TrackingListStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryMangaIdentityTest {

    @Test
    fun `normalization converts legacy plain and composite manga ids`() {
        val plain = normalizeLibraryItem(libraryItem(id = "42", type = "manga", savedAtEpochMs = 5L))
        val composite = normalizeLibraryItem(libraryItem(id = "manga:7:source:2:url", type = "series", savedAtEpochMs = 7L))

        assertEquals("manga:42", plain.id)
        assertEquals(MangaContentType, plain.type)
        assertEquals("manga:7:source:2:url", composite.id)
        assertEquals(MangaContentType, composite.type)
    }

    @Test
    fun `complete profile load normalizes legacy and pending keys and drops manga pending sync`() {
        val state = LibraryLocalState()
        val token = state.beginProfileLoad(profileId = 1).snapshot.token
        val snapshot = state.completeProfileLoad(
            token = token,
            activeProfileId = 1,
            items = listOf(
                libraryItem(id = "42", type = "manga", savedAtEpochMs = 5L, status = TrackingListStatus.WATCHING),
                libraryItem(id = "manga:7:source:2:url", type = "series", savedAtEpochMs = 7L),
            ),
            pendingUpsertKeys = listOf(
                LibrarySyncKey(contentId = "42", contentType = "manga"),
                LibrarySyncKey(contentId = "movie", contentType = "movie"),
            ),
            pendingDeleteKeys = listOf(
                LibrarySyncKey(contentId = "42", contentType = "manga"),
                LibrarySyncKey(contentId = "movie", contentType = "movie"),
            ),
        )!!

        assertEquals(setOf("manga:42", "manga:7:source:2:url"), snapshot.items.map { it.id }.toSet())
        assertTrue(snapshot.items.all { it.type == MangaContentType })
        assertEquals(5L, snapshot.items.first { it.id == "manga:42" }.savedAtEpochMs)
        assertEquals(TrackingListStatus.WATCHING, snapshot.items.first { it.id == "manga:42" }.status)
        assertEquals(listOf("movie"), snapshot.pendingUpsertKeys.map { it.contentId })
        assertEquals(listOf("movie"), snapshot.pendingDeleteKeys.map { it.contentId })
        assertEquals(listOf("manga:42"), snapshot.items.filter { it.id == "manga:42" }.map { it.id })
    }

    @Test
    fun `source-bound upsert migrates canonical unbound entry and preserves saved state`() {
        val state = loadedState(listOf(libraryItem(id = "manga:42", type = "manga", savedAtEpochMs = 10L, status = TrackingListStatus.COMPLETED)))
        val bound = libraryItem(id = "manga:42:source:7:url", type = "manga", savedAtEpochMs = 0L)

        val snapshot = state.upsert(bound)

        assertEquals(1, snapshot.items.size)
        assertEquals("manga:42:source:7:url", snapshot.items.single().id)
        assertEquals(10L, snapshot.items.single().savedAtEpochMs)
        assertEquals(TrackingListStatus.COMPLETED, snapshot.items.single().status)
        assertTrue(snapshot.pendingUpsertKeys.isEmpty())
    }

    @Test
    fun `distinct source bindings stay independent`() {
        val state = loadedState(emptyList())
        state.upsert(libraryItem(id = "manga:42:source:1:url-a", type = "manga", savedAtEpochMs = 1L))
        state.upsert(libraryItem(id = "manga:42:source:2:url-b", type = "manga", savedAtEpochMs = 2L))

        val first = state.findLibraryItem("manga:42:source:1:url-a", "manga")
        val second = state.findLibraryItem("manga:42:source:2:url-b", "manga")
        assertEquals(1L, first?.mangaIdentity?.sourceBinding?.sourceId)
        assertEquals(2L, second?.mangaIdentity?.sourceBinding?.sourceId)
    }

    @Test
    fun `unbound lookup does not select source-bound entry`() {
        val state = loadedState(listOf(libraryItem(id = "manga:42:source:7:url", type = "manga", savedAtEpochMs = 1L)))

        assertNull(state.findLibraryItem("manga:42", "manga"))
        assertFalse(state.containsLibraryItem("manga:42", "manga"))
    }

    @Test
    fun `typed removal removes only the selected binding`() {
        val state = loadedState(
            listOf(
                libraryItem(id = "manga:42:source:1:url-a", type = "manga", savedAtEpochMs = 1L),
                libraryItem(id = "manga:42:source:2:url-b", type = "manga", savedAtEpochMs = 2L),
            ),
        )

        val result = state.remove(id = "manga:42:source:1:url-a", type = "manga")

        assertEquals(1, result.affectedCount)
        assertEquals(1, state.snapshot().items.size)
        assertEquals("manga:42:source:2:url-b", state.snapshot().items.single().id)
    }

    @Test
    fun `manga upsert and removal do not queue server sync keys`() {
        val state = loadedState(emptyList())

        val saved = state.upsert(libraryItem(id = "manga:42", type = "manga", savedAtEpochMs = 1L)).snapshot
        assertTrue(saved.pendingUpsertKeys.isEmpty())

        val removed = state.remove(id = "manga:42", type = "manga").snapshot
        assertTrue(removed.pendingDeleteKeys.isEmpty())
    }

    @Test
    fun `normal movie sync keys remain queued`() {
        val state = loadedState(emptyList())

        val saved = state.upsert(libraryItem(id = "movie", type = "movie", savedAtEpochMs = 1L)).snapshot
        assertEquals(listOf("movie"), saved.pendingUpsertKeys.map { it.contentId })

        val removed = state.remove(id = "movie", type = "movie").snapshot
        assertEquals(listOf("movie"), removed.pendingDeleteKeys.map { it.contentId })
    }

    @Test
    fun `canonical manga identity id remains stable`() {
        assertEquals("manga:42", canonicalMangaIdentityId(42))
        assertEquals(42, mangaIdentityForId("manga:42:source:7:url", "manga")?.mangaId)
    }

    private fun loadedState(items: List<LibraryItem>): LibraryLocalState {
        val state = LibraryLocalState()
        val token = state.beginProfileLoad(profileId = 1).snapshot.token
        state.completeProfileLoad(token = token, activeProfileId = 1, items = items)
        return state
    }

    private fun libraryItem(
        id: String,
        type: String,
        savedAtEpochMs: Long = 1L,
        status: TrackingListStatus? = null,
    ): LibraryItem =
        LibraryItem(
            id = id,
            type = type,
            name = id,
            savedAtEpochMs = savedAtEpochMs,
            status = status,
            statusUpdatedAt = if (status == null) 0L else savedAtEpochMs,
        )
}