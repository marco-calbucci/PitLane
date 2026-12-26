package it.marcocalbucci.pitlane.backup

import it.marcocalbucci.pitlane.domain.model.BackupImportOutcome
import it.marcocalbucci.pitlane.domain.model.BackupImportPreview
import it.marcocalbucci.pitlane.domain.model.BackupInspection
import java.io.InputStream
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface BackupImportError {
    data object NotABackup : BackupImportError
    data object NewerVersion : BackupImportError
    data class Invalid(val where: String) : BackupImportError
    data object RideInProgress : BackupImportError

    /** The file could not be opened or read, or the database could not be written. */
    data object Failed : BackupImportError
    data object PickerUnavailable : BackupImportError
}

sealed interface BackupImportState {
    data object Idle : BackupImportState
    data object Running : BackupImportState

    /** Waiting for the confirmation: nothing has been written. */
    data class Confirm(
        val uri: String,
        val activeMotorcycleId: String?,
        val preview: BackupImportPreview,
    ) : BackupImportState

    data class Done(val missingFiles: Int) : BackupImportState
    data class Error(val error: BackupImportError) : BackupImportState
}

/**
 * Runs the import in [scope] (the application one): first the preview, then, on [confirm], the
 * replacement with the same file and the same active motorcycle.
 */
class BackupImportController(
    private val preview: suspend (InputStream, String?) -> BackupImportOutcome,
    private val replace: suspend (InputStream, String?) -> BackupImportOutcome,
    private val openInput: (String) -> InputStream?,
    private val scope: CoroutineScope,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) {
    private val mutableState = MutableStateFlow<BackupImportState>(BackupImportState.Idle)
    val state: StateFlow<BackupImportState> = mutableState.asStateFlow()

    fun start(uri: String, activeMotorcycleId: String?) {
        val current = mutableState.value
        if (current == BackupImportState.Running) return
        if (!mutableState.compareAndSet(current, BackupImportState.Running)) return
        scope.launch { mutableState.value = run(uri, activeMotorcycleId, preview) }
    }

    /** Only from [BackupImportState.Confirm]: a double tap imports once. */
    fun confirm() {
        val current = mutableState.value as? BackupImportState.Confirm ?: return
        if (!mutableState.compareAndSet(current, BackupImportState.Running)) return
        scope.launch { mutableState.value = run(current.uri, current.activeMotorcycleId, replace) }
    }

    fun dismiss() {
        val current = mutableState.value
        if (current != BackupImportState.Running) mutableState.compareAndSet(current, BackupImportState.Idle)
    }

    fun onPickerUnavailable() {
        val current = mutableState.value
        if (current != BackupImportState.Running) {
            mutableState.compareAndSet(current, BackupImportState.Error(BackupImportError.PickerUnavailable))
        }
    }

    private suspend fun run(
        uri: String,
        activeMotorcycleId: String?,
        action: suspend (InputStream, String?) -> BackupImportOutcome,
    ): BackupImportState = withContext(ioContext) {
        try {
            val input = openInput(uri) ?: return@withContext BackupImportState.Error(BackupImportError.Failed)
            when (val outcome = action(input, activeMotorcycleId)) {
                is BackupImportOutcome.Ready ->
                    BackupImportState.Confirm(uri, activeMotorcycleId, outcome.preview)
                is BackupImportOutcome.Done -> BackupImportState.Done(outcome.missingFiles.size)
                is BackupImportOutcome.Rejected -> BackupImportState.Error(errorOf(outcome.reason))
                BackupImportOutcome.RideInProgress -> BackupImportState.Error(BackupImportError.RideInProgress)
            }
        } catch (error: CancellationException) {
            mutableState.value = BackupImportState.Idle
            throw error
        } catch (error: Exception) {
            BackupImportState.Error(BackupImportError.Failed)
        }
    }

    private fun errorOf(reason: BackupInspection): BackupImportError = when (reason) {
        BackupInspection.NotABackup -> BackupImportError.NotABackup
        BackupInspection.NewerVersion -> BackupImportError.NewerVersion
        is BackupInspection.Invalid -> BackupImportError.Invalid(reason.problem.where)
        // Never a rejection: see BackupImportOutcome.Rejected.
        is BackupInspection.Valid -> BackupImportError.Failed
    }
}
