package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.attachments.ImportFailure
import it.marcocalbucci.pitlane.attachments.ImportJob
import it.marcocalbucci.pitlane.attachments.ImportStatus
import it.marcocalbucci.pitlane.domain.model.Attachment
import it.marcocalbucci.pitlane.domain.model.AttachmentKind
import it.marcocalbucci.pitlane.domain.model.AttachmentOwner
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkAttachmentsTest {

    private val owner = AttachmentOwner.OfWork("work")

    private fun attachment(id: String, position: Int, of: AttachmentOwner = owner) = Attachment(
        id = id,
        motorcycleId = "moto",
        owner = of,
        kind = AttachmentKind.Photo,
        fileName = "$id.jpg",
        mimeType = "image/jpeg",
        sizeBytes = 10,
        width = null,
        height = null,
        durationS = null,
        position = position,
        createdAt = Instant.parse("2026-12-16T10:00:00.000Z"),
    )

    private fun stateOf(
        attachments: List<Attachment>? = emptyList(),
        jobs: List<ImportJob> = emptyList(),
        local: AttachmentsLocal = AttachmentsLocal(),
    ) = workAttachmentsStateOf(attachments, jobs, owner, local)

    @Test
    fun onlyTheJobsOfThisWorkAreShown() {
        val jobs = listOf(
            ImportJob("a", owner, null),
            ImportJob("b", AttachmentOwner.OfWork("other"), AttachmentKind.Photo),
            ImportJob("c", AttachmentOwner.OfStep("work"), AttachmentKind.Photo),
            ImportJob("d", owner, AttachmentKind.Video, ImportStatus.Failed(ImportFailure.Unreadable)),
        )

        assertEquals(
            listOf(
                ImportRow("a", null, null),
                ImportRow("d", AttachmentKind.Video, ImportFailure.Unreadable),
            ),
            stateOf(jobs = jobs).imports,
        )
    }

    @Test
    fun theTilesAreNumberedFromOneInPositionOrder() {
        val state = stateOf(
            listOf(
                attachment("second", 5),
                attachment("step", 0, AttachmentOwner.OfStep("step")),
                attachment("first", 2),
            ),
        )

        assertEquals(listOf("first", "second"), state.tiles.map { it.id })
        assertEquals(listOf(1, 2), state.tiles.map { it.number })
    }

    @Test
    fun emptyIsSaidOnlyAfterAGoodRead() {
        assertFalse(WorkAttachmentsState().isEmpty)
        assertTrue(stateOf().isEmpty)
        assertFalse(stateOf(attachments = null).isEmpty)
        assertTrue(stateOf(attachments = null).loadFailed)
    }

    @Test
    fun aLargeVideoWaitsForConfirmation() {
        val asked = AttachmentsLocal().preparationStarted().largeVideoFound("content://video", 300L)

        assertFalse(asked.preparing)
        assertEquals(LargeVideo("content://video", 300L), stateOf(local = asked).largeVideo)
        assertNull(stateOf(local = asked.dismissLargeVideo()).largeVideo)
    }

    @Test
    fun theDeletionConfirmationFollowsItsAttachment() {
        val asked = AttachmentsLocal().askDelete("first")
        val list = listOf(attachment("first", 0))

        assertEquals("first", stateOf(list, local = asked).deleteTarget?.id)
        assertNull(stateOf(list, local = asked.dismissDelete()).deleteTarget)
        assertNull(stateOf(emptyList(), local = asked).deleteTarget)
    }

    @Test
    fun aFailedPreparationTurnsTheButtonsOnAgain() {
        val failed = AttachmentsLocal()
            .preparationStarted()
            .cameraReady("content://capture")
            .preparationFailed(AttachmentsError.CameraUnavailable)

        assertFalse(failed.preparing)
        assertNull(failed.cameraRequest)
        assertEquals(AttachmentsError.CameraUnavailable, failed.error)
        assertNull(failed.preparationStarted().error)
    }
}
