package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.usecase.CloseMaintenanceResult
import it.marcocalbucci.pitlane.domain.usecase.ClosureCheckResult
import it.marcocalbucci.pitlane.domain.usecase.ClosureInput
import it.marcocalbucci.pitlane.domain.usecase.ClosurePreview
import it.marcocalbucci.pitlane.ui.counters.FormInput
import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import it.marcocalbucci.pitlane.ui.counters.ReadingFormError
import it.marcocalbucci.pitlane.ui.counters.ReadingFormState
import it.marcocalbucci.pitlane.ui.counters.toFormErrors
import java.time.LocalDate

/** Which buttons the confirmation step offers. */
enum class ClosureCase {
    /** "Chiudi". */
    NotPeriodic,

    /** "Chiudi e mantieni" / "Chiudi e sospendi". */
    Ask,

    /** "Chiudi": the periodicity is kept without asking. */
    Automatic,

    /** No next deadline can be computed: "Chiudi e sospendi", or go back. */
    NoNextDue,
}

fun closureCaseOf(preview: ClosurePreview): ClosureCase = when {
    !preview.periodic -> ClosureCase.NotPeriodic
    !preview.canKeep -> ClosureCase.NoNextDue
    preview.mustAskKeep -> ClosureCase.Ask
    else -> ClosureCase.Automatic
}

/** The maintenance cannot be closed at all. */
enum class ClosureBlock { NotOpen, NotFound }

/** Result of reading the fields: a closure input, or the errors to show. */
sealed interface ClosureParse {
    data class Valid(val input: ClosureInput) : ClosureParse

    data class Invalid(val errors: Set<ReadingFormError>) : ClosureParse
}

/**
 * State of the closure panel. Step 1 = [preview] null, step 2 = [preview] present. Date, km and
 * hours are kept in a [ReadingFormState], so sanitizing and parsing are the same as for a reading.
 */
data class ClosureFormState(
    val form: ReadingFormState,
    /** True until the current readings have been used to prefill the fields. */
    val loading: Boolean = true,
    val preview: ClosurePreview? = null,
    /** The counter is updated only if the user switches it on. */
    val updateCounter: Boolean = false,
    val busy: Boolean = false,
    val failed: Boolean = false,
    val closed: Boolean = false,
    val blocked: ClosureBlock? = null,
) {
    val closureCase: ClosureCase? get() = preview?.let(::closureCaseOf)

    /** True when a repeated hours deadline cannot be computed (no hours, or hours not used). */
    val losesHoursRepetition: Boolean get() = preview?.skippedUnits?.contains(DueUnit.Hours) == true

    /** Km and hours of the current readings; hours only if the motorcycle uses them. */
    fun prefilled(current: CurrentReadings, usesHours: Boolean): ClosureFormState = copy(
        form = form.copy(
            km = current.km?.let { ReadingFormState.sanitizeKm(OdometerFormat.wholeKm(it.kmM).toString()) }.orEmpty(),
            hours = if (usesHours) current.hours?.hoursS?.let(::hoursText).orEmpty() else "",
        ),
        loading = false,
    )

    fun withDate(value: LocalDate): ClosureFormState = edited(form.withDate(value))

    fun withKm(value: String): ClosureFormState = edited(form.withKm(value))

    fun withHours(value: String): ClosureFormState = edited(form.withHours(value))

    fun withUpdateCounter(value: Boolean): ClosureFormState = copy(updateCounter = value, failed = false)

    fun parse(usesHours: Boolean): ClosureParse = when (val parsed = form.toInput(usesHours)) {
        is FormInput.Invalid -> ClosureParse.Invalid(parsed.errors)
        is FormInput.Valid -> ClosureParse.Valid(
            ClosureInput(parsed.input.readingDate, parsed.input.kmM, parsed.input.hoursS),
        )
    }

    fun withErrors(errors: Set<ReadingFormError>): ClosureFormState =
        copy(form = form.copy(errors = errors), preview = null, updateCounter = false, busy = false)

    /** Back from the confirmation step, with the typed values intact and the counter switch off. */
    fun backToForm(): ClosureFormState = copy(preview = null, updateCounter = false, failed = false)

    fun withCheck(result: ClosureCheckResult): ClosureFormState = when (result) {
        is ClosureCheckResult.Ready ->
            copy(form = form.copy(errors = emptySet()), preview = result.preview, updateCounter = false, busy = false)
        is ClosureCheckResult.Invalid -> withErrors(result.errors.toFormErrors())
        ClosureCheckResult.KmMissing -> withErrors(setOf(ReadingFormError.KmEmpty))
        ClosureCheckResult.NotOpen -> copy(preview = null, busy = false, blocked = ClosureBlock.NotOpen)
        ClosureCheckResult.MaintenanceNotFound,
        ClosureCheckResult.MotorcycleNotFound -> copy(preview = null, busy = false, blocked = ClosureBlock.NotFound)
    }

    fun withCloseResult(result: CloseMaintenanceResult): ClosureFormState = when (result) {
        // The preview stays, so the panel does not jump back to step 1 while it closes.
        is CloseMaintenanceResult.Closed -> copy(busy = false, closed = true)
        is CloseMaintenanceResult.Rejected -> withCheck(result.check)
        CloseMaintenanceResult.ChoiceRequired,
        is CloseMaintenanceResult.NoNextDue -> copy(busy = false, failed = true)
    }

    private fun edited(newForm: ReadingFormState): ClosureFormState =
        copy(form = newForm, preview = null, updateCounter = false, failed = false)

    private fun hoursText(hoursS: Long): String {
        val tenths = OdometerFormat.hourTenths(hoursS)
        val fraction = tenths % 10
        return if (fraction == 0L) "${tenths / 10}" else "${tenths / 10},$fraction"
    }
}
