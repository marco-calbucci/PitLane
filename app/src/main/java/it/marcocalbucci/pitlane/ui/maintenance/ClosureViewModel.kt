package it.marcocalbucci.pitlane.ui.maintenance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.usecase.CheckClosure
import it.marcocalbucci.pitlane.domain.usecase.CloseMaintenance
import it.marcocalbucci.pitlane.domain.usecase.ClosureInput
import it.marcocalbucci.pitlane.domain.usecase.ObserveOdometer
import it.marcocalbucci.pitlane.ui.counters.ReadingFormState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * One instance per opening of the closure panel. The fields are prefilled once from the current
 * readings; [proceed] computes the preview (writes nothing), [confirm] closes the maintenance.
 * Validation, next deadlines, counter proposal and persistence are the domain's.
 */
class ClosureViewModel(
    private val motorcycle: Motorcycle,
    private val maintenanceId: String,
    today: LocalDate,
    private val observeOdometer: ObserveOdometer,
    private val checkClosure: CheckClosure,
    private val closeMaintenance: CloseMaintenance,
) : ViewModel() {

    private val _state = MutableStateFlow(ClosureFormState(ReadingFormState(today = today)))
    val state: StateFlow<ClosureFormState> = _state.asStateFlow()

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
            _state.update { it.prefilled(current, motorcycle.usesHours) }
        }
    }

    fun onDateChange(value: LocalDate) = _state.update { it.withDate(value) }

    fun onKmChange(value: String) = _state.update { it.withKm(value) }

    fun onHoursChange(value: String) = _state.update { it.withHours(value) }

    fun onUpdateCounterChange(value: Boolean) = _state.update { it.withUpdateCounter(value) }

    fun back() {
        if (!_state.value.busy) _state.update { it.backToForm() }
    }

    /** Step 1 -> step 2. */
    fun proceed() {
        val current = _state.value
        if (current.loading || current.busy || current.closed || current.preview != null) return
        when (val parsed = current.parse(motorcycle.usesHours)) {
            is ClosureParse.Invalid -> _state.update { it.withErrors(parsed.errors) }
            is ClosureParse.Valid -> execute { it.withCheck(checkClosure(maintenanceId, parsed.input)) }
        }
    }

    /** [keepPeriodicity] is null for the plain "Chiudi" button. */
    fun confirm(keepPeriodicity: Boolean?) {
        val current = _state.value
        val preview = current.preview ?: return
        if (current.busy || current.closed) return
        val values = preview.values
        val input = ClosureInput(values.readingDate, values.kmM, values.hoursS)
        execute { it.withCloseResult(closeMaintenance(maintenanceId, input, keepPeriodicity, current.updateCounter)) }
    }

    /** Runs a domain call with the busy flag on; [block] returns how the state changes. */
    private fun execute(block: suspend (ClosureFormState) -> ClosureFormState) {
        _state.update { it.copy(busy = true, failed = false) }
        viewModelScope.launch {
            try {
                _state.value = block(_state.value)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update { it.copy(busy = false, failed = true) }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer, motorcycle: Motorcycle, maintenanceId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    ClosureViewModel(
                        motorcycle = motorcycle,
                        maintenanceId = maintenanceId,
                        today = container.timeProvider.today(),
                        observeOdometer = container.observeOdometer,
                        checkClosure = container.checkClosure,
                        closeMaintenance = container.closeMaintenance,
                    )
                }
            }
    }
}
