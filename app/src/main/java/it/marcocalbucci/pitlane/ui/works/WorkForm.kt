package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.AttributeInput
import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.WorkInput
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import it.marcocalbucci.pitlane.domain.rules.ManualUnits
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.rules.WorkError
import it.marcocalbucci.pitlane.domain.rules.WorkErrorCode
import it.marcocalbucci.pitlane.domain.rules.WorkValidator
import it.marcocalbucci.pitlane.domain.usecase.CheckNewWorkResult
import it.marcocalbucci.pitlane.domain.usecase.CounterProposal
import it.marcocalbucci.pitlane.domain.usecase.SaveWorkResult
import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import it.marcocalbucci.pitlane.ui.counters.ReadingFormState
import java.io.Serializable
import java.time.LocalDate

// Pure logic of "Nuovo lavoro" and "Modifica lavoro": no Android dependencies.

/** What the work panel works on, captured at opening. [token] is new at every opening. A null [workId] is a new work. */
data class WorkFormRequest(
    val token: String,
    val motorcycleId: String,
    val usesHours: Boolean,
    val folderId: String,
    val workId: String? = null,
) : Serializable {
    val isEdit: Boolean get() = workId != null
}

enum class WorkFormError {
    TitleEmpty,
    TitleTooLong,
    KmEmpty,
    KmInvalid,
    KmTooHigh,
    HoursInvalid,
    HoursTooHigh,
    DateOutOfRange,
}

/** A [blocking] failure cannot be solved in this panel: "Salva" stays off. */
enum class WorkFormFailure(val blocking: Boolean = false) {
    MotorcycleGone(blocking = true),
    FolderGone(blocking = true),
    WorkGone(blocking = true),
    LoadFailed(blocking = true),
    Rejected,
    Unexpected,
}

/** The codes of the attributes are left out: this form has no attributes. */
fun List<WorkError>.toWorkFormErrors(): Set<WorkFormError> = mapNotNull { error ->
    when (error.code) {
        WorkErrorCode.TitleEmpty -> WorkFormError.TitleEmpty
        WorkErrorCode.TitleTooLong -> WorkFormError.TitleTooLong
        WorkErrorCode.KmMissing -> WorkFormError.KmEmpty
        WorkErrorCode.KmNegative -> WorkFormError.KmInvalid
        WorkErrorCode.KmTooHigh -> WorkFormError.KmTooHigh
        WorkErrorCode.HoursNotAllowed, WorkErrorCode.HoursNegative -> WorkFormError.HoursInvalid
        WorkErrorCode.HoursTooHigh -> WorkFormError.HoursTooHigh
        WorkErrorCode.DateOutOfRange -> WorkFormError.DateOutOfRange
        else -> null
    }
}.toSet()

/** Step 2: the reading the app offers to add. [dateTaken]: that date already has a reading. */
data class WorkConfirmation(
    val values: WorkInput,
    val proposal: CounterProposal,
    val dateTaken: Boolean,
)

/**
 * The work being edited, as loaded. An untouched km or hours field ([kmText], [hoursText]) gives
 * back the stored meters or seconds, never the rounded value shown. The form does not edit
 * [attributes]: they are sent back as they are, with their ids.
 */
data class WorkOriginal(
    val kmM: Long,
    val hoursS: Long?,
    val kmText: String,
    val hoursText: String,
    val attributes: List<AttributeInput>,
)

/** Result of reading the fields: a domain input, or the errors to show. */
sealed interface WorkParse {
    data class Valid(val input: WorkInput) : WorkParse

    data class Invalid(val errors: Set<WorkFormError>) : WorkParse
}

/**
 * State of the work panel. Step 1 = [confirmation] null, step 2 = [confirmation] present (new works
 * only). Km and hours are kept as typed, sanitized and parsed like those of a reading. While [busy]
 * nothing can be changed or sent again. [original] is present only when editing.
 */
data class WorkFormState(
    val today: LocalDate,
    val title: String = "",
    val status: WorkStatus = WorkStatus.Todo,
    val date: LocalDate? = null,
    val km: String = "",
    val hours: String = "",
    val notes: String = "",
    val original: WorkOriginal? = null,
    /** True until the fields have been filled: current readings, or the work to edit. */
    val loading: Boolean = true,
    val errors: Set<WorkFormError> = emptySet(),
    val confirmation: WorkConfirmation? = null,
    /** The counter is updated only if the user switches it on. */
    val addReading: Boolean = false,
    val busy: Boolean = false,
    val failure: WorkFormFailure? = null,
    val saved: Boolean = false,
) {
    private val canSend: Boolean get() = !loading && !busy && !saved && failure?.blocking != true

    /** "Salva" of step 1. */
    val canProceed: Boolean get() = canSend && confirmation == null

    /** "Salva" of step 2. */
    val canConfirm: Boolean get() = canSend && confirmation != null

    /** Km and hours of the current readings; hours only if the motorcycle uses them. */
    fun prefilled(current: CurrentReadings, usesHours: Boolean): WorkFormState = copy(
        km = current.km?.let { kmText(it.kmM) }.orEmpty(),
        hours = if (usesHours) current.hours?.hoursS?.let(::hoursText).orEmpty() else "",
        loading = false,
    )

    /** Fills the panel with the work to edit; a null [entry] means it does not exist any more. */
    fun loaded(entry: WorkWithAttributes?, usesHours: Boolean): WorkFormState {
        if (entry == null) return loadFailed(WorkFormFailure.WorkGone)
        val work = entry.work
        val kmText = kmText(work.kmM)
        val hoursText = if (usesHours) work.hoursS?.let(::hoursText).orEmpty() else ""
        return copy(
            title = work.title,
            status = work.status,
            date = work.workDate,
            km = kmText,
            hours = hoursText,
            notes = work.notes.orEmpty(),
            original = WorkOriginal(
                kmM = work.kmM,
                hoursS = work.hoursS,
                kmText = kmText,
                hoursText = hoursText,
                attributes = entry.attributes
                    .sortedBy { it.position }
                    .map { AttributeInput(id = it.id, name = it.name, value = it.value, unit = it.unit) },
            ),
            loading = false,
        )
    }

    /** A new work filled with [input], as proposed by a closure with "Crea lavoro". */
    fun filledFrom(input: WorkInput, usesHours: Boolean): WorkFormState = copy(
        title = input.title,
        status = input.status,
        date = input.workDate,
        km = input.kmM?.let(::kmText).orEmpty(),
        hours = if (usesHours) input.hoursS?.let(::hoursText).orEmpty() else "",
        notes = input.notes.orEmpty(),
        loading = false,
    )

    fun loadFailed(value: WorkFormFailure): WorkFormState = copy(loading = false, failure = value)

    fun withTitle(value: String): WorkFormState =
        edited(WorkFormError.TitleEmpty, WorkFormError.TitleTooLong) { copy(title = value) }

    fun withStatus(value: WorkStatus): WorkFormState = edited { copy(status = value) }

    /** A null [value] removes the date. */
    fun withDate(value: LocalDate?): WorkFormState = edited(WorkFormError.DateOutOfRange) { copy(date = value) }

    fun withKm(value: String): WorkFormState =
        edited(WorkFormError.KmEmpty, WorkFormError.KmInvalid, WorkFormError.KmTooHigh) {
            copy(km = ReadingFormState.sanitizeKm(value))
        }

    fun withHours(value: String): WorkFormState =
        edited(WorkFormError.HoursInvalid, WorkFormError.HoursTooHigh) {
            copy(hours = ReadingFormState.sanitizeHours(value))
        }

    fun withNotes(value: String): WorkFormState = edited { copy(notes = value) }

    fun withAddReading(value: Boolean): WorkFormState = if (busy) this else copy(addReading = value)

    /** Back from step 2, with the typed values intact and the counter switch off. */
    fun back(): WorkFormState =
        if (busy || saved) this else copy(confirmation = null, addReading = false, failure = blockingFailure())

    /**
     * Only the format of the hours is checked here, the rest is the domain's. With wrong hours the
     * other errors are added too, so they are all shown at once.
     */
    fun parse(usesHours: Boolean): WorkParse {
        val tenths = if (usesHours && hours.isNotBlank()) ReadingFormState.parseHourTenths(hours) else null
        val input = WorkInput(
            title = title,
            notes = notes,
            status = status,
            kmM = original?.takeIf { it.kmText == km }?.kmM
                ?: km.toLongOrNull()?.let(ManualUnits::kmToMeters),
            // Without hours nothing is sent: the domain keeps the stored ones.
            hoursS = original?.takeIf { usesHours && it.hoursText == hours }?.hoursS
                ?: tenths?.let(ManualUnits::hourTenthsToSeconds),
            workDate = date,
            attributes = original?.attributes.orEmpty(),
        )
        if (usesHours && hours.isNotBlank() && tenths == null) {
            val others = when (val result = WorkValidator.validate(input, usesHours)) {
                is Validation.Invalid -> result.errors
                is Validation.Valid -> emptyList()
            }
            return WorkParse.Invalid(others.toWorkFormErrors() + WorkFormError.HoursInvalid)
        }
        return WorkParse.Valid(input)
    }

    fun started(): WorkFormState = copy(busy = true, errors = emptySet(), failure = null)

    fun withErrors(errors: Set<WorkFormError>): WorkFormState =
        copy(errors = errors, confirmation = null, addReading = false, busy = false)

    /** Without a counter proposal the state stays [busy]: the work has to be written at once. */
    fun withCheck(result: CheckNewWorkResult, dateTaken: Boolean): WorkFormState = when (result) {
        is CheckNewWorkResult.Ready -> {
            val proposal = result.preview.counterProposal
            if (proposal == null) {
                this
            } else {
                copy(
                    confirmation = WorkConfirmation(result.preview.values, proposal, dateTaken),
                    addReading = false,
                    busy = false,
                )
            }
        }
        is CheckNewWorkResult.Invalid -> invalid(result.errors)
        CheckNewWorkResult.MotorcycleNotFound -> failed(WorkFormFailure.MotorcycleGone)
        is CheckNewWorkResult.InvalidFolder -> failed(WorkFormFailure.FolderGone)
    }

    /** A null [result] is an unexpected failure. */
    fun finished(result: SaveWorkResult?): WorkFormState = when (result) {
        is SaveWorkResult.Saved -> copy(busy = false, saved = true)
        is SaveWorkResult.Invalid -> invalid(result.errors)
        SaveWorkResult.MotorcycleNotFound -> failed(WorkFormFailure.MotorcycleGone)
        is SaveWorkResult.InvalidFolder -> failed(WorkFormFailure.FolderGone)
        SaveWorkResult.Rejected -> failed(WorkFormFailure.Rejected)
        SaveWorkResult.WorkNotFound ->
            failed(if (original != null) WorkFormFailure.WorkGone else WorkFormFailure.Unexpected)
        null -> failed(WorkFormFailure.Unexpected)
    }

    private fun invalid(domainErrors: List<WorkError>): WorkFormState {
        val mapped = domainErrors.toWorkFormErrors()
        return if (mapped.isEmpty()) failed(WorkFormFailure.Unexpected) else withErrors(mapped)
    }

    private fun failed(value: WorkFormFailure): WorkFormState = copy(busy = false, failure = value)

    private fun blockingFailure(): WorkFormFailure? = failure?.takeIf { it.blocking }

    private fun edited(vararg cleared: WorkFormError, change: WorkFormState.() -> WorkFormState): WorkFormState =
        if (busy) this else change().copy(errors = errors - cleared.toSet(), failure = blockingFailure())

    private fun kmText(kmM: Long): String =
        ReadingFormState.sanitizeKm(OdometerFormat.wholeKm(kmM).toString())

    private fun hoursText(hoursS: Long): String {
        val tenths = OdometerFormat.hourTenths(hoursS)
        val fraction = tenths % 10
        return if (fraction == 0L) "${tenths / 10}" else "${tenths / 10},$fraction"
    }
}
