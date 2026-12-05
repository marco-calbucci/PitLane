package it.marcocalbucci.pitlane.ui.maintenance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.usecase.CreateMaintenance
import it.marcocalbucci.pitlane.domain.usecase.SaveMaintenanceResult
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * One instance per opening of the new-maintenance sheet (the key is built by the caller from the
 * moto id, `usesHours` and a fresh token), so every opening starts from an empty form.
 * [submit] maps the form to the domain input and calls the use case; validation is the domain's.
 * While the user has not typed a target, it follows the suggestion of [MaintenanceFormPrefill]
 * (current reading plus interval); the current readings are observed, so a late reading counts too.
 */
class MaintenanceFormViewModel(
    private val motorcycleId: String,
    private val usesHours: Boolean,
    private val createMaintenance: CreateMaintenance,
    currentReadings: Flow<CurrentReadings>,
    private val today: () -> LocalDate,
) : ViewModel() {

    private val _state = MutableStateFlow(MaintenanceFormState())
    val state: StateFlow<MaintenanceFormState> = _state.asStateFlow()

    private var current: CurrentReadings = CurrentReadings.Empty

    init {
        viewModelScope.launch {
            currentReadings.collect { readings ->
                current = readings
                _state.update { prefill(it) }
            }
        }
    }

    /** Any edit clears the previous errors and the failure message. */
    fun edit(change: (MaintenanceFormState) -> MaintenanceFormState) =
        _state.update { prefill(change(it)).copy(errors = emptyList(), failed = false) }

    fun submit() {
        val currentState = _state.value
        if (currentState.busy || currentState.saved) return
        val input = MaintenanceFormMapper.toInput(currentState, usesHours)
        _state.update { it.copy(busy = true, failed = false, errors = emptyList()) }
        viewModelScope.launch {
            try {
                when (val result = createMaintenance(motorcycleId, input)) {
                    is SaveMaintenanceResult.Saved ->
                        _state.update { it.copy(busy = false, saved = true) }
                    is SaveMaintenanceResult.Invalid ->
                        _state.update { it.copy(busy = false, errors = result.errors) }
                    else ->
                        _state.update { it.copy(busy = false, failed = true) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update { it.copy(busy = false, failed = true) }
            }
        }
    }

    private fun prefill(state: MaintenanceFormState): MaintenanceFormState =
        MaintenanceFormPrefill.apply(state, usesHours, today(), current)

    companion object {
        fun factory(container: AppContainer, motorcycle: Motorcycle): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    MaintenanceFormViewModel(
                        motorcycleId = motorcycle.id,
                        usesHours = motorcycle.usesHours,
                        createMaintenance = container.createMaintenance,
                        currentReadings = container.observeOdometer(motorcycle).map { it.current },
                        today = { container.timeProvider.today() },
                    )
                }
            }
    }
}
