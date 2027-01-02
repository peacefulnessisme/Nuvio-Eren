package com.nuvio.app.features.manga

import kotlinx.serialization.Serializable

@Serializable
data class MangaDetails(
    val id: Int,
    val idMal: Int? = null,
    val title: MangaTitle = MangaTitle(),
    val coverImage: MangaCover = MangaCover(),
    val bannerImage: String? = null,
    val description: String? = null,
    val format: String? = null,
    val status: String? = null,
    val chapters: Int? = null,
    val volumes: Int? = null,
    val averageScore: Int? = null,
    val meanScore: Int? = null,
    val startDate: MangaDate? = null,
    val genres: List<String> = emptyList(),
    val staff: MangaStaff? = null,
    val characters: MangaCharacters? = null,
    val relations: MangaRelations? = null,
    val recommendations: MangaRecommendations? = null,
    val synonyms: List<String> = emptyList(),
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
    val startDate: MangaDate? = null,
    val format: String? = null,
    val status: String? = null,
    val episodes: Int? = null,
    val seasonYear: Int? = null,
    val idMal: Int? = null,
) {
    fun toManga() = Manga(id, title, coverImage, startDate)
}

@Serializable
data class MangaRelationEdge(
    val relationType: String? = null,
    val node: MangaRelated? = null,
)

@Serializable
data class MangaRelations(
    val edges: List<MangaRelationEdge> = emptyList(),
    val nodes: List<MangaRelated> = emptyList(),
)

@Serializable
data class MangaRecommendations(val nodes: List<MangaRecommendation> = emptyList())

@Serializable
data class MangaRecommendation(val mediaRecommendation: MangaRelated? = null)

enum class MangaRatingProvider { ANILIST, MAL, MANGADEX, KITSU, MANGAUPDATES }

data class MangaExternalRating(
    val provider: MangaRatingProvider,
    val label: String,
    val valueText: String,
)

data class MangaVolume(
    val key: String,
    val label: String,
    val volumeNumber: Double?,
    val coverUrl: String?,
)

data class MangaChapterMeta(
    val id: String,
    val number: Double?,
    val numberLabel: String,
    val volumeKey: String,
    val volumeLabel: String?,
    val title: String,
    val releaseDate: String?,
    val description: String?,
    val thumbnailUrl: String?,
    val rating: MangaExternalRating? = null,
    /** Set for source-backed chapters so the reader can reopen the exact chapter URL/version. */
    val sourceChapterUrl: String? = null,
)

data class AnimeAdaptationProgress(
    val animeTitle: String,
    val animeYear: Int? = null,
    val chapterNumber: Double,
    val chapterNumberLabel: String,
    val rawEndLabel: String,
)

data class MangaRichMetadata(
    val ratings: List<MangaExternalRating> = emptyList(),
    val volumes: List<MangaVolume> = emptyList(),
    val chapters: List<MangaChapterMeta> = emptyList(),
    val logoUrl: String? = null,
    val animeProgress: AnimeAdaptationProgress? = null,
)

@Serializable
internal data class MangaDetailsData(@kotlinx.serialization.SerialName("Media") val media: MangaDetails? = null)

@Serializable
internal data class MangaDetailsResponse(val data: MangaDetailsData? = null)

private const val RELATED = "id type isAdult title{userPreferred english romaji native} coverImage{extraLarge large} startDate{year}"
private const val RELATED_EDGE = "$RELATED format status episodes seasonYear idMal"

internal const val DETAILS_QUERY = "query(\$id:Int){Media(id:\$id,type:MANGA){" +
    "id idMal synonyms title{userPreferred english romaji native} coverImage{extraLarge large} bannerImage description(asHtml:false) " +
    "format status chapters volumes averageScore meanScore startDate{year} genres " +
    "staff(sort:RELEVANCE,perPage:15){edges{role node{id name{full} image{large}}}} " +
    "characters(sort:[ROLE,RELEVANCE],perPage:20){nodes{id name{full} image{large}}} " +
    "relations{edges{relationType node{$RELATED_EDGE}} nodes{$RELATED}} " +
    "recommendations(sort:RATING_DESC,perPage:20){nodes{mediaRecommendation{$RELATED}}}}}"
