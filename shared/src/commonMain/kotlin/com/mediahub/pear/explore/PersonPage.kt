package com.mediahub.pear.explore

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mediahub.pear.meta.ArtworkRotation
import com.mediahub.pear.model.CastMember
import com.mediahub.pear.model.MetaPreview
import com.mediahub.pear.model.PersonProfile
import com.mediahub.pear.net.RemoteImage
import com.mediahub.pear.player.ui.PlayerInfoRules
import com.mediahub.pear.player.ui.PlayerSpinner
import com.mediahub.pear.shell.ContextMenuRequest
import com.mediahub.pear.shell.LocalAppEnv
import com.mediahub.pear.shell.LocalBottomInset
import com.mediahub.pear.shell.MenuAnchor
import com.mediahub.pear.shell.SegmentedControl
import com.mediahub.pear.shell.menuAnchor
import com.mediahub.pear.shell.titleMenuItems
import com.mediahub.pear.theme.PearText
import com.mediahub.pear.theme.PearTheme
import com.mediahub.pear.theme.weight
import com.mediahub.pear.todayIso
import com.mediahub.pear.nav.rememberZoomSource
import com.mediahub.pear.nav.zoomSource

/*
 * A person's page, inside Discover's preview or opened from a title's page (spec: `PersonView` in `CastViews.swift`).
 */

/** The filter's segments, each with the title type it keeps (null keeps everything). */
private val TYPES = listOf("All" to null, "Movies" to "movie", "Shows" to "series")

/** Who they are, then their credits as posters. [onTitle] previews one; [onWatch] goes to its page. */
@Composable
internal fun PersonPage(
    person: CastMember,
    onBack: () -> Unit,
    onTitle: (MetaPreview) -> Unit,
    onWatch: (MetaPreview) -> Unit,
    fullPage: Boolean = false,
) {
    val data = LocalAppEnv.current.data
    var profile by remember { mutableStateOf<PersonProfile?>(null) }
    var works by remember { mutableStateOf<List<PersonProfile.Work>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var type by remember { mutableStateOf(0) }
    var expanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val found = data.meta.tmdb.person(person.id)
        val all = found?.works.orEmpty()
        val allowed = data.classifier.filter(all.map { it.item }, data.content.rules).mapTo(HashSet()) { it.id }
        works = all.filter { it.id in allowed }
        profile = found
        loading = false
    }

    val shown = remember(works, type) {
        val wanted = TYPES[type].second
        if (wanted == null) works else works.filter { it.item.type == wanted }
    }

    // A page of its own scrolls on under the compact tab bar, so its last row needs room above it.
    val bottomInset = if (fullPage) LocalBottomInset.current else 0.dp
    PeekSubPage(person.name, onBack, fullPage) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(100.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + bottomInset),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Portrait(profile?.photo ?: person.photo, 160.dp, maxEdge = 480)
                    PearText(
                        person.name,
                        style = PearTheme.type.title.weight(FontWeight.Bold),
                        textAlign = TextAlign.Center,
                    )
                    val p = profile
                    if (p != null) {
                        PearText(
                            facts(p),
                            style = PearTheme.type.footnote,
                            color = PearTheme.colors.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                        p.biography?.takeIf { it.isNotEmpty() }?.let { bio ->
                            PearText(
                                bio,
                                style = PearTheme.type.subheadline,
                                maxLines = if (expanded) Int.MAX_VALUE else 4,
                                modifier = Modifier.fillMaxWidth()
                                    .discoverPress({ expanded = !expanded }, pressedScale = 1f)
                                    .animateContentSize(),
                            )
                        }
                        SegmentedControl(TYPES.map { it.first }, type, onSelect = { type = it })
                    } else if (loading) {
                        PlayerSpinner(Modifier.padding(24.dp))
                    } else {
                        PearText("Couldn’t load this profile.", color = PearTheme.colors.textSecondary)
                    }
                }
            }
            items(shown, key = { it.id }) { work -> WorkPoster(work, onTitle, onWatch) }
        }
    }
}

/** A poster, the title, then "year, part". */
@Composable
private fun WorkPoster(work: PersonProfile.Work, onTitle: (MetaPreview) -> Unit, onWatch: (MetaPreview) -> Unit) {
    val env = LocalAppEnv.current
    val c = PearTheme.colors
    val anchor = remember { MenuAnchor() }
    val zoom = rememberZoomSource(work.item.id, 12.dp)
    Column(
        Modifier.menuAnchor(anchor).discoverPress(
            onClick = { zoom.open { onTitle(work.item) } },
            onMenu = {
                val items = titleMenuItems(env, work.item, onDetails = { onWatch(work.item) })
                env.shell.openContextMenu(ContextMenuRequest(anchor.rect(), items))
            },
        ),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).zoomSource(zoom).clip(RoundedCornerShape(12.dp)).background(c.fill)) {
            RemoteImage(ArtworkRotation.poster(work.item, 0), Modifier.fillMaxSize(), maxEdge = 400)
        }
        PearText(work.item.name, style = PearTheme.type.caption.weight(FontWeight.SemiBold), maxLines = 1)
        PearText(
            listOf(work.date.take(4), work.role).filter { it.isNotEmpty() }.joinToString(", "),
            style = PearTheme.type.caption2,
            color = c.textSecondary,
            maxLines = 1,
        )
    }
}

/** Department, birth (and death) with the age, and birthplace, one to a line. */
private fun facts(p: PersonProfile): String {
    val lines = listOfNotNull(p.department).toMutableList()
    val born = p.birthday
    val bornText = PlayerInfoRules.longDate(born)
    if (born != null && bornText != null) {
        val died = p.deathday
        val diedText = PlayerInfoRules.longDate(died)
        val age = yearsBetween(born, if (died != null && diedText != null) died else todayIso())
        if (diedText == null) {
            lines.add("Born $bornText (age $age)")
        } else {
            lines.add("Born $bornText")
            lines.add("Died $diedText (age $age)")
        }
    }
    p.birthplace?.let { lines.add(it) }
    return lines.joinToString("\n")
}

/** Whole years from one `yyyy-MM-dd` date to a later one. */
private fun yearsBetween(from: String, to: String): Int {
    val years = to.take(4).toInt() - from.take(4).toInt()
    // "MM-dd" compares as text: a birthday still to come this year takes one off.
    return if (to.drop(5) < from.drop(5)) years - 1 else years
}
