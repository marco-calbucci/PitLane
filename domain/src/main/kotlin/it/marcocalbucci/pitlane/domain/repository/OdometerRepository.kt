package it.marcocalbucci.pitlane.domain.repository

import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port for odometer readings. Only live rows are returned.
 * [OdometerReading.createdAt] is the time of the operation and is also used as `updated_at`
 * (and as `deleted_at` of the readings replaced by [overwriteDate]).
 */
interface OdometerRepository {
    /** All readings of the motorcycle in the official order. */
    fun observeHistory(motorcycleId: String): Flow<List<OdometerReading>>

    /** Current km and hours readings, without loading the whole history. */
    fun observeCurrent(motorcycleId: String): Flow<CurrentReadings>

    /** All readings of the motorcycle in the official order (one-shot). */
    suspend fun history(motorcycleId: String): List<OdometerReading>

    suspend fun insert(reading: OdometerReading)

    /**
     * In one transaction: logically deletes every live reading of the motorcycle with the same
     * `reading_date` (any source), then inserts [reading].
     */
    suspend fun overwriteDate(reading: OdometerReading)
}
