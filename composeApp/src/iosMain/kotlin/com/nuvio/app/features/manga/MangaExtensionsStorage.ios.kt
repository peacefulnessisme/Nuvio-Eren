package com.nuvio.app.features.manga

import platform.Foundation.NSUserDefaults

actual object MangaExtensionsStorage {
    private const val KEY = "nuvio_manga_repos"

    actual fun loadRepos(): String? = NSUserDefaults.standardUserDefaults.stringForKey(KEY)

    actual fun loadReader(): String? = NSUserDefaults.standardUserDefaults.stringForKey("nuvio_manga_reader")

    actual fun saveReader(settings: String) {
        NSUserDefaults.standardUserDefaults.setObject(settings, forKey = "nuvio_manga_reader")
    }

    actual fun saveRepos(repos: String) {
        NSUserDefaults.standardUserDefaults.setObject(repos, forKey = KEY)
    }

    actual fun loadHideNsfw(): Boolean {
        val defaults = NSUserDefaults.standardUserDefaults
        return if (defaults.objectForKey("nuvio_manga_hide_nsfw") == null) true else defaults.boolForKey("nuvio_manga_hide_nsfw")
    }

    actual fun saveHideNsfw(hide: Boolean) {
        NSUserDefaults.standardUserDefaults.setBool(hide, forKey = "nuvio_manga_hide_nsfw")
    }

    actual fun loadProgress(): String? = NSUserDefaults.standardUserDefaults.stringForKey("nuvio_manga_progress")

    actual fun saveProgress(progress: String) {
        NSUserDefaults.standardUserDefaults.setObject(progress, forKey = "nuvio_manga_progress")
    }
}
