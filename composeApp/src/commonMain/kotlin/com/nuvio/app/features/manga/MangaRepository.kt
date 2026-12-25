package com.nuvio.app.features.manga

import com.nuvio.app.features.addons.httpPostJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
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
data class Manga(val id: Int, val title: MangaTitle = MangaTitle(), val coverImage: MangaCover = MangaCover())

@Serializable
private data class MangaPage(val media: List<Manga> = emptyList())

@Serializable
private data class MangaResponse(val data: Map<String, MangaPage>? = null)

object MangaRepository {
    private const val URL = "https://graphql.anilist.co"
    private const val FIELDS = "media(type:MANGA,isAdult:false,%s){id title{userPreferred} coverImage{extraLarge large}}"
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private var home: Map<String, List<Manga>>? = null

    private fun section(alias: String, args: String) =
        "$alias:Page(perPage:20){${FIELDS.replace("%s", args)}}"

    private val details = mutableMapOf<Int, MangaDetails>()

    suspend fun details(id: Int): MangaDetails = details[id] ?: run {
        val body = buildJsonObject {
            put("query", DETAILS_QUERY)
            put("variables", buildJsonObject { put("id", id) })
        }.toString()
        val response = json.decodeFromString<MangaDetailsResponse>(httpPostJson(URL, body))
        (response.data?.media ?: error("AniList returned no data")).also { details[id] = it }
    }

    suspend fun home(): Map<String, List<Manga>> = home ?: request(
        "query{" +
            section("trending", "sort:TRENDING_DESC") +
            section("popular", "sort:POPULARITY_DESC") +
            section("updated", "sort:UPDATED_AT_DESC,status:RELEASING,popularity_greater:1000") +
            section("latest", "sort:START_DATE_DESC,status:RELEASING,popularity_greater:500") +
            "}",
    ).also { home = it }

    suspend fun search(query: String, genre: String?): List<Manga> {
        val declarations = listOfNotNull(
            "\$search:String".takeIf { query.isNotBlank() },
            "\$genre:String".takeIf { genre != null },
        ).joinToString(",")
        val args = listOfNotNull(
            "search:\$search".takeIf { query.isNotBlank() },
            "genre:\$genre".takeIf { genre != null },
            if (query.isNotBlank()) "sort:SEARCH_MATCH" else "sort:POPULARITY_DESC",
        ).joinToString(",")
        val variables = buildJsonObject {
            if (query.isNotBlank()) put("search", query.trim())
            if (genre != null) put("genre", genre)
        }
        val header = if (declarations.isEmpty()) "query" else "query($declarations)"
        return request("$header{${section("results", args)}}", variables)["results"].orEmpty()
    }

    private suspend fun request(
        query: String,
        variables: kotlinx.serialization.json.JsonObject = buildJsonObject {},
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
