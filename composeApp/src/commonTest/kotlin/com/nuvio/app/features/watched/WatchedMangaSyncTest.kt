package com.nuvio.app.features.watched

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WatchedMangaSyncTest {

    @Test
    fun `merge snapshot preserves local manga and ignores remote manga`() {
        val manga = watchedItem(id = "manga:42", type = "manga", markedAtEpochMs = 5_000L)
        val remoteMovie = watchedItem(id = "movie", type = "movie", markedAtEpochMs = 1_000L)
        val remoteManga = watchedItem(id = "manga:99", type = "manga", markedAtEpochMs = 2_000L)

        val merged = mergeWatchedSnapshot(
            serverItems = listOf(remoteMovie, remoteManga),
            localItems = listOf(manga),
            dirtyKeys = emptySet(),
        )

        assertEquals(setOf(watchedItemKey(manga.type, manga.id), watchedItemKey(remoteMovie.type, remoteMovie.id)), merged.items.keys)
        assertFalse(merged.items.containsKey(watchedItemKey(remoteManga.type, remoteManga.id)))
        assertEquals(manga, merged.items[watchedItemKey(manga.type, manga.id)])
    }

    @Test
    fun `merge snapshot preserves local manga even when dirty and does not keep manga dirty`() {
        val manga = watchedItem(id = "manga:42", type = "manga", markedAtEpochMs = 5_000L)
        val key = watchedItemKey(manga.type, manga.id)

        val merged = mergeWatchedSnapshot(
            serverItems = emptyList(),
            localItems = listOf(manga),
            dirtyKeys = setOf(key),
        )

        assertEquals(mapOf(key to manga), merged.items)
        assertTrue(merged.dirtyKeys.isEmpty())
    }

    @Test
    fun `acknowledge successful push does not acknowledge manga dirty key`() {
        val manga = watchedItem(id = "manga:42", type = "manga", markedAtEpochMs = 5_000L)
        val pushedMovie = watchedItem(id = "movie", type = "movie", markedAtEpochMs = 1_000L)
        val mangaKey = watchedItemKey(manga.type, manga.id)
        val movieKey = watchedItemKey(pushedMovie.type, pushedMovie.id)

        val remaining = acknowledgeSuccessfulWatchedPush(
            currentItems = mapOf(mangaKey to manga, movieKey to pushedMovie),
            dirtyKeys = setOf(mangaKey, movieKey),
            pushedItems = listOf(manga, pushedMovie),
        )

        assertEquals(setOf(mangaKey), remaining)
    }

    @Test
    fun `watched sync items excludes manga but keeps server and other content`() {
        val manga = watchedItem(id = "manga:42", type = "manga")
        val movie = watchedItem(id = "tt1", type = "movie")
        val server = watchedItem(id = "server:1", type = "series")

        val synced = watchedSyncItems(listOf(manga, movie, server))

        assertEquals(listOf(movie, server), synced)
    }

    private fun watchedItem(
        id: String,
        type: String,
        markedAtEpochMs: Long = 1_000L,
    ): WatchedItem =
        WatchedItem(
            id = id,
            type = type,
            name = id,
            markedAtEpochMs = markedAtEpochMs,
        )
}