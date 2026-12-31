package com.mediahub.pear.model

/** A set of films that belong together (TMDB calls it a collection), in release order (spec: `Franchise`). */
data class Franchise(val name: String, val films: List<Film>) {
    data class Film(
        val tmdb: Int,
        /** Position in the whole set, from 1. Kept when the content filter hides a neighbour. */
        val number: Int,
        val item: MetaPreview,
        /** yyyy-MM-dd, "" when not announced. */
        val date: String,
        val rating: Double?,
        val votes: Int?,
    ) {
        val id: Int get() = tmdb
    }
}
