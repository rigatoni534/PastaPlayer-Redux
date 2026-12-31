package com.rigatoni534.pastaplayer.settings

import com.rigatoni534.pastaplayer.library.search
import com.rigatoni534.pastaplayer.library.searchWords
import com.rigatoni534.pastaplayer.library.searchable

/** A setting that was found, and where it is. */
class Found(val page: PageId, val section: String?, val item: SettingItem) {
    /** "Look › Theme". */
    val path: String get() = if (section == null || section == page.title) page.title else "${page.title} › $section"
}

/**
 * The settings on this device that match [query], best first: the title counts most, then what
 * it's about, where it is and other words for it. Matching is the library's.
 */
fun findSettings(query: String, settings: AppSettings, here: Here): List<Found> {
    val words = searchWords(query)
    if (words.isEmpty()) return emptyList()
    val all = PageId.entries.flatMap { page ->
        sectionsOf(page, settings, here).flatMap { section ->
            section.items.filter { it.findable }.map { item ->
                val choices = when (val c = item.control) {
                    is Control.Choice -> c.names(settings).joinToString(" ")
                    is Control.Many -> c.names.joinToString(" ")
                    else -> ""
                }
                searchable(
                    Found(page, section.title, item),
                    item.title,
                    item.words, page.title, section.title.orEmpty(), item.about(settings, here), choices,
                )
            }
        }
    }
    return search(all, words)
}
