package com.mediahub.pear.history

import com.mediahub.pear.data.AppData
import com.mediahub.pear.model.MetaPreview

private const val SEEN_LIMIT = 200

/**
 * Titles the profile has watched or started, most recent first, for the cast's "also in …" lines (spec: `seen` in
 * `CastViews.swift`). It reads observable state, so a screen can wrap it in `derivedStateOf`.
 */
fun AppData.seenTitles(): List<MetaPreview> {
    val dated = ArrayList<Pair<MetaPreview, Long>>()
    history.allEntries
        .filter { it.isTitleWatched || it.isInProgress }
        .forEach { dated.add(it.item to it.updated) }
    library.entries
        .filter { it.status == LibraryStatus.Watched }
        .forEach { dated.add(it.item to it.added) }
    val out = ArrayList(dated.sortedByDescending { it.second }.map { it.first })
    // Simkl's lists carry no date here, so they follow what this device knows the date of.
    if (libraryPrefs.usesSimkl(simkl.isConnected)) {
        simkl.library
            .filter { it.id == "simkl-completed" || it.id == "simkl-watching" }
            .forEach { out.addAll(it.items) }
    }
    return out.distinctBy { it.id }.take(SEEN_LIMIT)
}
