package com.mediahub.pear.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Cast & Crew (spec: the People section of `TMDBClient.swift`): what the app shows, then the TMDB answers it is
 * built from.
 */

/** Someone credited on a title. [role] is the part played or the job, several joined with commas. */
data class CastMember(val id: Int, val name: String, val role: String, val photo: String?)

/** A person's page: who they are and everything they are credited on. */
data class PersonProfile(
    val name: String,
    val department: String?,
    val biography: String?,
    /** ISO dates, "1970-07-30". */
    val birthday: String?,
    val deathday: String?,
    val birthplace: String?,
    val photo: String?,
    /** Newest first, one entry per title. */
    val works: List<Work>,
) {
    /** One title of theirs. [date] is its release or first air date, empty when unknown. */
    data class Work(val item: MetaPreview, val role: String, val date: String) {
        val id: String get() = item.id
    }
}

/** A credit on a title. Films give [character] or [job]; a show's aggregate credits list every part in [roles] or [jobs]. */
@Serializable
internal class TmdbCredit(
    val id: Int,
    val name: String? = null,
    @SerialName("profile_path") val profilePath: String? = null,
    val character: String? = null,
    val job: String? = null,
    val roles: List<Part>? = null,
    val jobs: List<Part>? = null,
) {
    @Serializable
    class Part(val character: String? = null, val job: String? = null)
}

@Serializable
internal class TmdbCredits(val cast: List<TmdbCredit>? = null, val crew: List<TmdbCredit>? = null)

/** A title asked for with its credits: `credits` for a film, `aggregate_credits` for a show. */
@Serializable
internal class TmdbTitlePeople(
    val credits: TmdbCredits? = null,
    @SerialName("aggregate_credits") val aggregateCredits: TmdbCredits? = null,
    @SerialName("created_by") val createdBy: List<TmdbCredit>? = null,
)

/** One of a person's combined credits: a list result's fields, plus their part in it. */
@Serializable
internal class TmdbAppearance(
    val id: Int,
    val title: String? = null,
    val name: String? = null,
    val overview: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("media_type") val mediaType: String? = null,
    @SerialName("vote_average") val voteAverage: Double? = null,
    @SerialName("genre_ids") val genreIds: List<Int>? = null,
    @SerialName("original_language") val originalLanguage: String? = null,
    @SerialName("origin_country") val originCountry: List<String>? = null,
    val character: String? = null,
    val job: String? = null,
    val adult: Boolean? = null,
) {
    fun toItem() = TmdbItem(
        id = id,
        title = title,
        name = name,
        overview = overview,
        posterPath = posterPath,
        backdropPath = backdropPath,
        releaseDate = releaseDate,
        firstAirDate = firstAirDate,
        mediaType = mediaType,
        voteAverage = voteAverage,
        genreIds = genreIds,
        originalLanguage = originalLanguage,
        originCountry = originCountry,
    )
}

@Serializable
internal class TmdbAppearances(val cast: List<TmdbAppearance>? = null, val crew: List<TmdbAppearance>? = null)

@Serializable
internal class TmdbPerson(
    val name: String,
    @SerialName("known_for_department") val knownForDepartment: String? = null,
    val biography: String? = null,
    val birthday: String? = null,
    val deathday: String? = null,
    @SerialName("place_of_birth") val placeOfBirth: String? = null,
    @SerialName("profile_path") val profilePath: String? = null,
    @SerialName("combined_credits") val combinedCredits: TmdbAppearances? = null,
)
