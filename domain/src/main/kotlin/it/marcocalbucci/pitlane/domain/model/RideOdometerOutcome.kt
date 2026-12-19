package it.marcocalbucci.pitlane.domain.model

/**
 * What the end of a ride does to the odometer. It is passed explicitly to
 * `RideRepository.finishRecording`, with no default, so the choice is never implicit.
 */
sealed interface RideOdometerOutcome {
    /** No reading is created. */
    data object Off : RideOdometerOutcome

    /**
     * The GPS [reading] created together with the end of the ride: its source is
     * [ReadingSource.Gps] and it never carries hours (hours stay manual).
     */
    data class Reading(val reading: OdometerReading) : RideOdometerOutcome {
        init {
            require(reading.source == ReadingSource.Gps) { "the reading of a ride must come from GPS" }
            require(reading.hoursS == null) { "a GPS reading has no hours" }
        }
    }
}
