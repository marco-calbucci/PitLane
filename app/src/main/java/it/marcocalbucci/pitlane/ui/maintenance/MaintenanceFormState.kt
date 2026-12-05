package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.IntervalDateUnit
import it.marcocalbucci.pitlane.domain.rules.MaintenanceDefaults
import it.marcocalbucci.pitlane.domain.rules.MaintenanceError

/**
 * One deadline block of the form, as typed. [target] and [warning] are in the unit of the block
 * (date, km, hours); [interval] is the repetition amount and is read only when the maintenance is
 * periodic. Blank text means "no value"; invalid text is mapped to an out-of-domain value by
 * [MaintenanceFormMapper], so the domain reports it.
 */
data class DueFieldState(
    val enabled: Boolean,
    val target: String = "",
    val warning: String = "",
    val interval: String = "",
    /**
     * True when the user typed the target: it is then never replaced by the suggestion of
     * [MaintenanceFormPrefill]. A blank target is not "touched".
     */
    val targetTouched: Boolean = false,
)

/** State of the new-maintenance form. Plain data: no Android types. */
data class MaintenanceFormState(
    val title: String = "",
    val notes: String = "",
    val periodic: Boolean = false,
    /** Visible only when periodic; on by default. */
    val askKeepPeriodicity: Boolean = true,
    val date: DueFieldState = DueFieldState(
        enabled = false,
        warning = MaintenanceDefaults.WARNING_DAYS.toString(),
    ),
    val dateIntervalUnit: IntervalDateUnit = IntervalDateUnit.Months,
    val km: DueFieldState = DueFieldState(
        enabled = true,
        warning = (MaintenanceDefaults.WARNING_KM_M / 1_000L).toString(),
    ),
    val hours: DueFieldState = DueFieldState(
        enabled = false,
        warning = (MaintenanceDefaults.WARNING_HOURS_S / 3_600L).toString(),
    ),
    val errors: List<MaintenanceError> = emptyList(),
    val busy: Boolean = false,
    val saved: Boolean = false,
    val failed: Boolean = false,
)
