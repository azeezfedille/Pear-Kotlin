package com.mediahub.pear.meta

import com.mediahub.pear.data.PearJson
import com.mediahub.pear.epochMillis
import com.mediahub.pear.model.CastMember
import com.mediahub.pear.model.MetaPreview
import com.mediahub.pear.net.FactStore
import com.mediahub.pear.net.Ttl
import com.mediahub.pear.net.attempt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/** Who is on one title, as person ids. */
@Serializable
data class CastCredits(
    /** "tv:70523" / "movie:603": the same title saved under its IMDb and TMDB ids counts once. */
    val title: String,
    val cast: Set<Int>,
    val crew: Set<Int>,
    val fetched: Long,
)

private const val INDEX_FILE = "cast-index.json"

/** A running show gains cast, so its credits are asked for again after this long. */
private const val SERIES_LIFETIME = 30 * Ttl.DAY
private const val LIMIT = 600
private const val BATCH = 6

private val indexSerializer = MapSerializer(String.serializer(), CastCredits.serializer())

/**
 * Who is in the titles you've watched, so a cast photo can say "also in Dark" (spec: `CastIndex.swift`, and the
 * matching of `SeenNotes` in `CastViews.swift`).
 *
 * It works from your history outwards: each watched title's credits are fetched once and kept on disk, after which
 * any cast list is matched without another request.
 */
class CastIndex(
    private val tmdb: TmdbClient,
    private val facts: FactStore = FactStore.None,
    private val now: () -> Long = ::epochMillis,
) {
    private val lock = Mutex()

    // Both guarded by `lock`.
    private val cache = LinkedHashMap<String, CastCredits>()
    private var loaded = false

    /** The key a title is told apart by, or null when TMDB can't place it (add-on specific ids). */
    suspend fun key(item: MetaPreview): String? =
        tmdb.tmdbIdentifier(item.id, item.type)?.let { titleKey(item.type, it) }

    /** Credits for a handful of titles, in the order given. Titles that can't be looked up are left out. */
    suspend fun credits(items: List<MetaPreview>): List<Pair<MetaPreview, CastCredits>> = withContext(Dispatchers.Default) {
        val stored = lock.withLock {
            loadIfNeeded()
            items.map { cache[cacheKey(it)] }
        }
        // Each answer, and whether it is a new one.
        val found = coroutineScope {
            items.mapIndexed { i, item ->
                async {
                    val old = stored[i]
                    if (old != null && (item.type != "series" || now() - old.fetched < SERIES_LIFETIME)) {
                        old to false
                    } else {
                        val id = tmdb.tmdbIdentifier(item.id, item.type)
                        val people = id?.let { tmdb.peopleIds(it, item.type) }
                        if (id == null || people == null) {
                            old to false // offline: an old answer beats none
                        } else {
                            CastCredits(titleKey(item.type, id), people.cast.toSet(), people.crew.toSet(), now()) to true
                        }
                    }
                }
            }.awaitAll()
        }
        if (found.any { it.second }) {
            lock.withLock {
                found.forEachIndexed { i, (credits, new) -> if (new && credits != null) cache[cacheKey(items[i])] = credits }
                save()
            }
        }
        items.indices.mapNotNull { i -> found[i].first?.let { items[i] to it } }
    }

    /**
     * The "also in …" line of each of [people], by person id. [item] is the title whose cast this is: it never counts
     * as somewhere else you've seen them. [seen] is what has been watched, most recent first.
     *
     * The titles are read in small batches and [onUpdate] gets the lines so far after each, so the first ones appear
     * while a long history is still being read the first time.
     */
    suspend fun notes(
        item: MetaPreview,
        people: List<CastMember>,
        seen: List<MetaPreview>,
        onUpdate: (Map<Int, String>) -> Unit,
    ) {
        if (people.isEmpty() || seen.isEmpty()) {
            onUpdate(emptyMap())
            return
        }
        val own = key(item)
        val matched = ArrayList<Pair<String, CastCredits>>()
        val counted = HashSet<String>()
        for (batch in seen.chunked(BATCH)) {
            for ((title, credits) in credits(batch)) {
                if (title.id != item.id && credits.title != own && counted.add(credits.title)) {
                    matched.add(title.name to credits)
                }
            }
            val next = HashMap<Int, String>()
            for (person in people) {
                var lead = "also in"
                var names = matched.filter { person.id in it.second.cast }.map { it.first }
                if (names.isEmpty()) {
                    lead = "also made"
                    names = matched.filter { person.id in it.second.crew }.map { it.first }
                }
                val first = names.firstOrNull() ?: continue
                next[person.id] = "$lead $first" + if (names.size > 1) " +${names.size - 1}" else ""
            }
            onUpdate(next)
        }
    }

    private fun titleKey(type: String, tmdbId: Int) = "${if (type == "series") "tv" else "movie"}:$tmdbId"

    private fun cacheKey(item: MetaPreview) = "${item.type}|${item.id}"

    /** Call with the lock held. */
    private fun loadIfNeeded() {
        if (loaded) return
        loaded = true
        facts.load(INDEX_FILE)
            ?.let { text -> attempt { PearJson.decodeFromString(indexSerializer, text) } }
            ?.let { cache.putAll(it) }
    }

    /** Keeps the most recently fetched when the index is full, then writes it. Call with the lock held. */
    private fun save() {
        if (cache.size > LIMIT) {
            val newest = cache.entries.sortedByDescending { it.value.fetched }
                .take(LIMIT * 2 / 3)
                .map { it.key to it.value }
            cache.clear()
            cache.putAll(newest)
        }
        facts.save(INDEX_FILE, PearJson.encodeToString(indexSerializer, cache))
    }
}
