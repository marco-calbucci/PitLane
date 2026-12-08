package it.marcocalbucci.pitlane.ui.maintenance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.DueInput
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.rules.ReactivationMode
import it.marcocalbucci.pitlane.domain.usecase.ReactivateMaintenance
import it.marcocalbucci.pitlane.domain.usecase.ReactivationCheckResult
import it.marcocalbucci.pitlane.domain.usecase.ReactivationResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The maintenance cannot be reactivated at all. */
enum class ReactivationBlock { NotSuspended, NotFound }

/** What one of the two choices would create. */
data class ReactivationOption(
    val mode: ReactivationMode,
    val dues: List<DueInput>,
    val skippedUnits: Set<DueUnit>,
)

data class ReactivationState(
    val loading: Boolean = true,
    val options: List<ReactivationOption> = emptyList(),
    /** Not null when no deadline at all can be computed; the set says which units were skipped. */
    val notComputable: Set<DueUnit>? = null,
    val busy: Boolean = false,
    val failed: Boolean = false,
    val done: Boolean = false,
    val blocked: ReactivationBlock? = null,
) {
    /** Repeated units that the new maintenance will lose. */
    val skippedUnits: Set<DueUnit> get() = options.flatMap { it.skippedUnits }.toSet()

    fun withChecks(checks: Map<ReactivationMode, ReactivationCheckResult>): ReactivationState {
        checks.values.firstNotNullOfOrNull(::blockOf)?.let {
            return copy(loading = false, busy = false, options = emptyList(), notComputable = null, blocked = it)
        }
        val ready = checks.mapNotNull { (mode, result) ->
            (result as? ReactivationCheckResult.Ready)?.let {
                ReactivationOption(mode, it.next.dues, it.next.skippedUnits)
            }
        }
        val skipped = checks.values
            .filterIsInstance<ReactivationCheckResult.NoComputableDue>()
            .flatMap { it.skippedUnits }
            .toSet()
        return copy(
            loading = false,
            busy = false,
            options = ready,
            notComputable = if (ready.isEmpty()) skipped else null,
        )
    }

    fun withResult(result: ReactivationResult): ReactivationState = when (result) {
        // The options stay, so the panel does not change while it closes.
        is ReactivationResult.Reactivated -> copy(busy = false, done = true)
        is ReactivationResult.Rejected -> when (val check = result.check) {
            is ReactivationCheckResult.NoComputableDue ->
                copy(busy = false, options = emptyList(), notComputable = check.skippedUnits)
            is ReactivationCheckResult.Ready -> copy(busy = false, failed = true)
            else -> copy(busy = false, options = emptyList(), blocked = blockOf(check))
        }
    }

    private fun blockOf(result: ReactivationCheckResult): ReactivationBlock? = when (result) {
        ReactivationCheckResult.NotSuspended -> ReactivationBlock.NotSuspended
        ReactivationCheckResult.MaintenanceNotFound,
        ReactivationCheckResult.MotorcycleNotFound -> ReactivationBlock.NotFound
        is ReactivationCheckResult.Ready,
        is ReactivationCheckResult.NoComputableDue -> null
    }
}

/** One instance per opening of the reactivation panel: it computes both choices, writes one. */
class ReactivationViewModel(
    private val maintenanceId: String,
    private val reactivateMaintenance: ReactivateMaintenance,
) : ViewModel() {

    private val _state = MutableStateFlow(ReactivationState())
    val state: StateFlow<ReactivationState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val checks = ReactivationMode.entries.associateWith {
                    reactivateMaintenance.check(maintenanceId, it)
                }
                _state.update { it.withChecks(checks) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update { it.copy(loading = false, failed = true) }
            }
        }
    }

    fun reactivate(mode: ReactivationMode) {
        val current = _state.value
        if (current.loading || current.busy || current.done) return
        _state.update { it.copy(busy = true, failed = false) }
        viewModelScope.launch {
            try {
                val result = reactivateMaintenance(maintenanceId, mode)
                _state.update { it.withResult(result) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update { it.copy(busy = false, failed = true) }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer, maintenanceId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    ReactivationViewModel(
                        maintenanceId = maintenanceId,
                        reactivateMaintenance = container.reactivateMaintenance,
                    )
                }
            }
    }
}
