package it.marcocalbucci.pitlane.ui.works

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.rules.MoveDirection
import it.marcocalbucci.pitlane.domain.usecase.ChecklistResult
import it.marcocalbucci.pitlane.domain.usecase.DeleteChecklistItem
import it.marcocalbucci.pitlane.domain.usecase.MoveChecklistItem
import it.marcocalbucci.pitlane.domain.usecase.ObserveChecklist
import it.marcocalbucci.pitlane.domain.usecase.SetChecklistItemDone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The checklist of one work. Scope: the back stack entry of the detail route. */
class WorkChecklistViewModel(
    private val observeChecklist: ObserveChecklist,
    private val setItemDone: SetChecklistItemDone,
    private val moveItem: MoveChecklistItem,
    private val deleteItem: DeleteChecklistItem,
    private val workId: String,
) : ViewModel() {

    private val _state = MutableStateFlow(WorkChecklistState())
    val state: StateFlow<WorkChecklistState> = _state.asStateFlow()

    /** One write at a time, in the order of the taps (the mutex is fair). */
    private val writes = Mutex()

    /** Follows the items while the block is shown: the block calls it. */
    suspend fun observeItems() {
        observeChecklist(workId)
            .catch { _state.update { it.loadFailure() } }
            .collect { items -> _state.update { it.withItems(items) } }
    }

    fun toggle(itemId: String) {
        val done = _state.value.doneAfterToggle(itemId) ?: return
        _state.update { it.toggleStarted(itemId, done) }
        viewModelScope.launch {
            val result = write { setItemDone(itemId, done) }
            _state.update { it.toggleFinished(itemId, result) }
        }
    }

    fun move(itemId: String, direction: MoveDirection) {
        _state.update { it.actionStarted() }
        viewModelScope.launch {
            val result = write { moveItem(itemId, direction) }
            _state.update { it.actionFinished(result) }
        }
    }

    fun toggleReordering() {
        _state.update { it.toggleReordering() }
    }

    fun askDelete(itemId: String) {
        _state.update { it.askDelete(itemId) }
    }

    fun dismissDelete() {
        _state.update { it.dismissDelete() }
    }

    fun confirmDelete() {
        val itemId = _state.value.deleteTarget?.id ?: return
        // Closed at once: a second tap finds nothing to delete.
        _state.update { it.dismissDelete() }
        viewModelScope.launch {
            val result = write { deleteItem(itemId) }
            _state.update { it.actionFinished(result) }
        }
    }

    /** Before opening another panel: an old failure is not left on screen. */
    fun clearError() {
        _state.update { it.actionStarted() }
    }

    /** Null on an unexpected failure. */
    private suspend fun write(action: suspend () -> ChecklistResult): ChecklistResult? = writes.withLock {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        fun factory(container: AppContainer, workId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    WorkChecklistViewModel(
                        observeChecklist = container.observeChecklist,
                        setItemDone = container.setChecklistItemDone,
                        moveItem = container.moveChecklistItem,
                        deleteItem = container.deleteChecklistItem,
                        workId = workId,
                    )
                }
            }
    }
}
