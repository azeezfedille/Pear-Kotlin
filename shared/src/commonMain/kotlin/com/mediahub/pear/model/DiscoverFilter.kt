package com.mediahub.pear.model

import kotlinx.serialization.Serializable

/**
 * What Discover is browsing for (spec: `DiscoverFilter` in `TMDBClient.swift`). Saved mixes store it as JSON with the
 * same field names as iOS. 0 and "" mean "any".
 *
 * The page compares a filter with `DiscoverFilter(kind)` to see whether anything is set, so an emptied set must be
 * null, never empty. Change the sets through the functions below, which keep that true.
 */
@Serializable
data class DiscoverFilter(
    /** "movie" or "tv". */
    val kind: String = "movie",
    val genres: Set<Int> = emptySet(),
    val decade: Int = 0,
    val minRating: Int = 0,
    val maxMinutes: Int = 0,
    /** ISO 639-1, or [EUROPE]. */
    val language: String = "",
    /** A [DiscoverSort] label. */
    val sort: String = DiscoverSort.Popular.label,
    // Nullable so filters saved by older builds still decode.
    val excluded: Set<Int>? = null,
    val vibes: Set<String>? = null,
    val gems: Boolean? = null,
    val providers: Set<Int>? = null,
    /** The country [providers] applies to. */
    val region: String? = null,
) {
    /** One tap on a genre: include it, then exclude it, then neither. */
    fun cycleGenre(id: Int): DiscoverFilter = when {
        id in genres -> copy(genres = genres - id, excluded = excluded.orEmpty() + id)
        id in excluded.orEmpty() -> copy(excluded = (excluded.orEmpty() - id).ifEmpty { null })
        else -> copy(genres = genres + id)
    }

    fun toggleVibe(vibe: String): DiscoverFilter {
        val current = vibes.orEmpty()
        val next = if (vibe in current) current - vibe else current + vibe
        return copy(vibes = next.ifEmpty { null })
    }

    /** A choice saved for another country starts over rather than mixing the two. */
    fun toggleProvider(id: Int, country: String): DiscoverFilter {
        val current = if (region == country) providers.orEmpty() else emptySet()
        val next = if (id in current) current - id else current + id
        return copy(providers = next.ifEmpty { null }, region = country.takeIf { next.isNotEmpty() })
    }

    fun toggleGems(): DiscoverFilter = copy(gems = if (gems == true) null else true)

    companion object {
        /** [language] value standing for every non-English European language. */
        const val EUROPE = "europe"
    }
}
