package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.WorkInput
import it.marcocalbucci.pitlane.domain.usecase.CloseMaintenanceResult
import it.marcocalbucci.pitlane.domain.usecase.CloseWithWorkResult
import it.marcocalbucci.pitlane.domain.usecase.ClosureCheckResult
import it.marcocalbucci.pitlane.domain.usecase.ClosureInput
import it.marcocalbucci.pitlane.domain.usecase.ClosurePreview
import it.marcocalbucci.pitlane.domain.usecase.ClosureWorkDefaults
import it.marcocalbucci.pitlane.ui.counters.FormInput
import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import it.marcocalbucci.pitlane.ui.counters.ReadingFormError
import it.marcocalbucci.pitlane.ui.counters.ReadingFormState
import it.marcocalbucci.pitlane.ui.counters.toFormErrors
import it.marcocalbucci.pitlane.ui.works.WorkFormError
import it.marcocalbucci.pitlane.ui.works.WorkFormState
import it.marcocalbucci.pitlane.ui.works.WorkParse
import it.marcocalbucci.pitlane.ui.works.toWorkFormErrors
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

/** The panel shown: data, confirmation, or the form of the linked work. */
enum class ClosureStep { Data, Confirm, Work }

/** The work cannot go in its default folder. */
enum class ClosureWorkFailure { InvalidFolderName, SystemFolderMissing }

/** Result of reading the fields: a closure input, or the errors to show. */
sealed interface ClosureParse {
    data class Valid(val input: ClosureInput) : ClosureParse

    data class Invalid(val errors: Set<ReadingFormError>) : ClosureParse
}

/** What "Salva e chiudi" has to do: send the closure with its work, or show the errors. */
sealed interface ClosureWorkSubmission {
    data class Send(
        val closure: ClosureInput,
        val work: WorkInput,
        val keepPeriodicity: Boolean?,
        val updateCounter: Boolean,
    ) : ClosureWorkSubmission

    data class Invalid(val errors: Set<WorkFormError>) : ClosureWorkSubmission
}

/**
 * State of the closure panel. Step 1 = [preview] null, step 2 = [preview] present, step 3 (only
 * with "Crea lavoro") = [onWorkStep]. Date, km and hours are kept in a [ReadingFormState], so
 * sanitizing and parsing are the same as for a reading. The work is kept in a [WorkFormState], so
 * it behaves like the one of "Nuovo lavoro". While [busy] nothing can be changed or sent again.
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
    /** The "Crea lavoro" switch: it survives a return to step 1. */
    val createWork: Boolean = false,
    /** Draft of the work: it survives a return to step 2, not one to step 1. */
    val workForm: WorkFormState? = null,
    val onWorkStep: Boolean = false,
    /** Answer given on step 2, sent with the work. */
    val keepPeriodicity: Boolean? = null,
    val workFailure: ClosureWorkFailure? = null,
) {
    val closureCase: ClosureCase? get() = preview?.let(::closureCaseOf)

    val step: ClosureStep
        get() = when {
            preview == null -> ClosureStep.Data
            onWorkStep && workForm != null -> ClosureStep.Work
            else -> ClosureStep.Confirm
        }

    /** False while an operation is running (no double tap) and once closed. */
    val canAct: Boolean get() = !busy && !closed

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

    fun withCreateWork(value: Boolean): ClosureFormState =
        if (canAct) copy(createWork = value, failed = false) else this

    /** Step 2 -> step 3, writing nothing. A draft already typed is kept. */
    fun openWorkStep(keep: Boolean?, usesHours: Boolean): ClosureFormState {
        val current = preview ?: return this
        if (!canAct) return this
        return copy(
            workForm = workForm
                ?: WorkFormState(today = form.today).filledFrom(ClosureWorkDefaults.from(current), usesHours),
            onWorkStep = true,
            keepPeriodicity = keep,
            failed = false,
            workFailure = null,
        )
    }

    /** Applies an edit of the work fields. */
    fun withWork(change: (WorkFormState) -> WorkFormState): ClosureFormState {
        val draft = workForm ?: return this
        if (!canAct) return this
        return copy(workForm = change(draft), failed = false, workFailure = null)
    }

    /** Step 3 -> step 2, with the work draft intact. */
    fun backToSummary(): ClosureFormState =
        if (canAct) copy(onWorkStep = false, failed = false, workFailure = null) else this

    /** Null when "Salva e chiudi" cannot run now. */
    fun workSubmission(usesHours: Boolean): ClosureWorkSubmission? {
        val current = preview ?: return null
        val draft = workForm ?: return null
        if (!canAct || !onWorkStep) return null
        return when (val parsed = draft.parse(usesHours)) {
            is WorkParse.Invalid -> ClosureWorkSubmission.Invalid(parsed.errors)
            is WorkParse.Valid -> ClosureWorkSubmission.Send(
                closure = ClosureInput(current.values.readingDate, current.values.kmM, current.values.hoursS),
                work = parsed.input,
                keepPeriodicity = keepPeriodicity,
                updateCounter = updateCounter,
            )
        }
    }

    fun withWorkErrors(errors: Set<WorkFormError>): ClosureFormState =
        copy(workForm = workForm?.withErrors(errors), busy = false)

    fun started(): ClosureFormState = copy(busy = true, failed = false, workFailure = null)

    fun parse(usesHours: Boolean): ClosureParse = when (val parsed = form.toInput(usesHours)) {
        is FormInput.Invalid -> ClosureParse.Invalid(parsed.errors)
        is FormInput.Valid -> ClosureParse.Valid(
            ClosureInput(parsed.input.readingDate, parsed.input.kmM, parsed.input.hoursS),
        )
    }

    fun withErrors(errors: Set<ReadingFormError>): ClosureFormState =
        withoutPreview().copy(form = form.copy(errors = errors), busy = false)

    /** Back from the confirmation step, with the typed values intact and the counter switch off. */
    fun backToForm(): ClosureFormState = withoutPreview().copy(failed = false)

    fun withCheck(result: ClosureCheckResult): ClosureFormState = when (result) {
        is ClosureCheckResult.Ready -> withoutPreview().copy(
            form = form.copy(errors = emptySet()),
            preview = result.preview,
            busy = false,
        )
        is ClosureCheckResult.Invalid -> withErrors(result.errors.toFormErrors())
        ClosureCheckResult.KmMissing -> withErrors(setOf(ReadingFormError.KmEmpty))
        ClosureCheckResult.NotOpen -> blockedBy(ClosureBlock.NotOpen)
        ClosureCheckResult.MaintenanceNotFound,
        ClosureCheckResult.MotorcycleNotFound -> blockedBy(ClosureBlock.NotFound)
    }

    fun withCloseResult(result: CloseMaintenanceResult): ClosureFormState = when (result) {
        // The preview stays, so the panel does not jump back to step 1 while it closes.
        is CloseMaintenanceResult.Closed -> copy(busy = false, closed = true)
        is CloseMaintenanceResult.Rejected -> withCheck(result.check)
        CloseMaintenanceResult.ChoiceRequired,
        is CloseMaintenanceResult.NoNextDue -> copy(busy = false, failed = true)
    }

    fun withWorkResult(result: CloseWithWorkResult): ClosureFormState = when (result) {
        is CloseWithWorkResult.Closed -> copy(busy = false, closed = true)
        is CloseWithWorkResult.CheckFailed -> withCheck(result.check)
        // The answer of step 2 is not valid any more: back there to give it again.
        CloseWithWorkResult.ChoiceRequired,
        is CloseWithWorkResult.NoNextDue -> copy(busy = false, onWorkStep = false, failed = true)
        is CloseWithWorkResult.InvalidWork -> {
            val errors = result.errors.toWorkFormErrors()
            if (errors.isEmpty()) copy(busy = false, failed = true) else withWorkErrors(errors)
        }
        is CloseWithWorkResult.InvalidFolderName ->
            copy(busy = false, workFailure = ClosureWorkFailure.InvalidFolderName)
        CloseWithWorkResult.SystemFolderMissing ->
            copy(busy = false, workFailure = ClosureWorkFailure.SystemFolderMissing)
        // InvalidFolder concerns an existing folder, which cannot be chosen yet.
        is CloseWithWorkResult.InvalidFolder,
        CloseWithWorkResult.Rejected -> copy(busy = false, failed = true)
    }

    private fun blockedBy(block: ClosureBlock): ClosureFormState =
        withoutPreview().copy(busy = false, blocked = block)

    /** Drops the confirmation and everything that depends on it. */
    private fun withoutPreview(): ClosureFormState = copy(
        preview = null,
        updateCounter = false,
        workForm = null,
        onWorkStep = false,
        keepPeriodicity = null,
        workFailure = null,
    )

    private fun edited(newForm: ReadingFormState): ClosureFormState =
        withoutPreview().copy(form = newForm, failed = false)

    private fun hoursText(hoursS: Long): String {
        val tenths = OdometerFormat.hourTenths(hoursS)
        val fraction = tenths % 10
        return if (fraction == 0L) "${tenths / 10}" else "${tenths / 10},$fraction"
    }
}
