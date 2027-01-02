package com.nuvio.app.features.manga

import com.nuvio.app.features.watched.watchedItemKeys
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MangaIdentityTest {

    @Test
    fun `canonical identity encodes and decodes without a source binding`() {
        val identity = MangaIdentity(mangaId = 42)

        assertEquals("manga:42", identity.libraryItemId)
        assertEquals(MangaIdentity(mangaId = 42), parseMangaIdentity("manga:42"))
        assertEquals(MangaIdentity(mangaId = 42), mangaIdentityForId("42", MangaContentType))
    }

    @Test
    fun `source-bound identity encodes and decodes exact binding`() {
        val binding = validMangaSourceBinding(7L, "https://example.com/manga/1")
        val identity = MangaIdentity(mangaId = 42, sourceBinding = binding)

        assertEquals("manga:42:source:7:https://example.com/manga/1", identity.libraryItemId)
        assertEquals(identity, parseMangaIdentity(identity.libraryItemId))
        assertEquals(binding, parseMangaIdentity(identity.libraryItemId)?.sourceBinding)
    }

    @Test
    fun `malformed or partial source tails fall back to canonical`() {
        assertEquals(MangaIdentity(mangaId = 42), parseMangaIdentity("manga:42:source:0:https://example.com"))
        assertEquals(MangaIdentity(mangaId = 42), parseMangaIdentity("manga:42:source:7:"))
        assertEquals(MangaIdentity(mangaId = 42), parseMangaIdentity("manga:42:source:abc:url"))
        assertNull(parseMangaIdentity("manga:0"))
        assertNull(parseMangaIdentity("manga:abc"))
    }

    @Test
    fun `distinct source bindings remain distinct identities`() {
        val first = MangaIdentity(mangaId = 42, sourceBinding = validMangaSourceBinding(1L, "https://a"))
        val second = MangaIdentity(mangaId = 42, sourceBinding = validMangaSourceBinding(2L, "https://a"))
        val third = MangaIdentity(mangaId = 42, sourceBinding = validMangaSourceBinding(1L, "https://b"))

        val ids = listOf(first, second, third).map { it.libraryItemId }.toSet()
        assertEquals(3, ids.size)
    }

    @Test
    fun `composite manga ids arriving with a non-manga type still resolve as manga`() {
        val identity = mangaIdentityForId("manga:42:source:7:https://example.com", "series")

        assertEquals(42, identity?.mangaId)
        assertTrue(identity?.isSourceBound == true)
        assertEquals("manga", isMangaContent("series", "manga:42:source:7:https://example.com").toString())
    }

    @Test
    fun `manga read state uses canonical watched key`() {
        val bound = MangaIdentity(mangaId = 42, sourceBinding = validMangaSourceBinding(7L, "https://example.com"))
        val watchedKeys = setOf(watchedItemKeys(type = MangaContentType, id = bound.canonicalItemId).first())

        assertTrue(isMangaRead(bound, watchedKeys))
        assertEquals(bound.canonicalItemId, bound.readWatchedItem(name = "Title", poster = null).id)
    }

    @Test
    fun `isMangaContent rejects non-manga types and ids`() {
        assertFalse(isMangaContent("movie", "tt123"))
        assertFalse(isMangaContent("series", "series:42"))
        assertTrue(isMangaContent("manga", "42"))
        assertTrue(isMangaContent("movie", "manga:42"))
    }
}