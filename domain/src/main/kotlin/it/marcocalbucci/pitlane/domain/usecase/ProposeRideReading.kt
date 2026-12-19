package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.ReadingInput
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.model.RideOdometerOutcome
import it.marcocalbucci.pitlane.domain.rules.LowerFlags
import java.time.Instant
import java.time.LocalDate

/**
 * What the user can do with the proposed reading of a ride. There is deliberately no overwrite:
 * overwriting a date would also delete the base reading the ride distance is added to.
 */
enum class RideReadingAction { Add, Cancel }

/** Why no reading is proposed for a ride. */
enum class RideReadingSkip {
    /** The odometer switch of the ride is off. */
    Disabled,

    /** The motorcycle has no readings: there is nothing to add the distance to. */
    EmptyHistory,

    /** The ride date is after today. */
    FutureDate,

    /** The ride covered no distance. */
    NoDistance,

    /** The ride date is before the date of the current reading: the new reading would not be current. */
    DateBeforeLast,

    /** The sum of the current km and the ride distance does not fit in a `Long`. */
    KmOverflow,

    /** Defensive: the shared [CounterProposals] rule offered nothing. Not reachable with the checks above. */
    NotNeeded,
}

/**
 * Everything [ProposeRideReading] needs, with no hidden clock or id generator.
 * [rideDate] and [distanceM] come from the ride (`ride_date`, `summary.distanceM`).
 * [readingId] and [createdAt] are those of the reading to create, if the user accepts.
 * [enabled] is the odometer switch of the ride: off unless explicitly turned on.
 */
data class RideReadingInput(
    val rideDate: LocalDate,
    val distanceM: Long,
    val today: LocalDate,
    val history: List<OdometerReading>,
    val readingId: String,
    val createdAt: Instant,
    val enabled: Boolean = false,
)

sealed interface RideReadingProposal {
    /**
     * The outcome to hand to the end of the ride: [RideOdometerOutcome.Reading] for a proposal
     * (to use only if the user chooses [RideReadingAction.Add]), [RideOdometerOutcome.Off] otherwise,
     * so the odometer switch of the ride is always written explicitly as off.
     */
    fun toOutcome(): RideOdometerOutcome

    /** [reading] is the GPS reading to add: last km + ride distance, no hours, dated as the ride. */
    data class Proposed(
        val reading: OdometerReading,
        val lower: LowerFlags,
    ) : RideReadingProposal {
        val actions: Set<RideReadingAction> get() = setOf(RideReadingAction.Add, RideReadingAction.Cancel)

        override fun toOutcome(): RideOdometerOutcome = RideOdometerOutcome.Reading(reading)
    }

    data class NotProposed(val reason: RideReadingSkip) : RideReadingProposal {
        override fun toOutcome(): RideOdometerOutcome = RideOdometerOutcome.Off
    }
}

/**
 * Proposes the GPS odometer reading of a finished ride, on top of the shared [CounterProposals] rule.
 * Writes nothing: the atomic save (ride, reading and link in one transaction) is a later step.
 *
 * Rules, in this order: switch off, empty history, future date, zero distance, date before the
 * current reading, km overflow. The same date as the current reading is allowed, with Add / Cancel only.
 */
class ProposeRideReading {
    operator fun invoke(input: RideReadingInput): RideReadingProposal {
        if (!input.enabled) return RideReadingProposal.NotProposed(RideReadingSkip.Disabled)
        val last = CurrentReadings.from(input.history).km
            ?: return RideReadingProposal.NotProposed(RideReadingSkip.EmptyHistory)
        if (input.rideDate > input.today) return RideReadingProposal.NotProposed(RideReadingSkip.FutureDate)
        if (input.distanceM <= 0L) return RideReadingProposal.NotProposed(RideReadingSkip.NoDistance)
        if (input.rideDate < last.readingDate) {
            return RideReadingProposal.NotProposed(RideReadingSkip.DateBeforeLast)
        }
        // distanceM > 0 here, so the subtraction cannot overflow.
        if (last.kmM > Long.MAX_VALUE - input.distanceM) {
            return RideReadingProposal.NotProposed(RideReadingSkip.KmOverflow)
        }
        val values = ReadingInput(readingDate = input.rideDate, kmM = last.kmM + input.distanceM)
        val counter = CounterProposals.of(values, input.history)
            ?: return RideReadingProposal.NotProposed(RideReadingSkip.NotNeeded)
        val reading = OdometerReading(
            id = input.readingId,
            motorcycleId = last.motorcycleId,
            readingDate = counter.input.readingDate,
            kmM = counter.input.kmM,
            hoursS = null,
            notes = null,
            source = ReadingSource.Gps,
            createdAt = input.createdAt,
        )
        return RideReadingProposal.Proposed(reading, counter.lower)
    }
}
