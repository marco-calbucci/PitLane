package it.marcocalbucci.pitlane.ui.maintenance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.usecase.DeleteMaintenance
import it.marcocalbucci.pitlane.domain.usecase.DeleteMaintenanceResult
import it.marcocalbucci.pitlane.domain.usecase.MaintenanceDetail
import it.marcocalbucci.pitlane.domain.usecase.ObserveMaintenanceDetail
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the detail screen shows: nothing yet, a missing maintenance, the maintenance, or "gone". */
sealed interface MaintenanceDetailState {
    data object Loading : MaintenanceDetailState
    data object NotFound : MaintenanceDetailState
    data class Loaded(
        val detail: MaintenanceDetail,
        val deleting: Boolean = false,
        val deleteFailed: Boolean = false,
    ) : MaintenanceDetailState

    /** Deleted (or periodicity removed) from this screen: it has to be closed. */
    data object Deleted : MaintenanceDetailState
}

private enum class Deletion { Idle, Running, Done, Failed }

/**
 * One maintenance of one motorcycle, with its deletion (for a suspended one: the removal of the
 * periodicity). Scope: the back stack entry of the detail route. `Loading` is the initial value, so a missing maintenance is never announced before the
 * first emission of the use case; while deleting, the vanished maintenance is not announced either.
 */
class MaintenanceDetailViewModel(
    observeDetail: ObserveMaintenanceDetail,
    private val deleteMaintenance: DeleteMaintenance,
    motorcycle: Motorcycle,
    private val maintenanceId: String,
) : ViewModel() {

    private val deletion = MutableStateFlow(Deletion.Idle)

    val state: StateFlow<MaintenanceDetailState> =
        combine(observeDetail(motorcycle, maintenanceId), deletion) { detail, deletion ->
            // While the periodicity is being removed, the changed maintenance is not drawn.
            val removed = deletion == Deletion.Running && detail != null &&
                detail.entry.maintenance.status == MaintenanceStatus.Closed &&
                detail.entry.maintenance.periodicity == Periodicity.None
            when {
                deletion == Deletion.Done -> MaintenanceDetailState.Deleted
                detail != null && !removed -> MaintenanceDetailState.Loaded(
                    detail = detail,
                    deleting = deletion == Deletion.Running,
                    deleteFailed = deletion == Deletion.Failed,
                )
                deletion == Deletion.Running -> MaintenanceDetailState.Loading
                else -> MaintenanceDetailState.NotFound
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), MaintenanceDetailState.Loading)

    fun delete() {
        if (deletion.value == Deletion.Running || deletion.value == Deletion.Done) return
        deletion.value = Deletion.Running
        viewModelScope.launch {
            deletion.value = try {
                when (deleteMaintenance(maintenanceId)) {
                    DeleteMaintenanceResult.Deleted,
                    DeleteMaintenanceResult.PeriodicityRemoved,
                    DeleteMaintenanceResult.NotFound -> Deletion.Done
                    DeleteMaintenanceResult.NotAllowed -> Deletion.Failed
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Deletion.Failed
            }
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        fun factory(container: AppContainer, motorcycle: Motorcycle, maintenanceId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    MaintenanceDetailViewModel(
                        observeDetail = container.observeMaintenanceDetail,
                        deleteMaintenance = container.deleteMaintenance,
                        motorcycle = motorcycle,
                        maintenanceId = maintenanceId,
                    )
                }
            }
    }
}
