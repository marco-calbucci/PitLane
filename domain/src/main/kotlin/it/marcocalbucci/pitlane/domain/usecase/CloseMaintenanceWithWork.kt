package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.model.HistoryEntry
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.PeriodicityChoice
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkInput
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import it.marcocalbucci.pitlane.domain.repository.FolderRepository
import it.marcocalbucci.pitlane.domain.repository.LinkedWorkPlan
import it.marcocalbucci.pitlane.domain.repository.MaintenanceRepository
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.rules.DestinationError
import it.marcocalbucci.pitlane.domain.rules.FolderError
import it.marcocalbucci.pitlane.domain.rules.FolderRules
import it.marcocalbucci.pitlane.domain.rules.FolderValidator
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.rules.WorkError
import it.marcocalbucci.pitlane.domain.rules.WorkValidator
import it.marcocalbucci.pitlane.domain.service.IdGenerator
import it.marcocalbucci.pitlane.domain.service.TimeProvider

/** Where the work created by a closure goes. */
sealed interface WorkDestination {
    /** A new subfolder of "Manutenzioni" named after the maintenance (duplicates allowed). */
    data object NewMaintenanceFolder : WorkDestination

    /** An existing not system folder of the same motorcycle. */
    data class Existing(val folderId: String) : WorkDestination
}

/** Prefill of the work form opened from the closure panel. */
object ClosureWorkDefaults {
    fun from(preview: ClosurePreview): WorkInput = WorkInput(
        title = preview.entry.maintenance.title,
        notes = preview.entry.maintenance.notes,
        status = WorkStatus.Done,
        kmM = preview.values.kmM,
        hoursS = preview.values.hoursS,
        workDate = preview.values.readingDate,
    )
}

sealed interface CloseWithWorkResult {
    /** [createdFolder] is null when the work went into an existing folder. */
    data class Closed(
        val history: HistoryEntry,
        val renewal: MaintenanceWithDues?,
        val skippedUnits: Set<DueUnit>,
        val reading: OdometerReading?,
        val work: WorkWithAttributes,
        val createdFolder: Folder?,
    ) : CloseWithWorkResult

    /** [check] is never [ClosureCheckResult.Ready]. */
    data class CheckFailed(val check: ClosureCheckResult) : CloseWithWorkResult

    data object ChoiceRequired : CloseWithWorkResult

    data class NoNextDue(val skippedUnits: Set<DueUnit>) : CloseWithWorkResult

    data class InvalidWork(val errors: List<WorkError>) : CloseWithWorkResult

    /** The [WorkDestination.Existing] folder is not a valid container. */
    data class InvalidFolder(val reason: DestinationError) : CloseWithWorkResult

    /** The maintenance title is not a valid folder name (possible only with imported data). */
    data class InvalidFolderName(val errors: List<FolderError>) : CloseWithWorkResult

    /** The motorcycle has no "Manutenzioni" folder: the domain has no name to create it. */
    data object SystemFolderMissing : CloseWithWorkResult

    /** The database refused the write because the situation changed meanwhile; nothing was written. */
    data object Rejected : CloseWithWorkResult
}

/**
 * "Crea lavoro": closes a maintenance and creates the linked work in one write. The only counter
 * proposal is the one of the closure ([CounterProposals] through [CheckClosure]): the work adds
 * none. The history row keeps the closure values; the work keeps those of its own form.
 */
class CloseMaintenanceWithWork(
    private val check: CheckClosure,
    private val motorcycles: MotorcycleRepository,
    private val maintenances: MaintenanceRepository,
    private val folders: FolderRepository,
    private val ids: IdGenerator,
    private val time: TimeProvider,
) {
    /**
     * [keepPeriodicity] and [updateCounter] behave as in [CloseMaintenance]. Attributes of [work]
     * are new ones, with a null id.
     */
    suspend operator fun invoke(
        maintenanceId: String,
        closure: ClosureInput,
        work: WorkInput,
        destination: WorkDestination = WorkDestination.NewMaintenanceFolder,
        keepPeriodicity: Boolean? = null,
        updateCounter: Boolean = false,
    ): CloseWithWorkResult {
        require(work.attributes.all { it.id == null }) { "new attributes have no id" }
        val preview = when (val result = check(maintenanceId, closure)) {
            is ClosureCheckResult.Ready -> result.preview
            else -> return CloseWithWorkResult.CheckFailed(result)
        }
        val choice = preview.periodicityChoice(keepPeriodicity)
            ?: return CloseWithWorkResult.ChoiceRequired
        if (choice == PeriodicityChoice.Kept && !preview.canKeep) {
            return CloseWithWorkResult.NoNextDue(preview.skippedUnits)
        }

        val maintenance = preview.entry.maintenance
        val motorcycleId = maintenance.motorcycleId
        val motorcycle = motorcycles.find(motorcycleId)
            ?: return CloseWithWorkResult.CheckFailed(ClosureCheckResult.MotorcycleNotFound)
        val values = when (val result = WorkValidator.validate(work, motorcycle.usesHours)) {
            is Validation.Invalid -> return CloseWithWorkResult.InvalidWork(result.errors)
            is Validation.Valid -> result.value
        }

        // Id of the system folder (new subfolder) or the validated existing folder, and the name.
        val parentId: String
        val folderName: String?
        when (destination) {
            is WorkDestination.Existing -> {
                FolderRules.destinationError(motorcycleId, folders.find(destination.folderId))?.let {
                    return CloseWithWorkResult.InvalidFolder(it)
                }
                parentId = destination.folderId
                folderName = null
            }
            WorkDestination.NewMaintenanceFolder -> {
                val system = folders.listAll(motorcycleId).firstOrNull { it.isSystem }
                    ?: return CloseWithWorkResult.SystemFolderMissing
                parentId = system.id
                folderName = when (val result = FolderValidator.validate(maintenance.title)) {
                    is Validation.Invalid -> return CloseWithWorkResult.InvalidFolderName(result.errors)
                    is Validation.Valid -> result.value
                }
            }
        }

        val now = time.now()
        val plan = preview.toPlan(choice, updateCounter, ids, now)
        val newFolder = folderName?.let {
            Folder(
                id = ids.newId(),
                motorcycleId = motorcycleId,
                parentId = parentId,
                name = it,
                isSystem = false,
                createdAt = now,
            )
        }
        val workId = ids.newId()
        val entry = WorkWithAttributes(
            work = Work(
                id = workId,
                motorcycleId = motorcycleId,
                folderId = newFolder?.id ?: parentId,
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
        val history = plan.history.copy(workId = workId, hadLinkedWork = true, linkedWorkAlive = true)
        val applied = maintenances.applyClosure(
            plan.copy(history = history, work = LinkedWorkPlan(entry, newFolder)),
        )
        if (!applied) return CloseWithWorkResult.Rejected
        val skipped = if (plan.renewal != null) preview.skippedUnits else emptySet()
        return CloseWithWorkResult.Closed(history, plan.renewal, skipped, plan.reading, entry, newFolder)
    }
}
