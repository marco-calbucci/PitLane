package it.marcocalbucci.pitlane.ui.works

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.StepInput
import it.marcocalbucci.pitlane.domain.rules.DisassemblyError
import it.marcocalbucci.pitlane.domain.usecase.AddStep
import it.marcocalbucci.pitlane.domain.usecase.DisassemblyResult
import it.marcocalbucci.pitlane.domain.usecase.UpdateStep
import java.io.Serializable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * What the step panel works on, captured at opening and kept across rotation. A null [stepId] is a
 * new step of [sectionId]. [token] is new at every opening.
 */
data class DisassemblyStepRequest(
    val token: String,
    val sectionId: String,
    val stepId: String? = null,
    val initialTitle: String = "",
    val initialNotes: String = "",
) : Serializable {
    val isEdit: Boolean get() = stepId != null
}

/** A [blocking] error cannot be solved by changing the text: "Salva" stays off. */
enum class StepFormError(val blocking: Boolean = false) {
    NotFound(blocking = true),
    Rejected,
    Unexpected,
}

/** [titleError] goes under the title; notes have no rule of their own. */
data class DisassemblyStepState(
    val title: String = "",
    val notes: String = "",
    val titleError: DisassemblyError? = null,
    val error: StepFormError? = null,
    val saving: Boolean = false,
    val done: Boolean = false,
) {
    val canSave: Boolean get() = !saving && !done && error?.blocking != true

    fun withTitle(value: String): DisassemblyStepState =
        copy(title = value, titleError = null, error = error?.takeIf { it.blocking })

    fun withNotes(value: String): DisassemblyStepState =
        copy(notes = value, error = error?.takeIf { it.blocking })

    fun started(): DisassemblyStepState = copy(saving = true, titleError = null, error = null)

    /** A null [result] is an unexpected failure. */
    fun finished(result: DisassemblyResult?): DisassemblyStepState = when (result) {
        is DisassemblyResult.StepSaved,
        is DisassemblyResult.SectionSaved,
        DisassemblyResult.Changed,
        -> copy(saving = false, done = true)

        is DisassemblyResult.Invalid -> copy(
            saving = false,
            titleError = if (DisassemblyError.TitleTooLong in result.errors) {
                DisassemblyError.TitleTooLong
            } else {
                DisassemblyError.TitleEmpty
            },
        )

        DisassemblyResult.WorkNotFound,
        DisassemblyResult.SectionNotFound,
        DisassemblyResult.StepNotFound,
        -> copy(saving = false, error = StepFormError.NotFound)

        DisassemblyResult.Rejected -> copy(saving = false, error = StepFormError.Rejected)

        null -> copy(saving = false, error = StepFormError.Unexpected)
    }
}

/** The step panel: one instance for every opening. */
class DisassemblyStepViewModel(
    private val request: DisassemblyStepRequest,
    private val addStep: AddStep,
    private val updateStep: UpdateStep,
    private val writes: Mutex,
) : ViewModel() {

    private val _state = MutableStateFlow(
        DisassemblyStepState(title = request.initialTitle, notes = request.initialNotes),
    )
    val state: StateFlow<DisassemblyStepState> = _state.asStateFlow()

    fun onTitleChange(title: String) {
        _state.update { it.withTitle(title) }
    }

    fun onNotesChange(notes: String) {
        _state.update { it.withNotes(notes) }
    }

    fun save() {
        val current = _state.value
        if (!current.canSave) return
        _state.value = current.started()
        viewModelScope.launch {
            val result = write(StepInput(current.title, current.notes))
            _state.update { it.finished(result) }
        }
    }

    /** Null on an unexpected failure. */
    private suspend fun write(input: StepInput): DisassemblyResult? = writes.withLock {
        try {
            val stepId = request.stepId
            if (stepId == null) addStep(request.sectionId, input) else updateStep(stepId, input)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        /** [writes] is the lock of the disassembly the step belongs to. */
        fun factory(
            container: AppContainer,
            request: DisassemblyStepRequest,
            writes: Mutex,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    DisassemblyStepViewModel(
                        request = request,
                        addStep = container.addStep,
                        updateStep = container.updateStep,
                        writes = writes,
                    )
                }
            }
    }
}
