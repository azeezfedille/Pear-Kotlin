package com.mediahub.pear.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.mediahub.pear.data.PrefKeys
import com.mediahub.pear.model.Addon
import com.mediahub.pear.model.QualityFilter
import com.mediahub.pear.model.QualityPrefs
import com.mediahub.pear.model.StreamItem
import com.mediahub.pear.model.StreamResolution
import com.mediahub.pear.shell.LocalAppEnv
import com.mediahub.pear.shell.rememberPref
import com.mediahub.pear.theme.PearIcon
import com.mediahub.pear.theme.PearRadii
import com.mediahub.pear.theme.PearText
import com.mediahub.pear.theme.PearTheme
import com.mediahub.pear.theme.weight

/*
 * The quality filter of a sources list (`QualityFilterButton` and its window in SourceFilter.swift).
 */

/** The saved filter, followed wherever it is changed from, and the way to change it. */
@Composable
internal fun rememberQualityFilter(): Pair<QualityFilter, (QualityFilter) -> Unit> {
    val prefs = LocalAppEnv.current.data.prefs
    val filter = rememberPref(prefs, PrefKeys.SOURCES_QUALITY) { QualityPrefs.filter(it) }
    return filter to { QualityPrefs.save(prefs, it) }
}

/** The button and, under it, its own small window, which stays open while several choices are made. */
@Composable
internal fun QualityFilterMenu(
    /** The sources the counts are taken from: what the add-on filter left. */
    groups: List<Pair<Addon, List<StreamItem>>>,
    modifier: Modifier = Modifier,
) {
    val (filter, onChange) = rememberQualityFilter()
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        QualityFilterButton(filter, onClick = { open = !open })
        if (open) {
            val gap = with(LocalDensity.current) { 6.dp.roundToPx() }
            val position = remember(gap) { BelowAnchorEnd(gap) }
            Popup(
                popupPositionProvider = position,
                onDismissRequest = { open = false },
                properties = PopupProperties(focusable = true),
            ) {
                QualityFilterPanel(groups, filter, onChange)
            }
        }
    }
}

/** Under the button with their right edges level, above it when there is no room below, and always inside the window. */
private class BelowAnchorEnd(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
        val maxY = (windowSize.height - popupContentSize.height).coerceAtLeast(0)
        val x = (anchorBounds.right - popupContentSize.width).coerceIn(0, maxX)
        val below = anchorBounds.bottom + gap
        val y = if (below <= maxY) below else (anchorBounds.top - popupContentSize.height - gap).coerceIn(0, maxY)
        return IntOffset(x, y)
    }
}

/** "4K, 1080p · HDR"; more than two sizes are counted instead of listed. */
private fun qualityLabel(filter: QualityFilter): String {
    val chosen = StreamResolution.entries.filter { it in filter.resolutions }
    val sizes = when {
        chosen.size > 2 -> "${chosen.size} sizes"
        chosen.isNotEmpty() -> chosen.joinToString(", ") { it.title }
        else -> null
    }
    val parts = listOfNotNull(sizes, "HDR".takeIf { filter.hdrOnly })
    return if (parts.isEmpty()) "Quality" else parts.joinToString(" · ")
}

@Composable
internal fun QualityFilterButton(filter: QualityFilter, onClick: () -> Unit, modifier: Modifier = Modifier, onDark: Boolean = false) {
    val c = PearTheme.colors
    val primary = if (onDark) Color.White else c.textPrimary
    val idle = if (onDark) Color.White.copy(alpha = 0.14f) else c.fill
    val active = if (onDark) Color.White.copy(alpha = 0.28f) else c.fillStrong
    Row(
        modifier.widthIn(max = 160.dp)
            .clip(RoundedCornerShape(PearRadii.pill))
            .background(if (filter.isActive) active else idle)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClickLabel = "Quality filter", onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PearIcon("slider.horizontal.3", size = 12.dp, tint = primary)
        PearText(qualityLabel(filter), style = PearTheme.type.footnote.weight(FontWeight.SemiBold), color = primary, maxLines = 1)
    }
}

/**
 * The window itself: sizes as small tiles with how many sources each has, and an HDR switch. [onDark] is for the
 * player, which is dark whatever the app's theme is.
 */
@Composable
internal fun QualityFilterPanel(
    groups: List<Pair<Addon, List<StreamItem>>>,
    filter: QualityFilter,
    onChange: (QualityFilter) -> Unit,
    onDark: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val c = PearTheme.colors
    val primary = if (onDark) Color.White else c.textPrimary
    val secondary = if (onDark) Color.White.copy(alpha = 0.65f) else c.textSecondary
    val all = groups.flatMap { it.second }
    // Each tile counts what it would show with the HDR switch as it is now.
    val pool = if (filter.hdrOnly) all.filter { it.traits.hdr } else all
    val counts = pool.groupingBy { it.traits.resolution }.eachCount()
    val present = all.mapTo(HashSet()) { it.traits.resolution }
    val offered = StreamResolution.entries.filter { it in present || it in filter.resolutions }
    val hdrCount = all.count { it.traits.hdr && (filter.resolutions.isEmpty() || it.traits.resolution in filter.resolutions) }
    val shown = all.count { filter.matches(it) }

    val shape = RoundedCornerShape(PearRadii.card)
    Column(
        modifier.width(280.dp)
            .clip(shape)
            .background(if (onDark) Color(0xFF1C1C1E) else c.surface)
            .border(1.dp, if (onDark) Color.White.copy(alpha = 0.14f) else c.hairline, shape)
            // Scrolls only when the window is too short for it (a phone held sideways with large text).
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                PearText("Quality", style = PearTheme.type.headline, color = primary)
                PearText(
                    if (filter.isActive) "Showing $shown of ${all.size}" else "${all.size} source${if (all.size == 1) "" else "s"}",
                    style = PearTheme.type.caption,
                    color = secondary,
                )
            }
            if (filter.isActive) {
                PearText(
                    "Reset",
                    style = PearTheme.type.footnote.weight(FontWeight.SemiBold),
                    color = c.accent,
                    modifier = Modifier.pointerHoverIcon(PointerIcon.Hand).clickable { onChange(QualityFilter()) },
                )
            }
        }

        // "All" first (null), then the sizes there are, three to a line.
        val tiles: List<StreamResolution?> = listOf<StreamResolution?>(null) + offered
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            tiles.chunked(3).forEach { line ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    line.forEach { r ->
                        if (r == null) {
                            QualityTile("All", pool.size, filter.resolutions.isEmpty(), primary, onDark, Modifier.weight(1f)) {
                                onChange(filter.copy(resolutions = emptySet()))
                            }
                        } else {
                            val on = r in filter.resolutions
                            val title = if (r == StreamResolution.Unlabelled) "Other" else r.title
                            QualityTile(title, counts[r] ?: 0, on, primary, onDark, Modifier.weight(1f)) {
                                onChange(filter.copy(resolutions = if (on) filter.resolutions - r else filter.resolutions + r))
                            }
                        }
                    }
                    repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        QualityTile("HDR / Dolby Vision only", hdrCount, filter.hdrOnly, primary, onDark, Modifier.fillMaxWidth()) {
            onChange(filter.copy(hdrOnly = !filter.hdrOnly))
        }
    }
}

/** Shown in place of the list when there are sources but the filter hides every one of them. */
@Composable
internal fun QualityHidesAll(hidden: Int, onClear: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PearText("No matching sources", style = PearTheme.type.headline)
        PearText(
            if (hidden == 1) "The quality filter hides the only source." else "The quality filter hides all $hidden sources.",
            style = PearTheme.type.footnote,
            color = PearTheme.colors.textSecondary,
        )
        PearText(
            "Clear filter",
            style = PearTheme.type.footnote.weight(FontWeight.SemiBold),
            color = PearTheme.colors.accent,
            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand).clickable(onClick = onClear),
        )
    }
}

/** One choice. A choice with nothing behind it is dimmed, but can still be switched off. */
@Composable
private fun QualityTile(
    title: String,
    count: Int,
    on: Boolean,
    primary: Color,
    onDark: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val c = PearTheme.colors
    val enabled = on || count > 0
    val text = if (on) c.onAccent else primary
    val idle = if (onDark) Color.White.copy(alpha = 0.12f) else c.fill
    Row(
        modifier.alpha(if (enabled) 1f else 0.4f)
            .heightIn(min = 34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (on) c.accent else idle)
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PearText(title, style = PearTheme.type.footnote.weight(FontWeight.SemiBold), color = text, maxLines = 1)
        PearText("$count", style = PearTheme.type.caption2, color = text.copy(alpha = 0.65f), maxLines = 1)
    }
}
