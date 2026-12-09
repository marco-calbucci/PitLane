package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.repository.FolderRepository
import it.marcocalbucci.pitlane.domain.repository.WorkRepository
import it.marcocalbucci.pitlane.domain.rules.DestinationError
import it.marcocalbucci.pitlane.domain.rules.FolderRules
import it.marcocalbucci.pitlane.domain.service.TimeProvider

sealed interface ChangeWorkResult {
    data object Changed : ChangeWorkResult

    data object WorkNotFound : ChangeWorkResult

    data class InvalidDestination(val reason: DestinationError) : ChangeWorkResult

    /** The database refused the write because the situation changed meanwhile; nothing was written. */
    data object Rejected : ChangeWorkResult
}

/** Quick status change, with free transitions. The same status writes nothing. */
class SetWorkStatus(
    private val works: WorkRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(workId: String, status: WorkStatus): ChangeWorkResult {
        val entry = works.find(workId) ?: return ChangeWorkResult.WorkNotFound
        if (entry.work.status == status) return ChangeWorkResult.Changed
        return if (works.setStatus(workId, status, time.now())) ChangeWorkResult.Changed else ChangeWorkResult.WorkNotFound
    }
}

/** Moves a work to another folder of the same motorcycle (never the root or the system folder). */
class MoveWork(
    private val works: WorkRepository,
    private val folders: FolderRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(workId: String, folderId: String): ChangeWorkResult {
        val entry = works.find(workId) ?: return ChangeWorkResult.WorkNotFound
        FolderRules.destinationError(entry.work.motorcycleId, folders.find(folderId))?.let {
            return ChangeWorkResult.InvalidDestination(it)
        }
        if (entry.work.folderId == folderId) return ChangeWorkResult.Changed
        return if (works.move(workId, folderId, time.now())) ChangeWorkResult.Changed else ChangeWorkResult.Rejected
    }
}

/** Archiving twice keeps the first archive time and writes nothing. */
class ArchiveWork(
    private val works: WorkRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(workId: String): ChangeWorkResult {
        val entry = works.find(workId) ?: return ChangeWorkResult.WorkNotFound
        if (entry.work.archived) return ChangeWorkResult.Changed
        val now = time.now()
        return if (works.setArchived(workId, now, now)) ChangeWorkResult.Changed else ChangeWorkResult.WorkNotFound
    }
}

/** Brings an archived work back to its own folder. A work that is not archived writes nothing. */
class RestoreWork(
    private val works: WorkRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(workId: String): ChangeWorkResult {
        val entry = works.find(workId) ?: return ChangeWorkResult.WorkNotFound
        if (!entry.work.archived) return ChangeWorkResult.Changed
        return if (works.setArchived(workId, null, time.now())) ChangeWorkResult.Changed else ChangeWorkResult.WorkNotFound
    }
}
