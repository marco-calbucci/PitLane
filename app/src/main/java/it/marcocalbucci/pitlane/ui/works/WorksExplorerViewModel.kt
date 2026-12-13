package it.marcocalbucci.pitlane.ui.works

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.usecase.ObserveActiveMotorcycle
import it.marcocalbucci.pitlane.domain.usecase.ObserveFolderContent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The works explorer: one instance for the works route, which holds the current folder in
 * [SavedStateHandle]. It follows the active motorcycle by itself, also while its tab is hidden,
 * so every change of motorcycle (there and back included) starts again from the root.
 */
class WorksExplorerViewModel(
    private val savedState: SavedStateHandle,
    observeActiveMotorcycle: ObserveActiveMotorcycle,
    observeFolderContent: ObserveFolderContent,
) : ViewModel() {

    /** The folder the delete panel is open on: if it disappears, the explorer goes to its parent. */
    private var expectedDeletion: FolderDeletion? = null

    init {
        viewModelScope.launch {
            observeActiveMotorcycle()
                .map { it?.id }
                .distinctUntilChanged()
                .collect { activeId ->
                    // Folder first: the new motorcycle is never paired with the old folder.
                    savedState[KEY_FOLDER] = keptFolderId(
                        savedMotorcycleId = savedState[KEY_MOTORCYCLE],
                        savedFolderId = savedState[KEY_FOLDER],
                        activeMotorcycleId = activeId,
                    )
                    savedState[KEY_MOTORCYCLE] = activeId
                }
        }
    }

    /** Null while loading. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<WorksExplorerState?> =
        combine(
            savedState.getStateFlow<String?>(KEY_MOTORCYCLE, null),
            savedState.getStateFlow<String?>(KEY_FOLDER, null),
        ) { motorcycleId, folderId -> motorcycleId to folderId }
            .flatMapLatest { (motorcycleId, folderId) ->
                if (motorcycleId == null) {
                    flowOf(null)
                } else {
                    observeFolderContent(motorcycleId, folderId).map { content ->
                        if (content == null) {
                            // The folder is gone: to its parent if deleted from here, else to the root.
                            savedState[KEY_FOLDER] = fallbackFolderId(folderId, expectedDeletion)
                            null
                        } else {
                            explorerStateOf(motorcycleId, content)
                        }
                    }
                }
            }
            // No replay once stopped: a stale folder is never shown on the way back to the tab.
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS, replayExpirationMillis = 0),
                null,
            )

    fun expectDeletion(deletion: FolderDeletion?) {
        expectedDeletion = deletion
    }

    /** The deletion is written: leaves the deleted folder, if it is still the one shown. */
    fun onFolderDeleted(deletion: FolderDeletion) {
        savedState[KEY_FOLDER] = folderAfterDelete(
            shownMotorcycleId = savedState[KEY_MOTORCYCLE],
            shownFolderId = savedState[KEY_FOLDER],
            deletion = deletion,
        )
    }

    fun openFolder(folderId: String) {
        savedState[KEY_FOLDER] = folderId
    }

    /** To the parent folder; nothing in the root. */
    fun goUp() {
        val current = state.value ?: return
        if (current.canGoUp) savedState[KEY_FOLDER] = current.parentId
    }

    /** To the level [index] of the breadcrumb (0 = root). */
    fun openCrumb(index: Int) {
        val crumb = state.value?.crumbs?.getOrNull(index) ?: return
        savedState[KEY_FOLDER] = crumb.folderId
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L
        private const val KEY_MOTORCYCLE = "motorcycleId"
        private const val KEY_FOLDER = "folderId"

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                WorksExplorerViewModel(
                    savedState = createSavedStateHandle(),
                    observeActiveMotorcycle = container.observeActiveMotorcycle,
                    observeFolderContent = container.observeFolderContent,
                )
            }
        }
    }
}
