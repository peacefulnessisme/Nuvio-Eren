package com.nuvio.app.features.manga

actual object MangaSources {
    actual suspend fun extensions(includeNsfw: Boolean): List<MangaExtensionInfo> = emptyList()
    actual fun trust(packageName: String) = Unit
    actual fun uninstall(packageName: String) = Unit
    actual suspend fun search(sourceId: Long, query: String): List<SourceManga> = emptyList()
    actual suspend fun chapters(sourceId: Long, manga: SourceManga): List<SourceChapter> = emptyList()
    actual suspend fun pageCount(sourceId: Long, chapter: SourceChapter): Int = 0
    actual suspend fun pageImage(sourceId: Long, chapter: SourceChapter, index: Int, sharpen: Int): String = ""
}
