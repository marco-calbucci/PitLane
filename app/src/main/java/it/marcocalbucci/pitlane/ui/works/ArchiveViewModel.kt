package it.marcocalbucci.pitlane.ui.works

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.usecase.ObserveArchivedWorks
import it.marcocalbucci.pitlane.domain.usecase.ObserveFolderTree
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * The archived works of one motorcycle, each with the path of its folder. Scope: the back stack
 * entry of the archive route. `Loading` is the initial value, so "empty" is never announced before
 * the first emission.
 */
class ArchiveViewModel(
    observeArchivedWorks: ObserveArchivedWorks,
    observeFolderTree: ObserveFolderTree,
    motorcycleId: String,
) : ViewModel() {

    val state: StateFlow<ArchiveState> =
        combine(observeArchivedWorks(motorcycleId), observeFolderTree(motorcycleId)) { works, tree ->
            archiveStateOf(works, tree)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ArchiveState.Loading)

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        fun factory(container: AppContainer, motorcycleId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    ArchiveViewModel(
                        observeArchivedWorks = container.observeArchivedWorks,
                        observeFolderTree = container.observeFolderTree,
                        motorcycleId = motorcycleId,
                    )
                }
            }
    }
}
