package com.nuvio.app.features.manga

internal expect object MangaExtensionsStorage {
    fun loadRepos(): String?
    fun saveRepos(repos: String)
    fun loadReader(): String?
    fun saveReader(settings: String)
    fun loadHideNsfw(): Boolean
    fun saveHideNsfw(hide: Boolean)
    fun loadProgress(): String?
    fun saveProgress(progress: String)
}
