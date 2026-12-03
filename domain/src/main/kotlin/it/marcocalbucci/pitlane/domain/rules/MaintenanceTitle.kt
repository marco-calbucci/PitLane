package it.marcocalbucci.pitlane.domain.rules

import java.util.Locale

/**
 * The one way to compare maintenance titles: list tie-break, history grouping and history filter.
 * Two titles that differ only by outer spaces or letter case are the same title.
 */
object MaintenanceTitle {
    fun normalize(title: String): String = title.trim().lowercase(Locale.ROOT)
}
