package it.marcocalbucci.pitlane.ui.works

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.rules.FolderTree
import it.marcocalbucci.pitlane.domain.usecase.ObserveFolderTree
import it.marcocalbucci.pitlane.domain.usecase.SearchWorks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The works search of one motorcycle. Scope: the back stack entry of the search route. Nothing is
 * read until the form has a condition (text, folder or status); the text is searched after a short
 * pause, folder and statuses at once. The results are read again on [refresh] (the screen calls it
 * when it comes back, e.g. from a detail where the work was archived or deleted).
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(
    searchWorks: SearchWorks,
    observeFolderTree: ObserveFolderTree,
    private val motorcycleId: String,
) : ViewModel() {

    private val formFlow = MutableStateFlow(SearchForm())
    private val refreshCount = MutableStateFlow(0)

    val form: StateFlow<SearchForm> = formFlow

    private val tree: StateFlow<FolderTree> =
        observeFolderTree(motorcycleId).stateIn(viewModelScope, SharingStarted.Eagerly, FolderTree(emptyList()))

    /** The rows of the folder filter, "every folder" first. */
    val folderOptions: StateFlow<List<FolderDestination>> =
        tree.map { searchFolderOptions(it) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, searchFolderOptions(FolderTree(emptyList())))

    val state: StateFlow<SearchState> = run {
        var lastQuery = ""
        // Only a change of the text waits; folder and statuses are searched at once.
        val settled = formFlow.debounce { next ->
            val wait = if (next.query != lastQuery) QUERY_PAUSE_MILLIS else 0L
            lastQuery = next.query
            wait
        }
        combine(settled, tree, refreshCount) { form, folders, _ -> form to folders }
            .transformLatest { (form, folders) ->
                if (!form.isActive) {
                    emit(SearchState.Idle)
                } else {
                    try {
                        emit(searchResultsOf(searchWorks(motorcycleId, form.toFilter()), folders))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        emit(SearchState.Failed)
                    }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SearchState.Idle)
    }

    init {
        // A folder that disappears while the screen is open is dropped from the form.
        viewModelScope.launch {
            tree.collect { folders -> formFlow.update { it.withTree(folders) } }
        }
    }

    fun onQueryChange(query: String) = formFlow.update { it.copy(query = query) }

    fun onFolderSelected(folderId: String?) = formFlow.update { it.copy(folderId = folderId) }

    fun onToggleStatus(status: WorkStatus) = formFlow.update { it.toggleStatus(status) }

    fun refresh() = refreshCount.update { it + 1 }

    companion object {
        private const val QUERY_PAUSE_MILLIS = 250L
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        fun factory(container: AppContainer, motorcycleId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    SearchViewModel(
                        searchWorks = container.searchWorks,
                        observeFolderTree = container.observeFolderTree,
                        motorcycleId = motorcycleId,
                    )
                }
            }
    }
}
