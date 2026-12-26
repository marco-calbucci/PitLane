package it.marcocalbucci.pitlane.backup

import it.marcocalbucci.pitlane.domain.model.BackupImportOutcome
import it.marcocalbucci.pitlane.domain.model.BackupImportPreview
import it.marcocalbucci.pitlane.domain.model.BackupInfo
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupImportControllerTest {

    private val preview = BackupImportPreview(
        info = BackupInfo("0.2.0", Instant.EPOCH, true, emptyMap(), emptyList()),
        replacedMotorcycle = "RS",
        deletesActiveMotorcycle = false,
        addedMotorcycles = emptyList(),
        skippedMotorcycles = emptyList(),
        added = 1,
        updated = 0,
        deleted = 0,
        invalidSettings = emptyList(),
    )
    private val replacedWith = mutableListOf<String?>()

    private fun controller(openInput: (String) -> InputStream? = { ByteArrayInputStream(ByteArray(0)) }) =
        BackupImportController(
            preview = { _, _ -> BackupImportOutcome.Ready(preview) },
            replace = { _, activeId ->
                replacedWith += activeId
                BackupImportOutcome.Done(preview, listOf("a.jpg"))
            },
            openInput = openInput,
            scope = CoroutineScope(Dispatchers.Unconfined),
            ioContext = Dispatchers.Unconfined,
        )

    @Test
    fun nothingIsWrittenBeforeTheConfirmation() {
        val controller = controller()

        controller.start("uri", "m1")

        assertEquals(BackupImportState.Confirm("uri", "m1", preview), controller.state.value)
        assertEquals(emptyList<String?>(), replacedWith)
    }

    @Test
    fun theConfirmationImportsOnceForTheSameMotorcycle() {
        val controller = controller()
        controller.start("uri", "m1")

        controller.confirm()
        controller.confirm()

        assertEquals(BackupImportState.Done(1), controller.state.value)
        assertEquals(listOf<String?>("m1"), replacedWith)
    }

    @Test
    fun cancellingGoesBackToIdle() {
        val controller = controller()
        controller.start("uri", null)

        controller.dismiss()
        controller.confirm()

        assertEquals(BackupImportState.Idle, controller.state.value)
        assertEquals(emptyList<String?>(), replacedWith)
    }

    @Test
    fun aFileThatCannotBeOpenedIsAnError() {
        val controller = controller(openInput = { null })

        controller.start("uri", null)

        assertEquals(BackupImportState.Error(BackupImportError.Failed), controller.state.value)
    }
}
