package com.mediahub.pear.perf

/**
 * The seam between desktop and Android performance tuning.
 *
 * Almost the whole UI is shared (commonMain), so "tune Android" cannot mean "edit the shared composables" — every edit
 * would land on desktop too, where the app already runs well. Instead every decision that trades a visual effect for
 * frame time is named here, and each platform answers it for itself:
 *
 * - `PerfPolicy.desktop.kt` answers with **today's behaviour, unchanged**. Desktop is the reference: if a dial is added
 *   here, the desktop actual must keep the old path, so a desktop build is provably unaffected by Android tuning.
 * - `PerfPolicy.android.kt` answers by [DeviceProfile.tier], so a 3 GB phone and a flagship do not get the same budget.
 *
 * Rules for this object:
 * 1. It holds *policy*, not state. No mutable fields, no platform calls that can fail.
 * 2. A dial that depends on the device tier must be a `get()` (computed), not an initialised `val`: `DeviceProfile.tier`
 *    is set in `PearApplication.onCreate`, which runs *after* this object may first be loaded. An initialised `val`
 *    would bake in the default tier (High) for the whole process.
 * 3. Every dial must be read at a call site. A dial nothing reads is dead weight — wire it or delete it.
 *
 * See docs/android/performance.md for the measurements and the reasoning behind each Android answer.
 */
expect object PerfPolicy {
    /**
     * Whether a poster card runs the mouse-hover machinery: `hoverable`, `collectIsHoveredAsState` and the hand cursor.
     *
     * A phone has no pointer, so this buys nothing there and costs three modifier nodes plus a flow collection per
     * poster — multiplied by every poster composed in the feed. Desktop keeps it: hover lift is part of the desktop feel.
     */
    val posterHoverEffects: Boolean

    /**
     * Whether a series poster resolves its broadcaster badge (Netflix, HBO…) on entering composition.
     *
     * Each uncached badge is a TMDB `/find` plus a `/tv/{id}` request. Because the phone feed composes every row at
     * once (see docs/android/performance.md, finding 1), switching this on for a phone means a burst of requests at
     * launch and on every scroll, competing with the poster images for the same radio and the same decode pool.
     */
    val posterNetworkBadge: Boolean

    /**
     * Whether [com.mediahub.pear.net.RemoteImage] fetches a small blurred stand-in while the full picture is in flight.
     *
     * It makes a slow load look better and costs a second request plus a second decode per picture. On a phone that is
     * twice the work on the path that is already the bottleneck; the flat placeholder is shown instead.
     */
    val imageProgressivePreview: Boolean

    /**
     * The longest edge any decoded picture may have, in pixels, on top of what the caller asked for.
     * [Int.MAX_VALUE] means no cap (desktop, and Android flagships).
     *
     * This is applied *in addition* to the Low-tier thumb rules in [DeviceProfile.capEdge], which are unchanged.
     * Decoded size drives both the memory budget and the cost of uploading the texture, so it is the cheapest dial
     * here: a poster drawn 110dp wide gains nothing from being decoded larger than the pixels it occupies.
     */
    val imageEdgeCap: Int
}
