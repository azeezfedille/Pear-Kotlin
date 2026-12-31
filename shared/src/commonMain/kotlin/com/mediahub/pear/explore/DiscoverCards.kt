package com.mediahub.pear.explore

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mediahub.pear.history.isInActiveLibrary
import com.mediahub.pear.meta.ArtworkRotation
import com.mediahub.pear.model.MetaPreview
import com.mediahub.pear.net.RemoteImage
import com.mediahub.pear.shell.DragLazyRow
import com.mediahub.pear.shell.LocalAppEnv
import com.mediahub.pear.shell.MenuAnchor
import com.mediahub.pear.shell.clickOrMenu
import com.mediahub.pear.shell.menuAnchor
import com.mediahub.pear.theme.PearIcon
import com.mediahub.pear.theme.PearMotion
import com.mediahub.pear.theme.PearText
import com.mediahub.pear.theme.PearTheme
import com.mediahub.pear.theme.weight
import kotlin.math.roundToInt
import com.mediahub.pear.nav.rememberZoomSource
import com.mediahub.pear.nav.zoomSource

/** What a Discover card can do. [menu] gets the card's rectangle in the window, for the title menu to open beside. */
class DiscoverCardActions(
    val open: (MetaPreview) -> Unit,
    val menu: (MetaPreview, Rect) -> Unit,
    val toggleSaved: (MetaPreview) -> Unit,
    val dismiss: (String) -> Unit,
)

private val HeroShape = RoundedCornerShape(26.dp)
private val RowShape = RoundedCornerShape(22.dp)
private const val ROWS_PER_COLUMN = 3

/** The translucent card surface (iOS `.ultraThinMaterial`). Flat, so a page full of cards stays cheap to scroll. */
@Composable
private fun Modifier.discoverSurface(shape: RoundedCornerShape, hovered: Boolean): Modifier {
    val c = PearTheme.colors
    return clip(shape)
        .background(c.surface.copy(alpha = 0.72f))
        .background(if (hovered) c.fillSubtle else Color.Transparent)
}

/** A left click, a right click and the press shrink for anything that sits in a row which can be dragged. */
@Composable
internal fun Modifier.discoverPress(onClick: () -> Unit, onMenu: () -> Unit = {}, pressedScale: Float = 0.97f): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) pressedScale else 1f, PearMotion.press<Float>())
    return graphicsLayer { scaleX = scale; scaleY = scale }
        .hoverable(source)
        .pointerHoverIcon(PointerIcon.Hand)
        .clickOrMenu(source, onClick = onClick, onMenu = onMenu)
}

/** A hero card: backdrop, title, a line of facts, a short synopsis and three buttons. */
@Composable
fun DiscoverHeroCard(pick: DiscoverPick, caption: String, width: Dp, actions: DiscoverCardActions) {
    val c = PearTheme.colors
    val item = pick.item
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val anchor = remember { MenuAnchor() }
    val zoom = rememberZoomSource(item.id, 16.dp)

    Column(
        Modifier.width(width).menuAnchor(anchor).hoverable(source).discoverSurface(HeroShape, hovered).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().discoverPress(
                onClick = { zoom.open { actions.open(item) } },
                onMenu = { actions.menu(item, anchor.rect()) },
            ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).zoomSource(zoom).clip(RoundedCornerShape(16.dp)).background(c.fill)) {
                RemoteImage(ArtworkRotation.detailBackdrop(item, 0), Modifier.fillMaxSize(), maxEdge = 780)
                if (pick.why.isNotEmpty()) {
                    Box(
                        Modifier.padding(8.dp).clip(RoundedCornerShape(percent = 50))
                            .background(c.surface.copy(alpha = 0.82f))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        PearText(pick.why, style = PearTheme.type.caption2.weight(FontWeight.Bold), maxLines = 1)
                    }
                }
            }
            PearText(
                item.name,
                style = PearTheme.type.title3.weight(FontWeight.ExtraBold),
                maxLines = 1,
                modifier = Modifier.padding(top = 4.dp),
            )
            PearText(
                factsLine(item.rating, caption),
                style = PearTheme.type.caption.weight(FontWeight.SemiBold),
                color = c.accent,
                maxLines = 1,
            )
            // Two lines are kept even when there is less to say, so every hero card is the same height.
            BasicText(
                item.description.orEmpty(),
                style = PearTheme.type.footnote.copy(color = c.textSecondary),
                overflow = TextOverflow.Ellipsis,
                minLines = 2,
                maxLines = 2,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            DiscoverButton("See it", { zoom.open { actions.open(item) } }, Modifier.weight(1f), prominent = true)
            DiscoverButton("Not this one", { actions.dismiss(item.id) }, Modifier.weight(1f))
            Box(
                Modifier.discoverPress({ actions.toggleSaved(item) })
                    .height(36.dp).width(48.dp).clip(RoundedCornerShape(percent = 50)).background(c.fill),
                contentAlignment = Alignment.Center,
            ) { BookmarkIcon(item) }
        }
    }
}

/** A list row: a tilted poster, then the title, facts and synopsis, and a bookmark. */
@Composable
fun DiscoverRowCard(item: MetaPreview, caption: String, actions: DiscoverCardActions, modifier: Modifier = Modifier) {
    val c = PearTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val anchor = remember { MenuAnchor() }
    val zoom = rememberZoomSource(item.id, 12.dp)
    // Which way the poster leans is fixed by the id, so a title always leans the same way.
    val tilt = remember(item.id) { if (item.id.encodeToByteArray().sumOf { it.toInt() and 0xFF } % 2 == 0) 2.5f else -2.5f }

    Row(
        modifier.fillMaxWidth().menuAnchor(anchor).hoverable(source).discoverSurface(RowShape, hovered).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).discoverPress(
                onClick = { zoom.open { actions.open(item) } },
                onMenu = { actions.menu(item, anchor.rect()) },
            ),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.width(84.dp).aspectRatio(2f / 3f).graphicsLayer { rotationZ = tilt }
                    .zoomSource(zoom).clip(RoundedCornerShape(12.dp)).background(c.fill),
            ) {
                RemoteImage(ArtworkRotation.poster(item, 0), Modifier.fillMaxSize(), maxEdge = 400)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PearText(item.name, style = PearTheme.type.headline.weight(FontWeight.ExtraBold), maxLines = 2)
                PearText(
                    factsLine(item.rating?.takeIf { it > 0 }, caption),
                    style = PearTheme.type.caption.weight(FontWeight.SemiBold),
                    color = c.accent,
                    maxLines = 1,
                )
                PearText(item.description.orEmpty(), style = PearTheme.type.footnote, color = c.textSecondary, maxLines = 2)
            }
        }
        Box(Modifier.discoverPress({ actions.toggleSaved(item) }).padding(6.dp)) { BookmarkIcon(item) }
    }
}

/** A sideways shelf of list rows, three to a column. */
@Composable
fun DiscoverShelfRow(
    title: String,
    titles: List<MetaPreview>,
    columnWidth: Dp,
    caption: (MetaPreview) -> String,
    actions: DiscoverCardActions,
    state: LazyListState = rememberLazyListState(),
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DiscoverSectionTitle(title)
        DragLazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            state = state,
        ) {
            items(titles.chunked(ROWS_PER_COLUMN), key = { it.first().id }) { column ->
                Column(Modifier.width(columnWidth), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    column.forEach { item -> key(item.id) { DiscoverRowCard(item, caption(item), actions) } }
                }
            }
        }
    }
}

@Composable
internal fun DiscoverSectionTitle(title: String) {
    PearText(title, style = PearTheme.type.title3.weight(FontWeight.Bold), modifier = Modifier.padding(horizontal = 16.dp))
}

@Composable
private fun DiscoverButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, prominent: Boolean = false) {
    val c = PearTheme.colors
    Box(
        modifier.discoverPress(onClick)
            .height(36.dp).clip(RoundedCornerShape(percent = 50))
            .background(if (prominent) c.accent else c.fill)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        PearText(
            label,
            style = PearTheme.type.subheadline.weight(FontWeight.SemiBold),
            color = if (prominent) c.onAccent else c.accent,
            maxLines = 1,
        )
    }
}

/** Filled when the title is in the active library (this device's list, or Simkl's). */
@Composable
private fun BookmarkIcon(item: MetaPreview) {
    val saved = LocalAppEnv.current.data.isInActiveLibrary(item.id)
    PearIcon(
        if (saved) "bookmark.fill" else "bookmark",
        size = 22.dp,
        tint = PearTheme.colors.accent,
        filled = saved,
        contentDescription = if (saved) "Remove from Library" else "Add to Library",
    )
}

/** "★ 7.8 · 2021 · Drama · Crime", leaving out what isn't known. */
private fun factsLine(rating: Double?, caption: String): String {
    val stars = rating?.let {
        val tenths = (it * 10).roundToInt()
        "★ ${tenths / 10}.${tenths % 10}"
    }
    return listOfNotNull(stars, caption.takeIf { it.isNotEmpty() }).joinToString(" · ")
}
