package com.nuvio.app.features.manga

import kotlinx.serialization.Serializable

@Serializable
data class MangaDetails(
    val id: Int,
    val title: MangaTitle = MangaTitle(),
    val coverImage: MangaCover = MangaCover(),
    val bannerImage: String? = null,
    val description: String? = null,
    val format: String? = null,
    val status: String? = null,
    val chapters: Int? = null,
    val volumes: Int? = null,
    val averageScore: Int? = null,
    val startDate: MangaDate? = null,
    val genres: List<String> = emptyList(),
    val staff: MangaStaff? = null,
    val characters: MangaCharacters? = null,
    val relations: MangaRelations? = null,
    val recommendations: MangaRecommendations? = null,
)

@Serializable
data class MangaDate(val year: Int? = null)

@Serializable
data class MangaName(val full: String? = null)

@Serializable
data class MangaImage(val large: String? = null)

@Serializable
data class MangaPerson(val id: Int, val name: MangaName = MangaName(), val image: MangaImage? = null)

@Serializable
data class MangaStaff(val edges: List<MangaStaffEdge> = emptyList())

@Serializable
data class MangaStaffEdge(val role: String? = null, val node: MangaPerson)

@Serializable
data class MangaCharacters(val nodes: List<MangaPerson> = emptyList())

@Serializable
data class MangaRelated(
    val id: Int,
    val type: String? = null,
    val isAdult: Boolean = false,
    val title: MangaTitle = MangaTitle(),
    val coverImage: MangaCover = MangaCover(),
) {
    fun toManga() = Manga(id, title, coverImage)
}

@Serializable
data class MangaRelations(val nodes: List<MangaRelated> = emptyList())

@Serializable
data class MangaRecommendations(val nodes: List<MangaRecommendation> = emptyList())

@Serializable
data class MangaRecommendation(val mediaRecommendation: MangaRelated? = null)

@Serializable
internal data class MangaDetailsData(@kotlinx.serialization.SerialName("Media") val media: MangaDetails? = null)

@Serializable
internal data class MangaDetailsResponse(val data: MangaDetailsData? = null)

private const val RELATED = "id type isAdult title{userPreferred} coverImage{extraLarge large}"

internal const val DETAILS_QUERY = "query(\$id:Int){Media(id:\$id,type:MANGA){" +
    "id title{userPreferred} coverImage{extraLarge large} bannerImage description(asHtml:false) " +
    "format status chapters volumes averageScore startDate{year} genres " +
    "staff(sort:RELEVANCE,perPage:6){edges{role node{id name{full}}}} " +
    "characters(sort:[ROLE,RELEVANCE],perPage:20){nodes{id name{full} image{large}}} " +
    "relations{nodes{$RELATED}} " +
    "recommendations(sort:RATING_DESC,perPage:20){nodes{mediaRecommendation{$RELATED}}}}}"
