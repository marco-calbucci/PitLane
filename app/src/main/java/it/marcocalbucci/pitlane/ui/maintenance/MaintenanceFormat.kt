package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.rules.DueEvaluation
import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import java.util.Locale
import kotlin.math.abs

/**
 * Numbers of the maintenance lists, as text. Only the amount is formatted here: the sentence
 * ("tra 800 km", "superati di 120 km") is in strings.xml, chosen by the screen. Km and hours use the
 * same rounding as the counters ([OdometerFormat]): whole km half up, hours to one decimal shown
 * only when it is not zero.
 */
object MaintenanceFormat {

    /**
     * Absolute distance of a deadline in its own unit: days, whole km, or hours with at most one
     * decimal comma. Null when the deadline is not computable.
     */
    fun amount(evaluation: DueEvaluation, locale: Locale): String? {
        val distance = evaluation.distance ?: return null
        val magnitude = abs(distance)
        return when (evaluation.due.unit) {
            DueUnit.Date -> String.format(locale, "%,d", magnitude)
            DueUnit.Km -> OdometerFormat.formatKm(magnitude, locale)
            DueUnit.Hours -> OdometerFormat.formatHours(magnitude, locale)
        }
    }
}
