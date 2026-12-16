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

    @Test
    fun theOpenPhotoCarriesItsNumber() {
        val list = listOf(attachment("first", 0), attachment("second", 1))

        val state = stateOf(list, local = AttachmentsLocal().openPhoto("second"))

        assertEquals(2, state.openedPhoto?.number)
        assertEquals("image/jpeg", state.openedPhoto?.mimeType)
        assertNull(stateOf(list, local = AttachmentsLocal().openPhoto("second").closePhoto()).openedPhoto)
    }

    @Test
    fun theViewerClosesOnlyAfterARead() {
        // As restored after a process restart: the id is there before the attachments.
        val restored = AttachmentsLocal(openedPhotoId = "first")

        assertFalse(WorkAttachmentsState().loaded)
        assertEquals("first", stateOf(listOf(attachment("first", 0)), local = restored).openedPhoto?.id)
        val gone = stateOf(emptyList(), local = restored)
        assertTrue(gone.loaded)
        assertNull(gone.openedPhoto)
    }

    @Test
    fun aVideoNeverGoesOnTheViewer() {
        val video = attachment("video", 0).copy(kind = AttachmentKind.Video, mimeType = "video/mp4")

        assertNull(stateOf(listOf(video), local = AttachmentsLocal().openPhoto("video")).openedPhoto)
    }

    @Test
    fun aVideoThatCannotBeOpenedLeavesTheScreenUsable() {
        val errors = listOf(
            AttachmentsError.VideoMissing,
            AttachmentsError.NoVideoPlayer,
            AttachmentsError.VideoOpenFailed,
        )

        errors.forEach { error ->
            val opening = AttachmentsLocal().videoOpeningStarted()
            val failed = opening.videoOpeningFinished(error)

            assertTrue(opening.openingVideo)
            assertFalse(failed.openingVideo)
            assertFalse(failed.preparing)
            assertEquals(error, stateOf(local = failed).error)
            assertNull(failed.videoOpeningStarted().error)
        }
    }

    private val ofStep = AttachmentOwner.OfStep("step")

    private fun withSteps(
        attachments: List<Attachment>? = emptyList(),
        jobs: List<ImportJob> = emptyList(),
        local: AttachmentsLocal = AttachmentsLocal(),
        live: Set<String> = setOf("step"),
        seen: Set<String> = live,
    ) = workAttachmentsStateOf(attachments, jobs, owner, local, StepIds(live, seen))

    @Test
    fun everyStepHasItsTilesNumberedFromOne() {
        val other = AttachmentOwner.OfStep("other")
        val state = withSteps(
            listOf(
                attachment("work", 0),
                attachment("b", 1, ofStep),
                attachment("a", 0, ofStep),
                attachment("c", 0, other),
            ),
            live = setOf("step", "other", "empty"),
        )

        assertEquals(listOf("work"), state.tiles.map { it.id })
        assertEquals(setOf("step", "other"), state.steps.keys)
        assertEquals(listOf("a", "b"), state.steps.getValue("step").tiles.map { it.id })
        assertEquals(listOf(1, 2), state.steps.getValue("step").tiles.map { it.number })
        assertEquals(listOf(1), state.steps.getValue("other").tiles.map { it.number })
        assertEquals("other", state.steps.getValue("other").tiles.single().stepId)
    }

    @Test
    fun theJobsOfAStepStayUnderIt() {
        val jobs = listOf(
            ImportJob("mine", ofStep, AttachmentKind.Photo),
            ImportJob("elsewhere", AttachmentOwner.OfStep("of another work"), AttachmentKind.Photo),
        )

        val state = withSteps(jobs = jobs)

        assertTrue(state.imports.isEmpty())
        assertEquals(setOf("step"), state.steps.keys)
        assertEquals(
            listOf(ImportRow("mine", AttachmentKind.Photo, null, ofStep = true)),
            state.steps.getValue("step").imports,
        )
    }

    @Test
    fun theFailureOfADeletedStepMovesToTheWork() {
        val failed = ImportStatus.Failed(ImportFailure.OwnerNotFound)
        val jobs = listOf(
            ImportJob("failed", ofStep, AttachmentKind.Photo, failed),
            ImportJob("running", ofStep, AttachmentKind.Photo),
        )

        val state = withSteps(jobs = jobs, live = emptySet(), seen = setOf("step"))

        assertEquals(
            listOf(ImportRow("failed", AttachmentKind.Photo, ImportFailure.OwnerNotFound, ofStep = true)),
            state.imports,
        )
        assertTrue(state.steps.isEmpty())
        assertFalse(state.isEmpty)
    }

    @Test
    fun theSavedTargetGivesBackItsOwner() {
        assertEquals(owner, targetOwnerOf("work", savedTargetOf(null)))
        assertEquals(ofStep, targetOwnerOf("work", savedTargetOf("step")))
        assertNull(targetOwnerOf("work", null))
    }

    @Test
    fun aLargeVideoRemembersItsStep() {
        val asked = AttachmentsLocal().preparationStarted().largeVideoFound("content://video", 300L, "step")

        assertEquals("step", withSteps(local = asked).largeVideo?.stepId)
    }

    @Test
    fun theAttachmentOfAStepCanBeOpenedAndDeleted() {
        val list = listOf(attachment("a", 0, ofStep))

        assertEquals("a", withSteps(list, local = AttachmentsLocal().openPhoto("a")).openedPhoto?.id)
        assertEquals("step", withSteps(list, local = AttachmentsLocal().askDelete("a")).deleteTarget?.stepId)
    }

    @Test
    fun anErrorIsShownWhereItHappened() {
        val local = AttachmentsLocal().deleteFailed("step")

        val shown = withSteps(local = local)
        assertNull(shown.error)
        assertEquals(AttachmentsError.DeleteFailed, shown.steps.getValue("step").error)

        // The step is gone: the error is not lost.
        val gone = withSteps(local = local, live = emptySet(), seen = setOf("step"))
        assertEquals(AttachmentsError.DeleteFailed, gone.error)
    }

    @Test
    fun theCountOfTheStepsIsUnknownWithoutAGoodRead() {
        val list = listOf(
            attachment("a", 0, ofStep),
            attachment("b", 1, ofStep),
            attachment("c", 0, AttachmentOwner.OfStep("other")),
        )
        val state = withSteps(list, live = setOf("step", "other", "empty"))

        assertEquals(2, state.attachmentCountOf(listOf("step")))
        assertEquals(3, state.attachmentCountOf(listOf("step", "other", "empty")))
        assertEquals(0, state.attachmentCountOf(listOf("empty")))
        assertNull(WorkAttachmentsState().attachmentCountOf(listOf("step")))
        assertNull(withSteps(attachments = null).attachmentCountOf(listOf("step")))
        assertEquals(0, WorkAttachmentsState().attachmentCountOf(emptyList()))
    }

    @Test
    fun theAttachmentsLineFollowsTheMessage() {
        assertEquals("Messaggio", withAttachmentsLine("Messaggio", null))
        assertEquals("Messaggio\nAllegati", withAttachmentsLine("Messaggio", "Allegati"))
    }

    @Test
    fun aMissingGalleryTurnsTheButtonsOnAgain() {
        val failed = AttachmentsLocal().preparationStarted().galleryUnavailable()

        assertFalse(failed.preparing)
        assertEquals(AttachmentsError.GalleryUnavailable, failed.error)
        assertNull(failed.openPhoto("first").error)
    }
}
