package it.marcocalbucci.pitlane.ui.works

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.rules.MoveDirection
import it.marcocalbucci.pitlane.domain.usecase.DeleteSection
import it.marcocalbucci.pitlane.domain.usecase.DeleteStep
import it.marcocalbucci.pitlane.domain.usecase.DisassemblyResult
import it.marcocalbucci.pitlane.domain.usecase.MoveSection
import it.marcocalbucci.pitlane.domain.usecase.MoveStep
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
    private val moveStep: MoveStep,
    private val deleteStep: DeleteStep,
    private val workId: String,
) : ViewModel() {

    private val _state = MutableStateFlow(WorkDisassemblyState())
    val state: StateFlow<WorkDisassemblyState> = _state.asStateFlow()

    /**
     * One write at a time on sections and steps, in the order of the taps (the mutex is fair). The
     * panels that add or edit them take the same lock.
     */
    val writes = Mutex()

    /** Follows the sections while the block is shown: the block calls it. */
    suspend fun observeSections() {
        observeDisassembly(workId)
            .catch { _state.update { it.loadFailure() } }
            .collect { sections -> _state.update { it.withSections(sections) } }
    }

    fun move(sectionId: String, direction: MoveDirection) {
        launchWrite { moveSection(sectionId, direction) }
    }

    // Not called "moveStep": the member function would win over the use case and call itself.
    fun moveStepInSection(stepId: String, direction: MoveDirection) {
        launchWrite { moveStep(stepId, direction) }
    }

    fun toggleReordering() {
        _state.update { it.toggleReordering() }
    }

    fun toggleStepReordering(sectionId: String) {
        _state.update { it.toggleStepReordering(sectionId) }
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
        launchWrite { deleteSection(sectionId) }
    }

    fun askDeleteStep(stepId: String) {
        _state.update { it.askDeleteStep(stepId) }
    }

    fun dismissDeleteStep() {
        _state.update { it.dismissDeleteStep() }
    }

    fun confirmDeleteStep() {
        val stepId = _state.value.deleteStepTarget?.id ?: return
        _state.update { it.dismissDeleteStep() }
        launchWrite { deleteStep(stepId) }
    }

    /** Before opening another panel: an old failure is not left on screen. */
    fun clearError() {
        _state.update { it.actionStarted() }
    }

    private fun launchWrite(action: suspend () -> DisassemblyResult) {
        _state.update { it.actionStarted() }
        viewModelScope.launch {
            val result = write(action)
            _state.update { it.actionFinished(result) }
        }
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
                        moveStep = container.moveStep,
                        deleteStep = container.deleteStep,
                        workId = workId,
                    )
                }
            }
    }
}
