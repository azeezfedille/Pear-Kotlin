package com.mediahub.pear.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mediahub.pear.data.BuiltinRows
import com.mediahub.pear.data.PrefKeys
import com.mediahub.pear.data.categoryKey
import com.mediahub.pear.data.isRowHidden
import com.mediahub.pear.history.addToActiveLibrary
import com.mediahub.pear.history.isInActiveLibrary
import com.mediahub.pear.history.removeFromActiveLibrary
import com.mediahub.pear.home.ThemeCarousel
import com.mediahub.pear.meta.ArtworkRotation
import com.mediahub.pear.model.MetaPreview
import com.mediahub.pear.player.ui.PlayerSpinner
import com.mediahub.pear.shell.ContextMenuItem
import com.mediahub.pear.shell.ContextMenuRequest
import com.mediahub.pear.shell.DiscoverPeekRequest
import com.mediahub.pear.shell.DragLazyRow
import com.mediahub.pear.shell.LocalAppEnv
import com.mediahub.pear.shell.LocalBottomInset
import com.mediahub.pear.shell.LocalFeedCollapse
import com.mediahub.pear.shell.LocalSidebarInset
import com.mediahub.pear.shell.LocalWideLayout
import com.mediahub.pear.shell.MenuAnchor
import com.mediahub.pear.shell.PearCircleButton
import com.mediahub.pear.shell.PlatformCaps
import com.mediahub.pear.shell.SegmentedControl
import com.mediahub.pear.shell.dragHorizontalScroll
import com.mediahub.pear.shell.menuAnchor
import com.mediahub.pear.shell.rememberPref
import com.mediahub.pear.shell.titleMenuItems
import com.mediahub.pear.theme.PearIcon
import com.mediahub.pear.theme.PearText
import com.mediahub.pear.theme.PearTheme
import com.mediahub.pear.theme.weight
import kotlinx.coroutines.launch

/** A chip that sets the genres to a feeling. The film and TV genre ids differ. */
private class Mood(val name: String, val film: Set<Int>, val tv: Set<Int>)

private val MOODS = listOf(
    Mood("Easy night", setOf(35, 10751), setOf(35, 10751)),
    Mood("On edge", setOf(53, 80), setOf(80, 9648)),
    Mood("Mind-bending", setOf(878, 9648), setOf(10765, 9648)),
    Mood("Adrenaline", setOf(28), setOf(10759)),
    Mood("Feel it", setOf(18, 10749), setOf(18)),
)

private val TIMES = listOf(
    0 to "all night", 30 to "half an hour", 60 to "an hour", 90 to "90 minutes", 120 to "two hours", 150 to "2½ hours",
)
private val ERAS = listOf(0 to "any year") + (2020 downTo 1950 step 10).map { it to "the ${it}s" }
private val RATINGS = listOf(0 to "anything") + (5..8).map { it to "$it or higher" }

private val GRID_MIN_WIDTH = 320.dp
private val GRID_GAP = 12.dp

/** How far the page scrolls, in pixels, before the sidebar is fully folded. The same as Home. */
private const val FOLD_DISTANCE = 260f

/**
 * The Discover page, under the Explore tab (spec: `ExploreView.swift`). The state lives in [DiscoverModel], so coming
 * back from a title or resizing the window reflows the page without loading it again.
 */
@Composable
fun ExploreScreen(
    onSelectTitle: (MetaPreview) -> Unit,
    modifier: Modifier = Modifier,
) {
    val env = LocalAppEnv.current
    val data = env.data
    val model = env.discover
    val scope = rememberCoroutineScope()
    val bottomInset = LocalBottomInset.current
    // How much of the left edge the glass sidebar covers. Only the backdrop runs under it.
    val inset = LocalSidebarInset.current

    val tmdbKey = rememberPref(data.prefs, PrefKeys.TMDB_KEY) { it.string(PrefKeys.TMDB_KEY, "") }
    val rules = data.content.rules
    val kind = model.filter.kind

    if (!data.meta.tmdb.hasKey) {
        Box(modifier.fillMaxSize().padding(start = inset), contentAlignment = Alignment.Center) {
            EmptyNote("safari", "Discover needs TMDB", "Add a TMDB API key in Settings → Integrations.")
        }
        return
    }

    LaunchedEffect(model.filter, rules.categoryKey, tmdbKey) { model.load() }
    LaunchedEffect(kind, rules.categoryKey, tmdbKey, data.profiles.activeID) { model.suggest() }
    LaunchedEffect(kind, tmdbKey) { model.loadGenres() }
    LaunchedEffect(
        rules.categoryKey,
        rules.isRowHidden(BuiltinRows.THEMES),
        tmdbKey,
        data.addons.enrichmentAddon?.id,
    ) { model.loadThemes() }

    val select by rememberUpdatedState(onSelectTitle)
    val actions = remember(env) {
        DiscoverCardActions(
            // A click opens the preview; the menu's "Details" goes straight to the title's page.
            open = { item -> env.shell.openDiscoverPeek(DiscoverPeekRequest(item) { select(it) }) },
            menu = { item, rect ->
                env.shell.openContextMenu(
                    ContextMenuRequest(rect, titleMenuItems(env, item, onDetails = { select(item) })),
                )
            },
            toggleSaved = { item ->
                scope.launch {
                    if (data.isInActiveLibrary(item.id)) data.removeFromActiveLibrary(item) else data.addToActiveLibrary(item)
                }
            },
            dismiss = { model.dismiss(it) },
        )
    }

    val genres = model.genres
    val caption: (MetaPreview) -> String = { item ->
        val names = genres.filter { item.genreIDs?.contains(it.id) == true }.take(2).map { it.name }
        (listOfNotNull(item.releaseInfo) + names).joinToString(" · ")
    }
    val content by remember(model) { derivedStateOf { model.content } }
    val list = rememberLazyListState()
    val heroRow = rememberLazyListState()

    // The hero card at the leading edge of the row gives the page its backdrop.
    val ambientUrl by remember(model) {
        derivedStateOf {
            val hero = content.hero
            val leading = heroRow.layoutInfo.visibleItemsInfo.firstOrNull { it.offset + it.size / 2 > 0 }?.index ?: 0
            (hero.getOrNull(leading) ?: hero.firstOrNull())?.let { ArtworkRotation.poster(it.item, 0) }
        }
    }

    // Scrolling down, or along a row, folds the sidebar to icons, as on Home.
    val collapse = if (LocalWideLayout.current) env.shell.exploreCollapse else null
    if (collapse != null) {
        LaunchedEffect(list, collapse) {
            snapshotFlow {
                if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / FOLD_DISTANCE).coerceIn(0f, 1f)
            }.collect {
                collapse.vertical = it
                if (it == 0f) collapse.expand()
            }
        }
    }

    // F5 and Ctrl+R reach the page through the shell, which holds the keyboard focus.
    val refresh: () -> Unit = { scope.launch { model.refresh() } }
    DisposableEffect(env.shell, model) {
        env.shell.refreshDiscover = refresh
        onDispose { env.shell.refreshDiscover = null }
    }

    Box(modifier.fillMaxSize()) {
        AmbientPoster({ ambientUrl }, Modifier.fillMaxSize())

        CompositionLocalProvider(LocalFeedCollapse provides collapse) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(start = inset)) {
                // Everything is sized from the page's own width: the sidebar takes a varying part of the window.
                val heroWidth = minOf(maxWidth * 0.9f, 420.dp)
                val shelfWidth = minOf(maxWidth * 0.88f, 400.dp)
                val columns = ((maxWidth - 32.dp + GRID_GAP) / (GRID_MIN_WIDTH + GRID_GAP)).toInt().coerceAtLeast(1)
                // Sections are 20 dp apart and grid lines 12 dp, so each item carries its own gap.
                val section = Modifier.padding(top = 20.dp)

                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = list,
                    contentPadding = PaddingValues(bottom = bottomInset + 32.dp),
                ) {
                    // One item, taller than the fold distance, so the sidebar folds smoothly instead of jumping.
                    item(key = "header") {
                        Column(Modifier.fillMaxWidth().padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                            PearText(
                                "Discover",
                                style = PearTheme.type.largeTitle.weight(FontWeight.ExtraBold),
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                            TopBar(model, refresh)
                            Sentence(model)
                            Chips(model)
                        }
                    }

                    if (content.hero.isNotEmpty()) {
                        item(key = "hero") {
                            Column(section, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                                DiscoverSectionTitle("Tonight’s picks")
                                DragLazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    state = heroRow,
                                ) {
                                    items(content.hero, key = { it.item.id }) { pick ->
                                        DiscoverHeroCard(pick, caption(pick.item), heroWidth, actions)
                                    }
                                }
                            }
                        }
                    }

                    items(content.shelves.take(2), key = { "shelf:${it.title}" }) { shelf ->
                        Box(section) { DiscoverShelfRow(shelf.title, shelf.items, shelfWidth, caption, actions) }
                    }
                    items(content.themes, key = { "theme:${it.id}" }) { row ->
                        ThemeCarousel(row, onSelectTitle, section)
                    }
                    items(content.shelves.drop(2), key = { "shelf:${it.title}" }) { shelf ->
                        Box(section) { DiscoverShelfRow(shelf.title, shelf.items, shelfWidth, caption, actions) }
                    }

                    if (content.rest.isNotEmpty()) {
                        item(key = "restTitle") {
                            Box(section.padding(bottom = 8.dp)) {
                                DiscoverSectionTitle(if (model.untouched) "More to explore" else "Matches")
                            }
                        }
                        items(content.rest.chunked(columns), key = { "rest:${it.first().id}" }) { line ->
                            Row(
                                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = GRID_GAP),
                                horizontalArrangement = Arrangement.spacedBy(GRID_GAP),
                            ) {
                                line.forEach { DiscoverRowCard(it, caption(it), actions, Modifier.weight(1f)) }
                                repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }

                    // Reaching this asks for the next page. It asks again after each page for as long as it stays in view.
                    item(key = "more") {
                        LaunchedEffect(model.page) { if (model.page > 0) model.loadMore() }
                        Box(Modifier.fillMaxWidth().padding(top = 1.dp), contentAlignment = Alignment.Center) {
                            when {
                                model.isLoading -> PlayerSpinner(Modifier.padding(24.dp))
                                content.nothingMatches -> EmptyNote("film.stack", "Nothing matches", "Remove a filter or two.")
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Movies or Shows, and the button for the full set of filters. */
@Composable
private fun TopBar(model: DiscoverModel, onRefresh: () -> Unit) {
    val env = LocalAppEnv.current
    val c = PearTheme.colors
    val plain = model.untouched
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SegmentedControl(
            labels = listOf("Movies", "Shows"),
            selectedIndex = if (model.filter.kind == "tv") 1 else 0,
            onSelect = { model.setKind(if (it == 1) "tv" else "movie") },
            // Weighted, so the Filters button is measured first and keeps its label on a narrow page.
            modifier = Modifier.padding(end = 12.dp).weight(1f, fill = false).widthIn(max = 220.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            // A mouse has no pull-to-refresh. A touch screen keeps the button too: the app has no pull gesture.
            PearCircleButton(onClick = onRefresh, symbol = "arrow.clockwise", size = if (PlatformCaps.isTouchFirst) 36.dp else 32.dp)
            val ink = if (plain) c.accent else c.onAccent
            Row(
                Modifier.discoverPress(onClick = { env.shell.discoverFiltersOpen = true })
                    .clip(RoundedCornerShape(percent = 50))
                    .background(if (plain) c.accent.copy(alpha = 0.16f) else c.accent)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PearIcon("line.3.horizontal.decrease", size = 16.dp, tint = ink)
                PearText("Filters", style = PearTheme.type.subheadline.weight(FontWeight.Bold), color = ink, maxLines = 1)
            }
        }
    }
}

/** "I have … / for something from … / rated …", each ending in a pill that opens its choices. */
@Composable
private fun Sentence(model: DiscoverModel) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Phrase("I have", model.filter.maxMinutes, TIMES) { model.filter = model.filter.copy(maxMinutes = it) }
        Phrase("for something from", model.filter.decade, ERAS) { model.filter = model.filter.copy(decade = it) }
        Phrase("rated", model.filter.minRating, RATINGS) { model.filter = model.filter.copy(minRating = it) }
    }
}

@Composable
private fun Phrase(lead: String, value: Int, options: List<Pair<Int, String>>, onPick: (Int) -> Unit) {
    val env = LocalAppEnv.current
    val c = PearTheme.colors
    val anchor = remember { MenuAnchor() }
    val style = PearTheme.type.title2.weight(FontWeight.Bold)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        PearText(lead, style = style, color = c.textSecondary, maxLines = 1)
        Row(
            Modifier.menuAnchor(anchor)
                .discoverPress(onClick = {
                    val items = options.map { (option, label) ->
                        ContextMenuItem(label, checked = option == value) { onPick(option) }
                    }
                    env.shell.openContextMenu(ContextMenuRequest(anchor.rect(), items))
                })
                .clip(RoundedCornerShape(percent = 50))
                .background(c.accent.copy(alpha = 0.14f))
                .padding(horizontal = 11.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PearText(options.firstOrNull { it.first == value }?.second.orEmpty(), style = style, color = c.accent, maxLines = 1)
            PearIcon("chevron.up.chevron.down", size = 12.dp, tint = c.accent.copy(alpha = 0.7f))
        }
    }
}

/** Clear, Hidden gems, the saved mixes and the moods, in one row that drags. */
@Composable
private fun Chips(model: DiscoverModel) {
    val env = LocalAppEnv.current
    val scroll = rememberScrollState()
    Row(
        Modifier.fillMaxWidth().dragHorizontalScroll(scroll).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!model.untouched) Chip("Clear", on = false, onClick = { model.clearFilter() })
        Chip("Hidden gems", on = model.filter.gems == true, onClick = { model.filter = model.filter.toggleGems() })
        model.saved.forEach { mix ->
            val anchor = remember(mix.name) { MenuAnchor() }
            Chip(
                mix.name,
                on = model.filter == mix.filter,
                onClick = { model.filter = mix.filter },
                modifier = Modifier.menuAnchor(anchor),
                onMenu = {
                    val delete = ContextMenuItem("Delete", "trash", destructive = true) { model.deleteMix(mix.name) }
                    env.shell.openContextMenu(ContextMenuRequest(anchor.rect(), listOf(delete)))
                },
            )
        }
        MOODS.forEach { mood ->
            val ids = if (model.filter.kind == "tv") mood.tv else mood.film
            val on = model.filter.genres == ids
            Chip(mood.name, on = on, onClick = { model.filter = model.filter.copy(genres = if (on) emptySet() else ids) })
        }
    }
}

@Composable
private fun Chip(
    title: String,
    on: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMenu: () -> Unit = {},
) {
    val c = PearTheme.colors
    Box(
        modifier.discoverPress(onClick, onMenu)
            .clip(RoundedCornerShape(percent = 50))
            .background(if (on) c.accent else c.fill)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        PearText(
            title,
            style = PearTheme.type.footnote.weight(FontWeight.SemiBold),
            color = if (on) c.onAccent else c.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun EmptyNote(symbol: String, title: String, message: String) {
    val c = PearTheme.colors
    Column(
        Modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PearIcon(symbol, size = 44.dp, tint = c.textSecondary)
        PearText(title, style = PearTheme.type.title3.weight(FontWeight.Bold), textAlign = TextAlign.Center)
        PearText(message, style = PearTheme.type.footnote, color = c.textSecondary, textAlign = TextAlign.Center)
    }
}
