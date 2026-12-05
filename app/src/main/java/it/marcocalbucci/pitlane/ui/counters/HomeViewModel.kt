package it.marcocalbucci.pitlane.ui.counters

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.rules.StaleRelevance
import it.marcocalbucci.pitlane.domain.usecase.ObserveMaintenances
import it.marcocalbucci.pitlane.domain.usecase.ObserveOdometer
import it.marcocalbucci.pitlane.domain.usecase.OdometerOverview
import it.marcocalbucci.pitlane.ui.maintenance.HomeDues
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * What the Home shows: the current readings with the "old data" flags already restricted to the
 * quantities used by an open maintenance, and the open maintenances in groups.
 */
data class HomeState(
    val overview: OdometerOverview,
    val dues: HomeDues,
)

/**
 * Home: current km/hours of the active motorcycle and its open maintenances. [state] is null until
 * both sources have emitted, so "Tutto in regola" never shows before the data. The instance is built
 * for a given motorcycle: the caller keys it on the moto id and on `usesHours`.
 */
class HomeViewModel(
    motorcycle: Motorcycle,
    observeOdometer: ObserveOdometer,
    observeMaintenances: ObserveMaintenances,
) : ViewModel() {

    val state: StateFlow<HomeState?> = combine(
        observeOdometer(motorcycle),
        observeMaintenances.open(motorcycle),
    ) { overview, items ->
        val stale = StaleRelevance.restrict(overview.stale, items.map { it.entry }, motorcycle.usesHours)
        HomeState(overview = overview.copy(stale = stale), dues = HomeDues.from(items))
    }.stateIn<HomeState?>(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(container: AppContainer, motorcycle: Motorcycle): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    HomeViewModel(motorcycle, container.observeOdometer, container.observeMaintenances)
                }
            }
    }
}
