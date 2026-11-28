package com.mediahub.pear.perf

/**
 * Desktop: the reference platform. Every answer here reproduces the behaviour the shared code had before this object
 * existed, so Android tuning cannot change a desktop build.
 *
 * Do not "optimise" this file. If desktop ever needs a dial of its own, add a new one and leave these alone.
 */
actual object PerfPolicy {
    /** Hover lift and the hand cursor: part of the desktop feel. */
    actual val posterHoverEffects: Boolean = true

    /** Badges resolve as they always did, lazily from visible posters. */
    actual val posterNetworkBadge: Boolean = true

    /** The blurred stand-in stays: a desktop link is usually fast enough that it is rarely seen anyway. */
    actual val imageProgressivePreview: Boolean = true

    /** No cap. Desktop decodes to whatever the caller asked for, as before. */
    actual val imageEdgeCap: Int = Int.MAX_VALUE
}
