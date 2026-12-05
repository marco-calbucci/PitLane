package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.rules.PeriodicityRules
import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import java.time.LocalDate

/**
 * Suggested first deadline of a new periodic maintenance (decision 7): current value plus
 * interval, written in the target field while the user has not typed it. Pure: the arithmetic is
 * [PeriodicityRules.firstTarget]; here only the parsing of the interval and the text of the result.
 *
 * An untouched target is "managed": it follows the interval (and is emptied when no suggestion is
 * possible, e.g. no reading yet, invalid interval, or the maintenance is not periodic). A target
 * typed by the user is never changed. For the creation form only: editing must not use this.
 */
object MaintenanceFormPrefill {

    fun apply(
        state: MaintenanceFormState,
        usesHours: Boolean,
        today: LocalDate,
        current: CurrentReadings,
    ): MaintenanceFormState {
        val date = state.date.managed(state.periodic) {
            val amount = MaintenanceFormMapper.parseOptionalInteger(state.date.interval, scale = 1L)
                ?: return@managed null
            PeriodicityRules.firstTarget(DueUnit.Date, amount, state.dateIntervalUnit, today, current)
                ?.targetDate
                ?.let(OdometerFormat::formatDate)
        }
        val km = state.km.managed(state.periodic) {
            val amount = MaintenanceFormMapper.parseOptionalInteger(state.km.interval, scale = METERS_PER_KM)
                ?: return@managed null
            PeriodicityRules.firstTarget(DueUnit.Km, amount, null, today, current)
                ?.targetAmount
                ?.let { OdometerFormat.wholeKm(it).toString() }
        }
        val hours = if (usesHours) {
            state.hours.managed(state.periodic) {
                val amount = MaintenanceFormMapper.parseOptionalHours(state.hours.interval)
                    ?: return@managed null
                PeriodicityRules.firstTarget(DueUnit.Hours, amount, null, today, current)
                    ?.targetAmount
                    ?.let(::hoursText)
            }
        } else {
            state.hours
        }
        return state.copy(date = date, km = km, hours = hours)
    }

    /** Replaces the target of an enabled, untouched block; typed or disabled blocks are returned as they are. */
    private inline fun DueFieldState.managed(periodic: Boolean, suggestion: () -> String?): DueFieldState {
        if (!enabled || targetTouched) return this
        val text = if (periodic) suggestion().orEmpty() else ""
        return if (text == target) this else copy(target = text)
    }

    /** Hours to one decimal with a comma, the decimal only when it is not zero. */
    private fun hoursText(seconds: Long): String {
        val tenths = OdometerFormat.hourTenths(seconds)
        val fraction = tenths % 10
        return if (fraction == 0L) (tenths / 10).toString() else "${tenths / 10},$fraction"
    }

    private const val METERS_PER_KM = 1_000L
}
