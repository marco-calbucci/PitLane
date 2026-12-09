package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.AttributeInput
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.ReadingInput
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkAttribute
import it.marcocalbucci.pitlane.domain.model.WorkInput
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import it.marcocalbucci.pitlane.domain.repository.FolderRepository
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.repository.OdometerRepository
import it.marcocalbucci.pitlane.domain.repository.WorkRepository
import it.marcocalbucci.pitlane.domain.rules.DestinationError
import it.marcocalbucci.pitlane.domain.rules.FolderRules
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.rules.WorkError
import it.marcocalbucci.pitlane.domain.rules.WorkValidator
import it.marcocalbucci.pitlane.domain.service.IdGenerator
import it.marcocalbucci.pitlane.domain.service.TimeProvider

/** [counterProposal] is the reading the app offers to add; the UI shows it as a switch, off by default. */
data class NewWorkPreview(
    /** Validated and normalized values. */
    val values: WorkInput,
    val counterProposal: CounterProposal?,
)

sealed interface CheckNewWorkResult {
    data class Ready(val preview: NewWorkPreview) : CheckNewWorkResult

    data class Invalid(val errors: List<WorkError>) : CheckNewWorkResult

    data object MotorcycleNotFound : CheckNewWorkResult

    /** The root is not a valid container for a work: it must go inside a (not system) folder. */
    data class InvalidFolder(val reason: DestinationError) : CheckNewWorkResult
}

/**
 * Validates a new work and computes the counter proposal. Writes nothing. The proposal uses the
 * same rule as the closures ([CounterProposals]) with the date of the work, or today if missing;
 * there is none for a work still to do (its km may be only planned), nor for a future date.
 */
class CheckNewWork(
    private val motorcycles: MotorcycleRepository,
    private val folders: FolderRepository,
    private val odometer: OdometerRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(motorcycleId: String, folderId: String, input: WorkInput): CheckNewWorkResult {
        val motorcycle = motorcycles.find(motorcycleId) ?: return CheckNewWorkResult.MotorcycleNotFound
        val values = when (val result = WorkValidator.validate(input, motorcycle.usesHours)) {
            is Validation.Invalid -> return CheckNewWorkResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        FolderRules.destinationError(motorcycleId, folders.find(folderId))?.let {
            return CheckNewWorkResult.InvalidFolder(it)
        }
        val today = time.today()
        val date = values.workDate ?: today
        val kmM = checkNotNull(values.kmM) { "validated input has km" }
        val proposal = if (values.status == WorkStatus.Todo || date.isAfter(today)) {
            null
        } else {
            CounterProposals.of(ReadingInput(date, kmM, values.hoursS), odometer.history(motorcycleId))
        }
        return CheckNewWorkResult.Ready(NewWorkPreview(values, proposal))
    }
}

sealed interface SaveWorkResult {
    /** [reading] is the manual reading written together with the work, if any. */
    data class Saved(val entry: WorkWithAttributes, val reading: OdometerReading? = null) : SaveWorkResult

    data class Invalid(val errors: List<WorkError>) : SaveWorkResult

    data object MotorcycleNotFound : SaveWorkResult

    data object WorkNotFound : SaveWorkResult

    data class InvalidFolder(val reason: DestinationError) : SaveWorkResult

    /** The database refused the write because the situation changed meanwhile; nothing was written. */
    data object Rejected : SaveWorkResult
}

/**
 * Creates a work in a folder. With [addProposedReading] the counter proposal of [CheckNewWork]
 * is written as a manual reading in the same transaction (ignored if there is no proposal).
 * New attributes must have a null id.
 */
class CreateWork(
    private val check: CheckNewWork,
    private val works: WorkRepository,
    private val ids: IdGenerator,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(
        motorcycleId: String,
        folderId: String,
        input: WorkInput,
        addProposedReading: Boolean = false,
    ): SaveWorkResult {
        require(input.attributes.all { it.id == null }) { "new attributes have no id" }
        val preview = when (val result = check(motorcycleId, folderId, input)) {
            is CheckNewWorkResult.Invalid -> return SaveWorkResult.Invalid(result.errors)
            CheckNewWorkResult.MotorcycleNotFound -> return SaveWorkResult.MotorcycleNotFound
            is CheckNewWorkResult.InvalidFolder -> return SaveWorkResult.InvalidFolder(result.reason)
            is CheckNewWorkResult.Ready -> result.preview
        }
        val values = preview.values
        val now = time.now()
        val workId = ids.newId()
        val entry = WorkWithAttributes(
            work = Work(
                id = workId,
                motorcycleId = motorcycleId,
                folderId = folderId,
                title = values.title,
                notes = values.notes,
                status = values.status,
                kmM = checkNotNull(values.kmM) { "validated input has km" },
                hoursS = values.hoursS,
                workDate = values.workDate,
                archivedAt = null,
                createdAt = now,
            ),
            attributes = values.attributes.toAttributes(workId) { ids.newId() },
        )
        val reading = preview.counterProposal?.takeIf { addProposedReading }?.input?.let {
            OdometerReading(
                id = ids.newId(),
                motorcycleId = motorcycleId,
                readingDate = it.readingDate,
                kmM = it.kmM,
                hoursS = it.hoursS,
                notes = null,
                source = ReadingSource.Manual,
                createdAt = now,
            )
        }
        return if (works.create(entry, reading, now)) SaveWorkResult.Saved(entry, reading) else SaveWorkResult.Rejected
    }
}

/**
 * Edits a work, archived ones included. Folder, archive and creation time are not touched.
 * Attributes with a known id are updated, without id inserted, left out deleted; an id
 * that does not belong to the work is a programming error. When the motorcycle does not use hours
 * the stored hours are kept.
 */
class UpdateWork(
    private val motorcycles: MotorcycleRepository,
    private val works: WorkRepository,
    private val ids: IdGenerator,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(workId: String, input: WorkInput): SaveWorkResult {
        val old = works.find(workId) ?: return SaveWorkResult.WorkNotFound
        val motorcycle = motorcycles.find(old.work.motorcycleId) ?: return SaveWorkResult.MotorcycleNotFound
        val knownIds = old.attributes.map { it.id }.toSet()
        val sentIds = input.attributes.mapNotNull { it.id }
        require(sentIds.all { it in knownIds }) { "unknown attribute id" }
        require(sentIds.toSet().size == sentIds.size) { "duplicate attribute id" }
        val values = when (val result = WorkValidator.validate(input, motorcycle.usesHours)) {
            is Validation.Invalid -> return SaveWorkResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        val entry = WorkWithAttributes(
            work = old.work.copy(
                title = values.title,
                notes = values.notes,
                status = values.status,
                kmM = checkNotNull(values.kmM) { "validated input has km" },
                hoursS = if (motorcycle.usesHours) values.hoursS else old.work.hoursS,
                workDate = values.workDate,
            ),
            attributes = values.attributes.toAttributes(workId) { ids.newId() },
        )
        return if (works.update(entry, time.now())) SaveWorkResult.Saved(entry) else SaveWorkResult.WorkNotFound
    }
}

/** Validated inputs to attributes, positions 0..n in the order given. */
internal fun List<AttributeInput>.toAttributes(workId: String, newId: () -> String): List<WorkAttribute> =
    mapIndexed { index, attribute ->
        WorkAttribute(
            id = attribute.id ?: newId(),
            workId = workId,
            name = attribute.name,
            value = checkNotNull(attribute.value) { "validated attribute has a value" },
            unit = attribute.unit,
            position = index,
        )
    }
