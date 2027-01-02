package com.nuvio.app.features.manga

import com.nuvio.app.features.addons.httpGetText
import com.nuvio.app.features.addons.httpGetTextWithHeaders
import com.nuvio.app.features.addons.httpPostJson
import com.nuvio.app.features.addons.httpRequestRaw
import kotlin.math.abs
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.decodeFromString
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
    private val cache = mutableMapOf<Int, CachedMangaMeta>()

    private data class CachedMangaMeta(
        val meta: MangaRichMetadata,
        val fromMihon: Boolean,
        val isFallback: Boolean,
    )

    data class MihonMatchResult(
        val sourceId: Long,
        val sourceName: String,
        val manga: SourceManga,
        val chapters: List<SourceChapter>,
    )

    suspend fun load(manga: MangaDetails, forceRefresh: Boolean = false): MangaRichMetadata {
        if (!forceRefresh) {
            val cached = cacheLock.withLock { cache[manga.id] }
            if (cached != null && cached.fromMihon && !cached.isFallback) {
                return cached.meta
            }
        }
        val searchTitle = manga.title.english?.takeIf { it.isNotBlank() }
            ?: manga.title.userPreferred.takeIf { it.isNotBlank() }
            ?: manga.title.romaji.orEmpty()
        val fallbackCover = manga.coverImage.extraLarge ?: manga.coverImage.large

        val (result, fromMihon, isFallback) = supervisorScope {
            val malDeferred = async { fetchMalRating(manga.idMal, searchTitle) }
            val kitsuDeferred = async { fetchKitsuRating(searchTitle) }
            val muDeferred = async { fetchMangaUpdatesInfo(manga, searchTitle) }
            val logoDeferred = async { fetchLogoUrl(manga, forceRefresh = forceRefresh) }
            val mdDeferred = async { fetchMangaDex(manga, searchTitle, fallbackCover) }
            val mihonDeferred = async { fetchBestMihonMatch(manga) }

            val md = mdDeferred.await()
            val mihonMatch = mihonDeferred.await()
            val muInfo = muDeferred.await()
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
                muInfo?.rating?.let { add(it) }
            }

            val volumes = if (md != null && md.volumes.isNotEmpty()) {
                md.volumes
            } else {
                buildFallbackVolumes(manga, fallbackCover)
            }

            val mdByNumber = md?.chapters.orEmpty()
                .mapNotNull { ch -> ch.number?.let { num -> numKey(num) to ch } }
                .toMap()

            val shortSeriesDesc = manga.description?.let(::cleanMarkdown)?.take(180)
            val chapters: List<MangaChapterMeta>
            val hasMihon = mihonMatch != null && mihonMatch.chapters.isNotEmpty()
            var fallbackUsed = false

            if (hasMihon && mihonMatch != null) {
                chapters = buildChaptersFromMihon(
                    manga = manga,
                    match = mihonMatch,
                    mdByNumber = mdByNumber,
                    volumes = volumes,
                    fallbackCover = fallbackCover,
                    shortSeriesDesc = shortSeriesDesc,
                )
            } else if (md != null && md.chapters.isNotEmpty()) {
                val mdChapters = md.chapters.map { ch ->
                    val volCover = volumes.firstOrNull { it.key == ch.volumeKey }?.coverUrl ?: fallbackCover
                    ch.copy(thumbnailUrl = ch.thumbnailUrl ?: volCover)
                }
                val anilistTotal = manga.chapters ?: 0
                chapters = if (anilistTotal > mdChapters.size) {
                    // Merge missing chapter numbers when MangaDex only has partial scanlations.
                    val existingKeys = mdChapters.mapNotNull { it.number?.let(::numKey) }.toSet()
                    val fallbackAll = buildFallbackChapters(manga, volumes, fallbackCover)
                        .filter { ch -> ch.number?.let(::numKey) !in existingKeys }
                    (mdChapters + fallbackAll).sortedBy { it.number ?: Double.MAX_VALUE }
                } else {
                    mdChapters
                }
            } else {
                fallbackUsed = true
                chapters = buildFallbackChapters(manga, volumes, fallbackCover)
            }

            val meta = MangaRichMetadata(
                ratings = ratings,
                volumes = volumes,
                chapters = chapters,
                logoUrl = logoDeferred.await(),
                animeProgress = muInfo?.animeProgress,
            )
            Triple(meta, hasMihon, fallbackUsed)
        }

        if (!isFallback && (result.ratings.isNotEmpty() || result.chapters.isNotEmpty())) {
            cacheLock.withLock {
                cache[manga.id] = CachedMangaMeta(
                    meta = result,
                    fromMihon = fromMihon,
                    isFallback = false,
                )
            }
        }
        return result
    }

    private suspend fun fetchBestMihonMatch(manga: MangaDetails): MihonMatchResult? =
        safeFetch(timeoutMs = 20_000L) {
            val includeNsfw = !MangaExtensionsRepository.hideNsfw()
            val extensions = try {
                MangaSources.extensions(includeNsfw = includeNsfw)
                    .filter { it.trusted && it.error == null }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                return@safeFetch null
            }
            val flatSources = extensions.flatMap { it.sources }
            if (flatSources.isEmpty()) return@safeFetch null

            val queries = listOfNotNull(
                manga.title.english?.takeIf { it.isNotBlank() },
                manga.title.userPreferred.takeIf { it.isNotBlank() },
                manga.title.romaji?.takeIf { it.isNotBlank() },
                manga.title.native?.takeIf { it.isNotBlank() },
            ).distinct()
            if (queries.isEmpty()) return@safeFetch null

            val matches = mutableListOf<MihonMatchResult>()
            supervisorScope {
                val jobs = flatSources.map { src ->
                    async {
                        safeFetch(timeoutMs = 15_000L) {
                            val foundManga = findBestMangaInSource(src.id, queries) ?: return@safeFetch null
                            val chapters = MangaSources.chapters(src.id, foundManga)
                            if (chapters.isEmpty()) return@safeFetch null
                            MihonMatchResult(
                                sourceId = src.id,
                                sourceName = src.name,
                                manga = foundManga,
                                chapters = chapters,
                            )
                        }
                    }
                }
                jobs.forEach { job ->
                    job.await()?.let { matches += it }
                }
            }
            matches.maxByOrNull { it.chapters.size }
        }

    private fun buildChaptersFromMihon(
        manga: MangaDetails,
        match: MihonMatchResult,
        mdByNumber: Map<String, MangaChapterMeta>,
        volumes: List<MangaVolume>,
        fallbackCover: String?,
        shortSeriesDesc: String?,
    ): List<MangaChapterMeta> {
        val grouped = linkedMapOf<String, MangaChapterMeta>()
        val fallbackYear = manga.startDate?.year?.toString()
        val thumbFallback = match.manga.thumbnail?.takeIf { it.isNotBlank() } ?: fallbackCover

        match.chapters.forEachIndexed { idx, srcCh ->
            val parsedFromName = extractChapterNumber(srcCh.name)
            val num = when {
                srcCh.number != null && srcCh.number > 0.0 -> srcCh.number
                parsedFromName != null -> parsedFromName
                srcCh.number != null && srcCh.number >= 0.0 -> srcCh.number
                else -> null
            }
            val key = num?.let(::numKey) ?: "idx-$idx"
            val numLabel = num?.let(::formatChapterNumber) ?: (idx + 1).toString()
            val mdMatch = num?.let { mdByNumber[numKey(it)] }
            val volStr = srcCh.volume ?: mdMatch?.volumeKey?.takeIf { it != "all" }
            val volKey = volStr ?: "all"
            val volCover = volumes.firstOrNull { it.key == volKey }?.coverUrl ?: thumbFallback
            val rawName = srcCh.name.trim()
            val title = when {
                mdMatch != null && !mdMatch.title.startsWith("Chapter ", ignoreCase = true) -> mdMatch.title
                rawName.isNotBlank() -> rawName
                else -> "Chapter $numLabel"
            }
            val dateStr = formatUploadDate(srcCh.dateUpload) ?: mdMatch?.releaseDate ?: fallbackYear
            val descParts = buildList {
                if (!srcCh.scanlator.isNullOrBlank()) add(srcCh.scanlator)
                else add(match.sourceName)
                val mdDesc = mdMatch?.description
                if (!mdDesc.isNullOrBlank()) {
                    add(mdDesc)
                }
            }
            val meta = MangaChapterMeta(
                id = "mihon-${match.sourceId}-${srcCh.url.hashCode()}-$idx",
                number = num,
                numberLabel = numLabel,
                volumeKey = volKey,
                volumeLabel = volStr?.let { "V$it" },
                title = title,
                releaseDate = dateStr,
                description = descParts.joinToString("  •  ").takeIf { it.isNotBlank() },
                thumbnailUrl = srcCh.thumbnailUrl ?: mdMatch?.thumbnailUrl ?: volCover,
                rating = mdMatch?.rating,
            )
            val existing = grouped[key]
            if (existing == null) {
                grouped[key] = meta
            } else if (existing.thumbnailUrl == fallbackCover && meta.thumbnailUrl != fallbackCover) {
                grouped[key] = meta
            }
        }

        return grouped.values.sortedWith(
            compareBy<MangaChapterMeta> { it.number ?: Double.MAX_VALUE }
                .thenBy { it.title },
        )
    }

    private fun numKey(number: Double): String {
        val rounded = number.toLong()
        return if (kotlin.math.abs(number - rounded.toDouble()) < 0.0001) {
            rounded.toString()
        } else {
            number.toString()
        }
    }

    internal fun formatChapterNumber(number: Double): String = numKey(number)

    internal fun formatUploadDate(epochMs: Long): String? {
        if (epochMs <= 0L) return null
        val days = epochMs / 86_400_000L
        // Howard Hinnant civil-from-days algorithm (multiplatform, zero JVM deps).
        val z = days + 719468L
        val era = (if (z >= 0L) z else z - 146096L) / 146097L
        val doe = z - era * 146097L
        val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
        val y = yoe + era * 400L
        val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
        val mp = (5L * doy + 2L) / 153L
        val d = doy - (153L * mp + 2L) / 5L + 1L
        val m = mp + if (mp < 10L) 3L else -9L
        val year = y + if (m <= 2L) 1L else 0L
        val mm = m.toString().padStart(2, '0')
        val dd = d.toString().padStart(2, '0')
        return "$year-$mm-$dd"
    }

    private const val ANILIST_LOGO_CDN_BASE =
        "https://cdn.jsdelivr.net/gh/AngeloSha/uchiyomi-title-logos@main"
    private const val ANILIST_LOGO_RAW_BASE =
        "https://raw.githubusercontent.com/AngeloSha/uchiyomi-title-logos/main"

    private val logoCacheLock = Mutex()
    private val logoCache = mutableMapOf<Int, String?>()

    private val anilistLogoIndexLock = Mutex()
    private var anilistLogoIndex: Map<Int, String>? = null

    private val adaptationCacheLock = Mutex()
    private val adaptationCache = mutableMapOf<Int, List<MangaRelated>>()

    private val mudaeRequestLock = Mutex()

    private data class MudaeSeries(
        val id: String,
        val name: String,
        val aliases: List<String>,
        val characters: Int,
        val rank: Int,
        val matchScore: Int = 0,
    )

    /**
     * Resolves the official title logo for a manga. The primary source is the Uchiyomi title-logo
     * library (transparent WebP logos keyed by AniList id, served from jsDelivr with a GitHub raw
     * fallback). When a manga is missing there, the logo of its anime adaptation is looked up on
     * Cinemeta/Metahub using AniList relation metadata and the adaptation year, and finally the
     * Mudae series database is searched by title as a fallback.
     */
    private suspend fun fetchLogoUrl(manga: MangaDetails, forceRefresh: Boolean): String? =
        cachedOrFetchLogo(
            mangaId = manga.id,
            forceRefresh = forceRefresh,
            title = manga.title,
            synonyms = manga.synonyms,
            relations = manga.relations,
            fetchRelationsWhenMissing = false,
        )

    private suspend fun cachedOrFetchLogo(
        mangaId: Int,
        forceRefresh: Boolean,
        title: MangaTitle,
        synonyms: List<String>,
        relations: MangaRelations?,
        fetchRelationsWhenMissing: Boolean,
    ): String? {
        if (!forceRefresh) {
            val (hasCached, cached) = logoCacheLock.withLock {
                if (logoCache.containsKey(mangaId)) true to logoCache[mangaId] else false to null
            }
            if (hasCached) return cached
        }
        val resolved = safeFetch(timeoutMs = 18_000L) {
            resolveLogoUrl(mangaId, title, synonyms, relations, fetchRelationsWhenMissing)
        }
        logoCacheLock.withLock {
            logoCache[mangaId] = resolved
        }
        return resolved
    }

    private suspend fun resolveLogoUrl(
        mangaId: Int,
        title: MangaTitle,
        synonyms: List<String>,
        relations: MangaRelations?,
        fetchRelationsWhenMissing: Boolean,
    ): String? {
        fetchAniListLogoUrl(mangaId)?.let { return it }
        val localAdaptations = animeAdaptations(relations)
        val adaptations = if (localAdaptations.isNotEmpty()) {
            localAdaptations
        } else if (fetchRelationsWhenMissing) {
            fetchAnimeAdaptationRelations(mangaId)
        } else {
            emptyList()
        }
        fetchCinemetaLogoForAdaptations(adaptations)?.let { return it }
        return fetchMudaeLogoUrl(title, synonyms)
    }

    private suspend fun fetchAniListLogoUrl(mangaId: Int): String? {
        if (mangaId <= 0) return null
        return anilistLogoIndex()[mangaId]
    }

    private suspend fun anilistLogoIndex(): Map<Int, String> = anilistLogoIndexLock.withLock {
        anilistLogoIndex?.let { return@withLock it }
        val loaded = fetchAniListLogoIndex()
        if (loaded != null && loaded.isNotEmpty()) {
            anilistLogoIndex = loaded
        }
        loaded.orEmpty()
    }

    private suspend fun fetchAniListLogoIndex(): Map<Int, String>? {
        val sources = listOf(
            "$ANILIST_LOGO_CDN_BASE/index.json" to ANILIST_LOGO_CDN_BASE,
            "$ANILIST_LOGO_RAW_BASE/index.json" to ANILIST_LOGO_RAW_BASE,
        )
        for ((indexUrl, baseUrl) in sources) {
            val payload = safeFetch(timeoutMs = 8_000L) { httpGetText(indexUrl) } ?: continue
            val root = runCatching { json.parseToJsonElement(payload) as? JsonObject }.getOrNull() ?: continue
            val parsed = buildMap {
                root.forEach { (key, value) ->
                    val id = key.toIntOrNull() ?: return@forEach
                    val file = (value as? JsonObject)?.text("file")?.takeIf { it.isNotBlank() } ?: return@forEach
                    put(id, "$baseUrl/${file.trimStart('/')}")
                }
            }
            if (parsed.isNotEmpty()) return parsed
        }
        return null
    }

    private fun animeAdaptations(relations: MangaRelations?): List<MangaRelated> {
        val edges = relations?.edges.orEmpty()
        val fromAdaptationEdges = edges.mapNotNull { edge ->
            val node = edge.node ?: return@mapNotNull null
            if (node.type != "ANIME" || node.isAdult) return@mapNotNull null
            if (!edge.relationType.equals("ADAPTATION", ignoreCase = true)) return@mapNotNull null
            node
        }
        val candidates = if (fromAdaptationEdges.isNotEmpty()) {
            fromAdaptationEdges
        } else {
            edges.mapNotNull { it.node }.filter { it.type == "ANIME" && !it.isAdult }
                .ifEmpty { relations?.nodes.orEmpty().filter { it.type == "ANIME" && !it.isAdult } }
        }
        fun formatPriority(format: String?): Int = when (format?.uppercase()) {
            "TV" -> 5
            "TV_SHORT" -> 4
            "ONA" -> 3
            "OVA" -> 2
            "SPECIAL" -> 1
            "MOVIE" -> 0
            else -> 0
        }
        return candidates
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<MangaRelated> { formatPriority(it.format) }
                    .thenByDescending { it.episodes ?: 0 }
                    .thenBy { it.startDate?.year ?: it.seasonYear ?: Int.MAX_VALUE }
                    .thenBy { it.id },
            )
    }

    private suspend fun fetchAnimeAdaptationRelations(mangaId: Int): List<MangaRelated> {
        if (mangaId <= 0) return emptyList()
        adaptationCacheLock.withLock { adaptationCache[mangaId] }?.let { return it }
        val loaded = safeFetch(timeoutMs = 6_000L) {
            val body = buildJsonObject {
                put(
                    "query",
                    "query(\$id:Int){Media(id:\$id,type:MANGA){id relations{edges{relationType " +
                        "node{id type isAdult format episodes seasonYear startDate{year} " +
                        "title{userPreferred english romaji native}}}}}}",
                )
                put("variables", buildJsonObject { put("id", mangaId) })
            }.toString()
            val response = json.decodeFromString<MangaDetailsResponse>(
                httpPostJson("https://graphql.anilist.co", body),
            )
            animeAdaptations(response.data?.media?.relations).ifEmpty { null }
        } ?: return emptyList()
        adaptationCacheLock.withLock { adaptationCache[mangaId] = loaded }
        return loaded
    }

    private suspend fun fetchCinemetaLogoForAdaptations(adaptations: List<MangaRelated>): String? {
        for (adaptation in adaptations) {
            val year = adaptation.seasonYear ?: adaptation.startDate?.year
            val titles = listOfNotNull(
                adaptation.title.english,
                adaptation.title.userPreferred,
                adaptation.title.romaji,
                adaptation.title.native,
            ).map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (titles.isEmpty()) continue
            val expected = titles.map(::normalize).filter { it.isNotBlank() }
            val catalogType = if (adaptation.format.equals("MOVIE", ignoreCase = true)) "movie" else "series"
            for (query in titles.take(3)) {
                val logo = safeFetch(timeoutMs = 5_000L) {
                    val url = "https://v3-cinemeta.strem.io/catalog/$catalogType/top/search=${encodeQuery(query)}.json"
                    val root = json.parseToJsonElement(httpGetText(url)) as? JsonObject ?: return@safeFetch null
                    val metas = (root["metas"] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
                    val matched = metas.filter { meta ->
                        val name = meta.text("name")?.let(::normalize).orEmpty()
                        expected.any { target -> titlesMatch(name, target) }
                    }
                    val best = if (year != null) {
                        matched.firstOrNull { meta ->
                            metaReleaseYear(meta)?.let { abs(it - year) <= 1 } == true
                        } ?: matched.singleOrNull()?.takeIf { metaReleaseYear(it) == null }
                    } else {
                        matched.firstOrNull()
                    } ?: return@safeFetch null
                    val imdbId = best.text("id")?.takeIf { it.startsWith("tt") } ?: return@safeFetch null
                    val logoUrl = "https://images.metahub.space/logo/medium/$imdbId/img"
                    if (httpExists(logoUrl)) logoUrl else null
                }
                if (logo != null) return logo
            }
        }
        return null
    }

    private suspend fun httpExists(url: String): Boolean = try {
        httpRequestRaw(
            method = "HEAD",
            url = url,
            headers = mapOf("Accept" to "image/*"),
            body = "",
            maxResponseBodyBytes = 0,
        ).status in 200..299
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    private suspend fun fetchMudaeLogoUrl(title: MangaTitle, synonyms: List<String>): String? {
        val variants = logoTitleVariants(title, synonyms)
        if (variants.isEmpty()) return null
        val targetVariants = variants.map(::normalizeTitle).filter { it.isNotBlank() }.toSet()
        val candidates = linkedMapOf<String, MudaeSeries>()
        for (query in variants.take(4)) {
            val results = mudaeSearch(query)
            var foundMatch = false
            for (candidate in results) {
                val score = mudaeMatchScore(candidate, targetVariants)
                if (score <= 0) continue
                foundMatch = true
                val current = candidates[candidate.id]
                if (current == null || score > current.matchScore) {
                    candidates[candidate.id] = candidate.copy(matchScore = score)
                }
            }
            if (foundMatch) break
        }
        if (candidates.isEmpty()) return null
        val ranked = candidates.values.sortedWith(
            compareByDescending<MudaeSeries> { it.matchScore }
                .thenByDescending { it.characters }
                .thenBy { it.rank },
        )
        for (candidate in ranked.take(2)) {
            mudaeLogoForSeries(candidate.id, candidate.name)?.let { return it }
        }
        return null
    }

    private fun logoTitleVariants(title: MangaTitle, synonyms: List<String>): List<String> =
        buildList {
            listOfNotNull(title.english, title.romaji, title.userPreferred, title.native)
                .forEach { add(it.trim()) }
            synonyms.forEach { add(it.trim()) }
        }
            .filter { it.isNotBlank() }
            .distinctBy { normalizeTitle(it) }
            .filter { normalizeTitle(it).isNotBlank() }

    private fun normalizeTitle(value: String): String = buildString {
        var pendingSpace = false
        for (ch in value.lowercase()) {
            if (ch.isLetterOrDigit()) {
                if (pendingSpace && !isEmpty()) append(' ')
                append(ch)
                pendingSpace = false
            } else {
                pendingSpace = true
            }
        }
    }

    private fun mudaeMatchScore(candidate: MudaeSeries, targetVariants: Set<String>): Int {
        val normalizedName = normalizeTitle(candidate.name)
        if (normalizedName.isNotEmpty() && normalizedName in targetVariants) return 2
        for (alias in candidate.aliases) {
            val normalizedAlias = normalizeTitle(alias)
            if (normalizedAlias.isNotEmpty() && normalizedAlias in targetVariants) return 1
        }
        return 0
    }

    private suspend fun mudaeSearch(query: String): List<MudaeSeries> {
        val payload = safeFetch(timeoutMs = 5_000L) {
            mudaeGet(
                "https://mudae.net/api/search?type=series&name=${encodeQuery(query)}&select=true&isBundle=false",
                accept = "application/json",
            )
        } ?: return emptyList()
        val root = runCatching { json.parseToJsonElement(payload) as? JsonObject }.getOrNull() ?: return emptyList()
        val results = root["results"] as? JsonArray ?: return emptyList()
        return results.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val id = obj.text("idSeries")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            MudaeSeries(
                id = id,
                name = obj.text("name").orEmpty(),
                aliases = obj.text("aliases").orEmpty()
                    .split('|')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() },
                characters = obj.double("characters")?.toInt() ?: 0,
                rank = obj.double("rank")?.toInt() ?: Int.MAX_VALUE,
            )
        }
    }

    private suspend fun mudaeLogoForSeries(id: String, name: String): String? {
        val payload = safeFetch(timeoutMs = 6_000L) {
            val slug = encodeQuery(name.ifBlank { "x" })
            mudaeGet("https://mudae.net/series/$id/$slug", accept = "text/html")
        } ?: return null
        val logoTag = Regex("<div[^>]*\\bid=\"logo\"[^>]*>[\\s\\S]*?<img[^>]*\\bsrc=\"([^\"]+)\"")
            .find(payload)
            ?: Regex("<img[^>]*\\bclass=\"logo\"[^>]*\\bsrc=\"([^\"]+)\"").find(payload)
        val src = logoTag?.groupValues?.getOrNull(1)?.trim().orEmpty()
        if (src.isBlank() || src.contains("none.png") || src.startsWith("data:")) return null
        val absolute = if (src.startsWith("http://") || src.startsWith("https://")) {
            src
        } else {
            "https://mudae.net/${src.trimStart('/')}"
        }
        return absolute
            .replace("/img-opt/logo", "")
            .replace(Regex("\\.webp(\\?.*)?$"), "")
    }

    private suspend fun mudaeGet(url: String, accept: String): String? = mudaeRequestLock.withLock {
        delay(200L)
        try {
            httpGetTextWithHeaders(
                url,
                mapOf(
                    "Accept" to accept,
                    "User-Agent" to "Mozilla/5.0 (Linux; Android 14; Mobile)",
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun titlesMatch(candidate: String, expected: String): Boolean {
        if (candidate.isBlank() || expected.isBlank()) return false
        if (candidate == expected) return true
        if (expected.length >= 5 && candidate.contains(expected)) return true
        if (candidate.length >= 5 && expected.contains(candidate)) return true
        val candidateTokens = candidate.split(' ').filter { it.length >= 2 }.toSet()
        val expectedTokens = expected.split(' ').filter { it.length >= 2 }
        if (candidateTokens.size >= 2 && expectedTokens.size >= 2) {
            val common = expectedTokens.count { it in candidateTokens }
            if (common >= 2 && common * 5 >= expectedTokens.size * 3) return true
        }
        return false
    }

    private fun metaReleaseYear(meta: JsonObject): Int? {
        val raw = meta.text("releaseInfo")?.takeIf { it.isNotBlank() } ?: meta.text("year")
        return Regex("(19|20)\\d{2}").find(raw.orEmpty())?.value?.toIntOrNull()
    }

    /**
     * Fast, cached official title logo lookup for the Manga hero carousel. Returns immediately on
     * cache hits, including cached misses, so a missing logo is not requested again in the session.
     */
    suspend fun fetchHeroLogoUrl(manga: Manga): String? = cachedOrFetchLogo(
        mangaId = manga.id,
        forceRefresh = false,
        title = manga.title,
        synonyms = manga.synonyms,
        relations = null,
        fetchRelationsWhenMissing = true,
    )

    fun cachedHeroLogos(): Map<Int, String?> = logoCache.toMap()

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

    private data class MangaUpdatesInfo(
        val rating: MangaExternalRating? = null,
        val animeProgress: AnimeAdaptationProgress? = null,
    )

    private fun latestAnimeAdaptation(manga: MangaDetails): MangaRelated? {
        val fromEdges = manga.relations?.edges.orEmpty()
            .filter { edge ->
                edge.node?.type == "ANIME" &&
                    !edge.node.isAdult &&
                    edge.relationType.equals("ADAPTATION", ignoreCase = true)
            }
            .mapNotNull { it.node }
        val candidates = if (fromEdges.isNotEmpty()) {
            fromEdges
        } else {
            manga.relations?.nodes.orEmpty().filter { it.type == "ANIME" && !it.isAdult }
        }
        if (candidates.isEmpty()) return null
        fun formatPriority(format: String?): Int = when (format?.uppercase()) {
            "TV" -> 4
            "TV_SHORT" -> 3
            "ONA" -> 2
            "MOVIE" -> 1
            else -> 0
        }
        return candidates
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<MangaRelated> { it.seasonYear ?: it.startDate?.year ?: 0 }
                    .thenByDescending { formatPriority(it.format) }
                    .thenByDescending { it.episodes ?: 0 }
                    .thenByDescending { it.id },
            )
            .firstOrNull()
    }

    private val ANIME_END_CHAPTER_REGEX = Regex(
        """(?:chap(?:ter)?\.?|ch\.?)\s*(\d+(?:\.\d+)?)""",
        RegexOption.IGNORE_CASE,
    )

    private fun parseAnimeEndChapter(rawEnd: String?): Pair<Double, String>? {
        val cleaned = rawEnd?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val matches = ANIME_END_CHAPTER_REGEX.findAll(cleaned).toList()
        if (matches.isEmpty()) return null
        val rawNum = matches.last().groupValues.getOrNull(1) ?: return null
        val num = rawNum.toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
        val label = if (num % 1.0 == 0.0) num.toInt().toString() else rawNum
        return num to label
    }

    private suspend fun fetchMangaUpdatesInfo(manga: MangaDetails, title: String): MangaUpdatesInfo? = safeFetch {
        if (title.isBlank()) return@safeFetch null
        val body = buildJsonObject {
            put("search", title)
            put("perpage", 5)
        }.toString()
        val root = json.parseToJsonElement(
            httpPostJson("https://api.mangaupdates.com/v1/series/search", body),
        ) as? JsonObject ?: return@safeFetch null
        val results = (root["results"] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
        if (results.isEmpty()) return@safeFetch null

        val expectedTitles = listOfNotNull(
            manga.title.english,
            manga.title.userPreferred,
            manga.title.romaji,
            manga.title.native,
        ).map(::normalize).filter { it.isNotBlank() }.toSet()

        val exactEntry = results.firstOrNull { entry ->
            val rec = entry["record"] as? JsonObject ?: return@firstOrNull false
            val recTitle = normalize(rec.text("title").orEmpty())
            recTitle.isNotBlank() && recTitle in expectedTitles
        }
        val selectedRecord = (exactEntry ?: results.first())["record"] as? JsonObject ?: return@safeFetch null
        val rating = selectedRecord.double("bayesian_rating")
            ?.takeIf { it > 0.0 }
            ?.let { MangaExternalRating(MangaRatingProvider.MANGAUPDATES, "MU", formatOneDecimal(it)) }

        var animeProgress: AnimeAdaptationProgress? = null
        val latestAnime = latestAnimeAdaptation(manga)
        if (latestAnime != null && exactEntry != null) {
            val seriesId = selectedRecord.long("series_id")
            if (seriesId != null && seriesId > 0L) {
                val detail = safeFetch {
                    json.parseToJsonElement(
                        httpGetText("https://api.mangaupdates.com/v1/series/$seriesId"),
                    ) as? JsonObject
                }
                val animeObj = detail?.get("anime") as? JsonObject
                val rawEnd = animeObj?.text("end")?.trim()?.takeIf { it.isNotBlank() }
                val parsed = parseAnimeEndChapter(rawEnd)
                if (parsed != null && rawEnd != null) {
                    val animeName = latestAnime.title.english?.takeIf { it.isNotBlank() }
                        ?: latestAnime.title.userPreferred.takeIf { it.isNotBlank() }
                        ?: latestAnime.title.romaji?.takeIf { it.isNotBlank() }
                        ?: latestAnime.title.native.orEmpty()
                    if (animeName.isNotBlank()) {
                        animeProgress = AnimeAdaptationProgress(
                            animeTitle = animeName,
                            animeYear = latestAnime.seasonYear ?: latestAnime.startDate?.year,
                            chapterNumber = parsed.first,
                            chapterNumberLabel = parsed.second,
                            rawEndLabel = rawEnd,
                        )
                    }
                }
            }
        }
        MangaUpdatesInfo(rating = rating, animeProgress = animeProgress)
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
        val searchUrl = "https://api.mangadex.org/manga?title=${encodeQuery(title)}&limit=10&includes[]=cover_art"
        val searchRoot = json.parseToJsonElement(httpGetText(searchUrl)) as? JsonObject ?: return@safeFetch null
        val candidates = (searchRoot["data"] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
        if (candidates.isEmpty()) return@safeFetch null

        val expectedTitles = listOfNotNull(
            manga.title.english,
            manga.title.userPreferred,
            manga.title.romaji,
            manga.title.native,
        ).map { normalize(it) }.filter { it.isNotBlank() }.toSet()

        val exactMatches = candidates.filter { cand ->
            val attrs = cand["attributes"] as? JsonObject ?: return@filter false
            val titlesObj = attrs["title"] as? JsonObject
            val primaryTitles = titlesObj?.values?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
            val altTitles = (attrs["altTitles"] as? JsonArray)
                ?.filterIsInstance<JsonObject>()
                ?.flatMap { it.values.mapNotNull { v -> (v as? JsonPrimitive)?.contentOrNull } }
                .orEmpty()
            (primaryTitles + altTitles).any { normalize(it) in expectedTitles }
        }
        val pool = exactMatches.ifEmpty { candidates }
        val best = pool.maxByOrNull { cand ->
            val attrs = cand["attributes"] as? JsonObject
            val yearMatch = if (manga.startDate?.year != null && attrs?.double("year")?.toInt() == manga.startDate.year) 10_000 else 0
            val lastCh = attrs?.text("lastChapter")?.toDoubleOrNull()?.toInt() ?: 0
            yearMatch + lastCh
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

    private fun JsonObject.long(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull?.toLongOrNull()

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
