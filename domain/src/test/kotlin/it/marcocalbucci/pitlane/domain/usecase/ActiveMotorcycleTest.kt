package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.fakes.FakeLocalPreferences
import it.marcocalbucci.pitlane.domain.fakes.FakeMotorcycleRepository
import it.marcocalbucci.pitlane.domain.fakes.testMotorcycle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActiveMotorcycleTest {
    private fun repo() = FakeMotorcycleRepository(listOf(testMotorcycle("m1"), testMotorcycle("m2")))

    @Test
    fun observeMotorcyclesReturnsTheLiveList() = runBlocking {
        val list = ObserveMotorcycles(repo())().first()
        assertEquals(listOf("m1", "m2"), list.map { it.id })
    }

    @Test
    fun activeIsTheOneSavedInThePreferences() = runBlocking {
        val observe = ObserveActiveMotorcycle(repo(), FakeLocalPreferences(activeId = "m2"))
        assertEquals("m2", observe().first()?.id)
    }

    @Test
    fun withNoPreferenceTheFirstMotorcycleIsUsed() = runBlocking {
        val observe = ObserveActiveMotorcycle(repo(), FakeLocalPreferences(activeId = null))
        assertEquals("m1", observe().first()?.id)
    }

    @Test
    fun aPreferencePointingToAMissingMotorcycleFallsBackToTheFirstWithoutWriting() = runBlocking {
        val prefs = FakeLocalPreferences(activeId = "deleted")
        val observe = ObserveActiveMotorcycle(repo(), prefs)

        assertEquals("m1", observe().first()?.id)
        assertEquals("deleted", prefs.activeMotorcycleId.value)
    }

    @Test
    fun noMotorcyclesMeansNoActiveMotorcycle() = runBlocking {
        val observe = ObserveActiveMotorcycle(FakeMotorcycleRepository(), FakeLocalPreferences(activeId = "m1"))
        assertNull(observe().first())
    }

    @Test
    fun setActiveChangesThePreferenceAndTheObservedMotorcycle() = runBlocking {
        val repo = repo()
        val prefs = FakeLocalPreferences(activeId = "m1")
        val observe = ObserveActiveMotorcycle(repo, prefs)

        assertTrue(SetActiveMotorcycle(repo, prefs)("m2"))

        assertEquals("m2", prefs.activeMotorcycleId.value)
        assertEquals("m2", observe().first()?.id)
    }

    @Test
    fun setActiveOnAMissingMotorcycleReturnsFalseAndChangesNothing() = runBlocking {
        val prefs = FakeLocalPreferences(activeId = "m1")

        assertFalse(SetActiveMotorcycle(repo(), prefs)("nope"))

        assertEquals("m1", prefs.activeMotorcycleId.value)
    }
}
