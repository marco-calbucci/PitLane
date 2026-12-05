package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.MaintenanceDue
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Fills the form from a saved maintenance (edit): the inverse of [MaintenanceFormMapper]. Pure.
 * Km are written as whole kilometers without grouping separator (the form rejects it); a target
 * that is not a multiple of 1 km would be rounded on save, which manual readings cannot produce.
 * Hours keep up to 4 decimals, enough to give back the same seconds.
 * Loaded targets are marked as typed: editing never replaces them with a suggestion.
 */
object MaintenanceFormInverseMapper {

    fun toState(entry: MaintenanceWithDues): MaintenanceFormState {
        val blank = MaintenanceFormState()
        val dues = entry.dues.associateBy { it.unit }
        val maintenance = entry.maintenance
        return blank.copy(
            title = maintenance.title,
            notes = maintenance.notes.orEmpty(),
            periodic = maintenance.periodicity == Periodicity.Active,
            askKeepPeriodicity = maintenance.askKeepPeriodicity,
            date = dues[DueUnit.Date]?.let(::dateBlock) ?: blank.date,
            dateIntervalUnit = dues[DueUnit.Date]?.intervalDateUnit ?: blank.dateIntervalUnit,
            // Km is on by default in a new form: off here if the maintenance has no km deadline.
            km = dues[DueUnit.Km]?.let(::kmBlock) ?: blank.km.copy(enabled = false),
            hours = dues[DueUnit.Hours]?.let(::hoursBlock) ?: blank.hours,
        )
    }

    private fun dateBlock(due: MaintenanceDue) = block(
        target = due.targetDate?.let(OdometerFormat::formatDate).orEmpty(),
        warning = due.warning.toString(),
        interval = due.intervalAmount?.toString().orEmpty(),
    )

    private fun kmBlock(due: MaintenanceDue) = block(
        target = due.targetAmount?.let(::kmText).orEmpty(),
        warning = kmText(due.warning),
        interval = due.intervalAmount?.let(::kmText).orEmpty(),
    )

    private fun hoursBlock(due: MaintenanceDue) = block(
        target = due.targetAmount?.let(::hoursText).orEmpty(),
        warning = hoursText(due.warning),
        interval = due.intervalAmount?.let(::hoursText).orEmpty(),
    )

    private fun block(target: String, warning: String, interval: String) = DueFieldState(
        enabled = true,
        target = target,
        warning = warning,
        interval = interval,
        targetTouched = target.isNotBlank(),
    )

    private fun kmText(meters: Long): String = OdometerFormat.wholeKm(meters).toString()

    private fun hoursText(seconds: Long): String =
        BigDecimal.valueOf(seconds)
            .divide(BigDecimal.valueOf(SECONDS_PER_HOUR), HOURS_DECIMALS, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
            .replace('.', ',')

    private const val SECONDS_PER_HOUR = 3_600L
    private const val HOURS_DECIMALS = 4
}
