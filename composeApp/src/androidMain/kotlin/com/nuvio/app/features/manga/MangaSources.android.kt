@file:Suppress("DEPRECATION")

package com.nuvio.app.features.manga

import android.app.Application
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import dalvik.system.DelegateLastClassLoader
import dalvik.system.PathClassLoader
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceFactory
import eu.kanade.tachiyomi.source.model.SManga
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton

actual object MangaSources {
    private var app: Application? = null
    private val loaded = mutableMapOf<String, MangaExtensionInfo>()
    private val sources = mutableMapOf<Long, Source>()
    private val manga = mutableMapOf<String, SManga>()

    fun initialize(application: Application) {
        if (app != null) return
        app = application
        Injekt.addSingleton<Application>(application)
        Injekt.addSingleton(NetworkHelper(application))
        Injekt.addSingleton<Json>(Json { ignoreUnknownKeys = true; explicitNulls = false })
        Injekt.addSingleton<ProtoBuf>(ProtoBuf)
    }

    private val trustStore
        get() = app!!.getSharedPreferences("nuvio_manga_trust", Context.MODE_PRIVATE)

    private fun packages(): List<PackageInfo> = app!!.packageManager
        .getInstalledPackages(
            PackageManager.GET_CONFIGURATIONS or PackageManager.GET_META_DATA or PackageManager.GET_SIGNATURES,
        )
        .filter { info -> info.reqFeatures.orEmpty().any { it.name == "tachiyomi.extension" } }

    // Trust is tied to the signing certificate, so a re-signed APK has to be trusted again.
    private fun key(info: PackageInfo): String {
        val digest = MessageDigest.getInstance("SHA-256")
        info.signatures?.forEach { digest.update(it.toByteArray()) }
        return info.packageName + ":" + digest.digest().joinToString("") { "%02x".format(it) }
    }

    actual fun trust(packageName: String) {
        val info = packages().firstOrNull { it.packageName == packageName } ?: return
        trustStore.edit().putBoolean(key(info), true).apply()
    }

    actual suspend fun extensions(): List<MangaExtensionInfo> = withContext(Dispatchers.IO) {
        synchronized(loaded) {
            packages().mapNotNull { info ->
                val appInfo = info.applicationInfo ?: return@mapNotNull null
                val meta = appInfo.metaData ?: return@mapNotNull null
                if (meta.getInt("tachiyomix.contentWarning") == 2 || meta.getInt("tachiyomi.extension.nsfw") == 1) {
                    return@mapNotNull null
                }
                val name = meta.getString("tachiyomix.name")
                    ?: appInfo.loadLabel(app!!.packageManager).toString().removePrefix("Tachiyomi: ")
                val key = key(info)
                if (!trustStore.getBoolean(key, false)) {
                    return@mapNotNull MangaExtensionInfo(info.packageName, name, trusted = false)
                }
                loaded[key] ?: try {
                    val classLoader = if (Build.VERSION.SDK_INT >= 27) {
                        DelegateLastClassLoader(appInfo.sourceDir, null, app!!.classLoader)
                    } else {
                        PathClassLoader(appInfo.sourceDir, null, app!!.classLoader)
                    }
                    val list = meta.getString("tachiyomi.extension.class").orEmpty()
                        .split(";")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .flatMap { entry ->
                            val className = if (entry.startsWith(".")) info.packageName + entry else entry
                            when (val instance = Class.forName(className, false, classLoader)
                                .getDeclaredConstructor().newInstance()) {
                                is Source -> listOf(instance)
                                is SourceFactory -> instance.createSources()
                                else -> error("Unknown source class")
                            }
                        }
                    list.forEach { sources[it.id] = it }
                    MangaExtensionInfo(
                        info.packageName,
                        name,
                        trusted = true,
                        sources = list.map { MangaSourceInfo(it.id, it.name, it.language) },
                    ).also { loaded[key] = it }
                } catch (e: Throwable) {
                    val cause = generateSequence(e) { it.cause }.last()
                    MangaExtensionInfo(info.packageName, name, trusted = true, error = cause.toString())
                }
            }
        }
    }

    actual suspend fun search(sourceId: Long, query: String): List<SourceManga> = call {
        val source = sources[sourceId] ?: error("Source not loaded")
        val page = if (query.isBlank()) {
            source.getPopularManga(1)
        } else {
            source.getSearchManga(1, query.trim(), source.getFilterList())
        }
        page.mangas.map {
            manga["$sourceId|${it.url}"] = it
            SourceManga(it.url, it.title, it.thumbnail_url)
        }
    }

    actual suspend fun chapters(sourceId: Long, manga: SourceManga): List<SourceChapter> = call {
        val source = sources[sourceId] ?: error("Source not loaded")
        val original = this.manga["$sourceId|${manga.url}"] ?: SManga.create().apply {
            url = manga.url
            title = manga.title
        }
        source.getMangaUpdate(original, emptyList(), fetchDetails = false, fetchChapters = true)
            .chapters()
            .map { SourceChapter(it.url, it.name) }
    }

    // Extension code can throw linkage Errors; turn them into ordinary exceptions.
    private suspend fun <T> call(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (e: LinkageError) {
            throw IllegalStateException(e.toString(), e)
        }
    }
}
