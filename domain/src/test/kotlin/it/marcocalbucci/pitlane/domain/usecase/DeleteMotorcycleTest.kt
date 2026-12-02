package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.fakes.FakeLocalPreferences
import it.marcocalbucci.pitlane.domain.fakes.FakeMotorcycleRepository
import it.marcocalbucci.pitlane.domain.fakes.FixedTimeProvider
import it.marcocalbucci.pitlane.domain.fakes.TEST_NOW
import it.marcocalbucci.pitlane.domain.fakes.testMotorcycle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeleteMotorcycleTest {
    private val time = FixedTimeProvider()

    private fun repo() = FakeMotorcycleRepository(
        listOf(testMotorcycle("m1"), testMotorcycle("m2"), testMotorcycle("m3")),
    )

    @Test
    fun deletesWithTheCurrentTime() = runBlocking {
        val repo = repo()
        val delete = DeleteMotorcycle(repo, FakeLocalPreferences(activeId = "m1"), time)

        delete("m2")

        assertEquals(listOf("m2" to TEST_NOW), repo.deletions)
        assertEquals(listOf("m1", "m3"), repo.listAll().map { it.id })
    }

    @Test
    fun deletingANonActiveMotorcycleKeepsTheActiveOne() = runBlocking {
        val prefs = FakeLocalPreferences(activeId = "m1")
        DeleteMotorcycle(repo(), prefs, time)("m3")
        assertEquals("m1", prefs.activeMotorcycleId.value)
    }

    @Test
    fun deletingTheActiveMotorcycleActivatesTheFirstRemainingOne() = runBlocking {
        val prefs = FakeLocalPreferences(activeId = "m1")
        DeleteMotorcycle(repo(), prefs, time)("m1")
        assertEquals("m2", prefs.activeMotorcycleId.value)
    }

    @Test
    fun deletingTheLastMotorcycleClearsTheActiveOne() = runBlocking {
        val prefs = FakeLocalPreferences(activeId = "only")
        val repo = FakeMotorcycleRepository(listOf(testMotorcycle("only")))

        DeleteMotorcycle(repo, prefs, time)("only")

        assertNull(prefs.activeMotorcycleId.value)
        assertEquals(emptyList<String>(), repo.listAll().map { it.id })
    }
}
