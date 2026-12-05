package it.marcocalbucci.pitlane.ui.maintenance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.usecase.MaintenanceDetail
import it.marcocalbucci.pitlane.domain.usecase.ObserveMaintenanceDetail
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** What the detail screen shows: nothing yet, a missing maintenance, or the maintenance. */
sealed interface MaintenanceDetailState {
    data object Loading : MaintenanceDetailState
    data object NotFound : MaintenanceDetailState
    data class Loaded(val detail: MaintenanceDetail) : MaintenanceDetailState
}

/**
 * One maintenance of one motorcycle, read only. Scope: the back stack entry of the detail route.
 * `Loading` is the initial value, so a missing maintenance is never announced before the first
 * emission of the use case.
 */
class MaintenanceDetailViewModel(
    observeDetail: ObserveMaintenanceDetail,
    motorcycle: Motorcycle,
    maintenanceId: String,
) : ViewModel() {

    val state: StateFlow<MaintenanceDetailState> =
        observeDetail(motorcycle, maintenanceId)
            .map<MaintenanceDetail?, MaintenanceDetailState> { detail ->
                if (detail == null) MaintenanceDetailState.NotFound else MaintenanceDetailState.Loaded(detail)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), MaintenanceDetailState.Loading)

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        fun factory(container: AppContainer, motorcycle: Motorcycle, maintenanceId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    MaintenanceDetailViewModel(
                        observeDetail = container.observeMaintenanceDetail,
                        motorcycle = motorcycle,
                        maintenanceId = maintenanceId,
                    )
                }
            }
    }
}
