package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.fakes.FakeLocalPreferences
import it.marcocalbucci.pitlane.domain.fakes.FakeMotorcycleRepository
import it.marcocalbucci.pitlane.domain.fakes.FixedTimeProvider
import it.marcocalbucci.pitlane.domain.fakes.SequentialIdGenerator
import it.marcocalbucci.pitlane.domain.fakes.TEST_NOW
import it.marcocalbucci.pitlane.domain.fakes.testMotorcycle
import it.marcocalbucci.pitlane.domain.model.MotorcycleDetails
import it.marcocalbucci.pitlane.domain.model.SystemFolderNames
import it.marcocalbucci.pitlane.domain.rules.MotorcycleError
import it.marcocalbucci.pitlane.domain.rules.Validation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CreateMotorcycleTest {
    private val folderNames = SystemFolderNames(maintenance = "Manutenzioni", rides = "Senza cartella")
    private val time = FixedTimeProvider() // today = 01-12-2026

    private fun details(
        name: String = "Aprilia RS 125",
        year: Int? = null,
        usesHours: Boolean = false,
    ) = MotorcycleDetails(name = name, year = year, usesHours = usesHours)

    @Test
    fun createsTheMotorcycleWithItsFolderIdsAndTheCurrentTime() = runBlocking {
        val repo = FakeMotorcycleRepository()
        val prefs = FakeLocalPreferences()
        val create = CreateMotorcycle(repo, prefs, SequentialIdGenerator(), time)

        val result = create(details(name = "  Aprilia RS 125 ", usesHours = true), folderNames)

        assertEquals(Validation.Valid("id-1"), result)
        val written = repo.created.single()
        assertEquals("id-1", written.id)
        assertEquals("id-2", written.maintenanceFolderId)
        assertEquals("id-3", written.ridesFolderId)
        assertEquals(folderNames, written.folderNames)
        assertEquals(TEST_NOW, written.createdAt)
        assertEquals("Aprilia RS 125", written.details.name)
        assertTrue(written.details.usesHours)
    }

    @Test
    fun theNewMotorcycleBecomesActive() = runBlocking {
        val repo = FakeMotorcycleRepository(listOf(testMotorcycle("existing")))
        val prefs = FakeLocalPreferences(activeId = "existing")
        val create = CreateMotorcycle(repo, prefs, SequentialIdGenerator(), time)

        create(details(), folderNames)

        assertEquals("id-1", prefs.activeMotorcycleId.value)
    }

    @Test
    fun invalidDetailsWriteNothingAndKeepTheActiveMotorcycle() = runBlocking {
        val repo = FakeMotorcycleRepository(listOf(testMotorcycle("existing")))
        val prefs = FakeLocalPreferences(activeId = "existing")
        val create = CreateMotorcycle(repo, prefs, SequentialIdGenerator(), time)

        val result = create(details(name = "   "), folderNames)

        assertEquals(Validation.Invalid(listOf(MotorcycleError.NameEmpty)), result)
        assertTrue(repo.created.isEmpty())
        assertEquals("existing", prefs.activeMotorcycleId.value)
    }

    @Test
    fun theYearLimitUsesTheYearOfTheInjectedToday() = runBlocking {
        val repo = FakeMotorcycleRepository()
        val create = CreateMotorcycle(repo, FakeLocalPreferences(), SequentialIdGenerator(), time)

        assertEquals(Validation.Valid("id-1"), create(details(year = 2027), folderNames))
        assertEquals(
            Validation.Invalid(listOf(MotorcycleError.YearOutOfRange)),
            create(details(year = 2028), folderNames),
        )
    }

    @Test
    fun updateSavesTheNormalizedDetailsWithTheCurrentTime() = runBlocking {
        val repo = FakeMotorcycleRepository(listOf(testMotorcycle("moto-1")))
        val update = UpdateMotorcycle(repo, time)

        val result = update("moto-1", MotorcycleDetails(name = " Nuovo nome ", brand = "  ", usesHours = true))

        assertEquals(Validation.Valid(Unit), result)
        val (id, saved, now) = repo.updates.single()
        assertEquals("moto-1", id)
        assertEquals(MotorcycleDetails(name = "Nuovo nome", brand = null, usesHours = true), saved)
        assertEquals(TEST_NOW, now)
    }

    @Test
    fun updateWithInvalidDetailsWritesNothing() = runBlocking {
        val repo = FakeMotorcycleRepository(listOf(testMotorcycle("moto-1")))
        val update = UpdateMotorcycle(repo, time)

        val result = update("moto-1", MotorcycleDetails(name = "", usesHours = false))

        assertEquals(Validation.Invalid(listOf(MotorcycleError.NameEmpty)), result)
        assertTrue(repo.updates.isEmpty())
    }
}
