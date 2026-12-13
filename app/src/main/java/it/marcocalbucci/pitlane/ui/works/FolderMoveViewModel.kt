package it.marcocalbucci.pitlane.ui.works

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.usecase.MoveFolder
import it.marcocalbucci.pitlane.domain.usecase.ObserveFolderTree
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The "Sposta cartella" panel: one instance for every opening. */
class FolderMoveViewModel(
    private val request: FolderMoveRequest,
    private val observeFolderTree: ObserveFolderTree,
    private val moveFolder: MoveFolder,
) : ViewModel() {

    private val _state = MutableStateFlow(FolderMoveState())
    val state: StateFlow<FolderMoveState> = _state.asStateFlow()

    /**
     * Follows the tree while the panel is shown: the panel calls it, so a closed panel leaves no
     * collector behind.
     */
    suspend fun observeTree() {
        observeFolderTree(request.motorcycleId)
            .catch { _state.update { it.loadFailed() } }
            .collect { tree -> _state.update { it.withTree(tree, request.folderId) } }
    }

    fun select(folderId: String?) {
        _state.update { it.select(folderId) }
    }

    fun move() {
        val current = _state.value
        val target = current.selected
        if (!current.canConfirm || target == null) return
        _state.value = current.started()
        viewModelScope.launch {
            val result = try {
                moveFolder(request.folderId, target.folderId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            _state.update { it.finished(result) }
        }
    }

    companion object {
        fun factory(container: AppContainer, request: FolderMoveRequest): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    FolderMoveViewModel(
                        request = request,
                        observeFolderTree = container.observeFolderTree,
                        moveFolder = container.moveFolder,
                    )
                }
            }
    }
}
