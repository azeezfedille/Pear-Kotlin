package com.mediahub.pear.perf

/**
 * Android: the tuned platform. Answers follow [DeviceProfile.tier], which `PearApplication.onCreate` sets from the
 * device's RAM and Android version before the first composition.
 *
 * Every tier-dependent answer is a `get()` on purpose — see rule 2 in the common declaration. Reading `tier` once into
 * an initialised `val` here would freeze the default (High) and quietly disable all of this on real phones.
 */
actual object PerfPolicy {
    /**
     * No pointer on a phone or tablet, so the hover lift, its flow collection and the hand cursor are pure cost.
     * The press scale is untouched: that is real feedback on touch and it is driven by the same interaction source.
     */
    actual val posterHoverEffects: Boolean = false

    /**
     * Flagships keep the badge; smaller phones drop it until the badge is resolved only for posters actually on screen
     * (docs/android/performance.md, fix 3). On a phone the whole feed composes at once, so "visible posters" is
     * currently "every poster in every row" — a request burst that competes with the artwork.
     */
    actual val posterNetworkBadge: Boolean
        get() = DeviceProfile.tier == DeviceTier.High

    /**
     * The stand-in doubles requests and decodes on the slow path. Low and Mid show the flat placeholder instead;
     * High keeps the crossfade.
     */
    actual val imageProgressivePreview: Boolean
        get() = DeviceProfile.tier == DeviceTier.High

    /**
     * Mid phones decode to at most a 1080p long edge. That leaves posters (asked at 600) untouched and only trims the
     * callers that take the 1600 default: a 1600x900 backdrop is 5.8 MB of pixels, a 1080x608 one is 2.6 MB.
     * Low is handled by the stricter thumb rules in [DeviceProfile.capEdge]; High is uncapped, as desktop is.
     */
    actual val imageEdgeCap: Int
        get() = when (DeviceProfile.tier) {
            DeviceTier.Low -> 960
            DeviceTier.Mid -> 1080
            DeviceTier.High -> Int.MAX_VALUE
        }
}
