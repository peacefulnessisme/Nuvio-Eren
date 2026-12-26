package com.nuvio.app.features.manga

import com.nuvio.app.features.addons.httpGetText
import com.nuvio.app.features.addons.httpPostJson
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

object MangaMetadataService {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val cacheLock = Mutex()
    private val cache = mutableMapOf<Int, MangaRichMetadata>()

    suspend fun load(manga: MangaDetails): MangaRichMetadata {
        cacheLock.withLock { cache[manga.id] }?.let { return it }
        val searchTitle = manga.title.english?.takeIf { it.isNotBlank() }
            ?: manga.title.userPreferred.takeIf { it.isNotBlank() }
            ?: manga.title.romaji.orEmpty()
        val fallbackCover = manga.coverImage.extraLarge ?: manga.coverImage.large

        val result = supervisorScope {
            val malDeferred = async { fetchMalRating(manga.idMal, searchTitle) }
            val kitsuDeferred = async { fetchKitsuRating(searchTitle) }
            val muDeferred = async { fetchMangaUpdatesRating(searchTitle) }
            val logoDeferred = async { fetchLogoUrl(manga, searchTitle) }
            val mdDeferred = async { fetchMangaDex(manga, searchTitle, fallbackCover) }

            val md = mdDeferred.await()
            val ratings = buildList {
                manga.averageScore?.takeIf { it > 0 }?.let { score ->
                    add(
                        MangaExternalRating(
                            provider = MangaRatingProvider.ANILIST,
                            label = "AniList",
                            valueText = "${score}%",
                        ),
                    )
                }
                malDeferred.await()?.let { add(it) }
                md?.rating?.let { add(it) }
                kitsuDeferred.await()?.let { add(it) }
                muDeferred.await()?.let { add(it) }
            }

            val volumes = if (md != null && md.volumes.isNotEmpty()) {
                md.volumes
            } else {
                buildFallbackVolumes(manga, fallbackCover)
            }

            val chapters = if (md != null && md.chapters.isNotEmpty()) {
                md.chapters.map { ch ->
                    val volCover = volumes.firstOrNull { it.key == ch.volumeKey }?.coverUrl ?: fallbackCover
                    ch.copy(thumbnailUrl = ch.thumbnailUrl ?: volCover)
                }
            } else {
                buildFallbackChapters(manga, volumes, fallbackCover)
            }

            MangaRichMetadata(
                ratings = ratings,
                volumes = volumes,
                chapters = chapters,
                logoUrl = logoDeferred.await(),
            )
        }

        if (result.ratings.isNotEmpty() || result.chapters.isNotEmpty()) {
            cacheLock.withLock { cache[manga.id] = result }
        }
        return result
    }

    /**
     * Fetches the official transparent title logo via Cinemeta/Metahub (same CDN used by
     * the app's movie/series detail hero) when a close title match exists.
     */
    private suspend fun fetchLogoUrl(manga: MangaDetails, title: String): String? = safeFetch {
        if (title.isBlank()) return@safeFetch null
        val candidates = listOfNotNull(
            manga.title.english?.takeIf { it.isNotBlank() },
            manga.title.userPreferred.takeIf { it.isNotBlank() },
            manga.title.romaji?.takeIf { it.isNotBlank() },
        ).distinct()
        val expected = candidates.map(::normalize).filter { it.isNotBlank() }.toSet()

        val url = "https://v3-cinemeta.strem.io/catalog/series/top/search=${encodeQuery(title)}.json"
        val root = json.parseToJsonElement(httpGetText(url)) as? JsonObject ?: return@safeFetch null
        val metas = (root["metas"] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
        if (metas.isEmpty()) return@safeFetch null

        val match = metas.firstOrNull { meta ->
            val name = meta.text("name")?.let(::normalize).orEmpty()
            name.isNotBlank() && name in expected
        } ?: metas.firstOrNull { meta ->
            val name = meta.text("name")?.let(::normalize).orEmpty()
            name.isNotBlank() && expected.any { name.startsWith(it) || it.startsWith(name) }
        } ?: return@safeFetch null

        val imdbId = match.text("id")?.takeIf { it.startsWith("tt") } ?: return@safeFetch null
        "https://images.metahub.space/logo/medium/$imdbId/img"
    }

    private suspend fun fetchMalRating(idMal: Int?, title: String): MangaExternalRating? = safeFetch {
        val url = if (idMal != null && idMal > 0) {
            "https://api.jikan.moe/v4/manga/$idMal"
        } else {
            if (title.isBlank()) return@safeFetch null
            "https://api.jikan.moe/v4/manga?q=${encodeQuery(title)}&limit=1"
        }
        val root = json.parseToJsonElement(httpGetText(url)) as? JsonObject ?: return@safeFetch null
        val dataObj = when (val data = root["data"]) {
            is JsonObject -> data
            is JsonArray -> data.firstOrNull() as? JsonObject
            else -> null
        } ?: return@safeFetch null
        val score = dataObj.double("score")?.takeIf { it > 0.0 } ?: return@safeFetch null
        MangaExternalRating(MangaRatingProvider.MAL, "MAL", formatOneDecimal(score))
    }

    private suspend fun fetchKitsuRating(title: String): MangaExternalRating? = safeFetch {
        if (title.isBlank()) return@safeFetch null
        val url = "https://kitsu.io/api/edge/manga?filter[text]=${encodeQuery(title)}&page[limit]=1"
        val root = json.parseToJsonElement(httpGetText(url)) as? JsonObject ?: return@safeFetch null
        val first = (root["data"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return@safeFetch null
        val attrs = first["attributes"] as? JsonObject ?: return@safeFetch null
        val rating = attrs.text("averageRating")?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: return@safeFetch null
        MangaExternalRating(MangaRatingProvider.KITSU, "Kitsu", formatOneDecimal(rating / 10.0))
    }

    private suspend fun fetchMangaUpdatesRating(title: String): MangaExternalRating? = safeFetch {
        if (title.isBlank()) return@safeFetch null
        val body = buildJsonObject {
            put("search", title)
            put("perpage", 1)
        }.toString()
        val root = json.parseToJsonElement(
            httpPostJson("https://api.mangaupdates.com/v1/series/search", body),
        ) as? JsonObject ?: return@safeFetch null
        val first = (root["results"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return@safeFetch null
        val record = first["record"] as? JsonObject ?: return@safeFetch null
        val score = record.double("bayesian_rating")?.takeIf { it > 0.0 } ?: return@safeFetch null
        MangaExternalRating(MangaRatingProvider.MANGAUPDATES, "MU", formatOneDecimal(score))
    }

    private data class MangaDexResult(
        val rating: MangaExternalRating?,
        val volumes: List<MangaVolume>,
        val chapters: List<MangaChapterMeta>,
    )

    private suspend fun fetchMangaDex(
        manga: MangaDetails,
        title: String,
        fallbackCover: String?,
    ): MangaDexResult? = safeFetch(timeoutMs = 20_000L) {
        if (title.isBlank()) return@safeFetch null
        val searchUrl = "https://api.mangadex.org/manga?title=${encodeQuery(title)}&limit=5&includes[]=cover_art"
        val searchRoot = json.parseToJsonElement(httpGetText(searchUrl)) as? JsonObject ?: return@safeFetch null
        val candidates = (searchRoot["data"] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
        if (candidates.isEmpty()) return@safeFetch null

        val expectedTitles = listOfNotNull(
            manga.title.english,
            manga.title.userPreferred,
            manga.title.romaji,
            manga.title.native,
        ).map { normalize(it) }.filter { it.isNotBlank() }.toSet()

        val best = candidates.firstOrNull { cand ->
            val attrs = cand["attributes"] as? JsonObject ?: return@firstOrNull false
            val titlesObj = attrs["title"] as? JsonObject
            val primaryTitles = titlesObj?.values?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
            primaryTitles.any { normalize(it) in expectedTitles }
        } ?: candidates.first()

        val mdId = best.text("id") ?: return@safeFetch null
        val attrs = best["attributes"] as? JsonObject
        val seriesDesc = ((attrs?.get("description") as? JsonObject)?.get("en") as? JsonPrimitive)?.contentOrNull
            ?.let(::cleanMarkdown)

        supervisorScope {
            val statsDef = async {
                safeFetch {
                    val root = json.parseToJsonElement(
                        httpGetText("https://api.mangadex.org/statistics/manga/$mdId"),
                    ) as? JsonObject ?: return@safeFetch null
                    val stat = ((root["statistics"] as? JsonObject)?.get(mdId) as? JsonObject) ?: return@safeFetch null
                    val ratingObj = stat["rating"] as? JsonObject ?: return@safeFetch null
                    val score = ratingObj.double("bayesian")?.takeIf { it > 0.0 }
                        ?: ratingObj.double("average")?.takeIf { it > 0.0 }
                        ?: return@safeFetch null
                    MangaExternalRating(MangaRatingProvider.MANGADEX, "MangaDex", formatOneDecimal(score))
                }
            }
            val coversDef = async {
                safeFetch(timeoutMs = 15_000L) {
                    val allCovers = mutableListOf<MangaVolume>()
                    var offset = 0
                    val limit = 100
                    while (offset < 500) {
                        val root = json.parseToJsonElement(
                            httpGetText(
                                "https://api.mangadex.org/cover?manga[]=$mdId&limit=$limit&offset=$offset&order[volume]=asc",
                            ),
                        ) as? JsonObject ?: break
                        val data = (root["data"] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
                        if (data.isEmpty()) break
                        data.forEach { item ->
                            val cAttrs = item["attributes"] as? JsonObject ?: return@forEach
                            val fileName = cAttrs.text("fileName") ?: return@forEach
                            val volStr = cAttrs.text("volume")?.takeIf { it.isNotBlank() } ?: return@forEach
                            val volNum = volStr.toDoubleOrNull()
                            allCovers += MangaVolume(
                                key = volStr,
                                label = "Volume $volStr",
                                volumeNumber = volNum,
                                coverUrl = "https://uploads.mangadex.org/covers/$mdId/$fileName.256.jpg",
                            )
                        }
                        val total = root.double("total")?.toInt() ?: break
                        offset += data.size
                        if (offset >= total) break
                    }
                    allCovers.distinctBy { it.key }
                        .sortedBy { it.volumeNumber ?: Double.MAX_VALUE }
                }
            }
            val chaptersDef = async {
                safeFetch(timeoutMs = 18_000L) {
                    // Paginate through all English chapters first; if none exist, fall back to any language.
                    val english = fetchMangaDexFeed(mdId, seriesDesc, englishOnly = true)
                    if (english.isNotEmpty()) english else fetchMangaDexFeed(mdId, seriesDesc, englishOnly = false)
                }
            }

            val rating = statsDef.await()
            val coverVolumes = coversDef.await().orEmpty()
            val chapters = chaptersDef.await().orEmpty()

            val volumeMap = coverVolumes.associateBy { it.key }.toMutableMap()
            chapters.forEach { ch ->
                if (ch.volumeKey !in volumeMap) {
                    volumeMap[ch.volumeKey] = MangaVolume(
                        key = ch.volumeKey,
                        label = if (ch.volumeKey == "all") "Chapters" else "Volume ${ch.volumeKey}",
                        volumeNumber = ch.volumeKey.toDoubleOrNull(),
                        coverUrl = fallbackCover,
                    )
                }
            }
            val allVolumes = volumeMap.values.sortedWith(
                compareBy<MangaVolume> { if (it.key == "all") 1 else 0 }
                    .thenBy { it.volumeNumber ?: Double.MAX_VALUE },
            )

            MangaDexResult(
                rating = rating,
                volumes = allVolumes,
                chapters = chapters,
            )
        }
    }

    private suspend fun fetchMangaDexFeed(
        mdId: String,
        seriesDesc: String?,
        englishOnly: Boolean,
    ): List<MangaChapterMeta> {
        val grouped = linkedMapOf<String, MangaChapterMeta>()
        val langParam = if (englishOnly) "&translatedLanguage[]=en" else ""
        val limit = 500
        var offset = 0
        val maxEntries = 5_000

        while (offset < maxEntries) {
            val url = "https://api.mangadex.org/manga/$mdId/feed" +
                "?order[chapter]=asc&limit=$limit&offset=$offset$langParam" +
                "&contentRating[]=safe&contentRating[]=suggestive&includes[]=scanlation_group"
            val root = json.parseToJsonElement(httpGetText(url)) as? JsonObject ?: break
            val data = (root["data"] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
            if (data.isEmpty()) break

            data.forEach { item ->
                val cAttrs = item["attributes"] as? JsonObject ?: return@forEach
                val id = item.text("id") ?: return@forEach
                val chStr = cAttrs.text("chapter")?.takeIf { it.isNotBlank() } ?: return@forEach
                val chNum = chStr.toDoubleOrNull()
                val volStr = cAttrs.text("volume")?.takeIf { it.isNotBlank() }
                val rawTitle = cAttrs.text("title")?.trim().orEmpty()
                val dateStr = cAttrs.text("publishAt")?.take(10)?.takeIf { it.isNotBlank() }
                val pages = cAttrs.text("pages")?.toIntOrNull()
                val groupName = (item["relationships"] as? JsonArray)
                    ?.filterIsInstance<JsonObject>()
                    ?.firstOrNull { it.text("type") == "scanlation_group" }
                    ?.let { (it["attributes"] as? JsonObject)?.text("name") }
                val volKey = volStr ?: "all"
                val displayTitle = rawTitle.ifBlank { "Chapter $chStr" }
                val descParts = buildList {
                    if (!groupName.isNullOrBlank()) add(groupName)
                    if (pages != null && pages > 0) add("$pages pages")
                    if (rawTitle.isBlank() && !seriesDesc.isNullOrBlank()) add(seriesDesc)
                }
                val meta = MangaChapterMeta(
                    id = id,
                    number = chNum,
                    numberLabel = chStr,
                    volumeKey = volKey,
                    volumeLabel = volStr?.let { "V$it" },
                    title = displayTitle,
                    releaseDate = dateStr,
                    description = descParts.joinToString("  •  ").takeIf { it.isNotBlank() },
                    thumbnailUrl = null,
                )
                val existing = grouped[chStr]
                if (existing == null || (existing.title.startsWith("Chapter ") && rawTitle.isNotBlank())) {
                    grouped[chStr] = meta
                }
            }

            val total = root.double("total")?.toInt() ?: break
            offset += data.size
            if (offset >= total) break
        }

        return grouped.values.sortedBy { it.number ?: Double.MAX_VALUE }
    }

    private fun buildFallbackVolumes(manga: MangaDetails, fallbackCover: String?): List<MangaVolume> {
        val count = (manga.volumes ?: 0).coerceIn(0, 200)
        if (count <= 1) {
            return listOf(MangaVolume(key = "all", label = "Chapters", volumeNumber = 1.0, coverUrl = fallbackCover))
        }
        return (1..count).map { num ->
            MangaVolume(
                key = num.toString(),
                label = "Volume $num",
                volumeNumber = num.toDouble(),
                coverUrl = fallbackCover,
            )
        }
    }

    private fun buildFallbackChapters(
        manga: MangaDetails,
        volumes: List<MangaVolume>,
        fallbackCover: String?,
    ): List<MangaChapterMeta> {
        val estimated = if (volumes.size > 1) volumes.size * 10 else 12
        val total = (manga.chapters ?: estimated).coerceIn(1, 2_500)
        val perVol = if (volumes.size > 1) (total + volumes.size - 1) / volumes.size else total
        val shortDesc = manga.description?.let(::cleanMarkdown)?.take(180)
        return (1..total).map { num ->
            val volIdx = ((num - 1) / perVol.coerceAtLeast(1)).coerceIn(0, volumes.lastIndex.coerceAtLeast(0))
            val volume = volumes.getOrNull(volIdx)
            MangaChapterMeta(
                id = "local-$num",
                number = num.toDouble(),
                numberLabel = num.toString(),
                volumeKey = volume?.key ?: "all",
                volumeLabel = if (volume != null && volume.key != "all") "V${volume.key}" else null,
                title = "Chapter $num",
                releaseDate = manga.startDate?.year?.toString(),
                description = shortDesc,
                thumbnailUrl = volume?.coverUrl ?: fallbackCover,
            )
        }
    }

    private suspend fun <T> safeFetch(timeoutMs: Long = 6_000L, block: suspend () -> T?): T? = try {
        withTimeoutOrNull(timeoutMs) { block() }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun JsonObject.text(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.double(key: String) = (get(key) as? JsonPrimitive)?.doubleOrNull

    private fun normalize(value: String): String =
        value.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    private fun cleanMarkdown(value: String): String =
        value.replace(Regex("<[^>]+>"), "")
            .replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun formatOneDecimal(value: Double): String {
        val rounded = (value * 10.0).roundToInt()
        val whole = rounded / 10
        val decimal = (rounded % 10).absoluteValue
        return "$whole.$decimal"
    }

    private fun encodeQuery(value: String): String = buildString {
        for (byte in value.encodeToByteArray()) {
            val c = byte.toInt() and 0xFF
            if (c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code || c in '0'.code..'9'.code || c in "-_.~".map { it.code }) {
                append(c.toChar())
            } else if (c == ' '.code) {
                append("%20")
            } else {
                append('%')
                append("0123456789ABCDEF"[c shr 4])
                append("0123456789ABCDEF"[c and 0x0F])
            }
        }
    }
}
