package com.nuvio.app.features.manga

import com.nuvio.app.features.addons.httpGetText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

data class MangaExtension(
    val name: String,
    val packageName: String,
    val version: String,
    val languages: List<String>,
    val apkUrl: String,
    val iconUrl: String?,
    val nsfw: Boolean = false,
)

object MangaExtensionsRepository {
    fun repos(): List<String> =
        MangaExtensionsStorage.loadRepos().orEmpty().lines().filter { it.isNotBlank() }

    fun save(repos: List<String>) = MangaExtensionsStorage.saveRepos(repos.distinct().joinToString("\n"))

    fun hideNsfw(): Boolean = MangaExtensionsStorage.loadHideNsfw()

    fun setHideNsfw(hide: Boolean) = MangaExtensionsStorage.saveHideNsfw(hide)

    /** Reads both the current index.json and the legacy index.min.json formats. */
    suspend fun load(url: String): List<MangaExtension> {
        val json = url.replace("index.min.json", "index.json").replace("index.pb", "index.json")
        val text = try {
            httpGetText(json)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (json == url) throw e
            httpGetText(url)
        }
        return withContext(Dispatchers.Default) { parse(Json.parseToJsonElement(text), json) }
    }

    private fun parse(root: JsonElement, url: String): List<MangaExtension> {
        val base = url.substringBeforeLast('/')
        if (root is JsonArray) {
            return root.filterIsInstance<JsonObject>().mapNotNull { item ->
                val pkg = item.text("pkg") ?: return@mapNotNull null
                val apk = item.text("apk") ?: return@mapNotNull null
                MangaExtension(
                    name = item.text("name").orEmpty().removePrefix("Tachiyomi: "),
                    packageName = pkg,
                    version = item.text("version").orEmpty(),
                    languages = listOfNotNull(item.text("lang")),
                    apkUrl = "$base/apk/$apk",
                    iconUrl = "$base/icon/$pkg.png",
                    nsfw = item.text("nsfw") == "1",
                )
            }
        }
        val list = ((root as? JsonObject)?.get("extensionList") as? JsonObject)?.get("extensions") as? JsonArray
            ?: error("Unsupported repository format")
        return list.filterIsInstance<JsonObject>().mapNotNull { item ->
            val resources = item["resources"] as? JsonObject ?: return@mapNotNull null
            MangaExtension(
                name = item.text("name").orEmpty(),
                packageName = item.text("packageName") ?: return@mapNotNull null,
                version = item.text("versionName").orEmpty(),
                languages = (item["sources"] as? JsonArray).orEmpty()
                    .mapNotNull { (it as? JsonObject)?.text("language") }
                    .distinct(),
                apkUrl = resources.text("apkUrl") ?: return@mapNotNull null,
                iconUrl = resources.text("iconUrl"),
                nsfw = item.text("contentWarning") == "CONTENT_WARNING_NSFW",
            )
        }
    }

    private fun JsonObject.text(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull
}
