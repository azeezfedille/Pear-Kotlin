package com.mediahub.pear.explore

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mediahub.pear.data.AppData
import com.mediahub.pear.data.ContentCategory
import com.mediahub.pear.data.PearJson
import com.mediahub.pear.data.PrefKeys
import com.mediahub.pear.data.categoryKey
import com.mediahub.pear.data.isRowHidden
import com.mediahub.pear.home.HomeModel
import com.mediahub.pear.meta.ThemeCatalog
import com.mediahub.pear.meta.ThemeRow
import com.mediahub.pear.model.DiscoverFilter
import com.mediahub.pear.model.DiscoverSort
import com.mediahub.pear.model.Genre
import com.mediahub.pear.model.MetaPreview
import com.mediahub.pear.model.SubLanguages
import com.mediahub.pear.net.attempt
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

/** A filter the person named and kept. Same field names as iOS. */
@Serializable
data class SavedMix(val name: String, val filter: DiscoverFilter)

/** One hero card. [why] is "Because of …", or empty for a plain result. */
data class DiscoverPick(val item: MetaPreview, val why: String)

data class DiscoverShelf(val title: String, val items: List<MetaPreview>)

/** What the page shows right now, top to bottom: hero, two shelves, themes, the other shelves, then the grid. */
data class DiscoverContent(
    val hero: List<DiscoverPick>,
    val shelves: List<DiscoverShelf>,
    val themes: List<ThemeRow>,
    /** "More to explore" when nothing is filtered, "Matches" otherwise. */
    val rest: List<MetaPreview>,
    val nothingMatches: Boolean,
)

private val savedSerializer = ListSerializer(SavedMix.serializer())

/** Original languages the "Acclaimed in …" shelf picks from. */
private val ACCLAIMED_LANGUAGES = listOf("ko", "ja", "fr", "es", "it", "de", "ar")

private const val LAST_PAGE = 40
private const val SEEDS = 10
private const val SHELF_SIZE = 12
private const val HERO_RESULTS = 8
private const val THEME_TITLES = 16
private const val MIN_THEME_TITLES = 3

/**
 * The state of the Discover page (spec: the state and loading parts of `ExploreView.swift`). Held by the app, not by
 * the screen, so opening a title or resizing the window doesn't reshuffle the page. Use it from the UI thread.
 *
 * Every load remembers what it was for and returns at once when that is already on screen, so the screen can call them
 * freely. It should call each one again when these change:
 * - [load]: [filter], the content categories, the TMDB key.
 * - [suggest]: the type, the content categories, the TMDB key, the profile.
 * - [loadGenres]: the type, the TMDB key.
 * - [loadThemes]: the content categories, the hidden rows, the TMDB key, the enrichment add-on.
 * [loadMore] is for scrolling to the end: call it again each time [page] changes while the end is in view.
 */
class DiscoverModel(private val data: AppData) {
    private val prefs get() = data.prefs
    private val tmdb get() = data.meta.tmdb

    // MARK: Filter

    var filter: DiscoverFilter by mutableStateOf(DiscoverFilter())

    /** Nothing is set beyond the type: the page shows picks, shelves and themes. */
    val untouched: Boolean get() = filter == DiscoverFilter(kind = filter.kind)

    /** Switching between Movies and Shows starts from an empty filter. */
    fun setKind(kind: String) {
        if (kind != filter.kind) filter = DiscoverFilter(kind = kind)
    }

    fun clearFilter() {
        filter = DiscoverFilter(kind = filter.kind)
    }

    // MARK: Stored settings (for every profile, as on iOS, and not in backups)

    var hideWatched: Boolean by mutableStateOf(prefs.bool(PrefKeys.DISCOVER_HIDE_WATCHED, true))
        private set

    /** Titles waved away with "Not this one". */
    var dismissed: Set<String> by mutableStateOf(readDismissed())
        private set

    var saved: List<SavedMix> by mutableStateOf(readSaved())
        private set

    fun changeHideWatched(on: Boolean) {
        hideWatched = on
        prefs.setBool(PrefKeys.DISCOVER_HIDE_WATCHED, on)
    }

    fun dismiss(id: String) {
        if (id in dismissed) return
        dismissed = dismissed + id
        prefs.setString(PrefKeys.DISCOVER_DISMISSED, dismissed.joinToString("") { "$it," })
    }

    /** Keeps the current filter under [name]. A mix with the same name is replaced. */
    fun saveMix(name: String) {
        if (name.isEmpty()) return
        storeSaved(saved.filter { it.name != name } + SavedMix(name, filter))
    }

    fun deleteMix(name: String) = storeSaved(saved.filter { it.name != name })

    private fun readDismissed(): Set<String> =
        prefs.string(PrefKeys.DISCOVER_DISMISSED, "").split(",").filter { it.isNotEmpty() }.toSet()

    private fun readSaved(): List<SavedMix> {
        val text = prefs.jsonText(PrefKeys.DISCOVER_SAVED) ?: return emptyList()
        return attempt { PearJson.decodeFromString(savedSerializer, text) } ?: emptyList()
    }

    private fun storeSaved(list: List<SavedMix>) {
        saved = list
        prefs.setJsonText(PrefKeys.DISCOVER_SAVED, PearJson.encodeToString(savedSerializer, list))
    }

    private fun tmdbKey() = prefs.string(PrefKeys.TMDB_KEY, "")

    // MARK: Results

    var items: List<MetaPreview> by mutableStateOf(emptyList())
        private set

    /** The last TMDB page asked for and answered. 0 before the first one. */
    var page: Int by mutableIntStateOf(0)
        private set

    var isLoading: Boolean by mutableStateOf(false)
        private set

    /** No more pages: an empty one came back, or the last allowed one. */
    var isDone: Boolean by mutableStateOf(false)
        private set

    private data class PageKey(val filter: DiscoverFilter, val categories: String, val tmdbKey: String)

    private var pageKey: PageKey? = null

    /** Raised on every reset, so a late reply to an earlier request is dropped. */
    private var pageRun = 0

    private fun currentPageKey() = PageKey(filter, data.content.rules.categoryKey, tmdbKey())

    private fun resetPages() {
        pageRun++
        pageKey = currentPageKey()
        items = emptyList()
        page = 0
        isDone = false
        isLoading = false
    }

    /** The first page of results, unless they are already here. */
    suspend fun load() {
        if (currentPageKey() == pageKey && page > 0) return
        resetPages()
        loadMore()
    }

    /** One more TMDB page. */
    suspend fun loadMore() {
        val wanted = pageKey ?: return
        if (isLoading || isDone || wanted != currentPageKey() || !tmdb.hasKey) return
        val run = pageRun
        val rules = data.content.rules
        isLoading = true
        try {
            val next = page + 1
            val raw = attempt { tmdb.browse(wanted.filter, next, rules) } ?: emptyList()
            // The European choice leaves out Latin American, Quebec and African titles in the same languages.
            val shownRules = if (wanted.filter.language == DiscoverFilter.EUROPE) {
                rules.copy(hiddenCategories = rules.hiddenCategories + ContentCategory.Foreign)
            } else {
                rules
            }
            val kept = data.classifier.filter(raw, shownRules)
            if (run != pageRun || wanted != currentPageKey()) return
            page = next
            isDone = raw.isEmpty() || next >= LAST_PAGE
            // TMDB can repeat a title across pages, and a list must not hold one twice.
            val known = items.mapTo(HashSet()) { it.id }
            items = items + kept.filter { known.add(it.id) }
        } finally {
            if (run == pageRun) isLoading = false
        }
    }

    /** A new mix: the results and the suggestions are asked for again. */
    suspend fun refresh() {
        resetPages()
        loadMore()
        suggestedKey = null
        suggest()
    }

    // MARK: Suggestions

    private var picks: List<DiscoverPick> by mutableStateOf(emptyList())
    private var shelves: List<DiscoverShelf> by mutableStateOf(emptyList())

    private data class SuggestKey(val kind: String, val categories: String, val tmdbKey: String, val profile: String)

    private var suggestedKey: SuggestKey? = null
    private var suggestRun = 0

    /** Picks from recent watches and saves, then shelves for finding something else. */
    suspend fun suggest() {
        val kind = filter.kind
        val rules = data.content.rules
        val wanted = SuggestKey(kind, rules.categoryKey, tmdbKey(), data.profiles.activeID)
        if (wanted == suggestedKey) return
        val run = ++suggestRun
        picks = emptyList()
        shelves = emptyList()
        suggestedKey = null
        if (!tmdb.hasKey) return

        val type = if (kind == "tv") "series" else "movie"
        val watched = (data.history.entries + data.history.archive).sortedByDescending { it.updated }.map { it.item }
        val known = HashSet<String>()
        val seeds = (watched + data.library.entries.map { it.item }).filter { it.type == type && known.add(it.id) }.take(SEEDS)

        val recommended = coroutineScope {
            seeds.map { seed -> async { attempt { tmdb.recommendations(seed.id, seed.type) } ?: emptyList() } }.awaitAll()
        }
        val score = HashMap<String, Double>()
        val found = LinkedHashMap<String, DiscoverPick>()
        for ((n, recs) in recommended.withIndex()) {
            for ((rank, r) in recs.withIndex()) {
                val rating = r.rating ?: 0.0
                if (rating < 7) continue
                score[r.id] = (score[r.id] ?: 0.0) + (1 - n * 0.06) / (1 + rank * 0.15) * (rating / 10)
                if (r.id !in found) found[r.id] = DiscoverPick(r, "Because of ${seeds[n].name}")
            }
        }
        fun unseen(i: MetaPreview) = i.id !in known && data.history.entry(i.id) == null && data.library.entry(i.id) == null
        val mine = data.classifier.filter(found.values.map { it.item }.filter(::unseen), rules)
            .sortedByDescending { score[it.id] ?: 0.0 }
            .take(SHELF_SIZE)
            .mapNotNull { found[it.id] }

        val code = ACCLAIMED_LANGUAGES.random()
        val language = SubLanguages.all.firstOrNull { it.code == code }?.name ?: code
        val lists = coroutineScope {
            val new = async { attempt { tmdb.fresh(kind, rules) } ?: emptyList() }
            val gems = async {
                attempt { tmdb.browse(DiscoverFilter(kind = kind, gems = true), (1..4).random(), rules) } ?: emptyList()
            }
            val world = async {
                attempt { tmdb.browse(DiscoverFilter(kind = kind, language = code, minRating = 7), 1, rules) } ?: emptyList()
            }
            val greats = async {
                attempt {
                    tmdb.browse(DiscoverFilter(kind = kind, sort = DiscoverSort.TopRated.label), (1..4).random(), rules)
                } ?: emptyList()
            }
            listOf(
                "New and highly rated" to new.await(),
                "Hidden gems" to gems.await(),
                "Acclaimed in $language" to world.await(),
                "All-time greats" to greats.await(),
            )
        }

        val used = mine.mapTo(HashSet()) { it.item.id }
        val built = ArrayList<DiscoverShelf>()
        for ((title, list) in lists) {
            val kept = data.classifier.filter(list.filter(::unseen), rules)
            val shelfItems = kept.filter { used.add(it.id) }.take(SHELF_SIZE)
            if (shelfItems.isNotEmpty()) built.add(DiscoverShelf(title, shelfItems))
        }
        if (run != suggestRun) return
        picks = mine
        shelves = built
        // No shelf at all is most likely a failed load, so it is tried again next time.
        if (built.isNotEmpty()) suggestedKey = wanted
    }

    // MARK: Genres and themes

    /** Every genre of the current type. The filter sheet leaves out the ones the content rules hide. */
    var genres: List<Genre> by mutableStateOf(emptyList())
        private set

    suspend fun loadGenres() {
        val kind = filter.kind
        val list = tmdb.genres(kind)
        if (kind == filter.kind) genres = list
    }

    private var themes: List<ThemeRow> by mutableStateOf(emptyList())
    private var themesKey: String? = null

    /** Today's theme rows for Discover: the same day number as Home, from the candidates Home leaves. */
    suspend fun loadThemes() {
        val rules = data.content.rules
        val day = HomeModel.currentDay()
        val addon = data.addons.enrichmentAddon
        val wanted = "$day|${rules.categoryKey}|${rules.isRowHidden("builtin:themes")}|${tmdbKey()}|${addon?.id}"
        if (wanted == themesKey) return
        // The add-on's enrichment runs inside this call, so leaving the page cancels it too.
        coroutineScope {
            ThemeCatalog.loadProgressive(
                tmdb = tmdb,
                count = ThemeCatalog.EXPLORE_CANDIDATES,
                offset = ThemeCatalog.HOME_CANDIDATES,
                limit = THEME_TITLES,
                rules = rules,
                dayNumber = day,
                http = data.network.http,
                enrichWith = addon,
                addonClient = data.addonClient,
                enrichScope = this,
                update = { themes = it },
            )
        }
        // No rows at all may be a failed load, so only a result is remembered.
        if (themes.isNotEmpty()) themesKey = wanted
    }

    // MARK: Page

    /**
     * The page as it should be drawn: dismissed titles never show, and nothing appears twice between hero, shelves
     * and grid. It reads snapshot state, so wrap it in `derivedStateOf` on screen.
     */
    val content: DiscoverContent
        get() {
            val plain = untouched
            val skip = dismissed
            val shown = items.filter {
                it.id !in skip && !(hideWatched && data.history.entry(it.id)?.isTitleWatched == true)
            }
            val personal = if (plain) picks.filter { it.item.id !in skip } else emptyList()
            val hero = personal.ifEmpty { shown.take(HERO_RESULTS).map { DiscoverPick(it, "") } }
            val heroIds = hero.mapTo(HashSet()) { it.item.id }
            val sections = if (plain) {
                shelves.mapNotNull { shelf ->
                    val left = shelf.items.filter { it.id !in skip && it.id !in heroIds }
                    if (left.isEmpty()) null else shelf.copy(items = left)
                }
            } else {
                emptyList()
            }
            val shelved = sections.flatMapTo(HashSet()) { shelf -> shelf.items.map { it.id } }
            return DiscoverContent(
                hero = hero,
                shelves = sections,
                themes = if (plain) themesOfType() else emptyList(),
                rest = shown.filter { it.id !in heroIds && it.id !in shelved },
                nothingMatches = shown.isEmpty() && isDone && !isLoading,
            )
        }

    /** The theme rows cut down to the current type. A row left with fewer than three titles is dropped. */
    private fun themesOfType(): List<ThemeRow> {
        val type = if (filter.kind == "tv") "series" else "movie"
        return themes.mapNotNull { row ->
            val kept = row.items.filter { it.item.type == type }
            if (kept.size < MIN_THEME_TITLES) null else row.copy(id = "${row.id}-$type", items = kept)
        }.take(ThemeCatalog.EXPLORE_ROWS)
    }
}
