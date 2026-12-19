package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.ReadingInput
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.model.RideOdometerOutcome
import it.marcocalbucci.pitlane.domain.rules.LowerFlags
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests of [ProposeRideReading]: pure, with "today" and the ids passed in. */
class ProposeRideReadingTest {
    private val propose = ProposeRideReading()

    private fun reading(
        id: String,
        date: LocalDate,
        kmM: Long,
        hoursS: Long? = null,
        source: ReadingSource = ReadingSource.Manual,
        createdAt: Instant = OLD,
    ) = OdometerReading(
        id = id,
        motorcycleId = "m1",
        readingDate = date,
        kmM = kmM,
        hoursS = hoursS,
        notes = null,
        source = source,
        createdAt = createdAt,
    )

    private fun input(
        rideDate: LocalDate = TODAY,
        distanceM: Long = 12_500L,
        today: LocalDate = TODAY,
        history: List<OdometerReading> = listOf(reading("last", TODAY.minusDays(3), 5_000_000L)),
        enabled: Boolean = true,
    ) = RideReadingInput(
        rideDate = rideDate,
        distanceM = distanceM,
        today = today,
        history = history,
        readingId = "new-reading",
        createdAt = CREATED,
        enabled = enabled,
    )

    private fun assertNotProposed(reason: RideReadingSkip, result: RideReadingProposal) {
        assertEquals(RideReadingProposal.NotProposed(reason), result)
        assertEquals(RideOdometerOutcome.Off, result.toOutcome())
    }

    @Test
    fun proposesLastKmPlusRideDistanceAsGpsReadingWithoutHours() {
        val result = propose(input())

        val proposed = result as RideReadingProposal.Proposed
        val reading = proposed.reading
        assertEquals(5_012_500L, reading.kmM)
        assertNull(reading.hoursS)
        assertNull(reading.notes)
        assertEquals(ReadingSource.Gps, reading.source)
        assertEquals(TODAY, reading.readingDate)
        assertEquals("new-reading", reading.id)
        assertEquals("m1", reading.motorcycleId)
        assertEquals(CREATED, reading.createdAt)
        assertEquals(LowerFlags(km = false, hours = false), proposed.lower)
    }

    @Test
    fun proposalMapsToTheReadingOutcome() {
        val result = propose(input())

        val outcome = result.toOutcome() as RideOdometerOutcome.Reading
        assertEquals((result as RideReadingProposal.Proposed).reading, outcome.reading)
    }

    @Test
    fun proposalOffersOnlyAddAndCancel() {
        val proposed = propose(input()) as RideReadingProposal.Proposed

        assertEquals(setOf(RideReadingAction.Add, RideReadingAction.Cancel), proposed.actions)
        assertEquals(listOf(RideReadingAction.Add, RideReadingAction.Cancel), RideReadingAction.entries.toList())
    }

    @Test
    fun switchIsOffByDefaultAndWritesAnExplicitOff() {
        val withoutSwitch = RideReadingInput(
            rideDate = TODAY,
            distanceM = 12_500L,
            today = TODAY,
            history = listOf(reading("last", TODAY.minusDays(3), 5_000_000L)),
            readingId = "new-reading",
            createdAt = CREATED,
        )
        assertFalse(withoutSwitch.enabled)

        assertNotProposed(RideReadingSkip.Disabled, propose(withoutSwitch))
    }

    @Test
    fun emptyHistoryGivesNoProposal() {
        assertNotProposed(RideReadingSkip.EmptyHistory, propose(input(history = emptyList())))
    }

    @Test
    fun futureRideDateGivesNoProposalButTodayIsAllowed() {
        assertNotProposed(RideReadingSkip.FutureDate, propose(input(rideDate = TODAY.plusDays(1))))
        assertTrue(propose(input(rideDate = TODAY)) is RideReadingProposal.Proposed)
    }

    @Test
    fun zeroOrNegativeDistanceGivesNoProposal() {
        assertNotProposed(RideReadingSkip.NoDistance, propose(input(distanceM = 0L)))
        assertNotProposed(RideReadingSkip.NoDistance, propose(input(distanceM = -1L)))
    }

    @Test
    fun smallestDistanceIsProposed() {
        val proposed = propose(input(distanceM = 1L)) as RideReadingProposal.Proposed

        assertEquals(5_000_001L, proposed.reading.kmM)
    }

    @Test
    fun sameDateAsTheLastReadingIsProposedWithAddAndCancelOnly() {
        val history = listOf(reading("last", TODAY.minusDays(1), 5_000_000L))

        val proposed = propose(input(rideDate = TODAY.minusDays(1), history = history))
            as RideReadingProposal.Proposed

        assertEquals(5_012_500L, proposed.reading.kmM)
        assertEquals(TODAY.minusDays(1), proposed.reading.readingDate)
        assertEquals(setOf(RideReadingAction.Add, RideReadingAction.Cancel), proposed.actions)
    }

    @Test
    fun sameDateWithSeveralReadingsUsesTheCurrentOneAsBase() {
        // Two readings on the same day: the later created one is the current one in the official order.
        val day = TODAY.minusDays(1)
        val history = listOf(
            reading("first", day, 5_000_000L, createdAt = OLD),
            reading("second", day, 5_100_000L, createdAt = OLD.plusSeconds(60)),
        )

        val proposed = propose(input(rideDate = day, history = history)) as RideReadingProposal.Proposed

        assertEquals(5_112_500L, proposed.reading.kmM)
    }

    @Test
    fun proposedReadingOnTheSameDateBecomesTheCurrentOneWithoutReplacingAnything() {
        val history = listOf(reading("last", TODAY, 5_000_000L))

        val proposed = propose(input(history = history)) as RideReadingProposal.Proposed

        // Added next to the existing one (no overwrite): both stay, the new one is the current km.
        val merged = history + proposed.reading
        assertEquals(proposed.reading, CurrentReadings.from(merged).km)
        assertEquals(2, merged.size)
    }

    @Test
    fun rideDateBeforeTheLastReadingGivesNoProposal() {
        val history = listOf(reading("last", TODAY.minusDays(1), 5_000_000L))

        assertNotProposed(
            RideReadingSkip.DateBeforeLast,
            propose(input(rideDate = TODAY.minusDays(2), history = history)),
        )
    }

    @Test
    fun theBaseIsTheCurrentKmReadingInTheOfficialOrderNotTheLargestKm() {
        // A back-dated reading with more km is not the current one: the latest date wins.
        val history = listOf(
            reading("older-but-more-km", TODAY.minusDays(5), 9_000_000L),
            reading("current", TODAY.minusDays(1), 5_000_000L, hoursS = 3_600L),
        )

        val proposed = propose(input(history = history)) as RideReadingProposal.Proposed

        assertEquals(5_012_500L, proposed.reading.kmM)
        assertNull(proposed.reading.hoursS)
    }

    @Test
    fun theBaseCanBeAnEarlierGpsReading() {
        val history = listOf(reading("gps", TODAY.minusDays(1), 5_000_000L, source = ReadingSource.Gps))

        val proposed = propose(input(history = history)) as RideReadingProposal.Proposed

        assertEquals(5_012_500L, proposed.reading.kmM)
    }

    @Test
    fun kmOverflowGivesNoProposal() {
        val history = listOf(reading("last", TODAY.minusDays(1), Long.MAX_VALUE - 10L))

        assertNotProposed(RideReadingSkip.KmOverflow, propose(input(distanceM = 11L, history = history)))
        val proposed = propose(input(distanceM = 10L, history = history)) as RideReadingProposal.Proposed
        assertEquals(Long.MAX_VALUE, proposed.reading.kmM)
    }

    @Test
    fun rulesAreCheckedInTheDocumentedOrder() {
        // Switch off wins over everything else.
        assertNotProposed(
            RideReadingSkip.Disabled,
            propose(input(enabled = false, history = emptyList(), rideDate = TODAY.plusDays(1), distanceM = 0L)),
        )
        // Empty history wins over future date and zero distance.
        assertNotProposed(
            RideReadingSkip.EmptyHistory,
            propose(input(history = emptyList(), rideDate = TODAY.plusDays(1), distanceM = 0L)),
        )
        // Future date wins over zero distance.
        assertNotProposed(RideReadingSkip.FutureDate, propose(input(rideDate = TODAY.plusDays(1), distanceM = 0L)))
        // Zero distance wins over a date before the last reading.
        assertNotProposed(
            RideReadingSkip.NoDistance,
            propose(input(rideDate = TODAY.minusDays(10), distanceM = 0L)),
        )
    }

    @Test
    fun counterProposalsKeepsItsBehaviourForItsOtherCallers() {
        val history = listOf(reading("last", TODAY.minusDays(1), 5_000_000L))

        // No readings at all: always proposed.
        assertNotNull(CounterProposals.of(ReadingInput(TODAY, 1_000L), emptyList()))
        // Higher km, date not before the current one: proposed.
        assertNotNull(CounterProposals.of(ReadingInput(TODAY, 5_100_000L), history))
        // Lower km: not proposed.
        assertNull(CounterProposals.of(ReadingInput(TODAY, 4_900_000L), history))
        // Higher km but dated before the current reading: not proposed.
        assertNull(CounterProposals.of(ReadingInput(TODAY.minusDays(2), 5_100_000L), history))
    }

    private companion object {
        val TODAY: LocalDate = LocalDate.of(2026, 12, 19)
        val OLD: Instant = Instant.parse("2026-12-01T08:00:00Z")
        val CREATED: Instant = Instant.parse("2026-12-19T10:00:00Z")
    }
}
