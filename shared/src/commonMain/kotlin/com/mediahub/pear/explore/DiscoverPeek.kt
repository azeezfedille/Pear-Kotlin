package com.mediahub.pear.explore

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mediahub.pear.detail.RatingLogo
import com.mediahub.pear.glass.SheetDragState
import com.mediahub.pear.glass.rememberSheetDrag
import com.mediahub.pear.glass.sheetHandleDrag
import com.mediahub.pear.history.addToActiveLibrary
import com.mediahub.pear.history.isInActiveLibrary
import com.mediahub.pear.history.removeFromActiveLibrary
import com.mediahub.pear.meta.ArtworkRotation
import com.mediahub.pear.meta.MdbRating
import com.mediahub.pear.meta.ReviewQuote
import com.mediahub.pear.model.CastMember
import com.mediahub.pear.model.MetaPreview
import com.mediahub.pear.model.TmdbDetails
import com.mediahub.pear.model.TmdbReview
import com.mediahub.pear.model.Video
import com.mediahub.pear.net.RemoteImage
import com.mediahub.pear.openUrl
import com.mediahub.pear.shell.DiscoverPeekPage
import com.mediahub.pear.shell.DiscoverPeekRequest
import com.mediahub.pear.shell.DragLazyRow
import com.mediahub.pear.shell.LocalAppEnv
import com.mediahub.pear.shell.LocalWideLayout
import com.mediahub.pear.shell.PearButtonStyle
import com.mediahub.pear.shell.PearCapsuleButton
import com.mediahub.pear.shell.PearCircleButton
import com.mediahub.pear.shell.PlatformCaps
import com.mediahub.pear.shell.dragHorizontalScroll
import com.mediahub.pear.theme.PearIcon
import com.mediahub.pear.theme.PearRadii
import com.mediahub.pear.theme.PearText
import com.mediahub.pear.theme.PearTheme
import com.mediahub.pear.theme.PearTransitions
import com.mediahub.pear.theme.weight
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import com.mediahub.pear.nav.HideZoomSource
import com.mediahub.pear.nav.InputBlocker
import com.mediahub.pear.nav.PosterZoom
import com.mediahub.pear.nav.zoomFrom
import com.mediahub.pear.theme.PearMotion
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateListOf

private val PANEL_WIDTH = 560.dp
private val PANEL_MIN_HEIGHT = 640.dp
private val PANEL_MAX_HEIGHT = 860.dp

/** What each source's score is multiplied by to be out of 100. */
private val CRITIC_SCALE = mapOf("Rotten Tomatoes" to 1.0, "Metacritic" to 1.0)
private val AUDIENCE_SCALE = mapOf("IMDb" to 10.0, "RT Audience" to 1.0, "Letterboxd" to 20.0, "Trakt" to 1.0)

private val LINKS = Regex("https?://\\S+")
private const val MIN_REVIEW_LENGTH = 80
private const val MAX_VIEWER_REVIEWS = 8

/**
 * A title at a glance (spec: `DiscoverPeek` in `DiscoverSheets.swift`): backdrop, actions, critics against audience,
 * synopsis, cast and written reviews. A centred panel on a wide window, a full-height sheet on a narrow one. The shell
 * draws it over the app. [scope] must outlive the sheet, so a library write is not cancelled by closing it.
 */
@Composable
fun AnimatedVisibilityScope.DiscoverPeekOverlay(
    request: DiscoverPeekRequest,
    scope: CoroutineScope,
    onDismiss: () -> Unit,
) {
    val c = PearTheme.colors
    val wide = LocalWideLayout.current
    val outside = remember { MutableInteractionSource() }
    val swallow = remember { MutableInteractionSource() }
    val drag = if (wide) null else rememberSheetDrag(expandable = false, onDismiss = onDismiss)

    val zoom = request.zoom
    // 0 on the card, 1 open. AnimatedVisibility keeps the preview until this has run back.
    val zoomed = transition.animateFloat(
        transitionSpec = { if (request.zoom != null) PearMotion.zoomSpec() else tween(PearMotion.FAST) },
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    if (zoom != null) HideZoomSource(zoom)

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .drawBehind { drawRect(Color.Black.copy(alpha = 0.45f * if (request.zoom != null) zoomed.value else 1f)) }
            .clickable(interactionSource = outside, indication = null, onClick = onDismiss),
        contentAlignment = if (wide) Alignment.Center else Alignment.BottomCenter,
    ) {
        val size = if (wide) {
            val room = (maxHeight - 48.dp).coerceAtLeast(0.dp)
            Modifier.padding(24.dp).widthIn(max = PANEL_WIDTH).fillMaxWidth()
                .height(minOf(maxOf(PANEL_MIN_HEIGHT, maxHeight * 0.86f), PANEL_MAX_HEIGHT, room))
        } else {
            Modifier.widthIn(max = 640.dp).fillMaxWidth().height((maxHeight - 24.dp).coerceAtLeast(0.dp))
        }
        val shape = if (wide) {
            RoundedCornerShape(PearRadii.sheet)
        } else {
            RoundedCornerShape(topStart = PearRadii.sheet, topEnd = PearRadii.sheet, bottomStart = 0.dp, bottomEnd = 0.dp)
        }
        val motion = if (zoom != null) {
            Modifier.zoomFrom(zoom, offsetY = { drag?.visualOffset ?: 0f }) { zoomed.value }
                .then(if (drag != null && PlatformCaps.isTouchFirst) Modifier.nestedScroll(drag.nestedConnection) else Modifier)
        } else {
            Modifier.animateEnterExit(
                enter = if (wide) PearTransitions.dialogIn else PearTransitions.sheetIn,
                exit = if (wide) PearTransitions.dialogOut else PearTransitions.sheetOut,
            ).then(if (drag != null) Modifier.pulledBy(drag) else Modifier)
        }
        Box(
            size
                .then(motion)
                .clickable(interactionSource = swallow, indication = null) {}
                .clip(shape)
                .background(c.surface),
        ) {
            val watch: (MetaPreview) -> Unit = { request.zoom = null; onDismiss(); request.onOpen(it) }
            // Another title starts from a blank sheet.
            key(request.item.id) { PeekPage(request.item, request, scope, onWatch = { watch(request.item) }) }
            // Pages opened from the preview, over it. Those underneath stay composed, so Back finds them as left.
            OpenedPages(request, scope, watch)
            if (drag != null) Grabber(drag)
        }
    }
}

/**
 * Moves the sheet with its drag. Only a touch screen lets the page's own scrolling pull the sheet: on a desktop the
 * mouse wheel would drag it down at the top of the page and leave it there.
 */
private fun Modifier.pulledBy(drag: SheetDragState): Modifier {
    val moved = graphicsLayer { translationY = drag.visualOffset }
    return if (PlatformCaps.isTouchFirst) moved.nestedScroll(drag.nestedConnection) else moved
}

@Composable
private fun BoxScope.Grabber(drag: SheetDragState) {
    Box(
        Modifier.align(Alignment.TopCenter).fillMaxWidth().height(24.dp).sheetHandleDrag(drag),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(width = 36.dp, height = 5.dp).clip(RoundedCornerShape(percent = 50))
                .background(PearTheme.colors.textTertiary),
        )
    }
}

/** The pages opened from the preview. One that zoomed out of a poster stays until it has zoomed back into it. */
@Composable
private fun OpenedPages(request: DiscoverPeekRequest, scope: CoroutineScope, onWatch: (MetaPreview) -> Unit) {
    val drawn = remember { mutableStateListOf<DiscoverPeekPage>() }
    val live = request.pages.toList()
    val leaving = drawn.filter { it !in live && (it as? DiscoverPeekPage.Title)?.zoom != null }
    SideEffect {
        for (page in live) if (page !in drawn) drawn.add(page)
        drawn.removeAll { it !in live && (it as? DiscoverPeekPage.Title)?.zoom == null }
    }
    for (page in live + leaving) {
        key(page) {
            val zoom = (page as? DiscoverPeekPage.Title)?.zoom
            if (zoom == null) {
                OpenedPage(page, request, scope, onWatch)
            } else {
                val gone = page !in live
                val progress = remember { Animatable(0f) }
                LaunchedEffect(gone) {
                    progress.animateTo(if (gone) 0f else 1f, PearMotion.zoomSpec())
                    if (gone) drawn.remove(page)
                }
                HideZoomSource(zoom)
                Box(Modifier.fillMaxSize().zoomFrom(zoom) { progress.value }) {
                    OpenedPage(page, request, scope, onWatch)
                    if (gone) InputBlocker(Modifier.matchParentSize())
                }
            }
        }
    }
}

/** One page opened from inside the preview. */
@Composable
private fun OpenedPage(
    page: DiscoverPeekPage,
    request: DiscoverPeekRequest,
    scope: CoroutineScope,
    onWatch: (MetaPreview) -> Unit,
) {
    val shell = LocalAppEnv.current.shell
    val back = { shell.backInDiscoverPeek() }
    val openPerson: (CastMember) -> Unit = { request.pages.add(DiscoverPeekPage.Person(it)) }
    when (page) {
        is DiscoverPeekPage.Cast -> CastGridPage(page.item, page.people, onBack = back, onPerson = openPerson)
        is DiscoverPeekPage.Person -> PersonPage(
            person = page.person,
            onBack = back,
            onTitle = { title -> request.pages.add(DiscoverPeekPage.Title(title).also { it.zoom = PosterZoom.take() }) },
            onWatch = onWatch,
        )
        is DiscoverPeekPage.Title -> {
            // Opaque, and takes every click that misses a control, so none reaches the page underneath.
            val swallow = remember { MutableInteractionSource() }
            Box(
                Modifier.fillMaxSize().background(PearTheme.colors.surface)
                    .clickable(interactionSource = swallow, indication = null) {},
            ) {
                PeekPage(page.item, request, scope, onWatch = { onWatch(page.item) })
                Box(Modifier.padding(start = 16.dp, top = if (LocalWideLayout.current) 16.dp else 28.dp)) {
                    PearCircleButton(onClick = back, symbol = "chevron.left")
                }
            }
        }
    }
}

/** Everything about one title: [request]'s own, or one opened from inside it. */
@Composable
private fun PeekPage(
    item: MetaPreview,
    request: DiscoverPeekRequest,
    scope: CoroutineScope,
    onWatch: () -> Unit,
) {
    val env = LocalAppEnv.current

    var details by remember { mutableStateOf<TmdbDetails?>(null) }
    var written by remember { mutableStateOf<List<TmdbReview>>(emptyList()) }
    var trailer by remember { mutableStateOf<Video?>(null) }
    var imdbId by remember { mutableStateOf(item.id.takeIf { it.startsWith("tt") }) }
    var scores by remember { mutableStateOf<List<MdbRating>>(emptyList()) }
    var critics by remember { mutableStateOf<List<ReviewQuote>>(emptyList()) }
    var imdbViewers by remember { mutableStateOf<List<ReviewQuote>>(emptyList()) }
    var people by remember { mutableStateOf<List<CastMember>>(emptyList()) }
    var expanded by remember { mutableStateOf<Set<String>>(emptySet()) }
    val toggle: (String) -> Unit = { expanded = if (it in expanded) expanded - it else expanded + it }

    // Details, reviews and video together, then the IMDb id, then what is looked up by it. Each call comes back
    // empty when it fails, and the section it fills stays hidden.
    LaunchedEffect(Unit) {
        val tmdb = env.data.meta.tmdb
        coroutineScope {
            val d = async { tmdb.cachedDetails(item.id, item.type) }
            val r = async { tmdb.reviews(item.id, item.type) }
            val v = async { tmdb.videos(item.id, item.type) }
            details = d.await()
            written = r.await()
            trailer = v.await().firstOrNull()
        }
        val imdb = imdbId
            ?: tmdb.tmdbIdentifier(item.id, item.type)?.let { tmdb.imdbId(it, item.type) }
            ?: return@LaunchedEffect
        imdbId = imdb
        coroutineScope {
            val s = async { env.data.meta.mdblist.ratings(imdb, item.type) }
            val cr = async { env.data.meta.imdbReviews.critics(imdb) }
            val vw = async { env.data.meta.imdbReviews.viewers(imdb) }
            scores = s.await()
            critics = cr.await()
            imdbViewers = vw.await()
        }
    }

    // On its own, so the cast shows as soon as it arrives.
    LaunchedEffect(Unit) { people = env.data.meta.tmdb.castAndCrew(item.id, item.type).orEmpty() }
    val notes = rememberSeenNotes(item, people)

    // TMDB's written reviews first, then IMDb's featured ones: many titles (shows especially) have few on TMDB.
    val viewers = remember(written, imdbViewers) { viewerQuotes(written, imdbViewers) }
    val saved = env.data.isInActiveLibrary(item.id, imdbId)

    Box(Modifier.fillMaxSize()) {
        AmbientPoster({ ArtworkRotation.poster(item, 0) }, Modifier.fillMaxSize())

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val quoteWidth = minOf(maxWidth * 0.82f, 380.dp)
            Column(
                Modifier.fillMaxWidth().fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Backdrop(item)
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Heading(item, details)
                    Actions(
                        onWatch = onWatch,
                        trailer = trailer,
                        saved = saved,
                        onToggleSaved = {
                            val imdb = imdbId
                            scope.launch {
                                if (saved) env.data.removeFromActiveLibrary(item, imdb)
                                else env.data.addToActiveLibrary(item, imdb)
                            }
                        },
                    )
                    Verdict(scores)
                    About(
                        tagline = details?.tagline,
                        overview = details?.overview?.takeIf { it.isNotEmpty() } ?: item.description.orEmpty(),
                        expanded = "overview" in expanded,
                        onToggle = { toggle("overview") },
                    )
                }
                CastSection(
                    people,
                    notes,
                    onAll = { request.pages.add(DiscoverPeekPage.Cast(item, people)) },
                    onPerson = { request.pages.add(DiscoverPeekPage.Person(it)) },
                )
                ReviewStrip("Critic reviews", critics, quoteWidth, expanded, toggle)
                ReviewStrip("Viewer reviews", viewers, quoteWidth, expanded, toggle)
            }
        }
    }
}

/** The wide picture, fading out from 55% down. */
@Composable
private fun Backdrop(item: MetaPreview) {
    Box(
        Modifier.fillMaxWidth().aspectRatio(16f / 9f)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(0.55f to Color.Black, 1f to Color.Transparent),
                    blendMode = BlendMode.DstIn,
                )
            }
            .background(PearTheme.colors.fill),
    ) {
        RemoteImage(ArtworkRotation.detailBackdrop(item, 0), Modifier.fillMaxSize(), maxEdge = 780)
    }
}

/** The title, then "year · minutes · genre". */
@Composable
private fun Heading(item: MetaPreview, details: TmdbDetails?) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PearText(
            item.name,
            style = PearTheme.type.largeTitle.weight(FontWeight.ExtraBold),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        val facts = listOfNotNull(
            item.releaseInfo,
            details?.minutes?.takeIf { it > 0 }?.let { "$it min" },
            details?.genres?.firstOrNull()?.name,
        ).joinToString(" · ")
        PearText(
            facts,
            style = PearTheme.type.subheadline.weight(FontWeight.SemiBold),
            color = PearTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Watch (which opens the title's page), the trailer if there is one, and the bookmark. */
@Composable
private fun Actions(onWatch: () -> Unit, trailer: Video?, saved: Boolean, onToggleSaved: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PearCapsuleButton(
            label = "Watch",
            onClick = onWatch,
            modifier = Modifier.weight(1f),
            symbol = "play.fill",
            style = PearButtonStyle.Accent,
        )
        trailer?.let { video -> IconAction("film", "Trailer", { openUrl(video.watchUrl) }) }
        IconAction(
            if (saved) "bookmark.fill" else "bookmark",
            if (saved) "Remove from Library" else "Add to Library",
            onToggleSaved,
            filled = saved,
        )
    }
}

@Composable
private fun IconAction(symbol: String, description: String, onClick: () -> Unit, filled: Boolean = false) {
    val c = PearTheme.colors
    Box(
        Modifier.discoverPress(onClick)
            .size(width = 56.dp, height = 44.dp).clip(RoundedCornerShape(percent = 50)).background(c.fill),
        contentAlignment = Alignment.Center,
    ) {
        PearIcon(symbol, size = 22.dp, tint = c.textPrimary, contentDescription = description, filled = filled)
    }
}

/** Critics against audience, then each source's own score. Hidden when there are no scores. */
@Composable
private fun Verdict(scores: List<MdbRating>) {
    if (scores.isEmpty()) return
    val c = PearTheme.colors
    val critics = average(scores, CRITIC_SCALE)
    val audience = average(scores, AUDIENCE_SCALE)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(c.fillSubtle).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (critics != null && audience != null) {
            val line = when {
                abs(critics - audience) < 10 -> "Critics and viewers agree."
                critics > audience -> "Critics like it more than viewers do."
                else -> "Viewers like it more than critics do."
            }
            PearText(line, style = PearTheme.type.headline.weight(FontWeight.ExtraBold))
        }
        if (critics != null || audience != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                critics?.let { Score("Critics", it, Modifier.weight(1f)) }
                audience?.let { Score("Audience", it, Modifier.weight(1f)) }
            }
        }
        val scroll = rememberScrollState()
        Row(
            Modifier.fillMaxWidth().dragHorizontalScroll(scroll),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            scores.forEach { rating ->
                Row(
                    Modifier.padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RatingLogo(rating.label)
                    PearText(rating.text, style = PearTheme.type.footnote.weight(FontWeight.SemiBold), maxLines = 1)
                }
            }
        }
    }
}

/** A percentage, its name and a bar. */
@Composable
private fun Score(title: String, value: Int, modifier: Modifier = Modifier) {
    val c = PearTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        PearText("$value%", style = PearTheme.type.largeTitle.weight(FontWeight.ExtraBold), maxLines = 1)
        PearText(title, style = PearTheme.type.caption.weight(FontWeight.SemiBold), color = c.textSecondary, maxLines = 1)
        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(percent = 50)).background(c.fill)) {
            Box(
                Modifier.fillMaxWidth(value.coerceIn(0, 100) / 100f).fillMaxHeight()
                    .clip(RoundedCornerShape(percent = 50)).background(c.accent),
            )
        }
    }
}

/** Tagline and synopsis, three lines until clicked. */
@Composable
private fun About(tagline: String?, overview: String, expanded: Boolean, onToggle: () -> Unit) {
    if (tagline.isNullOrEmpty() && overview.isEmpty()) return
    Column(
        Modifier.fillMaxWidth().discoverPress(onToggle, pressedScale = 1f).animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!tagline.isNullOrEmpty()) {
            PearText(tagline, style = PearTheme.type.headline.copy(fontStyle = FontStyle.Italic))
        }
        PearText(
            overview,
            style = PearTheme.type.subheadline,
            color = PearTheme.colors.textSecondary,
            maxLines = if (expanded) Int.MAX_VALUE else 3,
        )
    }
}

/** A sideways row of review cards. Hidden when there are none. */
@Composable
private fun ReviewStrip(
    title: String,
    quotes: List<ReviewQuote>,
    cardWidth: Dp,
    expanded: Set<String>,
    onToggle: (String) -> Unit,
) {
    if (quotes.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PearText(
            title,
            style = PearTheme.type.title3.weight(FontWeight.Bold),
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        DragLazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(quotes, key = { it.id }) { quote ->
                ReviewCard(quote, cardWidth, quote.id in expanded) { onToggle(quote.id) }
            }
        }
    }
}

/** Five lines of a review until clicked, who wrote it, and a link to the whole of it where there is one. */
@Composable
private fun ReviewCard(quote: ReviewQuote, width: Dp, expanded: Boolean, onToggle: () -> Unit) {
    val c = PearTheme.colors
    Box(Modifier.width(width).clip(RoundedCornerShape(22.dp)).background(c.fillSubtle).animateContentSize()) {
        // Behind the content rather than around it, so a click on the link does not also expand the card.
        Box(Modifier.matchParentSize().discoverPress(onToggle, pressedScale = 1f))
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PearText(quote.text, style = PearTheme.type.subheadline, maxLines = if (expanded) Int.MAX_VALUE else 5)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PearText(
                    listOfNotNull(quote.author, quote.score).joinToString(" · "),
                    style = PearTheme.type.caption.weight(FontWeight.Bold),
                    color = c.accent,
                    modifier = Modifier.weight(1f),
                )
                quote.url?.let { url ->
                    Box(Modifier.discoverPress({ openUrl(url) }).size(28.dp), contentAlignment = Alignment.Center) {
                        PearIcon("arrow.up.right", size = 14.dp, tint = c.accent, contentDescription = "Read the full review")
                    }
                }
            }
        }
    }
}

/** The average out of 100 of the sources named in [scale], or null when none of them has a score. */
private fun average(scores: List<MdbRating>, scale: Map<String, Double>): Int? {
    val values = scores.mapNotNull { rating ->
        val score = rating.score ?: return@mapNotNull null
        scale[rating.label]?.let { score * it }
    }
    return if (values.isEmpty()) null else (values.sum() / values.size).toInt()
}

private fun viewerQuotes(written: List<TmdbReview>, imdb: List<ReviewQuote>): List<ReviewQuote> {
    val tmdb = written.mapNotNull { review ->
        val text = review.content.replace(LINKS, "").trim()
        if (text.length <= MIN_REVIEW_LENGTH) return@mapNotNull null
        ReviewQuote(
            id = review.id,
            author = review.author,
            score = review.authorDetails?.rating?.let { "★ ${it.toInt()}/10" },
            text = text,
        )
    }
    // A list row must not hold the same key twice.
    return (tmdb + imdb).distinctBy { it.id }.take(MAX_VIEWER_REVIEWS)
}
