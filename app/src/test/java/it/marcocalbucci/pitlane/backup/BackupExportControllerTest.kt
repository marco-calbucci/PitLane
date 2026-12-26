package it.marcocalbucci.pitlane.backup

import it.marcocalbucci.pitlane.domain.model.BackupExportSummary
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupExportControllerTest {

    private class FakeDestination : BackupDestination {
        var canOpen = true
        var canDelete = true
        val opened = mutableListOf<String>()
        val deleted = mutableListOf<String>()

        override fun open(uri: String): OutputStream? {
            opened += uri
            return if (canOpen) ByteArrayOutputStream() else null
        }

        override fun delete(uri: String): Boolean {
            deleted += uri
            return canDelete
        }
    }

    private val destination = FakeDestination()

    /** Unconfined: everything runs inside `start`, up to the first real suspension. */
    private fun controller(export: suspend (OutputStream, String) -> BackupExportSummary) =
        BackupExportController(
            export = export,
            destination = destination,
            appVersion = "0.1.0",
            scope = CoroutineScope(Dispatchers.Unconfined),
            ioContext = EmptyCoroutineContext,
        )

    private fun summary(missing: List<String> = emptyList()) =
        BackupExportSummary(counts = emptyMap(), missingAttachments = missing, includesRides = true)

    @Test
    fun successReportsMissingAttachmentsAndKeepsTheFile() {
        var version: String? = null
        val controller = controller { _, appVersion ->
            version = appVersion
            summary(missing = listOf("a.jpg", "b.mp4"))
        }

        assertTrue(controller.start("doc"))

        assertEquals(BackupExportState.Succeeded(missingAttachments = 2), controller.state.value)
        assertEquals("0.1.0", version)
        assertTrue(destination.deleted.isEmpty())
    }

    @Test
    fun failureDeletesThePartialFile() {
        val controller = controller { _, _ -> throw IOException("disk full") }

        controller.start("doc")

        assertEquals(BackupExportState.Failed(fileLeftBehind = false), controller.state.value)
        assertEquals(listOf("doc"), destination.deleted)
    }

    @Test
    fun failureSaysWhenTheFileCouldNotBeDeleted() {
        destination.canDelete = false
        val controller = controller { _, _ -> throw IOException("disk full") }

        controller.start("doc")

        assertEquals(BackupExportState.Failed(fileLeftBehind = true), controller.state.value)
    }

    @Test
    fun documentThatCannotBeOpenedIsNotDeleted() {
        destination.canOpen = false
        val controller = controller { _, _ -> summary() }

        controller.start("doc")

        assertEquals(BackupExportState.Failed(fileLeftBehind = true), controller.state.value)
        assertTrue(destination.deleted.isEmpty())
    }

    @Test
    fun secondStartWhileRunningTouchesNothing() {
        val gate = CompletableDeferred<BackupExportSummary>()
        val controller = controller { _, _ -> gate.await() }

        assertTrue(controller.start("first"))
        assertEquals(BackupExportState.Running, controller.state.value)

        assertFalse(controller.start("second"))
        controller.onPickerUnavailable()
        assertEquals(BackupExportState.Running, controller.state.value)

        gate.complete(summary())
        assertEquals(BackupExportState.Succeeded(missingAttachments = 0), controller.state.value)
        assertEquals(listOf("first"), destination.opened)
        assertTrue(destination.deleted.isEmpty())
    }
}
