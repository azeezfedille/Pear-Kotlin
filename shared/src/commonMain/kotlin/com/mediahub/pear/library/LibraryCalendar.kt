package com.mediahub.pear.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import com.mediahub.pear.explore.discoverPress
import com.mediahub.pear.home.PosterCard
import com.mediahub.pear.meta.ArtworkRotation
import com.mediahub.pear.model.MetaPreview
import com.mediahub.pear.net.RemoteImage
import com.mediahub.pear.net.loadRemoteBitmap
import com.mediahub.pear.player.ui.PlayerSpinner
import com.mediahub.pear.shell.ContextMenuRequest
import com.mediahub.pear.shell.DragLazyRow
import com.mediahub.pear.shell.LocalAppEnv
import com.mediahub.pear.shell.LocalHttp
import com.mediahub.pear.shell.LocalImageCache
import com.mediahub.pear.shell.MenuAnchor
import com.mediahub.pear.shell.menuAnchor
import com.mediahub.pear.shell.titleMenuItems
import com.mediahub.pear.theme.PearIcon
import com.mediahub.pear.theme.PearMotion
import com.mediahub.pear.theme.PearText
import com.mediahub.pear.theme.PearTheme
import com.mediahub.pear.theme.weight
import kotlinx.coroutines.delay
import com.mediahub.pear.nav.rememberZoomSource
import com.mediahub.pear.nav.zoomSource

/*
 * The Library's calendar (spec: `LibraryCalendar.swift`): the next release up front, a month of little posters, the days
 * listed below, and wishlisted films with no date.
 */

internal const val FILTER_ALL = "all"
internal const val FILTER_CALENDAR = "calendar"

private val COLUMN_WIDTH = 620.dp
private val CELL_HEIGHT = 62.dp
private val CELL_SHAPE = RoundedCornerShape(12.dp)
private const val CELL_EDGE = 120
private const val ROW_EDGE = 240
private const val PRELOAD_DELAY_MILLIS = 350L
private const val FLIP_MILLIS = 300
private const val TOOLTIP_DELAY_MILLIS = 400L

/** What the Library page has chosen. Held by the app, so it outlives a layout switch or a change of tab. */
class LibraryPageState {
    var filter: String by mutableStateOf(FILTER_ALL)

    /** The first day of the month shown. Null follows today. */
    var month: CalendarDay? by mutableStateOf(null)
    var selected: CalendarDay? by mutableStateOf(null)

    /** Shows the month starting on [target], with no day picked. */
    fun show(target: CalendarDay, today: CalendarDay) {
        month = target.takeIf { it != today.monthStart }
        selected = null
    }
}

/** Left and Right change month, T goes to today, Escape lets go of a picked day. */
internal fun calendarKey(key: Key, calendar: ReleaseCalendar, page: LibraryPageState, today: CalendarDay): Boolean {
    val now = today.monthStart
    val month = page.month ?: now
    val releases = calendar.releases
    when (key) {
        Key.DirectionLeft -> {
            val first = minOf(releases.firstOrNull()?.day?.monthStart ?: now, now)
            if (month > first) page.show(month.plusMonths(-1), today)
        }
        Key.DirectionRight -> {
            val last = maxOf(releases.lastOrNull()?.day?.monthStart ?: now, now)
            if (month < last) page.show(month.plusMonths(1), today)
        }
        Key.T -> page.show(now, today)
        Key.Escape -> {
            val picked = page.selected
            if (picked == null || releases.none { it.day == picked }) return false
            page.selected = null
        }
        else -> return false
    }
    return true
}

/** Looks the dates up, and decodes the posters of the shown month and its neighbours ahead of a flip. */
@Composable
internal fun CalendarEffects(titles: CalendarTitles, month: CalendarDay, today: String) {
    val calendar = LocalAppEnv.current.data.releaseCalendar
    val http = LocalHttp.current
    val disk = LocalImageCache.current

    val key = titles.key(today)
    LaunchedEffect(key) { calendar.load(titles) }

    val releases = calendar.releases
    LaunchedEffect(month, releases) {
        delay(PRELOAD_DELAY_MILLIS) // let a flip that is under way finish first
        for (offset in listOf(0, 1, -1)) {
            val target = month.plusMonths(offset)
            for (release in releases.filter { it.day.monthStart == target }) {
                val url = ArtworkRotation.poster(release.item, 0) ?: continue
                loadRemoteBitmap(http, url, CELL_EDGE, disk)
                loadRemoteBitmap(http, url, ROW_EDGE, disk)
            }
        }
    }
}

/** The calendar's blocks, each a full-width grid item, so the days far below are not built until scrolled to. */
internal fun LazyGridScope.libraryCalendar(
    calendar: ReleaseCalendar,
    page: LibraryPageState,
    today: CalendarDay,
    onOpen: (MetaPreview) -> Unit,
) {
    val releases = calendar.releases
    val byDay = releases.groupBy { it.day }
    val month = page.month ?: today.monthStart
    // A day whose titles have left the library is no longer picked.
    val selected = page.selected?.takeIf { it in byDay }

    releases.firstOrNull { it.day >= today }?.let { next ->
        block("next") { NextUp(next, today, onOpen) }
    }

    block("month") { MonthCard(calendar, byDay, month, selected, today, page) }

    val days = byDay.keys.filter { if (selected != null) it == selected else it.monthStart == month }.sorted()
    if (days.isEmpty()) {
        if (!calendar.isLoading) block("empty") { Empty(nothingAtAll = releases.isEmpty()) }
    } else {
        days.forEach { day ->
            block("day-${day.epochDay}") {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PearText(day.headingText, style = PearTheme.type.headline.weight(FontWeight.Bold))
                    byDay[day].orEmpty().forEach { ReleaseRow(it, today, onOpen) }
                }
            }
        }
    }

    val unscheduled = calendar.unscheduled
    if (unscheduled.isNotEmpty()) block("someday") { Someday(unscheduled, onOpen) }
}

private fun LazyGridScope.block(key: String, content: @Composable () -> Unit) {
    item(key = "calendar-$key", span = { GridItemSpan(maxLineSpan) }) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = COLUMN_WIDTH).fillMaxWidth()) { content() }
        }
    }
}

/** A click opens the title; a right click or a long press opens its menu. */
@Composable
private fun Modifier.opensTitle(item: MetaPreview, onOpen: (MetaPreview) -> Unit): Modifier {
    val env = LocalAppEnv.current
    val anchor = remember { MenuAnchor() }
    return menuAnchor(anchor).discoverPress(
        onClick = { onOpen(item) },
        onMenu = {
            val items = titleMenuItems(env, item, onDetails = { onOpen(item) })
            env.shell.openContextMenu(ContextMenuRequest(anchor.rect(), items))
        },
    )
}

// MARK: Next up

@Composable
private fun NextUp(release: Release, today: CalendarDay, onOpen: (MetaPreview) -> Unit) {
    val c = PearTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val lift by animateFloatAsState(if (hovered) 1.015f else 1f, PearMotion.press<Float>())
    val zoom = rememberZoomSource(release.item.id, 16.dp)
    Box(
        Modifier.fillMaxWidth().aspectRatio(16f / 9f).graphicsLayer { scaleX = lift; scaleY = lift }
            .hoverable(source).opensTitle(release.item) { zoom.open { onOpen(it) } }
            .zoomSource(zoom)
            .clip(RoundedCornerShape(16.dp)).background(c.fill),
    ) {
        RemoteImage(ArtworkRotation.detailBackdrop(release.item, 0), Modifier.fillMaxSize(), maxEdge = 780)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f)),
            ),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            PearText(
                release.item.name,
                style = PearTheme.type.title2.weight(FontWeight.ExtraBold),
                color = Color.White,
                maxLines = 1,
            )
            PearText(
                release.detail,
                style = PearTheme.type.subheadline.weight(FontWeight.Medium),
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
            )
        }
        Row(
            Modifier.align(Alignment.TopStart).padding(14.dp).graphicsLayer { rotationZ = -4f }
                .clip(CircleShape).background(c.accent).padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PearIcon(if (release.season == null) "popcorn.fill" else "sparkles.tv.fill", size = 16.dp, tint = c.onAccent)
            PearText(
                release.countdown(today),
                style = PearTheme.type.subheadline.weight(FontWeight.ExtraBold),
                color = c.onAccent,
                maxLines = 1,
            )
        }
    }
}

// MARK: Month

@Composable
private fun MonthCard(
    calendar: ReleaseCalendar,
    byDay: Map<CalendarDay, List<Release>>,
    month: CalendarDay,
    selected: CalendarDay?,
    today: CalendarDay,
    page: LibraryPageState,
) {
    val c = PearTheme.colors
    val now = today.monthStart
    // The arrows stop at the first and last month that has a release or is the current one.
    val first = minOf(calendar.releases.firstOrNull()?.day?.monthStart ?: now, now)
    val last = maxOf(calendar.releases.lastOrNull()?.day?.monthStart ?: now, now)

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(c.fillSubtle).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PearText(
                    month.monthTitle,
                    style = PearTheme.type.title3.weight(FontWeight.ExtraBold),
                    maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (calendar.isLoading) PlayerSpinner(diameter = 16.dp)
            }
            if (month != now) {
                Box(
                    Modifier.discoverPress({ page.show(now, today) })
                        .height(30.dp).clip(CircleShape).background(c.fill).padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    PearText("Today", style = PearTheme.type.footnote.weight(FontWeight.SemiBold), color = c.accent)
                }
            }
            Arrow("chevron.left", "Previous month", enabled = month > first) { page.show(month.plusMonths(-1), today) }
            Arrow("chevron.right", "Next month", enabled = month < last) { page.show(month.plusMonths(1), today) }
        }
        AnimatedContent(
            targetState = month,
            transitionSpec = {
                (fadeIn(tween(FLIP_MILLIS)) + scaleIn(tween(FLIP_MILLIS), initialScale = 0.96f)) togetherWith
                    (fadeOut(tween(FLIP_MILLIS)) + scaleOut(tween(FLIP_MILLIS), targetScale = 0.96f))
            },
        ) { shown ->
            MonthGrid(shown, byDay, selected, today) { page.selected = if (selected == it) null else it }
        }
    }
}

@Composable
private fun Arrow(symbol: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = PearTheme.colors
    Box(
        (if (enabled) Modifier.discoverPress(onClick) else Modifier.alpha(0.35f))
            .size(30.dp).clip(CircleShape).background(c.fill),
        contentAlignment = Alignment.Center,
    ) {
        PearIcon(symbol, size = 16.dp, tint = c.accent, contentDescription = label)
    }
}

/** Plain rows rather than a lazy grid: there are never more than 49 cells. */
@Composable
private fun MonthGrid(
    month: CalendarDay,
    byDay: Map<CalendarDay, List<Release>>,
    selected: CalendarDay?,
    today: CalendarDay,
    onPick: (CalendarDay) -> Unit,
) {
    val firstWeekday = remember { localFirstWeekday() }
    val lead = (month.weekday - firstWeekday + 7) % 7
    val length = month.daysInMonth
    val weeks = (lead + length + 6) / 7

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (column in 0 until 7) {
                PearText(
                    localWeekdayInitial((firstWeekday - 1 + column) % 7 + 1),
                    style = PearTheme.type.caption2.weight(FontWeight.Bold),
                    color = PearTheme.colors.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        for (week in 0 until weeks) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (column in 0 until 7) {
                    val i = week * 7 + column - lead
                    if (i in 0 until length) {
                        val day = month.plusDays(i)
                        DayCell(day, byDay[day].orEmpty(), day == today, day == selected, Modifier.weight(1f)) {
                            onPick(day)
                        }
                    } else {
                        Box(Modifier.weight(1f).height(CELL_HEIGHT))
                    }
                }
            }
        }
    }
}

/** One day: its number, and a tilted poster (stacked when there is more than one title). */
@Composable
private fun DayCell(
    day: CalendarDay,
    releases: List<Release>,
    isToday: Boolean,
    on: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val c = PearTheme.colors
    val number = day.dayOfMonth
    val empty = releases.isEmpty()
    val scale by animateFloatAsState(if (on) 1.12f else 1f, PearMotion.press<Float>())
    val label = "${localShortMonthName(day.month)} $number" +
        releases.joinToString { it.item.name }.let { if (it.isEmpty()) "" else ": $it" }

    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    var tooltip by remember { mutableStateOf(false) }
    LaunchedEffect(hovered) {
        if (hovered) delay(TOOLTIP_DELAY_MILLIS)
        tooltip = hovered
    }

    // A box of its own, so the tooltip is placed by the cell and takes no room inside it.
    Box(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (empty) Modifier else Modifier.hoverable(source).discoverPress(onClick))
                .height(CELL_HEIGHT)
                .background(if (on) c.accent else if (empty) c.fillSubtle else c.fill, CELL_SHAPE)
                .then(if (isToday) Modifier.border(2.dp, c.accent, CELL_SHAPE) else Modifier)
                .semantics { contentDescription = label }
                .padding(top = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            PearText(
                "$number",
                style = PearTheme.type.caption.weight(if (isToday || !empty) FontWeight.ExtraBold else FontWeight.Medium),
                color = when {
                    on -> c.onAccent
                    isToday -> c.accent
                    empty -> c.textSecondary
                    else -> c.textPrimary
                },
                maxLines = 1,
            )
            releases.firstOrNull()?.let { lead ->
                Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) {
                    releases.firstOrNull { it.item.id != lead.item.id }?.let { second ->
                        Poster(
                            second.item, 24.dp, 5.dp, CELL_EDGE,
                            Modifier.offset(x = 4.dp).graphicsLayer { rotationZ = 10f },
                        )
                    }
                    Poster(lead.item, 24.dp, 5.dp, CELL_EDGE, Modifier.graphicsLayer { rotationZ = if (number % 2 == 0) 5f else -5f })
                }
            }
        }
        if (tooltip && !empty) DayTooltip(releases.map { it.item.name }.distinct())
    }
}

/** The titles releasing on a day, above its cell (below it at the top of the window). */
@Composable
private fun DayTooltip(names: List<String>) {
    val c = PearTheme.colors
    val gap = with(LocalDensity.current) { 6.dp.roundToPx() }
    val position = remember(gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val centred = anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2
                val x = centred.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
                val above = anchorBounds.top - popupContentSize.height - gap
                return IntOffset(x, if (above >= 0) above else anchorBounds.bottom + gap)
            }
        }
    }
    Popup(popupPositionProvider = position) {
        Column(
            Modifier.widthIn(max = 260.dp).clip(CELL_SHAPE).background(c.surface)
                .border(1.dp, c.fill, CELL_SHAPE).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            names.forEach { PearText(it, style = PearTheme.type.footnote.weight(FontWeight.SemiBold), maxLines = 1) }
        }
    }
}

@Composable
private fun Poster(item: MetaPreview, width: Dp, radius: Dp, maxEdge: Int, modifier: Modifier = Modifier) {
    Box(
        modifier.width(width).aspectRatio(2f / 3f).clip(RoundedCornerShape(radius)).background(PearTheme.colors.fill),
    ) {
        RemoteImage(ArtworkRotation.poster(item, 0), Modifier.fillMaxSize(), maxEdge = maxEdge)
    }
}

// MARK: Days

@Composable
private fun ReleaseRow(release: Release, today: CalendarDay, onOpen: (MetaPreview) -> Unit) {
    val c = PearTheme.colors
    val isToday = release.daysAway(today) == 0
    val zoom = rememberZoomSource(release.item.id, 12.dp)
    Row(
        Modifier.fillMaxWidth().opensTitle(release.item) { zoom.open { onOpen(it) } }
            .clip(RoundedCornerShape(22.dp)).background(c.fillSubtle).padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Poster(release.item, 56.dp, 12.dp, ROW_EDGE, Modifier.zoomSource(zoom))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            PearText(release.item.name, style = PearTheme.type.headline.weight(FontWeight.ExtraBold), maxLines = 2)
            PearText(
                release.detail,
                style = PearTheme.type.caption.weight(FontWeight.SemiBold),
                color = c.textSecondary,
                maxLines = 2,
            )
        }
        Box(
            Modifier.clip(CircleShape).background(if (isToday) c.accent else c.accent.copy(alpha = 0.16f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            PearText(
                release.countdown(today),
                style = PearTheme.type.caption.weight(FontWeight.ExtraBold),
                color = if (isToday) c.onAccent else c.accent,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun Empty(nothingAtAll: Boolean) {
    val c = PearTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PearIcon("moon.stars.fill", size = 44.dp, tint = c.textTertiary)
        PearText(
            if (nothingAtAll) "Nothing on the horizon" else "A quiet month",
            style = PearTheme.type.headline,
            textAlign = TextAlign.Center,
        )
        PearText(
            if (nothingAtAll) {
                "Save a show or a movie that isn’t out yet and its dates land here."
            } else {
                "Flip ahead to see what’s coming."
            },
            style = PearTheme.type.subheadline,
            color = c.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

// MARK: No date yet

@Composable
private fun Someday(items: List<MetaPreview>, onOpen: (MetaPreview) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            PearIcon("hourglass", size = 16.dp)
            PearText("Someday soon", style = PearTheme.type.headline.weight(FontWeight.Bold))
        }
        DragLazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = { it.id }) { item ->
                PosterCard(item = item, onClick = { onOpen(item) }, showsTitle = true)
            }
        }
    }
}
