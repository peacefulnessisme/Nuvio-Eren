package com.nuvio.app.features.manga

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private fun source(id: Long, name: String = "Source $id"): MangaSourceInfo =
    MangaSourceInfo(id = id, name = name, language = "en")

private fun sourceManga(url: String, title: String): SourceManga =
    SourceManga(url = url, title = title, thumbnail = null)

private fun sourceChapter(
    url: String,
    number: Double?,
    name: String = "Chapter $number",
    scanlator: String? = null,
): SourceChapter = SourceChapter(
    url = url,
    name = name,
    number = number,
    scanlator = scanlator,
)

private fun mangaDetails(): MangaDetails = MangaDetails(
    id = 42,
    title = MangaTitle(userPreferred = "Test Manga"),
)

private class FakeGateway(
    extensions: List<MangaExtensionInfo>,
    private val searchResults: Map<Long, List<SourceManga>>,
    private val chapters: MutableMap<String, List<SourceChapter>>,
    private val failingChapterUrls: MutableSet<String> = mutableSetOf(),
) : MangaSourceGateway {
    var extensionsList: List<MangaExtensionInfo> = extensions
    val chapterCalls = mutableListOf<Pair<Long, String>>()

    override suspend fun extensions(includeNsfw: Boolean): List<MangaExtensionInfo> = extensionsList

    override suspend fun search(sourceId: Long, query: String): List<SourceManga> =
        searchResults[sourceId].orEmpty()

    override suspend fun chapters(sourceId: Long, manga: SourceManga): List<SourceChapter> {
        chapterCalls += sourceId to manga.url
        if (manga.url in failingChapterUrls) throw IllegalStateException("source unavailable")
        return chapters[manga.url].orEmpty()
    }
}

private class GatedGateway(
    private val base: FakeGateway,
    private val gate: CompletableDeferred<Unit>,
    private val gatedUrl: String,
) : MangaSourceGateway by base {
    override suspend fun chapters(sourceId: Long, manga: SourceManga): List<SourceChapter> {
        if (manga.url == gatedUrl) gate.await()
        return base.chapters(sourceId, manga)
    }
}

private fun testBrowser(
    gateway: MangaSourceGateway,
    scope: kotlinx.coroutines.CoroutineScope,
): MangaSourceBrowser = MangaSourceBrowser(
    gateway = gateway,
    scope = scope,
    manga = mangaDetails(),
    cover = null,
    includeNsfw = false,
)

class MangaSourceBrowserTest {

    @Test
    fun `catalog exposes ambiguous candidates without auto selecting`() = runTest {
        val gateway = FakeGateway(
            extensions = listOf(
                MangaExtensionInfo(
                    packageName = "dev.miyamoto.ext",
                    name = "Test Extension",
                    trusted = true,
                    sources = listOf(source(1)),
                ),
            ),
            searchResults = mapOf(
                1L to listOf(
                    sourceManga("https://a/manga/1", "Alpha"),
                    sourceManga("https://a/manga/2", "Alpha Rex"),
                ),
            ),
            chapters = mutableMapOf(),
        )

        val browser = testBrowser(gateway, backgroundScope)
        browser.loadCatalog()
        advanceUntilIdle()

        val catalog = browser.catalog.value as MangaSourceCatalogState.Ready
        assertEquals(1, catalog.entries.size)
        assertEquals(2, catalog.entries.single().candidates.size)
        assertTrue(browser.chapters.value is MangaSourceChaptersState.Idle)
    }

    @Test
    fun `a single raw result still requires an explicit selection`() = runTest {
        val gateway = FakeGateway(
            extensions = listOf(
                MangaExtensionInfo("ext", "Test Extension", trusted = true, sources = listOf(source(1))),
            ),
            searchResults = mapOf(1L to listOf(sourceManga("https://a/manga/1", "Only Result"))),
            chapters = mutableMapOf(),
        )

        val browser = testBrowser(gateway, backgroundScope)
        browser.loadCatalog()
        advanceUntilIdle()

        val catalog = browser.catalog.value as MangaSourceCatalogState.Ready
        assertEquals(1, catalog.entries.single().candidates.size)
        assertTrue(browser.chapters.value is MangaSourceChaptersState.Idle)
    }

    @Test
    fun `selecting a candidate loads only that manga chapters`() = runTest {
        val gateway = FakeGateway(
            extensions = listOf(
                MangaExtensionInfo("ext", "Test Extension", trusted = true, sources = listOf(source(1))),
            ),
            searchResults = mapOf(
                1L to listOf(
                    sourceManga("https://a/manga/1", "Alpha"),
                    sourceManga("https://a/manga/2", "Alpha Rex"),
                ),
            ),
            chapters = mutableMapOf(
                "https://a/manga/1" to listOf(sourceChapter("https://a/1/ch1", 1.0)),
                "https://a/manga/2" to listOf(sourceChapter("https://a/2/ch1", 1.0)),
            ),
        )

        val browser = testBrowser(gateway, backgroundScope)
        browser.loadCatalog()
        advanceUntilIdle()
        val candidates = (browser.catalog.value as MangaSourceCatalogState.Ready)
            .entries.single().candidates

        browser.select("Test Extension", source(1), candidates[1])
        advanceUntilIdle()

        val state = browser.chapters.value
        assertTrue(state is MangaSourceChaptersState.Loaded)
        val loaded = state as MangaSourceChaptersState.Loaded
        assertEquals("https://a/manga/2", loaded.selection.manga.url)
        assertEquals(listOf("https://a/2/ch1"), loaded.chapters.map { it.url })
        assertEquals(listOf(1L to "https://a/manga/2"), gateway.chapterCalls.last())
    }

    @Test
    fun `switching sources cancels the older chapter request`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val base = FakeGateway(
            extensions = listOf(
                MangaExtensionInfo("ext", "Test Extension", trusted = true, sources = listOf(source(1))),
            ),
            searchResults = mapOf(
                1L to listOf(
                    sourceManga("https://a/manga/1", "Alpha"),
                    sourceManga("https://b/manga/1", "Beta"),
                ),
            ),
            chapters = mutableMapOf(
                "https://a/manga/1" to listOf(sourceChapter("https://a/1/ch1", 1.0)),
                "https://b/manga/1" to listOf(sourceChapter("https://b/1/ch1", 1.0)),
            ),
        )
        val gateway = GatedGateway(base, gate, gatedUrl = "https://a/manga/1")
        val browser = testBrowser(gateway, backgroundScope)

        browser.loadCatalog()
        advanceUntilIdle()
        val candidates = (browser.catalog.value as MangaSourceCatalogState.Ready)
            .entries.single().candidates
        val alpha = candidates.first { it.url == "https://a/manga/1" }
        val beta = candidates.first { it.url == "https://b/manga/1" }

        browser.select("Test Extension", source(1), alpha)
        assertTrue(browser.chapters.value is MangaSourceChaptersState.Loading)

        browser.select("Test Extension", source(1), beta)
        advanceUntilIdle()
        val loaded = browser.chapters.value as MangaSourceChaptersState.Loaded
        assertEquals("https://b/manga/1", loaded.selection.manga.url)
        assertEquals(listOf("https://b/1/ch1"), loaded.chapters.map { it.url })

        // Releasing the stale request must not overwrite the active source's chapters.
        gate.complete(Unit)
        advanceUntilIdle()
        val finalState = browser.chapters.value
        assertTrue(finalState is MangaSourceChaptersState.Loaded)
        assertEquals("https://b/manga/1", (finalState as MangaSourceChaptersState.Loaded).selection.manga.url)
    }

    @Test
    fun `refresh reloads the active source and replaces its chapters`() = runTest {
        val gateway = FakeGateway(
            extensions = listOf(
                MangaExtensionInfo("ext", "Test Extension", trusted = true, sources = listOf(source(1))),
            ),
            searchResults = mapOf(1L to listOf(sourceManga("https://a/manga/1", "Alpha"))),
            chapters = mutableMapOf(
                "https://a/manga/1" to listOf(sourceChapter("https://a/1/ch1", 1.0)),
            ),
        )
        val browser = testBrowser(gateway, backgroundScope)
        browser.loadCatalog()
        advanceUntilIdle()

        browser.select("Test Extension", source(1), sourceManga("https://a/manga/1", "Alpha"))
        advanceUntilIdle()
        assertEquals(1, (browser.chapters.value as MangaSourceChaptersState.Loaded).chapters.size)

        gateway.chapters["https://a/manga/1"] = listOf(sourceChapter("https://a/1/ch2", 2.0))
        browser.refresh()
        advanceUntilIdle()

        val loaded = browser.chapters.value as MangaSourceChaptersState.Loaded
        assertEquals(listOf("https://a/1/ch2"), loaded.chapters.map { it.url })
        assertEquals(2, gateway.chapterCalls.count { it.second == "https://a/manga/1" })
    }

    @Test
    fun `empty and error states are distinct and retryable`() = runTest {
        val gateway = FakeGateway(
            extensions = listOf(
                MangaExtensionInfo("ext", "Test Extension", trusted = true, sources = listOf(source(1), source(2))),
            ),
            searchResults = mapOf(
                1L to listOf(sourceManga("https://a/manga/1", "Alpha")),
                2L to listOf(sourceManga("https://b/manga/1", "Beta")),
            ),
            chapters = mutableMapOf(
                "https://a/manga/1" to emptyList(),
                "https://b/manga/1" to listOf(sourceChapter("https://b/1/ch1", 1.0)),
            ),
        )
        val browser = testBrowser(gateway, backgroundScope)
        browser.loadCatalog()
        advanceUntilIdle()

        browser.select("Test Extension", source(1), sourceManga("https://a/manga/1", "Alpha"))
        advanceUntilIdle()
        assertTrue(browser.chapters.value is MangaSourceChaptersState.Empty)
        val emptyCalls = gateway.chapterCalls.size

        browser.refresh()
        advanceUntilIdle()
        assertTrue(browser.chapters.value is MangaSourceChaptersState.Empty)
        assertEquals(emptyCalls + 1, gateway.chapterCalls.size)

        gateway.failingChapterUrls += "https://b/manga/1"
        browser.select("Test Extension", source(2), sourceManga("https://b/manga/1", "Beta"))
        advanceUntilIdle()
        val error = browser.chapters.value
        assertTrue(error is MangaSourceChaptersState.Error)
        assertEquals("source unavailable", (error as MangaSourceChaptersState.Error).message)

        gateway.failingChapterUrls.remove("https://b/manga/1")
        browser.refresh()
        advanceUntilIdle()
        val recovered = browser.chapters.value
        assertTrue(recovered is MangaSourceChaptersState.Loaded)
        assertEquals(listOf("https://b/1/ch1"), (recovered as MangaSourceChaptersState.Loaded).chapters.map { it.url })
    }

    @Test
    fun `merge keeps source order and distinct versions while removing exact duplicates`() {
        val first = listOf(
            sourceChapter("https://a/1/ch3", 3.0, "Ch. 3"),
            sourceChapter("https://a/1/ch2", 2.0, "Ch. 2"),
        )
        val overlapping = listOf(
            sourceChapter("https://a/1/ch3", 3.0, "Ch. 3"),
            sourceChapter("https://a/1/ch2", 2.0, "Ch. 2 alternate scan"),
        )
        val version = listOf(
            sourceChapter("https://a/1/ch2b", 2.0, "Ch. 2 alternate", scanlator = "Scan Group"),
        )

        val merged = mergeChapterPages(listOf(first, overlapping, version))

        assertEquals(
            listOf("https://a/1/ch3", "https://a/1/ch2", "https://a/1/ch2b"),
            merged.map { it.url },
        )
        assertEquals(listOf(3.0, 2.0, 2.0), merged.map { it.number })
    }

    @Test
    fun `source binding keeps canonical read identity`() {
        val selection = MangaSourceSelection(
            extensionName = "Test Extension",
            source = source(7),
            manga = sourceManga("https://src/manga/1", "Title"),
        )
        val identity = MangaIdentity(mangaId = 42, sourceBinding = selection.binding)

        assertEquals("manga:42", identity.canonicalItemId)
        assertEquals("manga:42:source:7:https://src/manga/1", identity.libraryItemId)
        assertNotEquals(identity.libraryItemId, identity.canonicalItemId)
    }

    @Test
    fun `restore of a missing source is unavailable and recovers on refresh`() = runTest {
        val gateway = FakeGateway(
            extensions = listOf(
                MangaExtensionInfo("ext", "Test Extension", trusted = true, sources = listOf(source(1))),
            ),
            searchResults = mapOf(1L to listOf(sourceManga("https://a/manga/1", "Alpha"))),
            chapters = mutableMapOf(
                "https://missing/manga/1" to listOf(sourceChapter("https://missing/1/ch1", 1.0)),
            ),
        )
        val browser = testBrowser(gateway, backgroundScope)

        browser.restore(MangaSourceBinding(999L, "https://missing/manga/1"))
        advanceUntilIdle()
        val unavailable = browser.chapters.value
        assertTrue(unavailable is MangaSourceChaptersState.Unavailable)
        assertEquals(
            "https://missing/manga/1",
            (unavailable as MangaSourceChaptersState.Unavailable).binding.sourceMangaUrl,
        )

        gateway.extensionsList = listOf(
            MangaExtensionInfo(
                "ext",
                "Test Extension",
                trusted = true,
                sources = listOf(source(1), source(999, "Saved Source")),
            ),
        )
        browser.refresh()
        advanceUntilIdle()
        val loaded = browser.chapters.value
        assertTrue(loaded is MangaSourceChaptersState.Loaded)
        val loadedState = loaded as MangaSourceChaptersState.Loaded
        assertEquals(999L, loadedState.selection.source.id)
        assertEquals(listOf("https://missing/1/ch1"), loadedState.chapters.map { it.url })
    }
}