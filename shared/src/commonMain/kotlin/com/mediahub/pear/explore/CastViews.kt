package com.mediahub.pear.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mediahub.pear.history.seenTitles
import com.mediahub.pear.model.CastMember
import com.mediahub.pear.model.MetaPreview
import com.mediahub.pear.net.RemoteImage
import com.mediahub.pear.shell.DragLazyRow
import com.mediahub.pear.shell.LocalAppEnv
import com.mediahub.pear.shell.LocalBottomInset
import com.mediahub.pear.shell.LocalWideLayout
import com.mediahub.pear.shell.PearCircleButton
import com.mediahub.pear.theme.PearIcon
import com.mediahub.pear.theme.PearText
import com.mediahub.pear.theme.PearTheme
import com.mediahub.pear.theme.weight

/*
 * The Cast & Crew strip and grid (spec: `CastViews.swift`).
 */

private val PORTRAIT = 104.dp
private val CIRCLE_WIDTH = 108.dp

/**
 * The "also in …" line of each of [people], by person id, worked out from the profile's own history. [item] is the
 * title whose cast this is.
 */
@Composable
internal fun rememberSeenNotes(item: MetaPreview, people: List<CastMember>): Map<Int, String> {
    val data = LocalAppEnv.current.data
    val seen by remember(data) { derivedStateOf { data.seenTitles() } }
    var notes by remember(item.id) { mutableStateOf<Map<Int, String>>(emptyMap()) }
    LaunchedEffect(item.id, people, seen.map { it.id }) {
        data.meta.castIndex.notes(item, people, seen) { notes = it }
    }
    return notes
}

/** The "Cast & Crew" heading, which opens everyone as a grid, over one row of them. Hidden when there is nobody. */
@Composable
internal fun CastSection(
    people: List<CastMember>,
    notes: Map<Int, String>,
    onAll: () -> Unit,
    onPerson: (CastMember) -> Unit,
) {
    if (people.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.padding(horizontal = 20.dp).discoverPress(onAll),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PearText("Cast & Crew", style = PearTheme.type.title3.weight(FontWeight.Bold))
            PearIcon("chevron.right", size = 14.dp, tint = PearTheme.colors.textSecondary)
        }
        DragLazyRow(
            Modifier.height(stripHeight(withNotes = notes.isNotEmpty())),
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(people, key = { it.id }) { CastCircle(it, notes[it.id]) { onPerson(it) } }
        }
    }
}

/**
 * Room for a portrait and two lines of each caption. The row is given it outright: sized by its visible items, it
 * would change height while it is dragged and move everything under it.
 */
@Composable
private fun stripHeight(withNotes: Boolean): Dp {
    val type = PearTheme.type
    return with(LocalDensity.current) {
        val lines = type.footnote.lineHeight.toDp() * 2 + type.caption.lineHeight.toDp() * 2
        val note = if (withNotes) type.caption2.lineHeight.toDp() * 2 + 4.dp else 0.dp
        PORTRAIT + 12.dp + lines + note
    }
}

/** Everyone, as a grid: over the preview, or as its own page when [fullPage]. */
@Composable
internal fun CastGridPage(
    item: MetaPreview,
    people: List<CastMember>,
    onBack: () -> Unit,
    onPerson: (CastMember) -> Unit,
    fullPage: Boolean = false,
) {
    val notes = rememberSeenNotes(item, people)
    // A page of its own scrolls on under the compact tab bar, so its last row needs room above it.
    val bottomInset = if (fullPage) LocalBottomInset.current else 0.dp
    PeekSubPage("Cast & Crew", onBack, fullPage) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(CIRCLE_WIDTH),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + bottomInset),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            gridItems(people, key = { it.id }) { person ->
                Box(contentAlignment = Alignment.TopCenter) { CastCircle(person, notes[person.id]) { onPerson(person) } }
            }
        }
    }
}

/**
 * A page opened from inside the preview. It is drawn over what was there, which stays composed, so going back finds
 * it as it was left. With [fullPage] it is a page on the navigation stack instead, on the page's own background.
 */
@Composable
internal fun PeekSubPage(title: String, onBack: () -> Unit, fullPage: Boolean = false, content: @Composable () -> Unit) {
    // Takes every click that misses a control, so none reaches the page underneath.
    val swallow = remember { MutableInteractionSource() }
    Column(
        Modifier.fillMaxSize().background(if (fullPage) PearTheme.colors.background else PearTheme.colors.surface)
            .clickable(interactionSource = swallow, indication = null) {},
    ) {
        Row(
            // In a narrow window the preview has the sheet's grabber across the top.
            Modifier.fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = if (fullPage || LocalWideLayout.current) 16.dp else 28.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PearCircleButton(onClick = onBack, symbol = "chevron.left")
            PearText(
                title,
                style = PearTheme.type.headline.weight(FontWeight.Bold),
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
    }
}

/** A round portrait, the name, the part or job, and where you've seen them before. */
@Composable
private fun CastCircle(person: CastMember, note: String?, onClick: () -> Unit) {
    val c = PearTheme.colors
    Column(
        Modifier.width(CIRCLE_WIDTH).discoverPress(onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Portrait(person.photo, PORTRAIT)
        PearText(
            person.name,
            style = PearTheme.type.footnote,
            maxLines = 2,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
        PearText(
            person.role,
            style = PearTheme.type.caption,
            color = c.textSecondary,
            maxLines = 2,
            textAlign = TextAlign.Center,
        )
        note?.let {
            PearText(
                it,
                style = PearTheme.type.caption2.weight(FontWeight.SemiBold),
                color = c.accent,
                maxLines = 2,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** A person's picture in a circle, or a figure where TMDB has none. [maxEdge] is the decode size in pixels. */
@Composable
internal fun Portrait(url: String?, size: Dp, maxEdge: Int = 320) {
    val c = PearTheme.colors
    Box(Modifier.size(size).clip(CircleShape).background(c.fill), contentAlignment = Alignment.Center) {
        if (url != null) {
            RemoteImage(url, Modifier.fillMaxSize(), maxEdge = maxEdge)
        } else {
            PearIcon("person.fill", size = size * 0.3f, tint = c.textSecondary)
        }
    }
}
