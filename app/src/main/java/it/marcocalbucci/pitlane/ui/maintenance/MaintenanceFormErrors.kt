package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.rules.MaintenanceError
import it.marcocalbucci.pitlane.domain.rules.MaintenanceErrorCode

/** The place of the form where a domain error is shown. */
enum class FormField {
    Title,

    /** The "Scadenze" section as a whole (no deadline at all). */
    Dues,

    /** The "Periodica" switch (periodic without any interval). */
    Periodic,

    /** A whole deadline block (duplicate or not allowed unit). */
    Unit,
    Target,
    Warning,
    Interval,
}

/** Pure mapping from the domain errors to the fields of the form. */
object MaintenanceFormErrors {

    fun fieldOf(error: MaintenanceError): FormField = when (error.code) {
        MaintenanceErrorCode.TitleEmpty,
        MaintenanceErrorCode.TitleTooLong -> FormField.Title
        MaintenanceErrorCode.NoDue -> FormField.Dues
        MaintenanceErrorCode.NoInterval -> FormField.Periodic
        MaintenanceErrorCode.DuplicateUnit,
        MaintenanceErrorCode.HoursNotAllowed -> FormField.Unit
        MaintenanceErrorCode.MissingTarget,
        MaintenanceErrorCode.UnexpectedTarget,
        MaintenanceErrorCode.TargetOutOfRange -> FormField.Target
        MaintenanceErrorCode.WarningNegative,
        MaintenanceErrorCode.WarningTooHigh -> FormField.Warning
        MaintenanceErrorCode.IntervalNotPositive,
        MaintenanceErrorCode.IntervalTooHigh,
        MaintenanceErrorCode.MissingIntervalDateUnit -> FormField.Interval
    }

    /** First error for [field] of the deadline row [unit] (null for the errors of the whole form). */
    fun find(errors: List<MaintenanceError>, field: FormField, unit: DueUnit? = null): MaintenanceErrorCode? =
        errors.firstOrNull { it.unit == unit && fieldOf(it) == field }?.code
}
