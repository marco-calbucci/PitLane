package it.marcocalbucci.pitlane.gps

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class DeleteMotorcycleWithGpsStopTest {

    private val calls = mutableListOf<String>()

    private fun wrapper(
        stopResult: Boolean = true,
        stopFailure: Exception? = null,
        deleteFailure: Exception? = null,
    ) = DeleteMotorcycleWithGpsStop(
        stopIfRecordingFor = { id ->
            calls += "stop:$id"
            stopFailure?.let { throw it }
            stopResult
        },
        deleteMotorcycle = { id ->
            calls += "delete:$id"
            deleteFailure?.let { throw it }
        },
    )

    @Test
    fun stopsTheGpsBeforeDeleting() = runBlocking<Unit> {
        wrapper(stopResult = true)("moto-1")

        assertEquals(listOf("stop:moto-1", "delete:moto-1"), calls)
    }

    @Test
    fun deletesAlsoWhenNothingWasBeingRecorded() = runBlocking<Unit> {
        wrapper(stopResult = false)("moto-2")

        assertEquals(listOf("stop:moto-2", "delete:moto-2"), calls)
    }

    @Test
    fun doesNotDeleteIfTheStopFails() = runBlocking<Unit> {
        try {
            wrapper(stopFailure = IllegalStateException("stop"))("moto-1")
            fail("IllegalStateException expected")
        } catch (expected: IllegalStateException) {
            assertEquals(listOf("stop:moto-1"), calls)
        }
    }

    @Test
    fun aFailedDeletionIsPropagatedAfterTheStop() = runBlocking<Unit> {
        try {
            wrapper(deleteFailure = IllegalStateException("delete"))("moto-1")
            fail("IllegalStateException expected")
        } catch (expected: IllegalStateException) {
            assertEquals(listOf("stop:moto-1", "delete:moto-1"), calls)
        }
    }
}
