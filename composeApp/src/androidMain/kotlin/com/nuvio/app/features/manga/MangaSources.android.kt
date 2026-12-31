@file:Suppress("DEPRECATION")

package com.nuvio.app.features.manga

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Build
import dalvik.system.DelegateLastClassLoader
import dalvik.system.PathClassLoader
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceFactory
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

    private val chapterCache = mutableMapOf<String, SChapter>()
    private val pageCache = mutableMapOf<String, List<Page>>()
    private val imageLock = Mutex()

    actual suspend fun pageCount(sourceId: Long, chapter: SourceChapter): Int = call {
        val source = sources[sourceId] ?: error("Source not loaded")
        val original = chapterCache["$sourceId|${chapter.url}"] ?: SChapter.create().apply {
            url = chapter.url
            name = chapter.name
        }
        source.getPageList(original).also { pageCache["$sourceId|${chapter.url}"] = it }.size
    }

    actual suspend fun pageImage(sourceId: Long, chapter: SourceChapter, index: Int, sharpen: Int): String = call {
        val source = sources[sourceId] as? HttpSource ?: error("Unsupported source")
        val page = pageCache["$sourceId|${chapter.url}"]?.getOrNull(index) ?: error("Page not found")
        val directory = File(app!!.cacheDir, "manga_pages").apply { mkdirs() }
        val name = MessageDigest.getInstance("SHA-256")
            .digest("$sourceId|${chapter.url}|$index".toByteArray())
            .joinToString("") { "%02x".format(it) }
        val original = File(directory, name)
        imageLock.withLock {
            if (!original.exists()) {
                if (page.imageUrl.isNullOrEmpty()) page.imageUrl = source.getImageUrl(page)
                val part = File(directory, "$name.part")
                source.getImage(page).use { response ->
                    check(response.isSuccessful) { "HTTP ${response.code}" }
                    part.outputStream().use { response.body.byteStream().copyTo(it) }
                }
                part.renameTo(original)
                trim(directory)
            }
            val file = if (sharpen > 0) sharpened(original, sharpen) else original
            "file://${file.absolutePath}"
        }
    }

    private fun trim(directory: File) {
        val files = directory.listFiles().orEmpty().sortedBy { it.lastModified() }
        var size = files.sumOf { it.length() }
        for (file in files) {
            if (size <= 300L * 1024 * 1024) break
            size -= file.length()
            file.delete()
        }
    }

    /** Sharpens edges by brightness, leaving flat areas (and their noise) alone. */
    private fun sharpened(source: File, level: Int): File {
        val target = File(source.parentFile, "${source.name}-s$level")
        if (target.exists()) return target
        return try {
            val input = BitmapFactory.decodeFile(source.path) ?: return source
            val width = input.width
            val height = input.height
            val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val amount = floatArrayOf(0.25f, 0.5f, 0.85f)[(level - 1).coerceIn(0, 2)]
            var above = IntArray(width)
            var row = IntArray(width)
            var below = IntArray(width)
            val result = IntArray(width)
            fun read(into: IntArray, y: Int) = input.getPixels(into, 0, width, 0, y.coerceIn(0, height - 1), width, 1)
            fun luma(c: Int) = (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10
            read(above, 0)
            read(row, 0)
            for (y in 0 until height) {
                read(below, y + 1)
                for (x in 0 until width) {
                    val c = row[x]
                    val edge = 4 * luma(c) - luma(row[maxOf(x - 1, 0)]) - luma(row[minOf(x + 1, width - 1)]) -
                        luma(above[x]) - luma(below[x])
                    val delta = if (edge > 8 || edge < -8) (edge * amount).toInt() else 0
                    result[x] = Color.rgb(
                        (Color.red(c) + delta).coerceIn(0, 255),
                        (Color.green(c) + delta).coerceIn(0, 255),
                        (Color.blue(c) + delta).coerceIn(0, 255),
                    )
                }
                output.setPixels(result, 0, width, 0, y, width, 1)
                val free = above
                above = row
                row = below
                below = free
            }
            target.outputStream().use { output.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            input.recycle()
            output.recycle()
            target
        } catch (e: OutOfMemoryError) {
            source
        }
    }

    fun initialize(application: Application) {
        if (app != null) return
        app = application
        Injekt.addSingleton<Application>(application)
        Injekt.addSingleton(NetworkHelper(application))
        Injekt.addSingleton<Json>(Json { ignoreUnknownKeys = true; explicitNulls = false })
        Injekt.addSingleton<ProtoBuf>(ProtoBuf)
    }

    private val trustStore
        get() = app?.getSharedPreferences("nuvio_manga_trust", Context.MODE_PRIVATE)

    private fun packages(): List<PackageInfo> {
        val pm = app?.packageManager ?: return emptyList()
        val baseList = runCatching {
            pm.getInstalledPackages(PackageManager.GET_CONFIGURATIONS)
        }.getOrElse { return emptyList() }

        return baseList.mapNotNull { info ->
            val isExtension = info.reqFeatures.orEmpty().any { it.name == "tachiyomi.extension" }
            if (!isExtension) return@mapNotNull null
            runCatching {
                pm.getPackageInfo(
                    info.packageName,
                    PackageManager.GET_CONFIGURATIONS or PackageManager.GET_META_DATA or PackageManager.GET_SIGNATURES,
                )
            }.getOrNull()
        }
    }

    // Trust is tied to the signing certificate, so a re-signed APK has to be trusted again.
    private fun key(info: PackageInfo): String {
        val digest = MessageDigest.getInstance("SHA-256")
        info.signatures?.forEach { digest.update(it.toByteArray()) }
        return info.packageName + ":" + digest.digest().joinToString("") { "%02x".format(it) }
    }

    actual fun trust(packageName: String) {
        val info = packages().firstOrNull { it.packageName == packageName } ?: return
        trustStore?.edit()?.putBoolean(key(info), true)?.apply()
    }

    actual fun uninstall(packageName: String) {
        val context = app ?: return
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    private fun inferredLanguages(packageName: String, meta: android.os.Bundle): List<String> {
        val explicit = meta.getString("tachiyomi.extension.lang").orEmpty().trim()
        if (explicit.isNotEmpty()) return explicit.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val match = Regex("""^eu\.kanade\.tachiyomi\.extension\.([a-zA-Z_-]+)\.""").find(packageName)
        return listOfNotNull(match?.groupValues?.getOrNull(1))
    }

    actual suspend fun extensions(includeNsfw: Boolean): List<MangaExtensionInfo> = withContext(Dispatchers.IO) {
        val application = app ?: return@withContext emptyList()
        synchronized(loaded) {
            val currentPackages = runCatching { packages() }.getOrElse { return@withContext emptyList() }
            val activeKeys = currentPackages.mapTo(mutableSetOf()) { runCatching { key(it) }.getOrDefault(it.packageName) }
            val removedKeys = loaded.keys.filter { it !in activeKeys }
            removedKeys.forEach { removed ->
                loaded.remove(removed)?.sources?.forEach { sources.remove(it.id) }
            }
            currentPackages.mapNotNull { info ->
                val appInfo = info.applicationInfo ?: return@mapNotNull null
                val meta = appInfo.metaData ?: return@mapNotNull null
                val isNsfw = runCatching {
                    meta.getInt("tachiyomix.contentWarning") == 2 || meta.getInt("tachiyomi.extension.nsfw") == 1
                }.getOrDefault(false)
                if (isNsfw && !includeNsfw) {
                    return@mapNotNull null
                }
                val name = runCatching {
                    meta.getString("tachiyomix.name")
                        ?: appInfo.loadLabel(application.packageManager).toString().removePrefix("Tachiyomi: ")
                }.getOrElse { info.packageName.substringAfterLast('.') }
                val version = info.versionName.orEmpty()
                val baseLanguages = runCatching { inferredLanguages(info.packageName, meta) }.getOrDefault(emptyList())
                val key = runCatching { key(info) }.getOrDefault(info.packageName)
                if (trustStore?.getBoolean(key, false) != true) {
                    return@mapNotNull MangaExtensionInfo(
                        packageName = info.packageName,
                        name = name,
                        trusted = false,
                        version = version,
                        languages = baseLanguages,
                        nsfw = isNsfw,
                    )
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
                    val sourceInfos = list.map { MangaSourceInfo(it.id, it.name, it.language) }
                    val langs = sourceInfos.map { it.language }.filter { it.isNotBlank() }.distinct().sorted()
                        .ifEmpty { baseLanguages }
                    MangaExtensionInfo(
                        packageName = info.packageName,
                        name = name,
                        trusted = true,
                        sources = sourceInfos,
                        version = version,
                        languages = langs,
                        nsfw = isNsfw,
                    ).also { loaded[key] = it }
                } catch (e: Throwable) {
                    val cause = generateSequence(e) { it.cause }.last()
                    MangaExtensionInfo(
                        packageName = info.packageName,
                        name = name,
                        trusted = true,
                        error = cause.toString(),
                        version = version,
                        languages = baseLanguages,
                        nsfw = isNsfw,
                    )
                }
            }.sortedBy { it.name.lowercase() }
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
            .map {
                chapterCache["$sourceId|${it.url}"] = it
                val parsedNum = it.number?.toDoubleOrNull()?.takeIf { n -> n >= 0.0 }
                    ?: it.chapter_number.takeIf { n -> n >= 0f }?.toDouble()
                val scanlatorLabel = it.scanlators.firstOrNull { s -> s.isNotBlank() }
                    ?: it.scanlator?.takeIf { s -> s.isNotBlank() }
                SourceChapter(
                    url = it.url,
                    name = it.name,
                    number = parsedNum,
                    volume = it.volume?.takeIf { v -> v.isNotBlank() && !v.equals("nan", ignoreCase = true) },
                    scanlator = scanlatorLabel,
                    dateUpload = it.date_upload,
                    thumbnailUrl = it.thumbnail?.url?.takeIf { u -> u.isNotBlank() },
                )
            }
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
