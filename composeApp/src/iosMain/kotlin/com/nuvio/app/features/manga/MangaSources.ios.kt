package com.nuvio.app.features.manga

actual object MangaSources {
    actual suspend fun extensions(): List<MangaExtensionInfo> = emptyList()
    actual fun trust(packageName: String) = Unit
    actual suspend fun search(sourceId: Long, query: String): List<SourceManga> = emptyList()
    actual suspend fun chapters(sourceId: Long, manga: SourceManga): List<SourceChapter> = emptyList()
}
