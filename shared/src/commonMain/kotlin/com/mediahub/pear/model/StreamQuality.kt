package com.mediahub.pear.model

import com.mediahub.pear.data.PearJson
import com.mediahub.pear.data.PrefKeys
import com.mediahub.pear.data.PrefStore
import com.mediahub.pear.net.attempt
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/** A stream's picture size as far as its add-on says (name, description or file name). Spec: `StreamQuality.swift`. */
enum class StreamResolution(val height: Int, val title: String) {
    Uhd(2160, "4K"),
    Qhd(1440, "1440p"),
    Fhd(1080, "1080p"),
    Hd(720, "720p"),
    Sd(480, "SD"),

    /** The add-on gave no size, so it can't be told. */
    Unlabelled(0, "Unlabelled"),
}

// A number only counts with its "p" / "i" ("1080p"), or as the height of a size ("1920x1080"): a bare "720" is as
// likely to be "720 MB".
private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

private val resolutionPatterns = listOf(
    StreamResolution.Uhd to pattern("(?<![0-9a-z])2160[pi]|(?<![0-9a-z])(4k|uhd)(?![0-9a-z])|x2160(?![0-9])"),
    StreamResolution.Qhd to pattern("(?<![0-9a-z])1440[pi]|(?<![0-9a-z])qhd(?![0-9a-z])|x1440(?![0-9])"),
    StreamResolution.Fhd to pattern("(?<![0-9a-z])1080[pi]|(?<![0-9a-z])(fhd|full\\s?hd)(?![0-9a-z])|x1080(?![0-9])"),
    StreamResolution.Hd to pattern("(?<![0-9a-z])720[pi]|x720(?![0-9])"),
    StreamResolution.Sd to pattern("(?<![0-9a-z])(576|480|360|240)[pi]|(?<![0-9a-z])(sd|dvdrip)(?![0-9a-z])|x(576|480|360)(?![0-9])"),
)

private val hdrPattern = pattern("(?<![0-9a-z])(hdr10\\+?|hdr|dovi|dolby\\s?vision|dv)(?![0-9a-z])")

/**
 * What can be read off a stream's text. Add-ons only describe streams in free text, so this looks for the usual tags
 * ("1080p", "4K", "HDR10", "DV"). Read once per stream, through [StreamItem.traits].
 */
class StreamTraits(val resolution: StreamResolution, val hdr: Boolean) {
    companion object {
        fun of(s: StreamItem): StreamTraits {
            val text = listOfNotNull(s.name, s.title, s.description, s.behaviorHints?.filename).joinToString("\n")
            val resolution = resolutionPatterns.firstOrNull { it.second.containsMatchIn(text) }?.first
                ?: StreamResolution.Unlabelled
            return StreamTraits(resolution, hdrPattern.containsMatchIn(text))
        }
    }
}

/** Narrows a sources list by picture quality. Works next to the add-on filter. */
data class QualityFilter(
    /** Empty means every size. */
    val resolutions: Set<StreamResolution> = emptySet(),
    val hdrOnly: Boolean = false,
) {
    val isActive: Boolean get() = resolutions.isNotEmpty() || hdrOnly

    fun matches(s: StreamItem): Boolean {
        if (!isActive) return true
        if (resolutions.isNotEmpty() && s.traits.resolution !in resolutions) return false
        return !hdrOnly || s.traits.hdr
    }

    /** The groups with only the matching sources; add-ons left with none are dropped. */
    fun apply(groups: List<Pair<Addon, List<StreamItem>>>): List<Pair<Addon, List<StreamItem>>> {
        if (!isActive) return groups
        return groups.mapNotNull { (addon, items) ->
            val kept = items.filter { matches(it) }
            if (kept.isEmpty()) null else addon to kept
        }
    }

    /** Comma-separated tokens: resolution heights, and "hdr". The same text the iOS app saves. */
    val raw: String
        get() = (StreamResolution.entries.filter { it in resolutions }.map { it.height.toString() } +
            listOfNotNull("hdr".takeIf { hdrOnly })).joinToString(",")

    companion object {
        fun fromRaw(raw: String): QualityFilter {
            val tokens = raw.split(",")
            return QualityFilter(
                resolutions = tokens.mapNotNull { t -> StreamResolution.entries.firstOrNull { it.height.toString() == t } }.toSet(),
                hdrOnly = "hdr" in tokens,
            )
        }
    }
}

/**
 * The saved quality filter: JSON text under `sources.quality`, the shape the iOS app writes (network key to filter).
 * This app can't tell networks apart, so it only uses "*", the filter for every network, and leaves the rest alone.
 */
object QualityPrefs {
    private const val EVERYWHERE = "*"
    private val serializer = MapSerializer(String.serializer(), String.serializer())

    private fun saved(prefs: PrefStore): Map<String, String> =
        prefs.string(PrefKeys.SOURCES_QUALITY)?.let { attempt { PearJson.decodeFromString(serializer, it) } } ?: emptyMap()

    fun filter(prefs: PrefStore): QualityFilter = QualityFilter.fromRaw(saved(prefs)[EVERYWHERE].orEmpty())

    fun save(prefs: PrefStore, filter: QualityFilter) =
        prefs.setString(PrefKeys.SOURCES_QUALITY, PearJson.encodeToString(serializer, saved(prefs) + (EVERYWHERE to filter.raw)))
}
