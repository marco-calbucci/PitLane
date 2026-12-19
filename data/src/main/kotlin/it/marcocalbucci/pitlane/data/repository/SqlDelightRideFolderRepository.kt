package it.marcocalbucci.pitlane.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import it.marcocalbucci.pitlane.data.db.IsoTimestamps
import it.marcocalbucci.pitlane.data.db.PitlaneDatabase
import it.marcocalbucci.pitlane.domain.model.RideFolder
import it.marcocalbucci.pitlane.domain.repository.RideFolderRepository
import java.time.Instant
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * SQLDelight implementation of [RideFolderRepository]. Only live rows are returned.
 *
 * Every write that returns a Boolean is one `transactionWithResult` that repeats the checks of the
 * use cases and returns `false`, writing nothing, if they no longer hold. An SQL exception rolls
 * everything back and is rethrown. The system folder is born with the motorcycle
 * ([SqlDelightMotorcycleRepository.createWithSystemFolders]) and never created or deleted here.
 */
class SqlDelightRideFolderRepository(
    private val database: PitlaneDatabase,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) : RideFolderRepository {
    private val queries = database.rideFolderQueries

    override fun observeAll(motorcycleId: String): Flow<List<RideFolder>> =
        queries.selectByMotorcycle(motorcycleId, ::toRideFolder).asFlow().mapToList(ioContext)

    override suspend fun listAll(motorcycleId: String): List<RideFolder> = withContext(ioContext) {
        queries.selectByMotorcycle(motorcycleId, ::toRideFolder).executeAsList()
    }

    override suspend fun find(id: String): RideFolder? = withContext(ioContext) {
        queries.selectLiveById(id, ::toRideFolder).executeAsOneOrNull()
    }

    override suspend fun create(folder: RideFolder, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            if (folder.isSystem) return@transactionWithResult false
            if (database.motorcycleQueries.selectLiveById(folder.motorcycleId).executeAsOneOrNull() == null) {
                return@transactionWithResult false
            }
            queries.insert(
                folder.id,
                folder.motorcycleId,
                folder.name,
                0L,
                IsoTimestamps.format(folder.createdAt),
                timestamp,
                null,
            )
            true
        }
    }

    override suspend fun rename(id: String, name: String, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            if (queries.selectLiveById(id, ::toRideFolder).executeAsOneOrNull() == null) {
                return@transactionWithResult false
            }
            queries.rename(name, timestamp, id)
            true
        }
    }

    /** The ride in `recording` counts as content: `countLiveByFolder` includes it. */
    override suspend fun softDeleteIfEmpty(id: String, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            val folder = queries.selectLiveById(id, ::toRideFolder).executeAsOneOrNull()
            if (folder == null || folder.isSystem) return@transactionWithResult false
            if (database.rideQueries.countLiveByFolder(id).executeAsOne() > 0L) return@transactionWithResult false
            queries.softDelete(timestamp, id)
            true
        }
    }
}

/** Row mapper for `SELECT * FROM ride_folder`; the generated row type is never named here. */
@Suppress("LongParameterList", "UNUSED_PARAMETER")
private fun toRideFolder(
    id: String,
    motorcycleId: String,
    name: String,
    isSystem: Long,
    createdAt: String,
    updatedAt: String,
    deletedAt: String?,
): RideFolder = RideFolder(
    id = id,
    motorcycleId = motorcycleId,
    name = name,
    isSystem = isSystem != 0L,
    createdAt = IsoTimestamps.parse(createdAt),
)
