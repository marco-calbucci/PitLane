package it.marcocalbucci.pitlane.attachments

import it.marcocalbucci.pitlane.domain.model.AttachmentKind
import it.marcocalbucci.pitlane.domain.model.AttachmentOwner
import org.junit.Assert.assertEquals
import org.junit.Test

class ImportJobsTest {

    private fun job(id: String) = ImportJob(id, AttachmentOwner.OfWork("w"), kind = null)

    private val two = ImportJobs.started(ImportJobs.started(emptyList(), job("a")), job("b"))

    @Test
    fun startedJobsAreRunningInOrder() {
        assertEquals(listOf("a", "b"), two.map { it.id })
        assertEquals(listOf(ImportStatus.Running, ImportStatus.Running), two.map { it.status })
    }

    @Test
    fun identifiedSetsTheKindOfThatJobOnly() {
        val jobs = ImportJobs.identified(two, "b", AttachmentKind.Video)

        assertEquals(listOf(null, AttachmentKind.Video), jobs.map { it.kind })
    }

    @Test
    fun succeededRemovesTheJob() {
        assertEquals(listOf("b"), ImportJobs.succeeded(two, "a").map { it.id })
    }

    @Test
    fun failedKeepsTheJobWithItsFailure() {
        val jobs = ImportJobs.failed(two, "a", ImportFailure.Unreadable)

        assertEquals(ImportStatus.Failed(ImportFailure.Unreadable), jobs.first().status)
        assertEquals(ImportStatus.Running, jobs.last().status)
    }

    @Test
    fun runningJobCannotBeDismissed() {
        assertEquals(two, ImportJobs.dismissed(two, "a"))
    }

    @Test
    fun failedJobIsClosedByDismiss() {
        val jobs = ImportJobs.failed(two, "a", ImportFailure.StorageError)

        assertEquals(listOf("b"), ImportJobs.dismissed(jobs, "a").map { it.id })
    }

    @Test
    fun failedJobDoesNotChangeAnyMore() {
        val jobs = ImportJobs.failed(two, "a", ImportFailure.StorageError)

        assertEquals(jobs, ImportJobs.succeeded(jobs, "a"))
        assertEquals(jobs, ImportJobs.failed(jobs, "a", ImportFailure.Rejected))
        assertEquals(jobs, ImportJobs.identified(jobs, "a", AttachmentKind.Photo))
    }
}
