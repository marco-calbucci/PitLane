package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.rules.DueEvaluation
import java.util.Locale
import kotlin.math.abs

/**
 * Numbers of the maintenance lists, as text. Only the amount is formatted here: the sentence
 * ("tra 800 km", "superati di 120 km") is in strings.xml, chosen by the screen.
 */
object MaintenanceFormat {

    /**
     * Absolute distance of a deadline in its own unit: days, whole km, or hours with one decimal
     * comma. Null when the deadline is not computable.
     */
    fun amount(evaluation: DueEvaluation, locale: Locale): String? {
        val distance = evaluation.distance ?: return null
        val magnitude = abs(distance)
        return when (evaluation.due.unit) {
            DueUnit.Date -> String.format(locale, "%,d", magnitude)
            DueUnit.Km -> String.format(locale, "%,d", magnitude / METERS_PER_KM)
            DueUnit.Hours -> String.format(locale, "%.1f", magnitude / SECONDS_PER_HOUR.toDouble())
        }
    }

    private const val METERS_PER_KM = 1_000L
    private const val SECONDS_PER_HOUR = 3_600L
}
