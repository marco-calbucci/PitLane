package it.marcocalbucci.pitlane.ui.works

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.model.WorkInput
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.usecase.CheckNewReading
import it.marcocalbucci.pitlane.domain.usecase.CheckNewWork
import it.marcocalbucci.pitlane.domain.usecase.CheckNewWorkResult
import it.marcocalbucci.pitlane.domain.usecase.CreateWork
import it.marcocalbucci.pitlane.domain.usecase.ObserveOdometer
import it.marcocalbucci.pitlane.domain.usecase.ReadingCheckResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * The "Nuovo lavoro" panel: one instance for every opening. Km and hours are prefilled once from
 * the current readings. [proceed] saves at once, unless there is a counter proposal to show first;
 * [confirm] saves from that second step.
 */
class WorkFormViewModel(
    private val motorcycle: Motorcycle,
    private val request: WorkFormRequest,
    today: LocalDate,
    private val observeOdometer: ObserveOdometer,
    private val checkNewWork: CheckNewWork,
    private val checkNewReading: CheckNewReading,
    private val createWork: CreateWork,
) : ViewModel() {

    private val _state = MutableStateFlow(WorkFormState(today = today))
    val state: StateFlow<WorkFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            // A failed read only means empty fields: the user can still type them.
            val current = try {
                observeOdometer(motorcycle).first().current
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                CurrentReadings.Empty
            }
            _state.update { it.prefilled(current, request.usesHours) }
        }
    }

    fun onTitleChange(value: String) = _state.update { it.withTitle(value) }

    fun onStatusChange(value: WorkStatus) = _state.update { it.withStatus(value) }

    fun onDateChange(value: LocalDate?) = _state.update { it.withDate(value) }

    fun onKmChange(value: String) = _state.update { it.withKm(value) }

    fun onHoursChange(value: String) = _state.update { it.withHours(value) }

    fun onNotesChange(value: String) = _state.update { it.withNotes(value) }

    fun onAddReadingChange(value: Boolean) = _state.update { it.withAddReading(value) }

    fun back() = _state.update { it.back() }

    fun proceed() {
        val current = _state.value
        if (!current.canProceed) return
        when (val parsed = current.parse(request.usesHours)) {
            is WorkParse.Invalid -> _state.value = current.withErrors(parsed.errors)
            is WorkParse.Valid -> execute { check(parsed.input) }
        }
    }

    fun confirm() {
        val current = _state.value
        val confirmation = current.confirmation ?: return
        if (!current.canConfirm) return
        execute { write(confirmation.values, current.addReading) }
    }

    private suspend fun check(input: WorkInput) {
        val result = checkNewWork(request.motorcycleId, request.folderId, input)
        val ready = result as? CheckNewWorkResult.Ready
        val proposal = ready?.preview?.counterProposal
        val dateTaken = proposal != null &&
            (checkNewReading(request.motorcycleId, proposal.input) as? ReadingCheckResult.Ready)
                ?.warnings?.hasSameDate == true
        _state.update { it.withCheck(result, dateTaken) }
        if (ready != null && proposal == null) write(ready.preview.values, addReading = false)
    }

    private suspend fun write(values: WorkInput, addReading: Boolean) {
        val result = createWork(request.motorcycleId, request.folderId, values, addReading)
        _state.update { it.finished(result) }
    }

    /** Sets the busy flag at once (no second tap) and turns any failure into a message. */
    private fun execute(block: suspend () -> Unit) {
        _state.update { it.started() }
        viewModelScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update { it.finished(null) }
            }
        }
    }

    companion object {
        fun factory(
            container: AppContainer,
            motorcycle: Motorcycle,
            request: WorkFormRequest,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                WorkFormViewModel(
                    motorcycle = motorcycle,
                    request = request,
                    today = container.timeProvider.today(),
                    observeOdometer = container.observeOdometer,
                    checkNewWork = container.checkNewWork,
                    checkNewReading = container.checkNewReading,
                    createWork = container.createWork,
                )
            }
        }
    }
}
