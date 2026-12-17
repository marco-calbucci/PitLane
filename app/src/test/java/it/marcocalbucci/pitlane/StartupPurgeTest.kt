package it.marcocalbucci.pitlane

import it.marcocalbucci.pitlane.data.purge.PurgeResult
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupPurgeTest {

    private val warnings = mutableListOf<String>()
    private val errors = mutableListOf<Exception>()
    private var calls = 0

    private fun startupPurge(result: () -> PurgeResult) = StartupPurge(
        purge = {
            calls++
            result()
        },
        logWarning = { warnings += it },
        logError = { _, error -> errors += error },
        ioContext = Dispatchers.Unconfined,
    )

    private val clean = PurgeResult(retainedFiles = emptyList(), orphansDeleted = 0)

    @Test
    fun itRunsOnlyOnce() = runBlocking {
        val purge = startupPurge { clean }

        purge.run()
        purge.run()

        assertEquals(1, calls)
        assertTrue(warnings.isEmpty())
        assertTrue(errors.isEmpty())
    }

    @Test
    fun aFailureIsReportedAndNotPropagated() = runBlocking {
        val failure = IllegalStateException("database")

        startupPurge { throw failure }.run()

        assertSame(failure, errors.single())
        assertTrue(warnings.isEmpty())
    }

    @Test
    fun cancellationIsRethrown() {
        val purge = startupPurge { throw CancellationException("stop") }

        assertThrows(CancellationException::class.java) { runBlocking { purge.run() } }
        assertTrue(errors.isEmpty())
    }

    @Test
    fun retainedFilesAreReported() = runBlocking {
        startupPurge { PurgeResult(listOf("a.jpg", "b.mp4"), orphansDeleted = 0) }.run()

        val warning = warnings.single()
        assertTrue("a.jpg" in warning)
        assertTrue("b.mp4" in warning)
        assertTrue(errors.isEmpty())
    }
}
