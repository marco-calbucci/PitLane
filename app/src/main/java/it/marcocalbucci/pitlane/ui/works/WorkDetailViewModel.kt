package it.marcocalbucci.pitlane.ui.works

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.usecase.ArchiveWork
import it.marcocalbucci.pitlane.domain.usecase.CheckWorkDeletion
import it.marcocalbucci.pitlane.domain.usecase.CheckWorkDeletionResult
import it.marcocalbucci.pitlane.domain.usecase.DeleteWork
import it.marcocalbucci.pitlane.domain.usecase.ObserveWorkAttachments
import it.marcocalbucci.pitlane.domain.usecase.ObserveWorkDetail
import it.marcocalbucci.pitlane.domain.usecase.RestoreWork
import it.marcocalbucci.pitlane.domain.usecase.SetWorkStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * One work of one motorcycle, with its quick status change, its archive/restore and its deletion. Scope: the back stack
 * entry of the detail route. `Loading` is the initial value, so a missing work is never announced
 * before the first emission of the use case.
 */
class WorkDetailViewModel(
    observeDetail: ObserveWorkDetail,
    private val setWorkStatus: SetWorkStatus,
    private val archiveWork: ArchiveWork,
    private val restoreWork: RestoreWork,
    private val checkWorkDeletion: CheckWorkDeletion,
    private val deleteWork: DeleteWork,
    private val observeWorkAttachments: ObserveWorkAttachments,
    motorcycleId: String,
    private val workId: String,
) : ViewModel() {

    private val change = MutableStateFlow(StatusChange.Idle)
    private val deletion = MutableStateFlow<WorkDeletion>(WorkDeletion.Idle)
    private val archiveChange = MutableStateFlow(ArchiveChange.Idle)

    val state: StateFlow<WorkDetailState> =
        combine(observeDetail(motorcycleId, workId), change, deletion, archiveChange) { detail, change, deletion, archive ->
            workDetailStateOf(detail, change, deletion, archive)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), WorkDetailState.Loading)

    /** The state may lag behind the flags: actions check these too, so a second tap never gets through. */
    private val isBusy: Boolean
        get() = change.value == StatusChange.Running ||
            archiveChange.value == ArchiveChange.Running ||
            deletion.value.isBusy

    fun changeStatus(status: WorkStatus) {
        val loaded = state.value as? WorkDetailState.Loaded ?: return
        if (isBusy || !loaded.canChangeTo(status)) return
        deletion.value = WorkDeletion.Idle
        archiveChange.value = ArchiveChange.Idle
        change.value = StatusChange.Running
        viewModelScope.launch {
            change.value = try {
                statusChangeAfter(setWorkStatus(workId, status))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                statusChangeAfter(null)
            }
        }
    }

    /** "Archivia": only for a work that is not archived yet. */
    fun archive() = changeArchive(restore = false)

    /** "Ripristina": only for an archived work; the detail stays open. */
    fun restore() = changeArchive(restore = true)

    private fun changeArchive(restore: Boolean) {
        val loaded = state.value as? WorkDetailState.Loaded ?: return
        if (isBusy || !loaded.canAct || loaded.archived != restore) return
        deletion.value = WorkDeletion.Idle
        change.value = StatusChange.Idle
        archiveChange.value = ArchiveChange.Running
        viewModelScope.launch {
            archiveChange.value = try {
                archiveChangeAfter(if (restore) restoreWork(workId) else archiveWork(workId))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                archiveChangeAfter(null)
            }
        }
    }

    /** "Elimina": reads what would be reopened and lost, then asks for confirmation. */
    fun askDelete() {
        if (state.value !is WorkDetailState.Loaded || isBusy) return
        change.value = StatusChange.Idle
        archiveChange.value = ArchiveChange.Idle
        deletion.value = WorkDeletion.Checking
        viewModelScope.launch {
            deletion.value = try {
                val result = checkWorkDeletion(workId)
                val attachments = if (result is CheckWorkDeletionResult.Ready) {
                    observeWorkAttachments(workId).first().size
                } else {
                    0
                }
                workDeletionAfterCheck(result, attachments)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                workDeletionAfterCheck(null)
            }
        }
    }

    fun confirmDelete() {
        if (deletion.value !is WorkDeletion.Confirm) return
        deletion.value = WorkDeletion.Deleting
        viewModelScope.launch {
            deletion.value = try {
                workDeletionAfterDelete(deleteWork(workId))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                workDeletionAfterDelete(null)
            }
        }
    }

    /** The confirmation is closed without deleting; no effect once the deletion has started. */
    fun dismissDelete() {
        deletion.update { if (it is WorkDeletion.Confirm) WorkDeletion.Idle else it }
    }

    /** Before opening another panel: an old failure is not left on screen. */
    fun clearErrors() {
        change.compareAndSet(StatusChange.Failed, StatusChange.Idle)
        archiveChange.compareAndSet(ArchiveChange.Failed, ArchiveChange.Idle)
        deletion.compareAndSet(WorkDeletion.Failed, WorkDeletion.Idle)
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        fun factory(container: AppContainer, motorcycleId: String, workId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    WorkDetailViewModel(
                        observeDetail = container.observeWorkDetail,
                        setWorkStatus = container.setWorkStatus,
                        archiveWork = container.archiveWork,
                        restoreWork = container.restoreWork,
                        checkWorkDeletion = container.checkWorkDeletion,
                        deleteWork = container.deleteWork,
                        observeWorkAttachments = container.observeWorkAttachments,
                        motorcycleId = motorcycleId,
                        workId = workId,
                    )
                }
            }
    }
}
