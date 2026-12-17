package it.marcocalbucci.pitlane.ui.maintenance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.usecase.CheckClosure
import it.marcocalbucci.pitlane.domain.usecase.CloseMaintenance
import it.marcocalbucci.pitlane.domain.usecase.CloseMaintenanceWithWork
import it.marcocalbucci.pitlane.domain.usecase.ClosureInput
import it.marcocalbucci.pitlane.domain.usecase.ObserveFolderTree
import it.marcocalbucci.pitlane.domain.usecase.ObserveOdometer
import it.marcocalbucci.pitlane.domain.usecase.WorkDestination
import it.marcocalbucci.pitlane.ui.counters.ReadingFormState
import it.marcocalbucci.pitlane.ui.works.WorkFormState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * One instance per opening of the closure panel. The fields are prefilled once from the current
 * readings; [proceed] computes the preview (writes nothing), [confirm] closes the maintenance or,
 * with "Crea lavoro", opens the work form, which [saveWork] writes together with the closure.
 * Validation, next deadlines, counter proposal and persistence are the domain's.
 */
class ClosureViewModel(
    private val motorcycle: Motorcycle,
    private val maintenanceId: String,
    today: LocalDate,
    private val observeOdometer: ObserveOdometer,
    private val checkClosure: CheckClosure,
    private val closeMaintenance: CloseMaintenance,
    private val closeWithWork: CloseMaintenanceWithWork,
    private val observeFolderTree: ObserveFolderTree,
) : ViewModel() {

    private val _state = MutableStateFlow(ClosureFormState(ReadingFormState(today = today)))
    val state: StateFlow<ClosureFormState> = _state.asStateFlow()

    private var foldersJob: Job? = null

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

    fun onCreateWorkChange(value: Boolean) = _state.update { it.withCreateWork(value) }

    fun onWorkTitleChange(value: String) = editWork { it.withTitle(value) }

    fun onWorkStatusChange(value: WorkStatus) = editWork { it.withStatus(value) }

    fun onWorkDateChange(value: LocalDate?) = editWork { it.withDate(value) }

    fun onWorkKmChange(value: String) = editWork { it.withKm(value) }

    fun onWorkHoursChange(value: String) = editWork { it.withHours(value) }

    fun onWorkNotesChange(value: String) = editWork { it.withNotes(value) }

    private fun editWork(change: (WorkFormState) -> WorkFormState) = _state.update { it.withWork(change) }

    /**
     * Follows the folder tree, for step 3. Only one collector at a time; after a failure the next
     * call tries again.
     */
    fun observeFolders() {
        if (foldersJob?.isActive == true) return
        _state.update { it.foldersLoading() }
        foldersJob = viewModelScope.launch {
            try {
                observeFolderTree(motorcycle.id).collect { tree -> _state.update { it.withTree(tree) } }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                foldersJob = null
                _state.update { it.foldersLoadFailed() }
            }
        }
    }

    fun onToggleFolderPicker() = _state.update { it.toggleFolderPicker() }

    fun onDestinationChange(value: WorkDestination) = _state.update { it.selectDestination(value) }

    fun back() {
        val current = _state.value
        if (current.busy) return
        _state.update { if (it.step == ClosureStep.Work) it.backToSummary() else it.backToForm() }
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
        if (current.createWork) {
            _state.update { it.openWorkStep(keepPeriodicity, motorcycle.usesHours) }
            return
        }
        val values = preview.values
        val input = ClosureInput(values.readingDate, values.kmM, values.hoursS)
        execute { it.withCloseResult(closeMaintenance(maintenanceId, input, keepPeriodicity, current.updateCounter)) }
    }

    /** "Salva e chiudi": closure and work in one write, in the chosen destination. */
    fun saveWork() {
        when (val submission = _state.value.workSubmission(motorcycle.usesHours) ?: return) {
            is ClosureWorkSubmission.Invalid -> _state.update { it.withWorkErrors(submission.errors) }
            is ClosureWorkSubmission.Send -> execute {
                val result = closeWithWork(
                    maintenanceId = maintenanceId,
                    closure = submission.closure,
                    work = submission.work,
                    destination = submission.destination,
                    keepPeriodicity = submission.keepPeriodicity,
                    updateCounter = submission.updateCounter,
                )
                // Not "it": the folders may have changed while writing.
                _state.value.withWorkResult(result)
            }
        }
    }

    /** Runs a domain call with the busy flag on; [block] returns how the state changes. */
    private fun execute(block: suspend (ClosureFormState) -> ClosureFormState) {
        _state.update { it.started() }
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
                        closeWithWork = container.closeMaintenanceWithWork,
                        observeFolderTree = container.observeFolderTree,
                    )
                }
            }
    }
}
