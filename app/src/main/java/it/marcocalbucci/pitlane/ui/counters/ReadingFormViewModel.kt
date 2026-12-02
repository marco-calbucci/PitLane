package it.marcocalbucci.pitlane.ui.counters

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.model.ReadingInput
import it.marcocalbucci.pitlane.domain.model.SameDateChoice
import it.marcocalbucci.pitlane.domain.usecase.CheckNewReading
import it.marcocalbucci.pitlane.domain.usecase.ReadingCheckResult
import it.marcocalbucci.pitlane.domain.usecase.SaveReading
import it.marcocalbucci.pitlane.domain.usecase.SaveReadingResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * One instance per opening of the new-reading panel (the key is built by the caller from the moto
 * id and a fresh token), so closing and reopening the panel always starts from empty fields.
 * Flow: [submit] checks the input; if a confirmation is needed the panel shows it, otherwise the
 * reading is saved at once. Validation, warnings and persistence are the domain's.
 */
class ReadingFormViewModel(
    private val motorcycleId: String,
    private val usesHours: Boolean,
    today: LocalDate,
    private val checkNewReading: CheckNewReading,
    private val saveReading: SaveReading,
) : ViewModel() {

    private val _state = MutableStateFlow(ReadingFormState(today = today))
    val state: StateFlow<ReadingFormState> = _state.asStateFlow()

    fun onKmChange(value: String) = _state.update { it.withKm(value) }

    fun onHoursChange(value: String) = _state.update { it.withHours(value) }

    fun onNotesChange(value: String) = _state.update { it.withNotes(value) }

    fun onDateChange(value: LocalDate) = _state.update { it.withDate(value) }

    fun submit() {
        val current = _state.value
        if (current.busy || current.saved || current.confirmation != null) return
        when (val parsed = current.toInput(usesHours)) {
            is FormInput.Invalid -> _state.update { it.copy(errors = parsed.errors) }
            is FormInput.Valid -> check(parsed.input)
        }
    }

    /** The user chose how to proceed on the confirmation step ([SameDateChoice.Add] = "Salva comunque"). */
    fun confirm(choice: SameDateChoice) {
        val pending = _state.value.confirmation ?: return
        if (_state.value.busy) return
        persist(pending.input, choice)
    }

    /** Back from the confirmation step to the form, with the typed values intact. */
    fun dismissConfirmation() = _state.update { it.copy(confirmation = null) }

    private fun check(input: ReadingInput) {
        _state.update { it.copy(busy = true, failed = false, errors = emptySet()) }
        viewModelScope.launch {
            try {
                when (val result = checkNewReading(motorcycleId, input)) {
                    is ReadingCheckResult.Invalid ->
                        _state.update { it.copy(busy = false, errors = result.errors.toFormErrors()) }
                    ReadingCheckResult.MotorcycleNotFound ->
                        _state.update { it.copy(busy = false, failed = true) }
                    is ReadingCheckResult.Ready ->
                        if (result.warnings.needsConfirmation) {
                            _state.update {
                                it.copy(busy = false, confirmation = ReadingConfirmation(result.input, result.warnings))
                            }
                        } else {
                            persist(result.input, SameDateChoice.Add)
                        }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update { it.copy(busy = false, failed = true) }
            }
        }
    }

    private fun persist(input: ReadingInput, choice: SameDateChoice) {
        _state.update { it.copy(busy = true, failed = false) }
        viewModelScope.launch {
            try {
                when (val result = saveReading(motorcycleId, input, choice)) {
                    is SaveReadingResult.Saved ->
                        _state.update { it.copy(busy = false, confirmation = null, saved = true) }
                    is SaveReadingResult.Invalid ->
                        _state.update {
                            it.copy(busy = false, confirmation = null, errors = result.errors.toFormErrors())
                        }
                    SaveReadingResult.MotorcycleNotFound ->
                        _state.update { it.copy(busy = false, confirmation = null, failed = true) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update { it.copy(busy = false, confirmation = null, failed = true) }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer, motorcycle: Motorcycle): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    ReadingFormViewModel(
                        motorcycleId = motorcycle.id,
                        usesHours = motorcycle.usesHours,
                        today = container.timeProvider.today(),
                        checkNewReading = container.checkNewReading,
                        saveReading = container.saveReading,
                    )
                }
            }
    }
}
