package com.nuvio.app.features.manga

import com.nuvio.app.features.addons.httpPostJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
data class MangaTitle(
    val userPreferred: String = "",
    val english: String? = null,
    val romaji: String? = null,
    val native: String? = null,
)

@Serializable
data class MangaCover(val extraLarge: String? = null, val large: String? = null)

@Serializable
data class Manga(
    val id: Int,
    val title: MangaTitle = MangaTitle(),
    val coverImage: MangaCover = MangaCover(),
    val startDate: MangaDate? = null,
    val bannerImage: String? = null,
    val description: String? = null,
    val status: String? = null,
    val averageScore: Int? = null,
    val genres: List<String> = emptyList(),
)

@Serializable
private data class MangaPage(val media: List<Manga> = emptyList())

@Serializable
private data class MangaResponse(val data: Map<String, MangaPage>? = null)

data class MangaCatalogDef(
    val key: String,
    val title: String,
    val args: String,
)

object MangaRepository {
    private const val URL = "https://graphql.anilist.co"
    private const val FIELDS = "media(type:MANGA,isAdult:false,%s){id title{userPreferred english romaji} coverImage{large extraLarge} bannerImage description(asHtml:false) status averageScore genres startDate{year}}"
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    private val lock = Mutex()
    private var homeCache: Map<String, List<Manga>> = emptyMap()
    private val detailsCache = mutableMapOf<Int, MangaDetails>()

    /** 24 curated manga catalogs split across 3 fast GraphQL multi-alias waves. */
    val Catalogs: List<MangaCatalogDef> = listOf(
        // Wave 1: Top discovery (loaded first for instant screen paint)
        MangaCatalogDef("trending", "Trending Manga", "sort:TRENDING_DESC"),
        MangaCatalogDef("popular", "Popular Manga", "sort:POPULARITY_DESC"),
        MangaCatalogDef("top_rated", "Top Rated", "sort:SCORE_DESC,popularity_greater:10000"),
        MangaCatalogDef("favorites", "Most Favorited", "sort:FAVOURITES_DESC"),
        MangaCatalogDef("updated", "Recently Updated", "sort:UPDATED_AT_DESC,status:RELEASING,popularity_greater:1000"),
        MangaCatalogDef("latest", "Latest Releases", "sort:START_DATE_DESC,status:RELEASING,popularity_greater:500"),
        MangaCatalogDef("manhwa", "Top Manhwa (Korean)", "countryOfOrigin:\"KR\",sort:POPULARITY_DESC"),
        MangaCatalogDef("manhua", "Top Manhua (Chinese)", "countryOfOrigin:\"CN\",sort:POPULARITY_DESC"),

        // Wave 2: Status & core genres
        MangaCatalogDef("releasing", "Ongoing Hits", "status:RELEASING,sort:POPULARITY_DESC"),
        MangaCatalogDef("finished", "Completed Classics", "status:FINISHED,sort:SCORE_DESC,popularity_greater:15000"),
        MangaCatalogDef("action", "Action", "genre:\"Action\",sort:POPULARITY_DESC"),
        MangaCatalogDef("adventure", "Adventure", "genre:\"Adventure\",sort:POPULARITY_DESC"),
        MangaCatalogDef("fantasy", "Fantasy", "genre:\"Fantasy\",sort:POPULARITY_DESC"),
        MangaCatalogDef("comedy", "Comedy", "genre:\"Comedy\",sort:POPULARITY_DESC"),
        MangaCatalogDef("drama", "Drama", "genre:\"Drama\",sort:POPULARITY_DESC"),
        MangaCatalogDef("romance", "Romance", "genre:\"Romance\",sort:POPULARITY_DESC"),

        // Wave 3: More genres & formats
        MangaCatalogDef("horror", "Horror", "genre:\"Horror\",sort:POPULARITY_DESC"),
        MangaCatalogDef("mystery", "Mystery", "genre:\"Mystery\",sort:POPULARITY_DESC"),
        MangaCatalogDef("psychological", "Psychological", "genre:\"Psychological\",sort:POPULARITY_DESC"),
        MangaCatalogDef("scifi", "Sci-Fi", "genre:\"Sci-Fi\",sort:POPULARITY_DESC"),
        MangaCatalogDef("slice_of_life", "Slice of Life", "genre:\"Slice of Life\",sort:POPULARITY_DESC"),
        MangaCatalogDef("sports", "Sports", "genre:\"Sports\",sort:POPULARITY_DESC"),
        MangaCatalogDef("supernatural", "Supernatural", "genre:\"Supernatural\",sort:POPULARITY_DESC"),
        MangaCatalogDef("thriller", "Thriller", "genre:\"Thriller\",sort:POPULARITY_DESC"),
    )

    private fun section(alias: String, args: String, perPage: Int = 18) =
        "$alias:Page(perPage:$perPage){${FIELDS.replace("%s", args)}}"

    suspend fun details(id: Int): MangaDetails {
        lock.withLock { detailsCache[id] }?.let { return it }
        val body = buildJsonObject {
            put("query", DETAILS_QUERY)
            put("variables", buildJsonObject { put("id", id) })
        }.toString()
        val response = json.decodeFromString<MangaDetailsResponse>(httpPostJson(URL, body))
        val loaded = response.data?.media ?: error("AniList returned no data")
        lock.withLock { detailsCache[id] = loaded }
        return loaded
    }

    /** Returns cached home catalogs immediately if already loaded. */
    fun cachedHome(): Map<String, List<Manga>> = homeCache

    /**
     * Loads all 24 manga catalogs in 3 parallel batched waves and invokes [onUpdate]
     * as soon as the first wave arrives so the UI paints immediately.
     */
    suspend fun homeProgressive(onUpdate: (Map<String, List<Manga>>) -> Unit): Map<String, List<Manga>> {
        val existing = lock.withLock { homeCache }
        if (existing.size >= Catalogs.size) {
            onUpdate(existing)
            return existing
        }
        val merged = existing.toMutableMap()
        if (merged.isNotEmpty()) {
            onUpdate(merged.toMap())
        }

        val waves = Catalogs.chunked(8)
        supervisorScope {
            val jobs = waves.map { wave ->
                async {
                    try {
                        val query = "query{" + wave.joinToString("") { section(it.key, it.args) } + "}"
                        request(query)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyMap()
                    }
                }
            }
            jobs.forEach { deferred ->
                val result = deferred.await()
                if (result.isNotEmpty()) {
                    merged.putAll(result)
                    lock.withLock { homeCache = merged.toMap() }
                    onUpdate(merged.toMap())
                }
            }
        }
        if (merged.isEmpty()) error("AniList returned no manga catalogs")
        return merged
    }

    suspend fun home(): Map<String, List<Manga>> = homeProgressive { }

    suspend fun search(
        query: String,
        genre: String?,
        sort: String? = null,
        countryOfOrigin: String? = null,
    ): List<Manga> {
        val resolvedSort = when {
            query.isNotBlank() && (sort == null || sort == "POPULARITY_DESC") -> "SEARCH_MATCH"
            !sort.isNullOrBlank() -> sort
            else -> "POPULARITY_DESC"
        }
        val declarations = listOfNotNull(
            "\$search:String".takeIf { query.isNotBlank() },
            "\$genre:String".takeIf { genre != null },
            "\$country:CountryCode".takeIf { !countryOfOrigin.isNullOrBlank() },
        ).joinToString(",")
        val args = listOfNotNull(
            "search:\$search".takeIf { query.isNotBlank() },
            "genre:\$genre".takeIf { genre != null },
            "countryOfOrigin:\$country".takeIf { !countryOfOrigin.isNullOrBlank() },
            "sort:$resolvedSort",
        ).joinToString(",")
        val variables = buildJsonObject {
            if (query.isNotBlank()) put("search", query.trim())
            if (genre != null) put("genre", genre)
            if (!countryOfOrigin.isNullOrBlank()) put("country", countryOfOrigin)
        }
        val header = if (declarations.isEmpty()) "query" else "query($declarations)"
        return request("$header{${section("results", args, perPage = 24)}}", variables)["results"].orEmpty()
    }

    private suspend fun request(
        query: String,
        variables: JsonObject = buildJsonObject {},
    ): Map<String, List<Manga>> {
        val body = buildJsonObject {
            put("query", query)
            put("variables", variables)
        }.toString()
        val response = json.decodeFromString<MangaResponse>(httpPostJson(URL, body))
        val data = response.data ?: error("AniList returned no data")
        return data.mapValues { it.value.media }
    }
}
