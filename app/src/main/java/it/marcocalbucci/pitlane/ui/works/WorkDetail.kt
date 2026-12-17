package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.usecase.ChangeWorkResult
import it.marcocalbucci.pitlane.domain.usecase.CheckWorkDeletionResult
import it.marcocalbucci.pitlane.domain.usecase.DeleteWorkResult
import it.marcocalbucci.pitlane.domain.usecase.WorkDetail

// Pure logic of the work detail: no Android dependencies.

/** The quick status change in progress, or its failure. */
enum class StatusChange { Idle, Running, Failed }

/** The archive or restore in progress, or its failure. */
enum class ArchiveChange { Idle, Running, Failed }

/** The archive action the menu offers: the opposite of the work's current state. */
enum class ArchiveAction { Archive, Restore }

fun archiveActionFor(archived: Boolean): ArchiveAction =
    if (archived) ArchiveAction.Restore else ArchiveAction.Archive

/** A null [result] is an unexpected failure. A work that is gone shows itself as not found. */
fun archiveChangeAfter(result: ChangeWorkResult?): ArchiveChange = when (result) {
    ChangeWorkResult.Changed, ChangeWorkResult.WorkNotFound -> ArchiveChange.Idle
    ChangeWorkResult.Rejected, is ChangeWorkResult.InvalidDestination, null -> ArchiveChange.Failed
}

/** A maintenance that the deletion reopens; [periodic] if its periodicity stays active. */
data class ReopenedTitle(val title: String, val periodic: Boolean)

/** Where "Elimina" is. */
sealed interface WorkDeletion {
    data object Idle : WorkDeletion

    /** Reading what the deletion would reopen. */
    data object Checking : WorkDeletion

    /** [attachments] counts those of the work and of its disassembly steps. */
    data class Confirm(
        val title: String,
        val reopened: List<ReopenedTitle>,
        val attachments: Int = 0,
    ) : WorkDeletion

    data object Deleting : WorkDeletion

    data object Failed : WorkDeletion

    /** The work is gone: the detail closes. */
    data object Deleted : WorkDeletion

    /** While true no other action can start. */
    val isBusy: Boolean get() = this != Idle && this != Failed
}

/** A null [result] is an unexpected failure. A work that is gone shows itself as not found. */
fun workDeletionAfterCheck(result: CheckWorkDeletionResult?, attachments: Int = 0): WorkDeletion = when (result) {
    is CheckWorkDeletionResult.Ready -> WorkDeletion.Confirm(
        title = result.work.title,
        reopened = result.reopened.map {
            ReopenedTitle(it.entry.maintenance.title, it.periodicity == Periodicity.Active)
        },
        attachments = attachments,
    )
    CheckWorkDeletionResult.WorkNotFound -> WorkDeletion.Idle
    null -> WorkDeletion.Failed
}

/** A null [result] is an unexpected failure. */
fun workDeletionAfterDelete(result: DeleteWorkResult?): WorkDeletion = when (result) {
    is DeleteWorkResult.Deleted, DeleteWorkResult.WorkNotFound -> WorkDeletion.Deleted
    DeleteWorkResult.Rejected, null -> WorkDeletion.Failed
}

/** Titles listed in the confirmation; the others are only counted. */
const val MAX_REOPENED_TITLES = 5

/**
 * The text of the confirmation: [message], [attachmentsLine] if there are attachments, then, if
 * something is reopened, [header] and one line per maintenance. [others] is used only beyond
 * [MAX_REOPENED_TITLES].
 */
fun workDeleteText(
    message: String,
    header: String,
    periodicMark: String,
    others: String,
    reopened: List<ReopenedTitle>,
    attachmentsLine: String? = null,
): String {
    val intro = listOfNotNull(message, attachmentsLine).joinToString("\n")
    if (reopened.isEmpty()) return intro
    val lines = reopened.take(MAX_REOPENED_TITLES).map {
        if (it.periodic) "• ${it.title} $periodicMark" else "• ${it.title}"
    }
    val rest = if (reopened.size > MAX_REOPENED_TITLES) listOf(others) else emptyList()
    return (listOf(intro, "", header) + lines + rest).joinToString("\n")
}

/** What the detail screen shows: nothing yet, a missing work, the work, or a deleted one. */
sealed interface WorkDetailState {
    data object Loading : WorkDetailState

    data object NotFound : WorkDetailState

    /** Deleted from here: the screen leaves. */
    data object Deleted : WorkDetailState

    data class Loaded(
        val detail: WorkDetail,
        val changingStatus: Boolean = false,
        val statusFailed: Boolean = false,
        val deletion: WorkDeletion = WorkDeletion.Idle,
        val changingArchive: Boolean = false,
        val archiveFailed: Boolean = false,
    ) : WorkDetailState {
        val archived: Boolean get() = detail.entry.work.archived

        /** "Archivia" or "Ripristina", whichever applies to the work now. */
        val archiveAction: ArchiveAction get() = archiveActionFor(archived)

        /**
         * Menu and chips. An edit opened while the status is being written would load, and save
         * back, the old one; nothing else starts while the archive is being changed or the work is
         * being deleted.
         */
        val canAct: Boolean get() = !changingStatus && !changingArchive && !deletion.isBusy

        /** False while an operation is running (no double tap) and for the status already set. */
        fun canChangeTo(status: WorkStatus): Boolean = canAct && detail.entry.work.status != status
    }
}

fun workDetailStateOf(
    detail: WorkDetail?,
    change: StatusChange,
    deletion: WorkDeletion = WorkDeletion.Idle,
    archive: ArchiveChange = ArchiveChange.Idle,
): WorkDetailState = when {
    deletion == WorkDeletion.Deleted -> WorkDetailState.Deleted
    detail != null -> WorkDetailState.Loaded(
        detail = detail,
        changingStatus = change == StatusChange.Running,
        statusFailed = change == StatusChange.Failed,
        deletion = deletion,
        changingArchive = archive == ArchiveChange.Running,
        archiveFailed = archive == ArchiveChange.Failed,
    )
    // The write can reach the observed data before its result: no flash of "not found".
    deletion == WorkDeletion.Deleting -> WorkDetailState.Loading
    else -> WorkDetailState.NotFound
}

/** A null [result] is an unexpected failure. A work that is gone shows itself as not found. */
fun statusChangeAfter(result: ChangeWorkResult?): StatusChange = when (result) {
    ChangeWorkResult.Changed, ChangeWorkResult.WorkNotFound -> StatusChange.Idle
    ChangeWorkResult.Rejected, is ChangeWorkResult.InvalidDestination, null -> StatusChange.Failed
}
