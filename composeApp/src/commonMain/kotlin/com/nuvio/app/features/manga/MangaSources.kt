package com.nuvio.app.features.manga

data class MangaExtensionInfo(
    val packageName: String,
    val name: String,
    val trusted: Boolean,
    val error: String? = null,
    val sources: List<MangaSourceInfo> = emptyList(),
    val version: String = "",
    val languages: List<String> = emptyList(),
    val nsfw: Boolean = false,
)

data class MangaSourceInfo(val id: Long, val name: String, val language: String)

data class SourceManga(val url: String, val title: String, val thumbnail: String?)

data class SourceChapter(
    val url: String,
    val name: String,
    val number: Double? = null,
    val volume: String? = null,
    val scanlator: String? = null,
    val dateUpload: Long = 0L,
    val thumbnailUrl: String? = null,
)

/** Installed Mihon-style extensions. Android only. */
expect object MangaSources {
    suspend fun extensions(includeNsfw: Boolean = false): List<MangaExtensionInfo>
    fun trust(packageName: String)
    fun uninstall(packageName: String)
    suspend fun search(sourceId: Long, query: String): List<SourceManga>
    suspend fun chapters(sourceId: Long, manga: SourceManga): List<SourceChapter>
    suspend fun pageCount(sourceId: Long, chapter: SourceChapter): Int
    /** Downloads one page and returns a file URL. [sharpen] is 0 (off) to 3. */
    suspend fun pageImage(sourceId: Long, chapter: SourceChapter, index: Int, sharpen: Int): String
}
