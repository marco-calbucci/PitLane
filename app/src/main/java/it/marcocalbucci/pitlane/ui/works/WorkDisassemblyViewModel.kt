package it.marcocalbucci.pitlane.ui.works

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.rules.MoveDirection
import it.marcocalbucci.pitlane.domain.usecase.DeleteSection
import it.marcocalbucci.pitlane.domain.usecase.DisassemblyResult
import it.marcocalbucci.pitlane.domain.usecase.MoveSection
import it.marcocalbucci.pitlane.domain.usecase.ObserveDisassembly
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The disassembly of one work. Scope: the back stack entry of the detail route. */
class WorkDisassemblyViewModel(
    private val observeDisassembly: ObserveDisassembly,
    private val moveSection: MoveSection,
    private val deleteSection: DeleteSection,
    private val workId: String,
) : ViewModel() {

    private val _state = MutableStateFlow(WorkDisassemblyState())
    val state: StateFlow<WorkDisassemblyState> = _state.asStateFlow()

    /** One write at a time, in the order of the taps (the mutex is fair). */
    private val writes = Mutex()

    /** Follows the sections while the block is shown: the block calls it. */
    suspend fun observeSections() {
        observeDisassembly(workId)
            .catch { _state.update { it.loadFailure() } }
            .collect { sections -> _state.update { it.withSections(sections) } }
    }

    fun move(sectionId: String, direction: MoveDirection) {
        _state.update { it.actionStarted() }
        viewModelScope.launch {
            val result = write { moveSection(sectionId, direction) }
            _state.update { it.actionFinished(result) }
        }
    }

    fun toggleReordering() {
        _state.update { it.toggleReordering() }
    }

    fun askDelete(sectionId: String) {
        _state.update { it.askDelete(sectionId) }
    }

    fun dismissDelete() {
        _state.update { it.dismissDelete() }
    }

    fun confirmDelete() {
        val sectionId = _state.value.deleteTarget?.id ?: return
        // Closed at once: a second tap finds nothing to delete.
        _state.update { it.dismissDelete() }
        viewModelScope.launch {
            val result = write { deleteSection(sectionId) }
            _state.update { it.actionFinished(result) }
        }
    }

    /** Before opening another panel: an old failure is not left on screen. */
    fun clearError() {
        _state.update { it.actionStarted() }
    }

    /** Null on an unexpected failure. */
    private suspend fun write(action: suspend () -> DisassemblyResult): DisassemblyResult? = writes.withLock {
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
                    WorkDisassemblyViewModel(
                        observeDisassembly = container.observeDisassembly,
                        moveSection = container.moveSection,
                        deleteSection = container.deleteSection,
                        workId = workId,
                    )
                }
            }
    }
}
