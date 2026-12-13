package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.usecase.ChangeWorkResult
import it.marcocalbucci.pitlane.domain.usecase.WorkDetail

// Pure logic of the work detail: no Android dependencies.

/** The quick status change in progress, or its failure. */
enum class StatusChange { Idle, Running, Failed }

/** What the detail screen shows: nothing yet, a missing work, or the work. */
sealed interface WorkDetailState {
    data object Loading : WorkDetailState

    data object NotFound : WorkDetailState

    data class Loaded(
        val detail: WorkDetail,
        val changingStatus: Boolean = false,
        val statusFailed: Boolean = false,
    ) : WorkDetailState {
        /** False while a change is running (no double tap) and for the status already set. */
        fun canChangeTo(status: WorkStatus): Boolean = !changingStatus && detail.entry.work.status != status

        /** An edit opened while the status is being written would load, and save back, the old one. */
        val canEdit: Boolean get() = !changingStatus
    }
}

fun workDetailStateOf(detail: WorkDetail?, change: StatusChange): WorkDetailState =
    if (detail == null) {
        WorkDetailState.NotFound
    } else {
        WorkDetailState.Loaded(
            detail = detail,
            changingStatus = change == StatusChange.Running,
            statusFailed = change == StatusChange.Failed,
        )
    }

/** A null [result] is an unexpected failure. A work that is gone shows itself as not found. */
fun statusChangeAfter(result: ChangeWorkResult?): StatusChange = when (result) {
    ChangeWorkResult.Changed, ChangeWorkResult.WorkNotFound -> StatusChange.Idle
    ChangeWorkResult.Rejected, is ChangeWorkResult.InvalidDestination, null -> StatusChange.Failed
}
