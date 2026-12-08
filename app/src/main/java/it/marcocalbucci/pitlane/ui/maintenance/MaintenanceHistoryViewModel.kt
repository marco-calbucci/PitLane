package it.marcocalbucci.pitlane.ui.maintenance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.HistoryEntry
import it.marcocalbucci.pitlane.domain.usecase.ObserveMaintenanceHistory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate

/** What the Storico tab shows. [rows] are filtered, [titles] and [hasHistory] come from all rows. */
data class MaintenanceHistoryState(
    val filter: HistoryFilterState,
    val titles: List<String>,
    val rows: List<HistoryEntry>,
    val hasHistory: Boolean,
)

/** History of one motorcycle with its filters. Scope: the back stack entry of the section. */
@OptIn(ExperimentalCoroutinesApi::class)
class MaintenanceHistoryViewModel(
    observeHistory: ObserveMaintenanceHistory,
    motorcycleId: String,
) : ViewModel() {

    private val filter = MutableStateFlow(HistoryFilterState())

    /** Null until the first read. Each list travels with the filter that produced it. */
    val state: StateFlow<MaintenanceHistoryState?> = combine(
        observeHistory(motorcycleId),
        filter.flatMapLatest { chosen ->
            observeHistory(motorcycleId, chosen.toFilter()).map { chosen to it }
        },
    ) { all, (chosen, rows) ->
        MaintenanceHistoryState(
            filter = chosen,
            titles = HistoryFilterState.titlesOf(all),
            rows = rows,
            hasHistory = all.isNotEmpty(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    fun onTitleChange(value: String?) = filter.update { it.copy(title = value) }

    fun onFromChange(value: LocalDate?) = filter.update { it.copy(from = value) }

    fun onToChange(value: LocalDate?) = filter.update { it.copy(to = value) }

    fun clearFilters() {
        filter.value = HistoryFilterState()
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        fun factory(container: AppContainer, motorcycleId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    MaintenanceHistoryViewModel(
                        observeHistory = container.observeMaintenanceHistory,
                        motorcycleId = motorcycleId,
                    )
                }
            }
    }
}
