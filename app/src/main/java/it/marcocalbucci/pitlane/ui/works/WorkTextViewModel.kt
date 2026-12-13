package it.marcocalbucci.pitlane.ui.works

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.rules.ChecklistError
import it.marcocalbucci.pitlane.domain.rules.ChecklistValidator
import it.marcocalbucci.pitlane.domain.rules.DisassemblyError
import it.marcocalbucci.pitlane.domain.rules.DisassemblyValidator
import it.marcocalbucci.pitlane.domain.usecase.AddChecklistItem
import it.marcocalbucci.pitlane.domain.usecase.AddSection
import it.marcocalbucci.pitlane.domain.usecase.ChecklistResult
import it.marcocalbucci.pitlane.domain.usecase.DisassemblyResult
import it.marcocalbucci.pitlane.domain.usecase.RenameSection
import it.marcocalbucci.pitlane.domain.usecase.UpdateChecklistItem
import java.io.Serializable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the single-field panel writes. */
enum class WorkTextKind(val maxLength: Int) {
    NewChecklistItem(ChecklistValidator.TEXT_MAX_LENGTH),
    EditChecklistItem(ChecklistValidator.TEXT_MAX_LENGTH),
    NewSection(DisassemblyValidator.TITLE_MAX_LENGTH),
    RenameSection(DisassemblyValidator.TITLE_MAX_LENGTH),
}

/**
 * What the panel works on, captured at opening and kept across rotation. [targetId] is the work for
 * a new item or section, and the item or section for an edit. [token] is new at every opening.
 */
data class WorkTextRequest(
    val token: String,
    val kind: WorkTextKind,
    val targetId: String,
    val initialText: String,
) : Serializable

/** The result of a save, whatever was written. */
enum class WorkTextOutcome { Saved, Empty, TooLong, NotFound, Rejected }

fun textOutcomeOf(result: ChecklistResult): WorkTextOutcome = when (result) {
    is ChecklistResult.Saved, ChecklistResult.Changed -> WorkTextOutcome.Saved
    is ChecklistResult.Invalid ->
        if (ChecklistError.TextTooLong in result.errors) WorkTextOutcome.TooLong else WorkTextOutcome.Empty
    ChecklistResult.WorkNotFound, ChecklistResult.ItemNotFound -> WorkTextOutcome.NotFound
    ChecklistResult.Rejected -> WorkTextOutcome.Rejected
}

fun textOutcomeOf(result: DisassemblyResult): WorkTextOutcome = when (result) {
    is DisassemblyResult.SectionSaved, is DisassemblyResult.StepSaved, DisassemblyResult.Changed ->
        WorkTextOutcome.Saved
    is DisassemblyResult.Invalid ->
        if (DisassemblyError.TitleTooLong in result.errors) WorkTextOutcome.TooLong else WorkTextOutcome.Empty
    DisassemblyResult.WorkNotFound,
    DisassemblyResult.SectionNotFound,
    DisassemblyResult.StepNotFound,
    -> WorkTextOutcome.NotFound
    DisassemblyResult.Rejected -> WorkTextOutcome.Rejected
}

/** A [blocking] error cannot be solved by changing the text: "Salva" stays off. */
enum class WorkTextError(val blocking: Boolean = false) {
    Empty,
    TooLong,
    NotFound(blocking = true),
    Rejected,
    Unexpected,
}

data class WorkTextState(
    val text: String,
    val error: WorkTextError? = null,
    val saving: Boolean = false,
    val done: Boolean = false,
) {
    val canSave: Boolean get() = !saving && !done && error?.blocking != true

    fun withText(value: String): WorkTextState =
        copy(text = value, error = error?.takeIf { it.blocking })

    fun started(): WorkTextState = copy(saving = true, error = null)

    /** A null [outcome] is an unexpected failure. */
    fun finished(outcome: WorkTextOutcome?): WorkTextState {
        val failure = when (outcome) {
            WorkTextOutcome.Saved -> null
            WorkTextOutcome.Empty -> WorkTextError.Empty
            WorkTextOutcome.TooLong -> WorkTextError.TooLong
            WorkTextOutcome.NotFound -> WorkTextError.NotFound
            WorkTextOutcome.Rejected -> WorkTextError.Rejected
            null -> WorkTextError.Unexpected
        }
        return copy(saving = false, done = failure == null, error = failure)
    }
}

/** The single-field panel: one instance for every opening. */
class WorkTextViewModel(
    private val request: WorkTextRequest,
    private val addChecklistItem: AddChecklistItem,
    private val updateChecklistItem: UpdateChecklistItem,
    private val addSection: AddSection,
    private val renameSection: RenameSection,
    private val disassemblyWrites: Mutex,
) : ViewModel() {

    private val _state = MutableStateFlow(WorkTextState(text = request.initialText))
    val state: StateFlow<WorkTextState> = _state.asStateFlow()

    fun onTextChange(text: String) {
        _state.update { it.withText(text) }
    }

    fun save() {
        val current = _state.value
        if (!current.canSave) return
        _state.value = current.started()
        viewModelScope.launch {
            val outcome = write(current.text)
            _state.update { it.finished(outcome) }
        }
    }

    /** Null on an unexpected failure. */
    private suspend fun write(text: String): WorkTextOutcome? = try {
        when (request.kind) {
            WorkTextKind.NewChecklistItem -> textOutcomeOf(addChecklistItem(request.targetId, text))
            WorkTextKind.EditChecklistItem -> textOutcomeOf(updateChecklistItem(request.targetId, text))
            WorkTextKind.NewSection ->
                textOutcomeOf(disassemblyWrites.withLock { addSection(request.targetId, text) })
            WorkTextKind.RenameSection ->
                textOutcomeOf(disassemblyWrites.withLock { renameSection(request.targetId, text) })
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    companion object {
        /** [disassemblyWrites] is the lock of the disassembly: the section writes take it. */
        fun factory(
            container: AppContainer,
            request: WorkTextRequest,
            disassemblyWrites: Mutex,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    WorkTextViewModel(
                        request = request,
                        addChecklistItem = container.addChecklistItem,
                        updateChecklistItem = container.updateChecklistItem,
                        addSection = container.addSection,
                        renameSection = container.renameSection,
                        disassemblyWrites = disassemblyWrites,
                    )
                }
            }
    }
}
