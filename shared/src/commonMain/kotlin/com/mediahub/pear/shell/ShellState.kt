package com.mediahub.pear.shell

import androidx.compose.ui.input.key.Key
import com.mediahub.pear.history.EpisodeItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import com.mediahub.pear.model.CatalogRow
import com.mediahub.pear.model.CatalogSource
import com.mediahub.pear.model.CastMember
import com.mediahub.pear.model.MetaPreview
import com.mediahub.pear.model.PlayRequest
import com.mediahub.pear.nav.NavController
import com.mediahub.pear.nav.PosterZoom
import com.mediahub.pear.nav.ZoomSource

sealed interface Route {
    data class Root(val tab: AppTab) : Route
    data class Catalogue(val row: CatalogRow) : Route {
        constructor(id: String, title: String) : this(CatalogRow(id, title, emptyList()))
        val id: String get() = row.id
        val title: String get() = row.title
    }
    data class Demo(val depth: Int) : Route
    data class Detail(val item: MetaPreview, val startSeason: Int? = null, val startEpisode: Int? = null) : Route

    /** Everyone in the cast and crew of [item], opened from its page. */
    data class Cast(val item: MetaPreview, val people: List<CastMember>) : Route

    /** Someone's profile and credits, opened from a title's page or its cast grid. */
    data class Person(val person: CastMember) : Route
    data class Player(val request: PlayRequest) : Route
    data object ProfileDetail : Route
    data object ContentSettings : Route
    data object Downloads : Route
    data object Integrations : Route
    data object PearPair : Route
    data object MediaServers : Route
    data object AddonsSettings : Route
    data object AIOMetadataSettings : Route
    data object SubtitleSettings : Route
    data object PlayerControlsSettings : Route
    data object About : Route
    data object ThemePreview : Route
    data object GlassGallery : Route
    data object StorageCheck : Route
    data object MetadataCheck : Route
    data object AddonsCheck : Route
    data object HistoryCheck : Route
    data object BackupCheck : Route
    data object PlayerCheck : Route
    data object P2PCheck : Route
    data object SimklLogin : Route
}

/**
 * A catalogue listed in the sidebar. [source] says where its titles come from: the page opened from the sidebar has no
 * row to start from (Home's "See all" passes one), so it loads its first page from the source itself.
 */
class CatalogueItem(
    val id: String,
    val title: String,
    val source: CatalogSource = CatalogSource.None,
    val prefKey: String? = null,
)

/**
 * A source picker for one title or episode. [ShellOverlays] draws it over the whole app, in the glass layer, so it can
 * blur what is behind it. Drawn inside a page it would sit in the blur source and come out transparent.
 */
class SourcePickerRequest(
    val item: MetaPreview,
    val imdbId: String,
    val season: Int?,
    val episode: Int?,
    val episodeTitle: String?,
    val thumb: String?,
    val logo: String?,
    val episodeInfo: EpisodeItem? = null,
    val onSelect: (PlayRequest) -> Unit,
)

/**
 * A title shown in Discover's preview sheet, which [ShellOverlays] draws like the source picker. [onOpen] goes to a
 * title's page: [item]'s, or that of one reached from inside the preview.
 */
class DiscoverPeekRequest(val item: MetaPreview, val onOpen: (MetaPreview) -> Unit) {
    /** The card the preview zoomed out of, if it did. */
    var zoom: ZoomSource? by mutableStateOf(null)

    /** The pages opened from inside the preview, the one showing last. */
    val pages = mutableStateListOf<DiscoverPeekPage>()
}

/** A page drawn over Discover's preview. Back closes it before the preview itself. */
sealed interface DiscoverPeekPage {
    // Plain classes, not data classes: the same person or title opened twice is two pages.

    /** Everyone in the cast and crew of [item]. */
    class Cast(val item: MetaPreview, val people: List<CastMember>) : DiscoverPeekPage

    /** Someone's profile and everything they are credited on. */
    class Person(val person: CastMember) : DiscoverPeekPage

    /** Another title's preview, opened from a person's credits. */
    class Title(val item: MetaPreview) : DiscoverPeekPage {
        /** The poster this page zooms out of. */
        var zoom: ZoomSource? = null
    }
}

class ShellState(initialTab: AppTab = AppTab.Home) {
    var tab: AppTab by mutableStateOf(initialTab)
        private set

    var catalogue: CatalogueItem? by mutableStateOf(null)
        private set

    var layoutOverride: LayoutOverride by mutableStateOf(LayoutOverride.Auto)
    /** Phone layout: the tab bar is folded into one round button while the person scrolls down (see TabBarCollapse). */
    var tabBarMinimized: Boolean by mutableStateOf(false)
    var savedWindowSize: DpSize? by mutableStateOf(null)
    val visited = mutableStateListOf(initialTab)

    val feedCollapse = FeedCollapse()

    /** Discover's own, so scrolling one of the two pages leaves the other's sidebar fold alone. */
    val exploreCollapse = FeedCollapse()

    /** Set by the Discover page while it exists: F5 and Ctrl+R ask it for a new mix. */
    var refreshDiscover: (() -> Unit)? = null

    /** Set by the Library page while it exists: F5 and Ctrl+R sync it and look the calendar's dates up again. */
    var refreshLibrary: (() -> Unit)? = null

    /** Set while the Library shows the calendar: month keys, T and Escape. Returns true if it took the key. */
    var calendarKeys: ((Key) -> Boolean)? = null

    /** Whether anything is drawn over the page, so the page's own keys stay out of it. */
    val overlayOpen: Boolean
        get() = contextMenu != null || discoverFiltersOpen || discoverPeek != null || sourcePicker != null ||
            playerLaunch != null || partySheetOpen || showProfiles || onboardingVisible

    /** Asked first when Escape is pressed. Returns true if it took the key (the player leaves full screen this way). */
    var escapeHook: (() -> Boolean)? = null

    /**
     * Set by the shell: if the window is full screen, leaves it and returns true. Asked after [escapeHook], so the player keeps
     * its own handling, but a window that is full screen with no player to say so (an old saved state, a player that was
     * closed) can still be left with Escape or the mouse's back button, whatever page is open.
     */
    var leaveWindowFullscreen: (() -> Boolean)? = null

    /** Set by the shell: F11 asks it to put the window into full screen, or back to what it was. Returns true if it took the key. */
    var toggleWindowFullscreen: (() -> Boolean)? = null

    /** Escape and the mouse's back button: an open menu or sheet, the player's full screen, the window's, then back a page. */
    fun escape(): Boolean =
        dismissOverlay() || escapeHook?.invoke() == true || leaveWindowFullscreen?.invoke() == true || back()

    /** Closes the topmost of the context menu, Discover's filters and its preview. Returns true if one was open. */
    fun dismissOverlay(): Boolean {
        when {
            contextMenu != null -> contextMenu = null
            discoverFiltersOpen -> discoverFiltersOpen = false
            discoverPeek != null -> backInDiscoverPeek()
            else -> return false
        }
        return true
    }

    var heroAmbientColor: Color by mutableStateOf(Color(0xFF0F3B36))
    /** False until a hero's colour has been read. Home glows in the accent until then, as iOS does. */
    var heroAmbientKnown: Boolean by mutableStateOf(false)
    /** Whether "Who's watching?" is open. The avatar, the sidebar and a profile page's Switch profile all set it. */
    var showProfiles: Boolean by mutableStateOf(false)

    /** Whether the watch party sheet is open. The profile sheet and the player's party button open it. */
    var partySheetOpen: Boolean by mutableStateOf(false)

    fun openParty() {
        partySheetOpen = true
    }

    fun closeParty() {
        partySheetOpen = false
    }

    /** Whether the first-launch setup covers the app (see `onboarding/OnboardingHost.kt`). */
    var onboardingVisible: Boolean by mutableStateOf(false)

    /** The source picker, if one is open. */
    var sourcePicker: SourcePickerRequest? by mutableStateOf(null)
        private set

    fun openSourcePicker(request: SourcePickerRequest) {
        sourcePicker = request
    }

    fun closeSourcePicker() {
        sourcePicker = null
    }

    /** The curtain that covers the app while a player opens, if one is pending (see PlayerLaunchCurtain). */
    var playerLaunch: PlayerLaunch? by mutableStateOf(null)
        private set

    /**
     * Opens the player behind a curtain: the curtain covers the app, the player is pushed onto [nav] under it, and the curtain
     * lifts. Use this instead of pushing [Route.Player] when the person picked a source. A second call while one is pending is ignored.
     */
    fun launchPlayer(request: PlayRequest, nav: NavController<Route> = currentNav()) {
        if (playerLaunch != null) return
        // A watch party can open a player by itself, and the preview must not stay on top of it.
        discoverPeek = null
        playerLaunch = PlayerLaunch(request, nav)
    }

    internal fun finishPlayerLaunch() {
        playerLaunch = null
    }

    /** Whether Discover's filter sheet is open. The shell draws it, so its menus can sit above it. */
    var discoverFiltersOpen: Boolean by mutableStateOf(false)

    /** Discover's preview sheet, if one is open. */
    var discoverPeek: DiscoverPeekRequest? by mutableStateOf(null)
        private set

    fun openDiscoverPeek(request: DiscoverPeekRequest) {
        request.zoom = PosterZoom.take()
        discoverPeek = request
    }

    fun closeDiscoverPeek() {
        discoverPeek = null
    }

    /** One step back inside the preview: the page over it closes, or with none open, the preview does. */
    fun backInDiscoverPeek() {
        val peek = discoverPeek ?: return
        if (peek.pages.isEmpty()) discoverPeek = null else peek.pages.removeAt(peek.pages.lastIndex)
    }

    /** The long-press style menu of a poster, season or episode, if one is open. */
    var contextMenu: ContextMenuRequest? by mutableStateOf(null)
        private set

    fun openContextMenu(request: ContextMenuRequest) {
        contextMenu = request
    }

    fun closeContextMenu() {
        contextMenu = null
    }

    private val tabNavs = HashMap<AppTab, NavController<Route>>()

    var catalogueNav: NavController<Route>? by mutableStateOf(null)
        private set

    fun navFor(tab: AppTab): NavController<Route> = tabNavs.getOrPut(tab) { NavController(Route.Root(tab)) }

    fun select(tab: AppTab) {
        tabBarMinimized = false
        sourcePicker = null
        contextMenu = null
        discoverFiltersOpen = false
        discoverPeek = null
        catalogue = null
        catalogueNav = null
        this.tab = tab
        if (tab !in visited) visited.add(tab)
    }

    /**
     * A tap on a tab (the sidebar, the phone tab bar, Ctrl+1 to Ctrl+4 and Ctrl+F). Tapping the tab already showing goes
     * back to its first page; with a sidebar catalogue open, or on another tab, it is [select].
     */
    fun tabClicked(tab: AppTab) {
        tabBarMinimized = false
        if (tab == this.tab && catalogue == null) {
            navFor(tab).popToRoot()
            sourcePicker = null
            contextMenu = null
            discoverFiltersOpen = false
            discoverPeek = null
            return
        }
        select(tab)
    }

    fun selectCatalogue(item: CatalogueItem) {
        catalogue = item
        catalogueNav = NavController(Route.Catalogue(CatalogRow(item.id, item.title, emptyList(), source = item.source, prefKey = item.prefKey)))
    }

    fun currentNav(): NavController<Route> = catalogueNav ?: navFor(tab)

    /**
     * Back: pops the current stack. A catalogue opened from the sidebar has nothing under it, so going back from its first
     * page returns to the tab that was open before it (the sidebar's catalogue is left).
     */
    fun back(): Boolean {
        if (currentNav().pop()) return true
        if (catalogue != null) {
            select(tab)
            return true
        }
        return false
    }
}