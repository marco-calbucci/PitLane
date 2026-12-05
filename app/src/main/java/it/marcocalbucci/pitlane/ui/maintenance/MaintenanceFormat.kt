package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.MaintenanceDue
import it.marcocalbucci.pitlane.domain.rules.DueEvaluation
import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import java.util.Locale
import kotlin.math.abs

/**
 * Numbers of the maintenance screens, as text. Only the amounts are formatted here: the sentences
 * ("tra 800 km", "Preavviso: 500 km") are in strings.xml, chosen by the screen. Km and hours use
 * the same rounding as the counters ([OdometerFormat]): whole km half up, hours to one decimal shown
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

    /** The target of a deadline: a GG-MM-AAAA date, whole km or hours (no unit). */
    fun target(due: MaintenanceDue, locale: Locale): String = when (due.unit) {
        DueUnit.Date -> due.targetDate?.let(OdometerFormat::formatDate).orEmpty()
        DueUnit.Km -> due.targetAmount?.let { OdometerFormat.formatKm(it, locale) }.orEmpty()
        DueUnit.Hours -> due.targetAmount?.let { OdometerFormat.formatHours(it, locale) }.orEmpty()
    }

    /** The warning of a deadline: days as a plain number, whole km or hours (no unit). */
    fun warning(due: MaintenanceDue, locale: Locale): String = amountOf(due.unit, due.warning, locale)

    /** The repetition of a deadline, in the same form as [warning]; null when the unit is not repeated. */
    fun interval(due: MaintenanceDue, locale: Locale): String? =
        due.intervalAmount?.let { amountOf(due.unit, it, locale) }

    private fun amountOf(unit: DueUnit, value: Long, locale: Locale): String = when (unit) {
        DueUnit.Date -> value.toString()
        DueUnit.Km -> OdometerFormat.formatKm(value, locale)
        DueUnit.Hours -> OdometerFormat.formatHours(value, locale)
    }
}
