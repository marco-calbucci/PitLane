package it.marcocalbucci.pitlane.ui.maintenance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.rules.MaintenanceListItem
import it.marcocalbucci.pitlane.domain.usecase.ObserveMaintenances
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** "Da fare" tab: open maintenances (most urgent first) and suspended periodic ones. */
data class MaintenanceListState(
    val open: List<MaintenanceListItem>,
    val suspended: List<MaintenanceWithDues>,
)

/** Maintenances of one motorcycle. Scope: the back stack entry of the section. */
class MaintenanceListViewModel(
    observeMaintenances: ObserveMaintenances,
    motorcycle: Motorcycle,
) : ViewModel() {

    /** Null until both lists have been read, so the empty state never flashes. */
    val state: StateFlow<MaintenanceListState?> =
        combine(
            observeMaintenances.open(motorcycle),
            observeMaintenances.suspended(motorcycle.id),
        ) { open, suspended -> MaintenanceListState(open, suspended) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        fun factory(container: AppContainer, motorcycle: Motorcycle): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    MaintenanceListViewModel(
                        observeMaintenances = container.observeMaintenances,
                        motorcycle = motorcycle,
                    )
                }
            }
    }
}
