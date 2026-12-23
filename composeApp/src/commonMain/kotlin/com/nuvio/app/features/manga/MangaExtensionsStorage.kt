package com.nuvio.app.features.manga

internal expect object MangaExtensionsStorage {
    fun loadRepos(): String?
    fun saveRepos(repos: String)
}
