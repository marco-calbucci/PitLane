package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.DueInput
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.IntervalDateUnit
import it.marcocalbucci.pitlane.domain.model.MaintenanceDue
import it.marcocalbucci.pitlane.domain.model.toInput
import java.time.LocalDate

/**
 * Deadlines of the next cycle. [skippedUnits] are the repeated units that cannot be computed:
 * their interval is lost in the new maintenance, so the UI must warn the user.
 * An empty [dues] means that no new maintenance can be created.
 */
data class NextDues(
    val dues: List<DueInput>,
    val skippedUnits: Set<DueUnit>,
)

enum class ReactivationMode { Now, AfterInterval }

object PeriodicityRules {
    /** Closure value plus interval (not previous deadline plus interval). */
    fun afterClosure(
        dues: List<MaintenanceDue>,
        closedOn: LocalDate,
        kmM: Long,
        hoursS: Long?,
        usesHours: Boolean,
    ): NextDues = next(
        dues = dues,
        date = closedOn,
        kmM = kmM,
        hoursS = if (usesHours) hoursS else null,
        addInterval = true,
    )

    /** [ReactivationMode.Now]: current value (distance 0). Otherwise current value plus interval. */
    fun onReactivation(
        dues: List<MaintenanceDue>,
        mode: ReactivationMode,
        today: LocalDate,
        current: CurrentReadings,
        usesHours: Boolean,
    ): NextDues = next(
        dues = dues,
        date = today,
        kmM = current.km?.kmM,
        hoursS = if (usesHours) current.hours?.hoursS else null,
        addInterval = mode == ReactivationMode.AfterInterval,
    )

    /**
     * Suggested first deadline of a new periodic maintenance (current value plus interval), as a
     * prefill of the form. Null when the needed reading is missing, or when the interval is outside
     * `1..max` of its unit (the limits of [MaintenanceValidator]): the form is not validated yet
     * and an absurd interval would overflow or throw in `java.time`.
     */
    fun firstTarget(
        unit: DueUnit,
        intervalAmount: Long,
        intervalDateUnit: IntervalDateUnit?,
        today: LocalDate,
        current: CurrentReadings,
    ): DueInput? {
        val maxInterval = maxInterval(unit, intervalDateUnit) ?: return null
        if (intervalAmount !in 1L..maxInterval) return null
        val warning = MaintenanceDefaults.warningFor(unit)
        return when (unit) {
            DueUnit.Date -> DueInput(
                unit,
                plus(today, intervalAmount, checkNotNull(intervalDateUnit)),
                null,
                warning,
                intervalAmount,
                intervalDateUnit,
            )
            DueUnit.Km -> current.km?.let {
                DueInput(unit, null, it.kmM + intervalAmount, warning, intervalAmount)
            }
            DueUnit.Hours -> current.hours?.hoursS?.let {
                DueInput(unit, null, it + intervalAmount, warning, intervalAmount)
            }
        }
    }

    /** Same limits as [MaintenanceValidator]; null for a date interval without its unit. */
    private fun maxInterval(unit: DueUnit, intervalDateUnit: IntervalDateUnit?): Long? = when (unit) {
        DueUnit.Date -> when (intervalDateUnit) {
            IntervalDateUnit.Days -> MaintenanceValidator.MAX_DAYS
            IntervalDateUnit.Months -> MaintenanceValidator.MAX_MONTHS
            IntervalDateUnit.Years -> MaintenanceValidator.MAX_YEARS
            null -> null
        }
        DueUnit.Km -> ReadingLimits.MAX_KM_M
        DueUnit.Hours -> ReadingLimits.MAX_HOURS_S
    }

    private fun next(
        dues: List<MaintenanceDue>,
        date: LocalDate,
        kmM: Long?,
        hoursS: Long?,
        addInterval: Boolean,
    ): NextDues {
        val result = mutableListOf<DueInput>()
        val skipped = mutableSetOf<DueUnit>()
        for (due in dues.sortedBy { it.unit }) {
            val interval = due.intervalAmount ?: continue
            val step = if (addInterval) interval else 0L
            if (due.unit == DueUnit.Date) {
                val dateUnit = checkNotNull(due.intervalDateUnit)
                result.add(due.toInput().copy(targetDate = plus(date, step, dateUnit)))
            } else {
                val base = if (due.unit == DueUnit.Km) kmM else hoursS
                if (base == null) {
                    skipped.add(due.unit)
                } else {
                    result.add(due.toInput().copy(targetAmount = base + step))
                }
            }
        }
        return NextDues(result, skipped)
    }

    /** `java.time` clamps to the end of the month: 31 January plus 1 month = 28 (29) February. */
    private fun plus(date: LocalDate, amount: Long, unit: IntervalDateUnit): LocalDate = when (unit) {
        IntervalDateUnit.Days -> date.plusDays(amount)
        IntervalDateUnit.Months -> date.plusMonths(amount)
        IntervalDateUnit.Years -> date.plusYears(amount)
    }
}
