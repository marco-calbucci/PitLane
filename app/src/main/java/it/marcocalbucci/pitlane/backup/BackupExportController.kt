package it.marcocalbucci.pitlane.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import it.marcocalbucci.pitlane.domain.model.BackupExportSummary
import java.io.OutputStream
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The document chosen by the user, identified by its URI. A port, so the controller is pure JVM code. */
interface BackupDestination {
    /** Opens the document for writing, truncating it. Null if the provider cannot open it. */
    fun open(uri: String): OutputStream?

    /** False if the document could not be deleted. */
    fun delete(uri: String): Boolean
}

/** A document of the system picker (Storage Access Framework). */
class AndroidBackupDestination(context: Context) : BackupDestination {
    private val resolver = context.applicationContext.contentResolver

    // "wt": overwriting an older backup must not leave its tail after the new ZIP.
    override fun open(uri: String): OutputStream? = resolver.openOutputStream(Uri.parse(uri), "wt")

    override fun delete(uri: String): Boolean = DocumentsContract.deleteDocument(resolver, Uri.parse(uri))
}

sealed interface BackupExportState {
    data object Idle : BackupExportState

    data object Running : BackupExportState

    data class Succeeded(val missingAttachments: Int) : BackupExportState

    /** [fileLeftBehind]: an incomplete or empty file may still be where the user chose to save. */
    data class Failed(val fileLeftBehind: Boolean) : BackupExportState

    /** The device has no system picker to choose where to save. */
    data object PickerUnavailable : BackupExportState
}

/**
 * Runs the export of the backup in [scope] (the application one), so it goes on when the user leaves
 * Settings. One export at a time. If it fails after the document was opened, the partial file is deleted.
 */
class BackupExportController(
    private val export: suspend (OutputStream, String) -> BackupExportSummary,
    private val destination: BackupDestination,
    private val appVersion: String,
    private val scope: CoroutineScope,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) {
    private val mutableState = MutableStateFlow<BackupExportState>(BackupExportState.Idle)
    val state: StateFlow<BackupExportState> = mutableState.asStateFlow()

    /** False, and nothing is touched, if an export is already running. */
    fun start(uri: String): Boolean {
        val current = mutableState.value
        if (current == BackupExportState.Running) return false
        if (!mutableState.compareAndSet(current, BackupExportState.Running)) return false
        scope.launch { mutableState.value = run(uri) }
        return true
    }

    fun onPickerUnavailable() {
        val current = mutableState.value
        if (current != BackupExportState.Running) {
            mutableState.compareAndSet(current, BackupExportState.PickerUnavailable)
        }
    }

    private suspend fun run(uri: String): BackupExportState = withContext(ioContext) {
        // A document that was never opened has not been touched: it is not deleted.
        var opened = false
        try {
            val output = destination.open(uri)
                ?: return@withContext BackupExportState.Failed(fileLeftBehind = true)
            opened = true
            val summary = export(output, appVersion)
            BackupExportState.Succeeded(summary.missingAttachments.size)
        } catch (error: CancellationException) {
            if (opened) deleteQuietly(uri)
            mutableState.value = BackupExportState.Idle
            throw error
        } catch (error: Exception) {
            BackupExportState.Failed(fileLeftBehind = !opened || !deleteQuietly(uri))
        }
    }

    private fun deleteQuietly(uri: String): Boolean =
        try {
            destination.delete(uri)
        } catch (error: Exception) {
            false
        }
}
