package it.marcocalbucci.pitlane.ui.works

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.usecase.DeleteFolder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The "Elimina cartella" panel: one instance for every opening. Only empty folders are deleted. */
class FolderDeleteViewModel(
    private val folderId: String,
    private val deleteFolder: DeleteFolder,
) : ViewModel() {

    private val _state = MutableStateFlow<FolderDeleteState>(FolderDeleteState.Confirm)
    val state: StateFlow<FolderDeleteState> = _state.asStateFlow()

    fun confirm() {
        if (!_state.value.canConfirm) return
        _state.value = FolderDeleteState.Deleting
        viewModelScope.launch {
            val result = try {
                deleteFolder(folderId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            _state.value = deleteStateOf(result)
        }
    }

    companion object {
        fun factory(container: AppContainer, folderId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    FolderDeleteViewModel(folderId = folderId, deleteFolder = container.deleteFolder)
                }
            }
    }
}
