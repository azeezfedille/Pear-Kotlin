package com.mediahub.pear.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mediahub.pear.history.EpisodeItem
import com.mediahub.pear.history.LibraryStatus
import com.mediahub.pear.model.DownloadRecord
import com.mediahub.pear.model.Franchise
import com.mediahub.pear.model.MetaPreview
import com.mediahub.pear.model.downloadKey
import com.mediahub.pear.shell.AppEnv
import com.mediahub.pear.shell.ContextMenuItem
import com.mediahub.pear.shell.ContextMenuRequest
import com.mediahub.pear.shell.DragLazyRow
import com.mediahub.pear.shell.LocalAppEnv
import com.mediahub.pear.shell.LocalWideLayout
import com.mediahub.pear.shell.WideScale
import com.mediahub.pear.shell.markTitleWatched
import com.mediahub.pear.theme.PearText
import com.mediahub.pear.theme.PearTheme
import com.mediahub.pear.theme.weight
import com.mediahub.pear.todayIso
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** The card's width before scaling (see [EpisodeCard]), to centre the row on a card. */
private const val CARD_WIDTH = 250f

/** What the section has loaded. The page can hold it, so switching layouts neither loads it again nor moves the row. */
class FranchiseState {
    var franchise: Franchise? by mutableStateOf(null)
    var currentTmdb: Int? by mutableStateOf(null)

    /** Films are listed by TMDB id, but history and downloads may hold them under their IMDb id. */
    val imdbIds = mutableStateMapOf<Int, String>()
    val runtimes = mutableStateMapOf<Int, Int>()

    /** Where the row is scrolled. Made when the row first shows. */
    var row: LazyListState? = null
}

/**
 * The whole film series a film belongs to, in release order, as episode-style cards with the watched ones ticked
 * (spec: `FranchiseSection.swift`). Draws nothing until there are at least two films to show.
 */
@Composable
fun FranchiseSection(
    /** The film whose page this is. */
    item: MetaPreview,
    /** Its IMDb id, "" while not known. */
    imdbId: String,
    collectionId: Int,
    /** Opens this film's sources. Every other card opens that film's page. */
    onPlay: () -> Unit,
    onSelectTitle: (MetaPreview) -> Unit,
    state: FranchiseState = remember(collectionId) { FranchiseState() },
) {
    val env = LocalAppEnv.current
    LaunchedEffect(state, collectionId) { loadFranchise(env, item, collectionId, state) }

    val franchise = state.franchise ?: return
    val films = franchise.films
    if (films.size < 2) return

    val series = FilmSeries(env, item, imdbId, state, onPlay, onSelectTitle)
    val watched = films.filter { series.isWatched(it) }.mapTo(HashSet()) { it.id }
    // Up next is the first released film after the furthest one you've seen.
    val today = todayIso()
    val furthest = films.lastOrNull { it.id in watched }?.number
    val next = furthest?.let { n -> films.firstOrNull { it.number > n && it.releasedBy(today) }?.id }
    val scale = if (LocalWideLayout.current) WideScale.CARD else 1f

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PearText(
                franchise.name,
                modifier = Modifier.weight(1f).alignByBaseline(),
                style = PearTheme.type.title3.weight(FontWeight.Bold),
                maxLines = 2,
            )
            PearText(
                "${watched.size} of ${films.size} watched",
                modifier = Modifier.alignByBaseline(),
                style = PearTheme.type.subheadline,
                color = PearTheme.colors.textSecondary,
            )
        }

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            // Opens centred on this film, with no animation. The first film leaves the row at its start.
            val row = state.row ?: run {
                val index = films.indexOfFirst { it.tmdb == state.currentTmdb }
                val lead = if (index > 0) {
                    with(density) { ((maxWidth - (CARD_WIDTH * scale).dp) / 2 - 20.dp).roundToPx() }
                } else {
                    0
                }
                LazyListState(maxOf(index, 0), -lead).also { state.row = it }
            }
            DragLazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                state = row,
                foldFromArrival = true,
            ) {
                items(films) { film ->
                    FilmCard(series, films, film, watched = film.id in watched, upNext = film.id == next, scale = scale)
                }
            }
        }
    }
}

@Composable
private fun FilmCard(
    series: FilmSeries,
    films: List<Franchise.Film>,
    film: Franchise.Film,
    watched: Boolean,
    upNext: Boolean,
    scale: Float,
) {
    val env = series.env
    val state = series.state
    // Runtimes aren't part of the collection list, so each card asks for its own once it is on screen.
    LaunchedEffect(film.tmdb) {
        if (film.tmdb !in state.runtimes) {
            val minutes = env.data.meta.tmdb.cachedDetails(film.item.id, "movie")?.minutes
            if (minutes != null && minutes > 0) state.runtimes[film.tmdb] = minutes
        }
    }
    // Collected here, so a progress tick redraws the cards and not the page.
    val records by env.data.downloads.records.collectAsState()
    val current = series.isCurrent(film)

    EpisodeCard(
        ep = EpisodeItem(
            id = film.number,
            name = film.item.name,
            overview = film.item.description,
            image = film.item.backdropUrl ?: film.item.posterUrl,
            rating = film.rating,
            runtime = state.runtimes[film.tmdb],
            airDate = film.date.ifEmpty { null },
            votes = film.votes,
        ),
        onClick = { series.open(film) },
        isSelected = current,
        isWatched = watched,
        isUpNext = upNext,
        onMenu = { rect -> env.shell.openContextMenu(ContextMenuRequest(rect, series.menu(film, films, watched))) },
        scale = scale,
        isFilm = true,
        isCurrent = current,
        download = series.download(film, records),
    )
}

/** Watched state and actions of the films in one series, as seen from the page of [item]. */
private class FilmSeries(
    val env: AppEnv,
    private val item: MetaPreview,
    private val imdbId: String,
    val state: FranchiseState,
    private val onPlay: () -> Unit,
    private val onSelectTitle: (MetaPreview) -> Unit,
) {
    fun isCurrent(film: Franchise.Film): Boolean = film.tmdb == state.currentTmdb

    fun open(film: Franchise.Film) {
        if (isCurrent(film)) onPlay() else onSelectTitle(film.item)
    }

    /** Every id this film may be saved under. */
    private fun ids(film: Franchise.Film): List<String> {
        val current = isCurrent(film)
        return listOfNotNull(
            film.item.id,
            item.id.takeIf { current },
            state.imdbIds[film.tmdb],
            imdbId.takeIf { current && it.isNotEmpty() },
        ).distinct()
    }

    /** This film's download, if there is one. Downloads are filed under the IMDb id. */
    fun download(film: Franchise.Film, records: List<DownloadRecord>): DownloadRecord? =
        ids(film).filterNot { it.startsWith("tmdb:") }.firstNotNullOfOrNull { id ->
            records.firstOrNull { it.id == downloadKey(id, null, null) }
        }

    fun isWatched(film: Franchise.Film): Boolean {
        val ids = ids(film)
        val entries = ids.mapNotNull { env.data.history.entry(it) }
        if (entries.any { it.isTitleWatched }) return true
        if (entries.any { it.done == false }) return false // unmarked by hand
        if (ids.any { env.data.library.entry(it)?.status == LibraryStatus.Watched }) return true
        if (!env.data.libraryPrefs.usesSimkl(env.data.simkl.isConnected)) return false
        val completed = env.data.simkl.library.firstOrNull { it.id == "simkl-completed" } ?: return false
        return completed.items.any { it.id in ids }
    }

    private suspend fun mark(film: Franchise.Film) {
        val ids = ids(film)
        // Reuses the record the film already has, so it isn't listed twice under two ids.
        val target = ids.firstNotNullOfOrNull { env.data.history.entry(it)?.item }
            ?: if (isCurrent(film)) item else film.item
        markTitleWatched(env, target)
        val saved = ids.firstNotNullOfOrNull { env.data.library.entry(it) }
        if (saved != null && saved.status != LibraryStatus.Watched) env.data.library.set(saved.item, LibraryStatus.Watched)
    }

    private fun unmark(film: Franchise.Film) {
        val ids = ids(film)
        for (id in ids) env.data.history.unmarkWatched(id)
        val saved = ids.firstNotNullOfOrNull { env.data.library.entry(it) }
        if (saved != null && saved.status == LibraryStatus.Watched) env.data.library.set(saved.item, LibraryStatus.PlanToWatch)
    }

    /** Marks the unwatched films up to [last], oldest first. Films not out yet are skipped, unless it is the one clicked. */
    private fun markUntil(last: Franchise.Film, films: List<Franchise.Film>) {
        val today = todayIso()
        val todo = films.filter {
            it.number <= last.number && !isWatched(it) && (it.id == last.id || it.releasedBy(today))
        }
        val profile = env.data.profiles.activeID
        // On the app's own scope, so closing the menu or the page doesn't stop it part way.
        env.data.uiScope.launch {
            for (film in todo) {
                if (env.data.profiles.activeID != profile) break // never into another profile's history
                mark(film)
            }
        }
    }

    fun menu(film: Franchise.Film, films: List<Franchise.Film>, watched: Boolean): List<ContextMenuItem> = buildList {
        if (isCurrent(film)) {
            add(ContextMenuItem("Choose Source", "list.bullet") { onPlay() })
            val record = download(film, env.data.downloads.records.value)
            if (record != null) {
                addAll(downloadActions(env.data.downloads, record))
            } else {
                add(ContextMenuItem("Download…", "arrow.down.circle") { onPlay() })
            }
        } else {
            add(ContextMenuItem("Details", "info.circle") { onSelectTitle(film.item) })
        }
        if (watched) {
            add(ContextMenuItem("Unmark as Watched", "circle", destructive = true) { unmark(film) })
        } else {
            add(ContextMenuItem("Mark as Watched", "checkmark.circle") { mark(film) })
        }
        if (film.number > 1) {
            add(ContextMenuItem("Mark Films Until Here as Watched", "checkmark.circle.fill") { markUntil(film, films) })
        }
    }
}

private fun Franchise.Film.releasedBy(today: String): Boolean = date.isNotEmpty() && date <= today

/** The series without the films the content filter hides (never this one), then every film's IMDb id. */
private suspend fun loadFranchise(env: AppEnv, item: MetaPreview, collectionId: Int, state: FranchiseState) {
    val tmdb = env.data.meta.tmdb
    if (state.franchise == null) {
        val found = tmdb.franchise(collectionId) ?: return
        val mine = tmdb.tmdbIdentifier(item.id, item.type)
        val allowed = env.data.classifier.filter(found.films.map { it.item }, env.data.content.rules).mapTo(HashSet()) { it.id }
        state.currentTmdb = mine
        state.franchise = found.copy(films = found.films.filter { it.item.id in allowed || it.tmdb == mine })
    }
    val films = state.franchise?.films ?: return
    if (films.size < 2) return
    // Permanent facts that TmdbClient keeps on disk, so this costs requests only the first time.
    coroutineScope {
        for (film in films) {
            if (film.tmdb in state.imdbIds) continue
            launch { tmdb.imdbId(film.tmdb, "movie")?.let { state.imdbIds[film.tmdb] = it } }
        }
    }
}
