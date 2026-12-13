package it.marcocalbucci.pitlane.ui.works

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.usecase.CreateFolder
import it.marcocalbucci.pitlane.domain.usecase.RenameFolder
import it.marcocalbucci.pitlane.domain.usecase.SaveFolderResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The "Nuova cartella" / "Rinomina cartella" panel: one instance for every opening. */
class FolderNameViewModel(
    private val request: FolderNameRequest,
    private val createFolder: CreateFolder,
    private val renameFolder: RenameFolder,
) : ViewModel() {

    private val _state = MutableStateFlow(FolderNameState(name = request.initialName))
    val state: StateFlow<FolderNameState> = _state.asStateFlow()

    fun onNameChange(name: String) {
        _state.update { it.withName(name) }
    }

    fun save() {
        val current = _state.value
        if (!current.canSave) return
        _state.value = current.started()
        viewModelScope.launch {
            val result = write(current.name)
            _state.update { it.finished(result) }
        }
    }

    /** Null on an unexpected failure. */
    private suspend fun write(name: String): SaveFolderResult? = try {
        val folderId = request.folderId
        if (folderId == null) {
            createFolder(request.motorcycleId, request.parentId, name)
        } else {
            renameFolder(folderId, name)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    companion object {
        fun factory(container: AppContainer, request: FolderNameRequest): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    FolderNameViewModel(
                        request = request,
                        createFolder = container.createFolder,
                        renameFolder = container.renameFolder,
                    )
                }
            }
    }
}
