package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.IntervalDateUnit
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.rules.MaintenanceDefaults
import it.marcocalbucci.pitlane.domain.rules.MaintenanceError
import it.marcocalbucci.pitlane.domain.usecase.SaveMaintenanceResult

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

/** Why the form of an existing maintenance cannot be used: the fields are hidden, nothing is saved. */
enum class MaintenanceFormBlock { NotEditable, NotFound, LoadFailed }

/** State of the maintenance form (creation and edit). Plain data: no Android types. */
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
    /** Edit only: the maintenance is being read. */
    val loading: Boolean = false,
    val blocked: MaintenanceFormBlock? = null,
) {
    val canSave: Boolean get() = !busy && !saved && !loading && blocked == null

    /** State after the answer of the save use case. */
    fun afterSave(result: SaveMaintenanceResult): MaintenanceFormState = when (result) {
        is SaveMaintenanceResult.Saved -> copy(busy = false, saved = true)
        is SaveMaintenanceResult.Invalid -> copy(busy = false, errors = result.errors)
        SaveMaintenanceResult.NotEditable -> copy(busy = false, blocked = MaintenanceFormBlock.NotEditable)
        SaveMaintenanceResult.MaintenanceNotFound -> copy(busy = false, blocked = MaintenanceFormBlock.NotFound)
        SaveMaintenanceResult.MotorcycleNotFound -> copy(busy = false, failed = true)
    }

    companion object {
        /** First state of the edit form, once the maintenance has been read (null = it does not exist). */
        fun forEdit(entry: MaintenanceWithDues?): MaintenanceFormState = when {
            entry == null -> MaintenanceFormState(blocked = MaintenanceFormBlock.NotFound)
            entry.maintenance.status != MaintenanceStatus.Open ->
                MaintenanceFormState(blocked = MaintenanceFormBlock.NotEditable)
            else -> MaintenanceFormInverseMapper.toState(entry)
        }
    }
}
