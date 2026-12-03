package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.DueInput
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.IntervalDateUnit
import it.marcocalbucci.pitlane.domain.model.MaintenanceInput

enum class MaintenanceErrorCode {
    TitleEmpty,
    TitleTooLong,
    NoDue,
    DuplicateUnit,
    HoursNotAllowed,
    MissingTarget,
    UnexpectedTarget,
    TargetOutOfRange,
    WarningNegative,
    WarningTooHigh,
    IntervalNotPositive,
    IntervalTooHigh,
    MissingIntervalDateUnit,
    NoInterval,
}

/** [unit] is the deadline row the error refers to, null for errors of the whole form. */
data class MaintenanceError(val code: MaintenanceErrorCode, val unit: DueUnit? = null)

object MaintenanceValidator {
    const val TITLE_MAX_LENGTH = 80
    const val MAX_DAYS = 36_500L
    const val MAX_MONTHS = 1_200L
    const val MAX_YEARS = 100L

    /**
     * Normalizes (trimmed text, intervals dropped when not periodic) and checks the input.
     * [hiddenDues] are saved rows that the form cannot show (hours rows of a motorcycle that no
     * longer uses hours): they are kept, they count as deadlines and they are not checked again.
     * The returned input contains them too. Past targets are allowed.
     */
    fun validate(
        input: MaintenanceInput,
        usesHours: Boolean,
        hiddenDues: List<DueInput> = emptyList(),
    ): Validation<MaintenanceInput, MaintenanceError> {
        val title = input.title.trim()
        val visible = input.dues.map { normalize(it, input.periodic) }
        val all = visible + hiddenDues.map { normalize(it, input.periodic) }

        val errors = buildList {
            if (title.isEmpty()) {
                add(MaintenanceError(MaintenanceErrorCode.TitleEmpty))
            } else if (title.length > TITLE_MAX_LENGTH) {
                add(MaintenanceError(MaintenanceErrorCode.TitleTooLong))
            }
            if (all.isEmpty()) add(MaintenanceError(MaintenanceErrorCode.NoDue))
            visible.groupBy { it.unit }.filterValues { it.size > 1 }.keys.forEach {
                add(MaintenanceError(MaintenanceErrorCode.DuplicateUnit, it))
            }
            visible.forEach { due ->
                if (due.unit == DueUnit.Hours && !usesHours) {
                    add(MaintenanceError(MaintenanceErrorCode.HoursNotAllowed, due.unit))
                } else {
                    checkRow(due).forEach { add(MaintenanceError(it, due.unit)) }
                }
            }
            if (input.periodic && all.isNotEmpty() && all.none { it.intervalAmount != null }) {
                add(MaintenanceError(MaintenanceErrorCode.NoInterval))
            }
        }

        return if (errors.isEmpty()) {
            Validation.Valid(
                input.copy(
                    title = title,
                    notes = input.notes?.trim()?.takeIf { it.isNotEmpty() },
                    dues = all,
                ),
            )
        } else {
            Validation.Invalid(errors)
        }
    }

    private fun normalize(due: DueInput, periodic: Boolean): DueInput {
        val interval = if (periodic) due.intervalAmount else null
        val dateUnit = if (due.unit == DueUnit.Date && interval != null) due.intervalDateUnit else null
        return due.copy(intervalAmount = interval, intervalDateUnit = dateUnit)
    }

    private fun checkRow(due: DueInput): List<MaintenanceErrorCode> = buildList {
        val maxAmount = when (due.unit) {
            DueUnit.Date -> MAX_DAYS
            DueUnit.Km -> ReadingLimits.MAX_KM_M
            DueUnit.Hours -> ReadingLimits.MAX_HOURS_S
        }
        if (due.unit == DueUnit.Date) {
            val date = due.targetDate
            if (date == null) {
                add(MaintenanceErrorCode.MissingTarget)
            } else if (date.year !in 1..9999) {
                add(MaintenanceErrorCode.TargetOutOfRange)
            }
            if (due.targetAmount != null) add(MaintenanceErrorCode.UnexpectedTarget)
        } else {
            val amount = due.targetAmount
            if (amount == null) {
                add(MaintenanceErrorCode.MissingTarget)
            } else if (amount < 0 || amount > maxAmount) {
                add(MaintenanceErrorCode.TargetOutOfRange)
            }
            if (due.targetDate != null) add(MaintenanceErrorCode.UnexpectedTarget)
        }

        if (due.warning < 0) {
            add(MaintenanceErrorCode.WarningNegative)
        } else if (due.warning > maxAmount) {
            add(MaintenanceErrorCode.WarningTooHigh)
        }

        val interval = due.intervalAmount ?: return@buildList
        if (interval <= 0) add(MaintenanceErrorCode.IntervalNotPositive)
        val maxInterval = if (due.unit == DueUnit.Date) {
            when (due.intervalDateUnit) {
                IntervalDateUnit.Days -> MAX_DAYS
                IntervalDateUnit.Months -> MAX_MONTHS
                IntervalDateUnit.Years -> MAX_YEARS
                null -> {
                    add(MaintenanceErrorCode.MissingIntervalDateUnit)
                    return@buildList
                }
            }
        } else {
            maxAmount
        }
        if (interval > maxInterval) add(MaintenanceErrorCode.IntervalTooHigh)
    }
}
