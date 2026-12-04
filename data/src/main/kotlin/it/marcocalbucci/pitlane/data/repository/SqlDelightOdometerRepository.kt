package it.marcocalbucci.pitlane.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import it.marcocalbucci.pitlane.data.db.IsoTimestamps
import it.marcocalbucci.pitlane.data.db.PitlaneDatabase
import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.repository.OdometerRepository
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight implementation of [OdometerRepository]. Only live rows are returned, always in the
 * official order (`reading_date DESC, created_at DESC, id DESC`, never `updated_at`).
 * [OdometerReading.createdAt] is also written as `updated_at`, and as `deleted_at` of the readings
 * replaced by [overwriteDate].
 */
class SqlDelightOdometerRepository(
    private val database: PitlaneDatabase,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) : OdometerRepository {
    private val queries = database.odometerReadingQueries

    override fun observeHistory(motorcycleId: String): Flow<List<OdometerReading>> =
        queries.selectByMotorcycle(motorcycleId, ::toReading).asFlow().mapToList(ioContext)

    /**
     * Km and hours are read together on every change of the table, so the two values always come
     * from the same snapshot (never a new km with the old hours).
     */
    override fun observeCurrent(motorcycleId: String): Flow<CurrentReadings> =
        queries.selectCurrentKmReading(motorcycleId, ::toReading).asFlow()
            .map { kmQuery ->
                withContext(ioContext) {
                    CurrentReadings(
                        km = kmQuery.executeAsOneOrNull(),
                        hours = queries.selectCurrentHoursReading(motorcycleId, ::toReading).executeAsOneOrNull(),
                    )
                }
            }
            .distinctUntilChanged()

    override suspend fun history(motorcycleId: String): List<OdometerReading> = withContext(ioContext) {
        queries.selectByMotorcycle(motorcycleId, ::toReading).executeAsList()
    }

    override suspend fun insert(reading: OdometerReading) {
        withContext(ioContext) { insertRow(reading) }
    }

    override suspend fun overwriteDate(reading: OdometerReading) {
        withContext(ioContext) {
            val timestamp = IsoTimestamps.format(reading.createdAt)
            database.transaction {
                queries.softDeleteByDate(timestamp, reading.motorcycleId, IsoTimestamps.formatDate(reading.readingDate))
                insertRow(reading)
            }
        }
    }

    private fun insertRow(reading: OdometerReading) {
        val timestamp = IsoTimestamps.format(reading.createdAt)
        queries.insert(
            reading.id,
            reading.motorcycleId,
            IsoTimestamps.formatDate(reading.readingDate),
            reading.kmM,
            reading.hoursS,
            reading.notes,
            reading.source.toDbValue(),
            timestamp,
            timestamp,
            null,
        )
    }
}

internal fun ReadingSource.toDbValue(): String = when (this) {
    ReadingSource.Manual -> "manual"
    ReadingSource.Gps -> "gps"
}

private fun String.toReadingSource(): ReadingSource = when (this) {
    "manual" -> ReadingSource.Manual
    "gps" -> ReadingSource.Gps
    else -> error("Unknown odometer_reading.source: $this")
}

/** Row mapper for `SELECT * FROM odometer_reading`; the generated row type is never named here. */
@Suppress("LongParameterList", "UNUSED_PARAMETER")
private fun toReading(
    id: String,
    motorcycleId: String,
    readingDate: String,
    kmM: Long,
    hoursS: Long?,
    notes: String?,
    source: String,
    createdAt: String,
    updatedAt: String,
    deletedAt: String?,
): OdometerReading = OdometerReading(
    id = id,
    motorcycleId = motorcycleId,
    readingDate = IsoTimestamps.parseDate(readingDate),
    kmM = kmM,
    hoursS = hoursS,
    notes = notes,
    source = source.toReadingSource(),
    createdAt = IsoTimestamps.parse(createdAt),
)
