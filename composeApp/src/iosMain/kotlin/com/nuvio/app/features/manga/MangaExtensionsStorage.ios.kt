package com.nuvio.app.features.manga

import platform.Foundation.NSUserDefaults

actual object MangaExtensionsStorage {
    private const val KEY = "nuvio_manga_repos"

    actual fun loadRepos(): String? = NSUserDefaults.standardUserDefaults.stringForKey(KEY)

    actual fun saveRepos(repos: String) {
        NSUserDefaults.standardUserDefaults.setObject(repos, forKey = KEY)
    }
}
