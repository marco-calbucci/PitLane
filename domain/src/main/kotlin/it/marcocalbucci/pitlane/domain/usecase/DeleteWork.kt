package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.repository.MaintenanceReopening
import it.marcocalbucci.pitlane.domain.repository.MaintenanceRepository
import it.marcocalbucci.pitlane.domain.repository.WorkDeletionPlan
import it.marcocalbucci.pitlane.domain.repository.WorkRepository
import it.marcocalbucci.pitlane.domain.rules.ReopeningRules
import it.marcocalbucci.pitlane.domain.service.TimeProvider
import kotlinx.coroutines.flow.first

/** A maintenance that the deletion reopens, with the periodicity it will have. */
data class ReopenedMaintenance(
    val entry: MaintenanceWithDues,
    val periodicity: Periodicity,
)

sealed interface CheckWorkDeletionResult {
    /** [reopened] is the summary the app shows before deleting. */
    data class Ready(val work: Work, val reopened: List<ReopenedMaintenance>) : CheckWorkDeletionResult

    data object WorkNotFound : CheckWorkDeletionResult
}

/**
 * Computes what the deletion of a work would reopen: the closed maintenances with a history row
 * linked to it. Rows without a work id (purged work) reopen nothing. Writes nothing.
 */
class CheckWorkDeletion(
    private val works: WorkRepository,
    private val maintenances: MaintenanceRepository,
) {
    suspend operator fun invoke(workId: String): CheckWorkDeletionResult {
        val work = works.find(workId)?.work ?: return CheckWorkDeletionResult.WorkNotFound
        val reopened = maintenances.observeHistory(work.motorcycleId).first()
            .filter { it.hadLinkedWork && it.workId == workId }
            // The history comes latest first: the latest closure of a maintenance decides.
            .distinctBy { it.maintenanceId }
            .mapNotNull { row ->
                val entry = maintenances.find(row.maintenanceId)
                    ?.takeIf { it.maintenance.status == MaintenanceStatus.Closed }
                    ?: return@mapNotNull null
                ReopenedMaintenance(
                    entry,
                    ReopeningRules.periodicityAfter(row.periodicityChoice, entry.maintenance.periodicity),
                )
            }
        return CheckWorkDeletionResult.Ready(work, reopened)
    }
}

sealed interface DeleteWorkResult {
    data class Deleted(val reopenedIds: List<String>) : DeleteWorkResult

    data object WorkNotFound : DeleteWorkResult

    /** The database refused the write because the situation changed meanwhile; nothing was written. */
    data object Rejected : DeleteWorkResult
}

/**
 * Logical deletion of a work (archived ones included) with its children, reopening the linked
 * maintenances in the same write. The history rows stay and then show a deleted work. Readings
 * written by the closures and renewals are not touched.
 */
class DeleteWork(
    private val check: CheckWorkDeletion,
    private val works: WorkRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(workId: String): DeleteWorkResult {
        val ready = when (val result = check(workId)) {
            is CheckWorkDeletionResult.Ready -> result
            CheckWorkDeletionResult.WorkNotFound -> return DeleteWorkResult.WorkNotFound
        }
        val plan = WorkDeletionPlan(
            workId = workId,
            reopenings = ready.reopened.map { MaintenanceReopening(it.entry.id, it.periodicity) },
            now = time.now(),
        )
        return if (works.softDeleteCascade(plan)) {
            DeleteWorkResult.Deleted(plan.reopenings.map { it.maintenanceId })
        } else {
            DeleteWorkResult.Rejected
        }
    }
}
