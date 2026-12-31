package com.nuvio.app.features.manga

import android.content.Context
import android.content.SharedPreferences

actual object MangaExtensionsStorage {
    private var preferences: SharedPreferences? = null

    fun initialize(context: Context) {
        preferences = context.getSharedPreferences("nuvio_manga_extensions", Context.MODE_PRIVATE)
    }

    actual fun loadRepos(): String? = preferences?.getString("repos", null)

    actual fun loadReader(): String? = preferences?.getString("reader", null)

    actual fun saveReader(settings: String) {
        preferences?.edit()?.putString("reader", settings)?.apply()
    }

    actual fun saveRepos(repos: String) {
        preferences?.edit()?.putString("repos", repos)?.apply()
    }

    actual fun loadHideNsfw(): Boolean = preferences?.getBoolean("hide_nsfw", true) ?: true

    actual fun saveHideNsfw(hide: Boolean) {
        preferences?.edit()?.putBoolean("hide_nsfw", hide)?.apply()
    }

    actual fun loadProgress(): String? = preferences?.getString("progress", null)

    actual fun saveProgress(progress: String) {
        preferences?.edit()?.putString("progress", progress)?.apply()
    }
}
