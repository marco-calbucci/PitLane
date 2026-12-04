package it.marcocalbucci.pitlane.ui.maintenance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.rules.MaintenanceListItem
import it.marcocalbucci.pitlane.domain.usecase.ObserveMaintenances
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** Open maintenances of one motorcycle, most urgent first. Scope: the back stack entry of the section. */
class MaintenanceListViewModel(
    observeMaintenances: ObserveMaintenances,
    motorcycle: Motorcycle,
) : ViewModel() {

    val items: StateFlow<List<MaintenanceListItem>> =
        observeMaintenances.open(motorcycle)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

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
