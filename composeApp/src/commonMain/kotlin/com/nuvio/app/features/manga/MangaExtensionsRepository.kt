package com.nuvio.app.features.manga

import com.nuvio.app.features.addons.httpGetText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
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

@Serializable
private data class LegacyExtensionDto(
    val name: String? = null,
    val pkg: String? = null,
    val apk: String? = null,
    val lang: String? = null,
    val version: String? = null,
    val nsfw: JsonElement? = null,
)

object MangaExtensionsRepository {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }
    private val cacheLock = Mutex()
    private val repoCache = mutableMapOf<String, List<MangaExtension>>()

    fun repos(): List<String> =
        MangaExtensionsStorage.loadRepos().orEmpty().lines().map { it.trim() }.filter { it.isNotBlank() }

    fun save(repos: List<String>) =
        MangaExtensionsStorage.saveRepos(repos.map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString("\n"))

    fun hideNsfw(): Boolean = MangaExtensionsStorage.loadHideNsfw()

    fun setHideNsfw(hide: Boolean) = MangaExtensionsStorage.saveHideNsfw(hide)

    suspend fun clearCache() {
        cacheLock.withLock { repoCache.clear() }
    }

    /**
     * Loads and parses Mihon / Tachiyomi extension repositories safely.
     * Supports Keiyoushi (`index.min.json` / `index.json`), `index.pb` URLs,
     * and the newer `extensionList` JSON object format.
     */
    suspend fun load(url: String, forceRefresh: Boolean = false): List<MangaExtension> {
        val cleaned = url.trim().trimEnd('/')
        if (cleaned.isBlank()) return emptyList()

        if (!forceRefresh) {
            cacheLock.withLock { repoCache[cleaned]?.let { return it } }
        }

        val candidates = buildCandidateUrls(cleaned)
        var lastError: Throwable? = null
        var loadedExtensions: List<MangaExtension>? = null

        for (candidate in candidates) {
            try {
                val text = httpGetText(candidate).trimStart('\uFEFF').trim()
                if (text.isBlank()) continue
                val parsed = withContext(Dispatchers.Default) { parseRaw(text, candidate) }
                if (parsed.isNotEmpty()) {
                    loadedExtensions = parsed.distinctBy { it.packageName }
                    break
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                lastError = IllegalStateException("Repository index is too large to parse on this device", e)
            } catch (e: StackOverflowError) {
                lastError = IllegalStateException("Repository index is malformed or too deeply nested", e)
            } catch (e: Exception) {
                lastError = e
            }
        }

        val result = loadedExtensions
            ?: throw (lastError ?: IllegalStateException("Couldn't load repository: $cleaned"))

        cacheLock.withLock { repoCache[cleaned] = result }
        return result
    }

    private fun buildCandidateUrls(url: String): List<String> = buildList {
        when {
            url.endsWith("index.pb", ignoreCase = true) -> {
                add(url.replace(Regex("index\\.pb$", RegexOption.IGNORE_CASE), "index.min.json"))
                add(url.replace(Regex("index\\.pb$", RegexOption.IGNORE_CASE), "index.json"))
            }
            url.endsWith("index.json", ignoreCase = true) -> {
                // Prefer index.min.json first for huge repos like Keiyoushi to avoid high memory usage.
                add(url.replace(Regex("index\\.json$", RegexOption.IGNORE_CASE), "index.min.json"))
                add(url)
            }
            url.endsWith("index.min.json", ignoreCase = true) -> {
                add(url)
                add(url.replace(Regex("index\\.min\\.json$", RegexOption.IGNORE_CASE), "index.json"))
            }
            else -> {
                add(url)
                add("$url/index.min.json")
                add("$url/index.json")
            }
        }
    }.distinct()

    private fun parseRaw(text: String, url: String): List<MangaExtension> {
        val base = url.substringBeforeLast('/')
        return if (text.startsWith("[")) {
            val items = json.decodeFromString<List<LegacyExtensionDto>>(text)
            items.mapNotNull { item ->
                val pkg = item.pkg?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val apk = item.apk?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val nsfwValue = (item.nsfw as? JsonPrimitive)?.contentOrNull?.trim()
                val rawName = item.name.orEmpty().trim()
                MangaExtension(
                    name = rawName.removePrefix("Tachiyomi: ").removePrefix("Mihon: ").ifBlank { pkg },
                    packageName = pkg,
                    version = item.version.orEmpty().trim(),
                    languages = listOfNotNull(item.lang?.trim()?.takeIf { it.isNotEmpty() }),
                    apkUrl = if (apk.startsWith("http://") || apk.startsWith("https://")) apk else "$base/apk/$apk",
                    iconUrl = "$base/icon/$pkg.png",
                    nsfw = nsfwValue == "1" || nsfwValue.equals("true", ignoreCase = true),
                )
            }
        } else {
            val root = json.parseToJsonElement(text)
            parseObjectFormat(root)
        }
    }

    private fun parseObjectFormat(root: JsonElement): List<MangaExtension> {
        val list = ((root as? JsonObject)?.get("extensionList") as? JsonObject)?.get("extensions") as? JsonArray
            ?: ((root as? JsonObject)?.get("extensions") as? JsonArray)
            ?: error("Unsupported repository format")
        return list.filterIsInstance<JsonObject>().mapNotNull { item ->
            val resources = item["resources"] as? JsonObject ?: return@mapNotNull null
            val pkg = item.text("packageName")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val apkUrl = resources.text("apkUrl")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            MangaExtension(
                name = item.text("name").orEmpty().ifBlank { pkg },
                packageName = pkg,
                version = item.text("versionName").orEmpty(),
                languages = (item["sources"] as? JsonArray).orEmpty()
                    .mapNotNull { (it as? JsonObject)?.text("language")?.trim()?.takeIf { l -> l.isNotEmpty() } }
                    .distinct(),
                apkUrl = apkUrl,
                iconUrl = resources.text("iconUrl"),
                nsfw = item.text("contentWarning") == "CONTENT_WARNING_NSFW",
            )
        }
    }

    private fun JsonObject.text(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull
}
