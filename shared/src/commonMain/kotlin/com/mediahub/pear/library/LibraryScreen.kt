package com.mediahub.pear.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.clip
import com.mediahub.pear.data.AppData
import com.mediahub.pear.explore.discoverPress
import com.mediahub.pear.history.LibrarySource
import com.mediahub.pear.model.CatalogRow
import com.mediahub.pear.player.ui.PlayerSpinner
import com.mediahub.pear.todayIso
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import com.mediahub.pear.shell.DragLazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mediahub.pear.glass.GlassButton
import com.mediahub.pear.glass.GlassTopBar
import com.mediahub.pear.home.PosterCard
import com.mediahub.pear.shell.LocalWideLayout
import com.mediahub.pear.model.MetaPreview
import com.mediahub.pear.shell.LocalAppEnv
import com.mediahub.pear.shell.LocalBottomInset
import com.mediahub.pear.theme.PearIcon
import com.mediahub.pear.theme.PearText
import com.mediahub.pear.theme.PearTheme
import com.mediahub.pear.theme.weight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DATE_CHECK_MILLIS = 60_000L

@Composable
fun LibraryScreen(
    onSelectTitle: (MetaPreview) -> Unit,
    onOpenDownloads: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val env = LocalAppEnv.current
    val scope = rememberCoroutineScope()
    val usingSimkl = env.data.libraryPrefs.usesSimkl(env.data.simkl.isConnected)

    val rows = remember(usingSimkl, env.data.simkl.library, env.data.library.entries, env.data.history.entries) {
        if (usingSimkl) {
            env.data.simkl.library
        } else {
            env.data.library.rows(env.data.history.continueWatching)
        }
    }

    val page = env.libraryPage
    val collapsedSections = remember { mutableStateOf(setOf<String>()) }
    val bottomInset = LocalBottomInset.current

    // A section that is gone (another profile, another source) falls back to All.
    val active = page.filter.takeIf { f -> f == FILTER_CALENDAR || rows.any { sectionKey(it) == f } } ?: FILTER_ALL
    val calendarShown = active == FILTER_CALENDAR && rows.isNotEmpty()
    val displayedRows = if (active == FILTER_ALL) rows else rows.filter { sectionKey(it) == active }

    // Looked at again now and then, so a window left open past midnight recounts and reloads.
    var todayText by remember { mutableStateOf(todayIso()) }
    LaunchedEffect(Unit) {
        while (true) {
            todayText = todayIso()
            delay(DATE_CHECK_MILLIS)
        }
    }
    val today = CalendarDay.parse(todayText)!!
    if (calendarShown) CalendarEffects(env.data.calendarTitles(), page.month ?: today.monthStart, todayText)

    var refreshing by remember { mutableStateOf(false) }
    val refresh: () -> Unit = {
        if (!refreshing) {
            refreshing = true
            scope.launch {
                try {
                    env.data.refreshLibrary()
                } finally {
                    refreshing = false
                }
            }
        }
    }
    val latestRefresh by rememberUpdatedState(refresh)
    DisposableEffect(env.shell) {
        env.shell.refreshLibrary = { latestRefresh() }
        onDispose { env.shell.refreshLibrary = null }
    }
    DisposableEffect(env.shell, calendarShown) {
        env.shell.calendarKeys = if (calendarShown) {
            { key -> calendarKey(key, env.data.releaseCalendar, page, CalendarDay.parse(todayText)!!) }
        } else {
            null
        }
        onDispose { env.shell.calendarKeys = null }
    }

    Box(modifier.fillMaxSize()) {
        if (rows.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PearIcon("books.vertical.fill", size = 48.dp, tint = PearTheme.colors.textTertiary)
                    PearText(
                        if (usingSimkl) "Your Simkl library is empty." else "Your library is empty.",
                        style = PearTheme.type.headline,
                    )
                    PearText(
                        "Bookmark titles to add them to your watchlist.",
                        style = PearTheme.type.subheadline,
                        color = PearTheme.colors.textSecondary,
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = if (LocalWideLayout.current) 165.dp else 110.dp),
                contentPadding = PaddingValues(
                    start = if (calendarShown) 16.dp else 20.dp,
                    end = if (calendarShown) 16.dp else 20.dp,
                    top = 92.dp,
                    bottom = bottomInset + 32.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                // Section Filter Chips Row
                item(span = { GridItemSpan(maxLineSpan) }) {
                    DragLazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            LibraryChip("All", "square.grid.2x2.fill", rows.sumOf { it.items.size }, active == FILTER_ALL) {
                                page.filter = FILTER_ALL
                            }
                        }
                        item {
                            LibraryChip("Calendar", "calendar", null, calendarShown) { page.filter = FILTER_CALENDAR }
                        }
                        items(rows) { r ->
                            val key = sectionKey(r)
                            LibraryChip(r.title, r.symbol, r.items.size, active == key) {
                                page.filter = if (active == key) FILTER_ALL else key
                            }
                        }
                    }
                }

                if (calendarShown) libraryCalendar(env.data.releaseCalendar, page, today, onSelectTitle)

                // Render each library section
                if (!calendarShown) displayedRows.forEach { row ->
                    val isCollapsed = collapsedSections.value.contains(row.id) && active == FILTER_ALL
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                if (active == FILTER_ALL) {
                                    val current = collapsedSections.value
                                    collapsedSections.value = if (current.contains(row.id)) current - row.id else current + row.id
                                }
                            }.padding(top = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.symbol?.let { PearIcon(it, size = 16.dp, tint = PearTheme.colors.accent) }
                                PearText(row.title, style = PearTheme.type.title3.weight(FontWeight.Bold))
                                PearText("(${row.items.size})", style = PearTheme.type.subheadline, color = PearTheme.colors.textSecondary)
                            }
                            if (active == FILTER_ALL) {
                                PearIcon(if (isCollapsed) "chevron.right" else "chevron.down", size = 14.dp, tint = PearTheme.colors.textSecondary)
                            }
                        }
                    }

                    if (!isCollapsed) {
                        items(row.items, key = { "${row.id}-${it.id}" }) { item ->
                            PosterCard(item = item, width = null, showsTitle = true, onClick = { onSelectTitle(item) })
                        }
                    }
                }
            }
        }

        GlassTopBar(
            title = "Library",
            modifier = Modifier.align(Alignment.TopCenter).padding(16.dp),
            trailing = {
                if (refreshing) {
                    Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) { PlayerSpinner(diameter = 18.dp) }
                } else {
                    GlassButton(onClick = refresh, symbol = "arrow.clockwise", size = 38.dp)
                }
                GlassButton(
                    onClick = onOpenDownloads,
                    symbol = "arrow.down.circle",
                    size = 38.dp,
                )
            },
        )
    }
}

/** Syncs the library the way this profile keeps it, then looks every release date up again. */
private suspend fun AppData.refreshLibrary() {
    val source = libraryPrefs.source(simkl.isConnected)
    if (libraryPrefs.autoSync && simkl.isConnected && source != LibrarySource.PearPair) {
        libraryPrefs.sync(simkl, library, history, force = true)
    } else if (libraryPrefs.usesSimkl(simkl.isConnected)) {
        simkl.sync(force = true)
    }
    // Pear.pair runs on its own; titles it brings in reload the calendar as they land.
    if (source == LibrarySource.PearPair && pairStore.isSignedIn) pairSync.syncNow()
    releaseCalendar.load(calendarTitles(), force = true)
}

/** "plan", "watched", "plantowatch"…: a section's id without its source, or the hash a local row carries. */
private fun sectionKey(row: CatalogRow): String = row.id.removePrefix("simkl-").removePrefix("local-").substringBefore('-')

/** A filter chip: icon, title and count. The selected one is filled with the accent. */
@Composable
private fun LibraryChip(title: String, symbol: String?, count: Int?, on: Boolean, onClick: () -> Unit) {
    val c = PearTheme.colors
    val content = if (on) c.onAccent else c.textPrimary
    Row(
        Modifier.discoverPress(onClick).clip(RoundedCornerShape(percent = 50))
            .background(if (on) c.accent else c.fill).padding(horizontal = 14.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        symbol?.let { PearIcon(it, size = 14.dp, tint = content) }
        PearText(title, style = PearTheme.type.subheadline.weight(FontWeight.SemiBold), color = content, maxLines = 1)
        count?.let {
            PearText(
                "$it",
                style = PearTheme.type.subheadline.weight(FontWeight.Medium),
                color = content.copy(alpha = 0.65f),
                maxLines = 1,
            )
        }
    }
}
