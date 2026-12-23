package it.marcocalbucci.pitlane.ui.counters

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.ChecklistItem
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.model.SavedRide
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.rules.StaleRelevance
import it.marcocalbucci.pitlane.domain.usecase.ObserveMaintenances
import it.marcocalbucci.pitlane.domain.usecase.ObserveOdometer
import it.marcocalbucci.pitlane.domain.usecase.OdometerOverview
import it.marcocalbucci.pitlane.ui.maintenance.HomeDues
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** A work in progress shown on the Home, with the progress of its checklist (0 of 0 = no checklist). */
data class HomeWork(
    val work: Work,
    val doneItems: Int,
    val totalItems: Int,
) {
    /** Whole percent of the checklist done; 0 when there is no checklist. */
    val percent: Int get() = if (totalItems == 0) 0 else doneItems * 100 / totalItems
}

/**
 * What the Home shows: the current readings with the "old data" flags already restricted to the
 * quantities used by an open maintenance, the open maintenances in groups, the works in progress and
 * the latest saved rides (newest first).
 */
data class HomeState(
    val overview: OdometerOverview,
    val dues: HomeDues,
    val works: List<HomeWork> = emptyList(),
    val rides: List<SavedRide> = emptyList(),
)

/**
 * Home: current km/hours of the active motorcycle, its open maintenances, its works in progress and
 * its latest rides. [state] is null until every source has emitted, so "Tutto in regola" never shows
 * before the data. The instance is built for a given motorcycle: the caller keys it on the moto id and
 * on `usesHours`.
 */
class HomeViewModel(
    motorcycle: Motorcycle,
    observeOdometer: ObserveOdometer,
    observeMaintenances: ObserveMaintenances,
    observePendingWorks: (String) -> Flow<List<Work>> = { flowOf(emptyList()) },
    observeChecklist: (String) -> Flow<List<ChecklistItem>> = { flowOf(emptyList()) },
    observeSavedRides: (String) -> Flow<List<SavedRide>> = { flowOf(emptyList()) },
) : ViewModel() {

    /** Works in progress (not the ones still to do), at most [HOME_WORKS_LIMIT], each with its checklist progress. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val worksInProgress: Flow<List<HomeWork>> =
        observePendingWorks(motorcycle.id).flatMapLatest { pending ->
            val shown = pending.filter { it.status == WorkStatus.InProgress }.take(HOME_WORKS_LIMIT)
            if (shown.isEmpty()) {
                flowOf(emptyList<HomeWork>())
            } else {
                combine(
                    shown.map { work ->
                        observeChecklist(work.id).map { items ->
                            HomeWork(work = work, doneItems = items.count { it.isDone }, totalItems = items.size)
                        }
                    },
                ) { it.toList() }
            }
        }

    val state: StateFlow<HomeState?> = combine(
        observeOdometer(motorcycle),
        observeMaintenances.open(motorcycle),
        worksInProgress,
        observeSavedRides(motorcycle.id).map { it.take(HOME_RIDES_LIMIT) },
    ) { overview, items, works, rides ->
        val stale = StaleRelevance.restrict(overview.stale, items.map { it.entry }, motorcycle.usesHours)
        HomeState(
            overview = overview.copy(stale = stale),
            dues = HomeDues.from(items),
            works = works,
            rides = rides,
        )
    }.stateIn<HomeState?>(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        /** Works and rides listed on the Home; the full lists are in their own sections. */
        const val HOME_WORKS_LIMIT = 2
        const val HOME_RIDES_LIMIT = 3

        fun factory(container: AppContainer, motorcycle: Motorcycle): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    HomeViewModel(
                        motorcycle = motorcycle,
                        observeOdometer = container.observeOdometer,
                        observeMaintenances = container.observeMaintenances,
                        observePendingWorks = container::observePendingWorks,
                        observeChecklist = { workId -> container.observeChecklist(workId) },
                        observeSavedRides = container::observeSavedRides,
                    )
                }
            }
    }
}
