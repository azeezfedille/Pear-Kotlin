package com.mediahub.pear.explore

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.mediahub.pear.data.ContentCategory
import com.mediahub.pear.data.hidesGenre
import com.mediahub.pear.data.hidesLanguage
import com.mediahub.pear.glass.FlatSheet
import com.mediahub.pear.glass.rememberSheetDrag
import com.mediahub.pear.model.DiscoverFilter
import com.mediahub.pear.model.DiscoverSort
import com.mediahub.pear.model.StreamingProvider
import com.mediahub.pear.model.SubLanguages
import com.mediahub.pear.net.RemoteImage
import com.mediahub.pear.player.ui.PlayerSpinner
import com.mediahub.pear.shell.ContextMenuItem
import com.mediahub.pear.shell.ContextMenuRequest
import com.mediahub.pear.shell.DragLazyRow
import com.mediahub.pear.shell.LocalAppEnv
import com.mediahub.pear.shell.LocalWideLayout
import com.mediahub.pear.shell.MenuAnchor
import com.mediahub.pear.shell.PearCapsuleButton
import com.mediahub.pear.shell.PearSwitch
import com.mediahub.pear.shell.SettingsDivider
import com.mediahub.pear.shell.SettingsRow
import com.mediahub.pear.shell.menuAnchor
import com.mediahub.pear.theme.PearIcon
import com.mediahub.pear.theme.PearRadii
import com.mediahub.pear.theme.PearText
import com.mediahub.pear.theme.PearTheme
import com.mediahub.pear.theme.PearTransitions
import com.mediahub.pear.theme.weight

/** Streaming availability is per country in TMDB, with no worldwide choice: the US list is used for everyone. */
private const val REGION = "US"

private val VIBES = listOf(
    "heist", "time travel", "revenge", "survival", "dystopia", "coming of age", "serial killer",
    "based on true story", "small town", "space", "martial arts", "friendship",
)

private val LANGUAGES = listOf("en", "ar", "fr", "es", "de", "it", "ja", "ko", "hi", "tr")

/** What the streaming list is showing. [services] is null when the request failed. */
private class Services(val services: List<StreamingProvider>?)

/**
 * The full set of Discover filters (spec: `DiscoverFilterSheet` in `DiscoverSheets.swift`): a centred panel on a wide
 * window, a bottom sheet that drags on a narrow one. The shell draws it over the app. Every change applies at once.
 */
@Composable
fun AnimatedVisibilityScope.DiscoverFilterOverlay(onDismiss: () -> Unit) {
    val wide = LocalWideLayout.current
    val outside = remember { MutableInteractionSource() }
    val swallow = remember { MutableInteractionSource() }
    val drag = if (wide) null else rememberSheetDrag(expandable = false, onDismiss = onDismiss)

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
            .clickable(interactionSource = outside, indication = null, onClick = onDismiss),
        contentAlignment = if (wide) Alignment.Center else Alignment.BottomCenter,
    ) {
        val size = if (wide) {
            Modifier.padding(24.dp).widthIn(max = 560.dp).fillMaxWidth().heightIn(max = 760.dp)
        } else {
            Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(max = maxHeight * 0.92f)
        }
        FlatSheet(
            modifier = size
                .animateEnterExit(
                    enter = if (wide) PearTransitions.dialogIn else PearTransitions.sheetIn,
                    exit = if (wide) PearTransitions.dialogOut else PearTransitions.sheetOut,
                )
                .clickable(interactionSource = swallow, indication = null) {},
            floating = wide,
            drag = drag,
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PearText("Filters", style = PearTheme.type.title3.weight(FontWeight.Bold))
                PearCapsuleButton(label = "Done", onClick = onDismiss)
            }
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Genres()
                Streaming()
                Vibes()
                Options()
                KeepMix(onDismiss)
            }
        }
    }
}

@Composable
private fun Genres() {
    val env = LocalAppEnv.current
    val model = env.discover
    val rules = env.data.content.rules
    val filter = model.filter

    FilterSection("Genres: tap to include, again to exclude") {
        ChipGrid(
            model.genres.filter { !rules.hidesGenre(it.id) }.map { genre ->
                FilterChip(genre.name, on = genre.id in filter.genres, out = genre.id in filter.excluded.orEmpty()) {
                    model.filter = model.filter.cycleGenre(genre.id)
                }
            },
        )
    }
}

@Composable
private fun Streaming() {
    val env = LocalAppEnv.current
    val model = env.discover
    val c = PearTheme.colors
    val kind = model.filter.kind
    var loaded by remember(kind) { mutableStateOf<Services?>(null) }
    LaunchedEffect(kind) { loaded = Services(env.data.meta.tmdb.providers(kind, REGION)) }

    FilterSection("Streaming on", footer = "US services and availability. Data from JustWatch.") {
        val services = loaded?.services
        when {
            loaded == null -> PlayerSpinner(Modifier.padding(16.dp), diameter = 24.dp)
            services.isNullOrEmpty() -> PearText(
                if (services == null) "Couldn’t load services." else "No services listed.",
                style = PearTheme.type.subheadline,
                color = c.textSecondary,
            )
            else -> DragLazyRow(Modifier.height(64.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(services, key = { it.id }) { service ->
                    val filter = model.filter
                    val on = filter.region == REGION && service.id in filter.providers.orEmpty()
                    Box(
                        Modifier
                            .discoverPress({ model.filter = model.filter.toggleProvider(service.id, REGION) })
                            .border(3.dp, if (on) c.accent else Color.Transparent, RoundedCornerShape(15.dp))
                            .padding(3.dp),
                    ) {
                        RemoteImage(
                            service.logo,
                            Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)),
                            contentDescription = service.name,
                            maxEdge = 160,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Vibes() {
    val model = LocalAppEnv.current.discover
    val chosen = model.filter.vibes.orEmpty()
    FilterSection("Vibes") {
        ChipGrid(
            VIBES.map { vibe ->
                val title = vibe.split(" ").joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
                FilterChip(title, on = vibe in chosen) { model.filter = model.filter.toggleVibe(vibe) }
            },
        )
    }
}

/** The switches and the one-of-many choices. */
@Composable
private fun Options() {
    val env = LocalAppEnv.current
    val model = env.discover
    val rules = env.data.content.rules
    val filter = model.filter
    val gems = filter.gems == true

    val languages = buildList {
        add("" to "Any")
        // Follows the content settings. A current choice stays listed so the row can show it.
        if (ContentCategory.European !in rules.hiddenCategories || filter.language == DiscoverFilter.EUROPE) {
            add(DiscoverFilter.EUROPE to "European (non-English)")
        }
        LANGUAGES.filter { !rules.hidesLanguage(it) || it == filter.language }.forEach { code ->
            add(code to (SubLanguages.all.firstOrNull { it.code == code }?.name ?: code))
        }
    }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(PearRadii.lg)).background(PearTheme.colors.fillSubtle)
            .padding(vertical = 4.dp),
    ) {
        SettingsRow("Hide watched") { PearSwitch(model.hideWatched, { model.changeHideWatched(it) }) }
        SettingsDivider()
        SettingsRow("Hidden gems only") { PearSwitch(gems, { model.filter = model.filter.toggleGems() }) }
        SettingsDivider()
        ChoiceRow("Sort by", filter.sort, DiscoverSort.entries.map { it.label to it.label }, enabled = !gems) {
            model.filter = model.filter.copy(sort = it)
        }
        SettingsDivider()
        ChoiceRow("Era", filter.decade, listOf(0 to "Any") + (2020 downTo 1950 step 10).map { it to "${it}s" }) {
            model.filter = model.filter.copy(decade = it)
        }
        SettingsDivider()
        ChoiceRow("Minimum score", filter.minRating, listOf(0 to "Any") + (5..8).map { it to "$it+" }) {
            model.filter = model.filter.copy(minRating = it)
        }
        SettingsDivider()
        ChoiceRow(
            "Time you have",
            filter.maxMinutes,
            listOf(0 to "Any") + listOf(30, 60, 90, 120, 150).map { it to "Under $it min" },
        ) { model.filter = model.filter.copy(maxMinutes = it) }
        SettingsDivider()
        ChoiceRow("Language", filter.language, languages) { model.filter = model.filter.copy(language = it) }
    }
}

/** A row showing the current choice; clicking it opens the others beside the value. */
@Composable
private fun <T> ChoiceRow(
    title: String,
    value: T,
    options: List<Pair<T, String>>,
    enabled: Boolean = true,
    onPick: (T) -> Unit,
) {
    val env = LocalAppEnv.current
    val c = PearTheme.colors
    val anchor = remember { MenuAnchor() }
    val open: () -> Unit = {
        val items = options.map { (option, label) -> ContextMenuItem(label, checked = option == value) { onPick(option) } }
        env.shell.openContextMenu(ContextMenuRequest(anchor.rect(), items))
    }
    SettingsRow(
        title,
        modifier = Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.4f },
        onClick = if (enabled) open else null,
    ) {
        Row(
            Modifier.menuAnchor(anchor),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PearText(
                options.firstOrNull { it.first == value }?.second.orEmpty(),
                style = PearTheme.type.subheadline,
                color = c.textSecondary,
                maxLines = 1,
            )
            PearIcon("chevron.up.chevron.down", size = 12.dp, tint = c.textSecondary)
        }
    }
}

/** Saves the current filter under a name, as a chip on the page. The same name replaces the old one. */
@Composable
private fun KeepMix(onSaved: () -> Unit) {
    val model = LocalAppEnv.current.discover
    val c = PearTheme.colors
    var name by remember { mutableStateOf("") }
    val save: () -> Unit = {
        if (name.isNotEmpty()) {
            model.saveMix(name)
            onSaved()
        }
    }

    FilterSection("Keep this mix") {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(PearRadii.md)).background(c.fill)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            if (name.isEmpty()) PearText("Name it", color = c.textSecondary)
            BasicTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                textStyle = PearTheme.type.body.copy(color = c.textPrimary),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        PearCapsuleButton(
            label = "Save filter",
            onClick = save,
            modifier = Modifier.graphicsLayer { alpha = if (name.isEmpty()) 0.4f else 1f },
        )
    }
}

@Composable
private fun FilterSection(title: String, footer: String? = null, content: @Composable () -> Unit) {
    val c = PearTheme.colors
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PearText(title, style = PearTheme.type.footnote.weight(FontWeight.SemiBold), color = c.textSecondary)
        content()
        footer?.let { PearText(it, style = PearTheme.type.caption, color = c.textTertiary) }
    }
}

/** [on] is included; [out] is excluded, shown struck through in red. */
private class FilterChip(val title: String, val on: Boolean, val out: Boolean = false, val tap: () -> Unit)

/** Chips in equal columns, as many as fit at 105 dp or wider. */
@Composable
private fun ChipGrid(chips: List<FilterChip>) {
    val c = PearTheme.colors
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = ((maxWidth + 8.dp) / (105.dp + 8.dp)).toInt().coerceAtLeast(1)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            chips.chunked(columns).forEach { line ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEach { chip ->
                        val fill = when {
                            chip.on -> c.accent
                            chip.out -> c.red.copy(alpha = 0.3f)
                            else -> c.fill
                        }
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(percent = 50)).background(fill)
                                .pointerHoverIcon(PointerIcon.Hand).clickable(onClick = chip.tap)
                                .padding(horizontal = 8.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            val style = PearTheme.type.footnote.weight(FontWeight.SemiBold)
                            PearText(
                                chip.title,
                                style = if (chip.out) style.copy(textDecoration = TextDecoration.LineThrough) else style,
                                color = if (chip.on) c.onAccent else c.textPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                    repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
