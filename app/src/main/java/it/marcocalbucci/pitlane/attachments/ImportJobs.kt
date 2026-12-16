package it.marcocalbucci.pitlane.attachments

import it.marcocalbucci.pitlane.domain.model.AttachmentKind
import it.marcocalbucci.pitlane.domain.model.AttachmentOwner

sealed interface ImportStatus {
    data object Running : ImportStatus

    data class Failed(val failure: ImportFailure) : ImportStatus
}

/** One import not yet saved, or failed and not yet closed. [kind] is null until the source is read. */
data class ImportJob(
    val id: String,
    val owner: AttachmentOwner,
    val kind: AttachmentKind?,
    val status: ImportStatus = ImportStatus.Running,
)

/**
 * Pure state transitions of the job list. A running import cannot be cancelled: it leaves the list
 * only by succeeding. A failed one stays until it is dismissed.
 */
object ImportJobs {
    fun started(jobs: List<ImportJob>, job: ImportJob): List<ImportJob> = jobs + job

    fun identified(jobs: List<ImportJob>, id: String, kind: AttachmentKind): List<ImportJob> =
        jobs.map { if (it.isRunning(id)) it.copy(kind = kind) else it }

    fun succeeded(jobs: List<ImportJob>, id: String): List<ImportJob> = jobs.filterNot { it.isRunning(id) }

    fun failed(jobs: List<ImportJob>, id: String, failure: ImportFailure): List<ImportJob> =
        jobs.map { if (it.isRunning(id)) it.copy(status = ImportStatus.Failed(failure)) else it }

    fun dismissed(jobs: List<ImportJob>, id: String): List<ImportJob> =
        jobs.filterNot { it.id == id && it.status is ImportStatus.Failed }

    private fun ImportJob.isRunning(jobId: String): Boolean = id == jobId && status == ImportStatus.Running
}
