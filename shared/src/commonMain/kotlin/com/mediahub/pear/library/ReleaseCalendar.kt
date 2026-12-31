package com.mediahub.pear.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mediahub.pear.data.AppData
import com.mediahub.pear.history.LibraryStatus
import com.mediahub.pear.meta.TmdbClient
import com.mediahub.pear.model.EpisodeInfo
import com.mediahub.pear.model.MetaPreview
import com.mediahub.pear.todayIso
import kotlin.time.TimeSource
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/*
 * Release dates for the Library calendar (spec: `ReleaseCalendar.swift`, and `tracked` in `LibraryView.swift`).
 */

/** Something from the library with a release date: an episode (or a same-day batch of them) or a movie. */
data class Release(
    val item: MetaPreview,
    val day: CalendarDay,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeName: String? = null,
    /** Episodes of one season landing on the same day. */
    val count: Int = 1,
) {
    val id: String get() = "${item.id}|${season ?: 0}|${day.epochDay}"

    val detail: String
        get() = when {
            season == null || episode == null -> "Movie premiere"
            count > 1 -> "Season $season · $count episodes"
            else -> listOfNotNull("S$season E$episode", episodeName?.takeIf { it.isNotEmpty() }).joinToString(" · ")
        }

    /** Whole days from [today]; negative once it is out. */
    fun daysAway(today: CalendarDay): Int = today.daysUntil(day)

    fun countdown(today: CalendarDay): String {
        val days = daysAway(today)
        return when {
            days < 0 -> "Out now" // only if the page stays open past midnight
            days == 0 -> "Today!"
            days == 1 -> "Tomorrow"
            days <= 30 -> "In $days days"
            else -> day.shortText
        }
    }
}

/** The saved titles the calendar follows. */
data class CalendarTitles(val shows: List<MetaPreview>, val movies: List<MetaPreview>) {
    val all: List<MetaPreview> get() = shows + movies

    /** Changes when the day or the set of titles does, which is when the dates are looked up again. */
    fun key(today: String = todayIso()): String = today + "|" + all.map { it.id }.sorted().joinToString(",")
}

/**
 * Every saved show, and the films in Plan to Watch. With Simkl "saved" is its three lists; otherwise it is what was
 * saved on this device. Titles only played do not count.
 */
fun AppData.calendarTitles(): CalendarTitles {
    val saved: List<MetaPreview>
    val planned: List<MetaPreview>
    if (libraryPrefs.usesSimkl(simkl.isConnected)) {
        saved = simkl.library.flatMap { it.items }
        planned = simkl.library.firstOrNull { it.id == "simkl-plantowatch" }?.items.orEmpty()
    } else {
        saved = library.entries.map { it.item }
        planned = library.entries.filter { it.status == LibraryStatus.PlanToWatch }.map { it.item }
    }
    val seen = HashSet<String>()
    val shows = saved.filter { it.type == "series" && seen.add(it.id) }
    val movies = planned.filter { it.type != "series" && seen.add(it.id) }
    return CalendarTitles(shows, movies)
}

/** What one title's lookup found. [undated] is a film TMDB has no release date for. */
private class Lookup(val releases: List<Release>, val undated: Boolean = false)

private const val PARALLEL = 4
private const val PUBLISH_EVERY_MILLIS = 350L
private const val MAX_SEASONS = 3

/**
 * Kept in memory, and looked up again only when the tracked titles change, the day changes, or a refresh is asked for.
 * Use from the UI thread.
 */
class ReleaseCalendar(private val tmdb: TmdbClient) {
    /** Sorted by day, then name. */
    var releases: List<Release> by mutableStateOf(emptyList())
        private set

    /** Wishlisted films with no release date yet. */
    var unscheduled: List<MetaPreview> by mutableStateOf(emptyList())
        private set

    var isLoading: Boolean by mutableStateOf(false)
        private set

    private var loadedKey = ""
    private var generation = 0

    /** Set by a forced load until one finishes, so a load that takes over from it is forced as well. */
    private var freshWanted = false

    /** [force] looks everything up again even when neither the day nor the titles have changed. */
    suspend fun load(titles: CalendarTitles, force: Boolean = false) {
        val todayText = todayIso()
        val key = titles.key(todayText)
        if (!force && key == loadedKey) return
        if (force) freshWanted = true
        val fresh = freshWanted
        val today = CalendarDay.parse(todayText) ?: return
        val mine = ++generation
        isLoading = true
        loadedKey = ""

        // Titles that left the library disappear at once; the rest stay on screen while they are looked up again.
        val all = titles.all
        val ids = all.mapTo(HashSet()) { it.id }
        releases = releases.filter { it.item.id in ids }
        unscheduled = unscheduled.filter { it.id in ids }

        var failed = false
        // Published in small batches: one update per title would redraw the calendar dozens of times a second.
        val gathered = releases.toMutableList()
        var published: TimeSource.Monotonic.ValueTimeMark? = null
        fun publish() {
            releases = gathered.sortedWith(compareBy<Release> { it.day }.thenBy { it.item.name })
            published = TimeSource.Monotonic.markNow()
        }

        try {
            coroutineScope {
                val results = Channel<Pair<MetaPreview, Lookup?>>(Channel.UNLIMITED)
                val gate = Semaphore(PARALLEL) // a few at a time, so a big library doesn't flood the network
                all.forEach { item ->
                    launch { gate.withPermit { results.send(item to fetch(item, today, fresh)) } }
                }
                repeat(all.size) {
                    val (item, found) = results.receive()
                    // A newer load has taken over: its answers are the ones that count.
                    if (mine != generation) {
                        coroutineContext.cancelChildren()
                        return@coroutineScope
                    }
                    if (found == null) {
                        failed = true
                    } else {
                        gathered.removeAll { it.item.id == item.id }
                        gathered.addAll(found.releases)
                        val last = published
                        val due = if (last == null) {
                            gathered.isNotEmpty() // the first dates show at once
                        } else {
                            last.elapsedNow().inWholeMilliseconds > PUBLISH_EVERY_MILLIS
                        }
                        if (due) publish()
                        val listed = unscheduled.any { it.id == item.id }
                        if (found.undated && !listed) unscheduled = unscheduled + item
                        if (!found.undated && listed) unscheduled = unscheduled.filter { it.id != item.id }
                    }
                }
            }
            if (mine == generation) {
                publish()
                freshWanted = false
                // A failed title is asked for again next time.
                if (!failed) loadedKey = key
            }
        } finally {
            if (mine == generation) isLoading = false
        }
    }

    /** Null when the lookup failed. */
    private suspend fun fetch(item: MetaPreview, today: CalendarDay, fresh: Boolean): Lookup? {
        val details = tmdb.basicDetails(item.id, item.type) ?: return null

        if (item.type != "series") {
            val date = details.releaseDate
            if (date.isNullOrEmpty()) return Lookup(emptyList(), undated = true)
            val day = CalendarDay.parse(date)
            return Lookup(if (day != null && day >= today) listOf(Release(item, day)) else emptyList())
        }

        // Nothing coming for a show that finished long ago: skip the episode requests.
        val lastAired = CalendarDay.parse(details.lastAirDate)
        if ((details.status == "Ended" || details.status == "Canceled") && lastAired != null && lastAired < today) {
            return Lookup(emptyList())
        }
        // Only the newest season that has started, and any announced after it, can hold upcoming episodes.
        val seasons = details.seasons.orEmpty().filter { it.seasonNumber > 0 }
        val started = seasons
            .filter { season -> CalendarDay.parse(season.airDate)?.let { it <= today } == true }
            .maxOfOrNull { it.seasonNumber } ?: 0

        val out = ArrayList<Release>()
        for (season in seasons.map { it.seasonNumber }.filter { it >= started }.sorted().take(MAX_SEASONS)) {
            val episodes = tmdb.episodesOrNull(item.id, item.type, season, fresh) ?: return null
            val byDay = HashMap<CalendarDay, MutableList<EpisodeInfo>>()
            for (e in episodes) {
                val day = CalendarDay.parse(e.airDate) ?: continue
                if (day >= today) byDay.getOrPut(day) { ArrayList() }.add(e)
            }
            for ((day, list) in byDay) {
                val first = list.minBy { it.episodeNumber }
                out.add(Release(item, day, season, first.episodeNumber, first.name, list.size))
            }
        }
        return Lookup(out)
    }
}
