package it.marcocalbucci.pitlane.ui.maintenance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.usecase.CreateMaintenance
import it.marcocalbucci.pitlane.domain.usecase.UpdateMaintenance
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Creation ([maintenanceId] null) or edit of a maintenance. One instance per opening of the sheet
 * (the key is built by the caller with a fresh token), so every opening starts clean.
 * [submit] maps the form to the domain input and calls the use case; validation is the domain's.
 *
 * Creation only: while the user has not typed a target, it follows the suggestion of
 * [MaintenanceFormPrefill] (current reading plus interval); the current readings are observed, so a
 * late reading counts too. Edit reads the maintenance once and never suggests.
 */
class MaintenanceFormViewModel(
    private val motorcycleId: String,
    private val usesHours: Boolean,
    private val maintenanceId: String?,
    private val createMaintenance: CreateMaintenance,
    private val updateMaintenance: UpdateMaintenance,
    loadEntry: suspend (String) -> MaintenanceWithDues?,
    currentReadings: Flow<CurrentReadings>,
    private val today: () -> LocalDate,
) : ViewModel() {

    val isEdit: Boolean get() = maintenanceId != null

    private val _state = MutableStateFlow(MaintenanceFormState(loading = maintenanceId != null))
    val state: StateFlow<MaintenanceFormState> = _state.asStateFlow()

    private var current: CurrentReadings = CurrentReadings.Empty

    init {
        if (maintenanceId == null) {
            viewModelScope.launch {
                currentReadings.collect { readings ->
                    current = readings
                    _state.update { prefill(it) }
                }
            }
        } else {
            viewModelScope.launch {
                _state.value = try {
                    MaintenanceFormState.forEdit(loadEntry(maintenanceId))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    MaintenanceFormState(blocked = MaintenanceFormBlock.LoadFailed)
                }
            }
        }
    }

    /** Any edit clears the previous errors and the failure message. */
    fun edit(change: (MaintenanceFormState) -> MaintenanceFormState) =
        _state.update {
            if (it.loading || it.blocked != null) {
                it
            } else {
                prefill(change(it)).copy(errors = emptyList(), failed = false)
            }
        }

    fun submit() {
        val currentState = _state.value
        if (!currentState.canSave) return
        val input = MaintenanceFormMapper.toInput(currentState, usesHours)
        _state.update { it.copy(busy = true, failed = false, errors = emptyList()) }
        viewModelScope.launch {
            try {
                val result = if (maintenanceId == null) {
                    createMaintenance(motorcycleId, input)
                } else {
                    updateMaintenance(maintenanceId, input)
                }
                _state.update { it.afterSave(result) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update { it.copy(busy = false, failed = true) }
            }
        }
    }

    private fun prefill(state: MaintenanceFormState): MaintenanceFormState =
        if (maintenanceId == null) {
            MaintenanceFormPrefill.apply(state, usesHours, today(), current)
        } else {
            state
        }

    companion object {
        fun factory(
            container: AppContainer,
            motorcycle: Motorcycle,
            maintenanceId: String? = null,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    MaintenanceFormViewModel(
                        motorcycleId = motorcycle.id,
                        usesHours = motorcycle.usesHours,
                        maintenanceId = maintenanceId,
                        createMaintenance = container.createMaintenance,
                        updateMaintenance = container.updateMaintenance,
                        loadEntry = { id -> container.observeMaintenanceDetail(motorcycle, id).first()?.entry },
                        currentReadings = container.observeOdometer(motorcycle).map { it.current },
                        today = { container.timeProvider.today() },
                    )
                }
            }
    }
}
