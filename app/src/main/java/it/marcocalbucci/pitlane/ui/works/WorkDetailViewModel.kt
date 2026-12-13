package it.marcocalbucci.pitlane.ui.works

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.usecase.ObserveWorkDetail
import it.marcocalbucci.pitlane.domain.usecase.SetWorkStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * One work of one motorcycle, with its quick status change. Scope: the back stack entry of the
 * detail route. `Loading` is the initial value, so a missing work is never announced before the
 * first emission of the use case.
 */
class WorkDetailViewModel(
    observeDetail: ObserveWorkDetail,
    private val setWorkStatus: SetWorkStatus,
    motorcycleId: String,
    private val workId: String,
) : ViewModel() {

    private val change = MutableStateFlow(StatusChange.Idle)

    val state: StateFlow<WorkDetailState> =
        combine(observeDetail(motorcycleId, workId), change) { detail, change ->
            workDetailStateOf(detail, change)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), WorkDetailState.Loading)

    fun changeStatus(status: WorkStatus) {
        val loaded = state.value as? WorkDetailState.Loaded ?: return
        // The state may lag behind the flag: check both, so a second tap never gets through.
        if (change.value == StatusChange.Running || !loaded.canChangeTo(status)) return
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

    fun clearStatusError() {
        change.compareAndSet(StatusChange.Failed, StatusChange.Idle)
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        fun factory(container: AppContainer, motorcycleId: String, workId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    WorkDetailViewModel(
                        observeDetail = container.observeWorkDetail,
                        setWorkStatus = container.setWorkStatus,
                        motorcycleId = motorcycleId,
                        workId = workId,
                    )
                }
            }
    }
}
