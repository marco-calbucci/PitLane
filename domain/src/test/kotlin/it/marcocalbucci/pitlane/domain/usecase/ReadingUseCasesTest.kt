package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.fakes.FakeMotorcycleRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeOdometerRepository
import it.marcocalbucci.pitlane.domain.fakes.FixedTimeProvider
import it.marcocalbucci.pitlane.domain.fakes.SequentialIdGenerator
import it.marcocalbucci.pitlane.domain.fakes.TEST_NOW
import it.marcocalbucci.pitlane.domain.fakes.TEST_TODAY
import it.marcocalbucci.pitlane.domain.fakes.testMotorcycle
import it.marcocalbucci.pitlane.domain.fakes.testReading
import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.ReadingInput
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.model.SameDateChoice
import it.marcocalbucci.pitlane.domain.rules.ReadingError
import it.marcocalbucci.pitlane.domain.rules.StaleFlags
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** CheckNewReading, SaveReading and ObserveOdometer, with in-memory repositories. */
class ReadingUseCasesTest {
    private val today = TEST_TODAY // 01-12-2026
    private val time = FixedTimeProvider()

    // moto-1 uses hours, moto-2 does not.
    private val motorcycles = FakeMotorcycleRepository(
        listOf(
            testMotorcycle("moto-1", usesHours = true),
            testMotorcycle("moto-2", usesHours = false),
        ),
    )

    private fun input(
        kmM: Long = 5_000_000L,
        hoursS: Long? = null,
        notes: String? = null,
    ) = ReadingInput(readingDate = today, kmM = kmM, hoursS = hoursS, notes = notes)

    private fun check(odometer: FakeOdometerRepository) = CheckNewReading(motorcycles, odometer, time)

    private fun save(odometer: FakeOdometerRepository) =
        SaveReading(motorcycles, odometer, SequentialIdGenerator("reading"), time)

    // --- CheckNewReading ---

    @Test
    fun checkReturnsTheNormalizedInputAndTheWarnings() = runBlocking {
        val odometer = FakeOdometerRepository(listOf(testReading("a", today, 5_000_000L)))

        val result = check(odometer)("moto-1", input(kmM = 4_000_000L, notes = "  correzione "))

        val ready = result as ReadingCheckResult.Ready
        assertEquals("correzione", ready.input.notes)
        assertTrue(ready.warnings.hasSameDate)
        assertTrue(ready.warnings.lowerOnAdd.km)
        assertTrue(ready.warnings.needsConfirmation)
    }

    @Test
    fun checkWritesNothing() = runBlocking {
        val odometer = FakeOdometerRepository(listOf(testReading("a", today, 5_000_000L)))
        check(odometer)("moto-1", input(kmM = 4_000_000L))
        assertEquals(listOf("a"), odometer.all.map { it.id })
    }

    @Test
    fun checkRejectsInvalidInput() = runBlocking {
        val result = check(FakeOdometerRepository())("moto-1", input(kmM = -1_000L))
        assertEquals(ReadingCheckResult.Invalid(listOf(ReadingError.KmNegative)), result)
    }

    @Test
    fun checkOnAMissingMotorcycleReportsIt() = runBlocking {
        val result = check(FakeOdometerRepository())("missing", input())
        assertEquals(ReadingCheckResult.MotorcycleNotFound, result)
    }

    // --- SaveReading ---

    @Test
    fun saveInsertsAManualReadingWithGeneratedIdAndCurrentTime() = runBlocking {
        val odometer = FakeOdometerRepository()

        val result = save(odometer)("moto-1", input(kmM = 5_000_000L, hoursS = 36_000L, notes = " Tagliando "))

        val saved = (result as SaveReadingResult.Saved).reading
        assertEquals(
            OdometerReading(
                id = "reading-1",
                motorcycleId = "moto-1",
                readingDate = today,
                kmM = 5_000_000L,
                hoursS = 36_000L,
                notes = "Tagliando",
                source = ReadingSource.Manual,
                createdAt = TEST_NOW,
            ),
            saved,
        )
        assertEquals(listOf(saved), odometer.all)
    }

    @Test
    fun saveWithAddKeepsTheReadingsAlreadyOnThatDate() = runBlocking {
        val odometer = FakeOdometerRepository(listOf(testReading("a", today, 5_000_000L)))

        save(odometer)("moto-1", input(kmM = 5_100_000L), SameDateChoice.Add)

        assertEquals(setOf("a", "reading-1"), odometer.all.map { it.id }.toSet())
        assertTrue(odometer.replacedIds.isEmpty())
    }

    @Test
    fun saveWithOverwriteReplacesEveryReadingOfThatDateOfAnySource() = runBlocking {
        val odometer = FakeOdometerRepository(
            listOf(
                testReading("manual", today, 5_000_000L),
                testReading("gps", today, 5_010_000L, source = ReadingSource.Gps),
                testReading("other-day", today.minusDays(3), 4_900_000L),
                testReading("other-moto", today, 100_000L, motorcycleId = "moto-2"),
            ),
        )

        save(odometer)("moto-1", input(kmM = 5_200_000L), SameDateChoice.Overwrite)

        assertEquals(setOf("manual", "gps"), odometer.replacedIds.toSet())
        assertEquals(
            setOf("other-day", "other-moto", "reading-1"),
            odometer.all.map { it.id }.toSet(),
        )
    }

    @Test
    fun saveRejectsInvalidInputWithoutWriting() = runBlocking {
        val odometer = FakeOdometerRepository()

        val result = save(odometer)("moto-1", input(kmM = -1L))

        assertEquals(SaveReadingResult.Invalid(listOf(ReadingError.KmNegative)), result)
        assertTrue(odometer.all.isEmpty())
    }

    @Test
    fun saveRejectsHoursForAMotorcycleThatDoesNotUseThem() = runBlocking {
        val odometer = FakeOdometerRepository()

        val result = save(odometer)("moto-2", input(hoursS = 3_600L))

        assertEquals(SaveReadingResult.Invalid(listOf(ReadingError.HoursNotAllowed)), result)
        assertTrue(odometer.all.isEmpty())
    }

    @Test
    fun saveOnAMissingMotorcycleReportsItWithoutWriting() = runBlocking {
        val odometer = FakeOdometerRepository()

        val result = save(odometer)("missing", input())

        assertEquals(SaveReadingResult.MotorcycleNotFound, result)
        assertTrue(odometer.all.isEmpty())
    }

    // --- ObserveOdometer ---

    @Test
    fun overviewWithNoReadingsIsEmptyAndNotOld() = runBlocking {
        val observe = ObserveOdometer(FakeOdometerRepository(), time)

        val overview = observe(testMotorcycle("moto-1", usesHours = true)).first()

        assertEquals(CurrentReadings.Empty, overview.current)
        assertEquals(StaleFlags.None, overview.stale)
    }

    @Test
    fun overviewFlagsOnlyTheValueThatIsOlderThan30Days() = runBlocking {
        val odometer = FakeOdometerRepository(
            listOf(
                testReading("h", today.minusDays(40), 4_000_000L, hoursS = 36_000L),
                testReading("k", today.minusDays(2), 4_100_000L),
            ),
        )

        val overview = ObserveOdometer(odometer, time)(testMotorcycle("moto-1", usesHours = true)).first()

        assertEquals("k", overview.current.km?.id)
        assertEquals("h", overview.current.hours?.id)
        assertEquals(StaleFlags(km = false, hours = true), overview.stale)
    }

    @Test
    fun overviewNeverFlagsHoursForAMotorcycleWithoutHours() = runBlocking {
        val odometer = FakeOdometerRepository(
            listOf(testReading("a", today.minusDays(60), 4_000_000L, hoursS = 36_000L, motorcycleId = "moto-2")),
        )

        val overview = ObserveOdometer(odometer, time)(testMotorcycle("moto-2", usesHours = false)).first()

        assertEquals(StaleFlags(km = true, hours = false), overview.stale)
    }

    @Test
    fun overviewThresholdCanBeChanged() = runBlocking {
        val odometer = FakeOdometerRepository(listOf(testReading("a", today.minusDays(10), 4_000_000L)))
        val observe = ObserveOdometer(odometer, time)

        assertEquals(true, observe(testMotorcycle(), staleThresholdDays = 7).first().stale.km)
        assertEquals(false, observe(testMotorcycle()).first().stale.km)
    }

    @Test
    fun historyIsInTheOfficialOrder() = runBlocking {
        val odometer = FakeOdometerRepository(
            listOf(
                testReading("old", today.minusDays(5), 4_000_000L),
                testReading("new", today, 4_200_000L),
            ),
        )

        val history = ObserveOdometer(odometer, time).history("moto-1").first()

        assertEquals(listOf("new", "old"), history.map { it.id })
    }
}
