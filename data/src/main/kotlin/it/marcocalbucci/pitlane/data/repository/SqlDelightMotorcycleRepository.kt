package it.marcocalbucci.pitlane.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import it.marcocalbucci.pitlane.data.db.IsoTimestamps
import it.marcocalbucci.pitlane.data.db.PitlaneDatabase
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.model.MotorcycleDetails
import it.marcocalbucci.pitlane.domain.model.NewMotorcycle
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import java.time.Instant
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * SQLDelight implementation of [MotorcycleRepository]. Blocking database work runs on [ioContext]
 * (tests pass an empty context so everything stays on the test thread).
 * Multi-table writes are single transactions containing only single queries, never observable flows.
 */
class SqlDelightMotorcycleRepository(
    private val database: PitlaneDatabase,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) : MotorcycleRepository {
    private val queries = database.motorcycleQueries

    override fun observeAll(): Flow<List<Motorcycle>> =
        queries.selectActive(::toMotorcycle).asFlow().mapToList(ioContext)

    override suspend fun listAll(): List<Motorcycle> = withContext(ioContext) {
        queries.selectActive(::toMotorcycle).executeAsList()
    }

    override suspend fun find(id: String): Motorcycle? = withContext(ioContext) {
        queries.selectLiveById(id, ::toMotorcycle).executeAsOneOrNull()
    }

    override suspend fun createWithSystemFolders(newMotorcycle: NewMotorcycle) {
        withContext(ioContext) {
            val details = newMotorcycle.details
            val timestamp = IsoTimestamps.format(newMotorcycle.createdAt)
            database.transaction {
                queries.insert(
                    newMotorcycle.id,
                    details.name,
                    details.brand,
                    details.model,
                    details.plate,
                    details.year?.toLong(),
                    details.usesHours.toDbFlag(),
                    timestamp,
                    timestamp,
                    null,
                )
                database.folderQueries.insert(
                    newMotorcycle.maintenanceFolderId,
                    newMotorcycle.id,
                    null,
                    newMotorcycle.folderNames.maintenance,
                    1L,
                    timestamp,
                    timestamp,
                    null,
                )
                database.rideFolderQueries.insert(
                    newMotorcycle.ridesFolderId,
                    newMotorcycle.id,
                    newMotorcycle.folderNames.rides,
                    1L,
                    timestamp,
                    timestamp,
                    null,
                )
            }
        }
    }

    override suspend fun update(id: String, details: MotorcycleDetails, now: Instant) {
        withContext(ioContext) {
            queries.updateDetails(
                details.name,
                details.brand,
                details.model,
                details.plate,
                details.year?.toLong(),
                details.usesHours.toDbFlag(),
                IsoTimestamps.format(now),
                id,
            )
        }
    }

    /**
     * Logical deletion of the motorcycle and of every child, in one transaction. Does nothing if the
     * motorcycle does not exist or is already deleted. Attachment files stay on disk until the purge.
     * Global `favorite_route` rows are not touched. A ride still in `recording` is discarded
     * physically (`ride_point` first, then `ride`), never deleted logically: the saved rides are
     * deleted logically with the same timestamp as the motorcycle.
     */
    override suspend fun softDeleteCascade(id: String, now: Instant) {
        withContext(ioContext) {
            val timestamp = IsoTimestamps.format(now)
            database.transaction {
                if (queries.selectLiveById(id).executeAsOneOrNull() == null) return@transaction
                database.workAttributeQueries.softDeleteByMotorcycle(timestamp, id)
                database.workChecklistItemQueries.softDeleteByMotorcycle(timestamp, id)
                database.disassemblyStepQueries.softDeleteByMotorcycle(timestamp, id)
                database.disassemblySectionQueries.softDeleteByMotorcycle(timestamp, id)
                database.attachmentQueries.softDeleteByMotorcycle(timestamp, id)
                database.workQueries.softDeleteByMotorcycle(timestamp, id)
                database.maintenanceDueQueries.softDeleteByMotorcycle(timestamp, id)
                database.maintenanceHistoryQueries.softDeleteByMotorcycle(timestamp, id)
                database.maintenanceQueries.softDeleteByMotorcycle(timestamp, id)
                database.odometerReadingQueries.softDeleteByMotorcycle(timestamp, id)
                database.folderQueries.softDeleteByMotorcycle(timestamp, id)
                database.ridePointQueries.deleteOfRecordingByMotorcycle(id)
                database.rideQueries.deleteRecordingByMotorcycle(id)
                database.rideQueries.softDeleteByMotorcycle(timestamp, id)
                database.rideFolderQueries.softDeleteByMotorcycle(timestamp, id)
                queries.softDelete(timestamp, id)
            }
        }
    }
}

private fun Boolean.toDbFlag(): Long = if (this) 1L else 0L

/** Row mapper for `SELECT * FROM motorcycle`; the generated row type is never named here. */
@Suppress("LongParameterList", "UNUSED_PARAMETER")
private fun toMotorcycle(
    id: String,
    name: String,
    brand: String?,
    model: String?,
    plate: String?,
    year: Long?,
    usesHours: Long,
    createdAt: String,
    updatedAt: String,
    deletedAt: String?,
): Motorcycle = Motorcycle(
    id = id,
    name = name,
    brand = brand,
    model = model,
    plate = plate,
    year = year?.toInt(),
    usesHours = usesHours != 0L,
)
