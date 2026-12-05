package it.marcocalbucci.pitlane.ui.moto

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.SystemFolderNames
import it.marcocalbucci.pitlane.domain.rules.MotorcycleError
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.usecase.CountOpenHoursDue
import it.marcocalbucci.pitlane.domain.usecase.CreateMotorcycle
import it.marcocalbucci.pitlane.domain.usecase.ObserveMotorcycles
import it.marcocalbucci.pitlane.domain.usecase.UpdateMotorcycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Form of a motorcycle. [motorcycleId] null = creation (Welcome or "Aggiungi moto"); otherwise the
 * motorcycle is read once and edited. Validation and persistence are done by the domain use cases.
 */
class MotoFormViewModel(
    private val motorcycleId: String?,
    private val observeMotorcycles: ObserveMotorcycles,
    private val createMotorcycle: CreateMotorcycle,
    private val updateMotorcycle: UpdateMotorcycle,
    private val countOpenHoursDue: CountOpenHoursDue,
    private val folderNames: SystemFolderNames,
) : ViewModel() {

    private val _state = MutableStateFlow(MotoFormState(loading = motorcycleId != null))
    val state: StateFlow<MotoFormState> = _state.asStateFlow()

    init {
        if (motorcycleId != null) {
            viewModelScope.launch {
                val found = observeMotorcycles().first().firstOrNull { it.id == motorcycleId }
                _state.value = if (found == null) {
                    MotoFormState(notFound = true)
                } else {
                    found.toFormState().copy(
                        openHoursDueCount = if (found.usesHours) hoursDueCount(found.id) else 0,
                    )
                }
            }
        }
    }

    /** The warning is only informative: if the count cannot be read the form works without it. */
    private suspend fun hoursDueCount(id: String): Int =
        try {
            countOpenHoursDue(id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            0
        }

    fun onNameChange(value: String) = _state.update { it.withName(value) }

    fun onBrandChange(value: String) = _state.update { it.withBrand(value) }

    fun onModelChange(value: String) = _state.update { it.withModel(value) }

    fun onYearChange(value: String) = _state.update { it.withYear(value) }

    fun onPlateChange(value: String) = _state.update { it.withPlate(value) }

    fun onUsesHoursChange(value: Boolean) = _state.update { it.withUsesHours(value) }

    fun save() {
        val current = _state.value
        if (current.loading || current.saving || current.notFound) return
        _state.update { it.copy(saving = true, failed = false) }
        viewModelScope.launch {
            try {
                val details = current.toDetails()
                val errors: List<MotorcycleError>? = if (motorcycleId == null) {
                    when (val result = createMotorcycle(details, folderNames)) {
                        is Validation.Valid -> null
                        is Validation.Invalid -> result.errors
                    }
                } else {
                    when (val result = updateMotorcycle(motorcycleId, details)) {
                        is Validation.Valid -> null
                        is Validation.Invalid -> result.errors
                    }
                }
                _state.update {
                    if (errors == null) {
                        it.copy(saving = false, saved = true)
                    } else {
                        it.copy(saving = false, errors = errors.toFormErrors())
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update { it.copy(saving = false, failed = true) }
            }
        }
    }

    /**
     * Called by the screen after it has reacted to a successful save. Creation starts again from a
     * blank form (the same instance can serve the Welcome screen more than once); edit just clears the flag.
     */
    fun consumeSaved() {
        _state.update { if (motorcycleId == null) MotoFormState() else it.copy(saved = false) }
    }

    companion object {
        fun factory(container: AppContainer, motorcycleId: String?): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    MotoFormViewModel(
                        motorcycleId = motorcycleId,
                        observeMotorcycles = container.observeMotorcycles,
                        createMotorcycle = container.createMotorcycle,
                        updateMotorcycle = container.updateMotorcycle,
                        countOpenHoursDue = container.countOpenHoursDue,
                        folderNames = container.systemFolderNames,
                    )
                }
            }
    }
}
