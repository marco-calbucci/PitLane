package it.marcocalbucci.pitlane.data.purge

import it.marcocalbucci.pitlane.data.db.IsoTimestamps
import it.marcocalbucci.pitlane.data.db.PitlaneDatabase
import it.marcocalbucci.pitlane.data.files.AttachmentFileStore
import it.marcocalbucci.pitlane.data.files.FileDeletion
import java.time.Duration
import java.time.Instant
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Outcome of a purge. [retainedFiles] are the files that could not be deleted: their rows (and the
 * ancestors of those rows) are still in the database and will be tried again.
 */
data class PurgeResult(
    val retainedFiles: List<String>,
    val orphansDeleted: Int,
)

/**
 * Physical deletion of what was logically deleted more than [retention] ago. A row deleted exactly
 * [retention] ago is kept.
 *
 * Order: the files of the expired attachments, then all the rows in one transaction from leaf to
 * root, then the orphan files. An interruption between files and rows is healed by the next run (a
 * missing file counts as deleted). A parent with any child left is kept, so nothing is ever removed
 * from under a row that stays.
 *
 * Rides: `ride_point` first, then `ride`, before readings, ride folders, favorite routes and
 * motorcycles, so a purged ride frees what it referenced. What a ride that stays references (its
 * motorcycle, folder, favorite route and reading) is kept. A ride in `recording` has no
 * `deleted_at` and is never purged.
 */
class TrashPurger internal constructor(
    private val database: PitlaneDatabase,
    private val files: AttachmentFileStore,
    private val retention: Duration = Duration.ofDays(RETENTION_DAYS),
    private val ioContext: CoroutineContext = Dispatchers.IO,
) {
    private val queries = database.purgeQueries

    suspend fun purge(now: Instant): PurgeResult = withContext(ioContext) {
        val cutoff = IsoTimestamps.format(now.minus(retention))
        val removableIds = mutableListOf<String>()
        val retainedFiles = mutableListOf<String>()
        queries.selectExpiredAttachments(cutoff, ::ExpiredAttachment).executeAsList().forEach {
            if (files.deleteIfPresent(it.fileName) == FileDeletion.Failed) {
                retainedFiles += it.fileName
            } else {
                removableIds += it.id
            }
        }
        database.transaction { deleteRows(cutoff, removableIds) }
        val knownFileNames = queries.selectAllFileNames().executeAsList().toSet()
        PurgeResult(retainedFiles, files.deleteOrphans(knownFileNames, now))
    }

    /** To be called inside a transaction: the order follows the foreign keys. */
    private fun deleteRows(cutoff: String, attachmentIds: List<String>) {
        attachmentIds.forEach { queries.deleteAttachment(it, cutoff) }
        queries.deleteWorkAttributes(cutoff)
        queries.deleteChecklistItems(cutoff)
        queries.deleteSteps(cutoff)
        queries.deleteSections(cutoff)
        queries.clearHistoryWorkIds(cutoff)
        queries.deleteWorks(cutoff)
        deleteFolderTrees(cutoff)
        queries.deleteMaintenanceDues(cutoff)
        queries.deleteMaintenanceHistory(cutoff)
        queries.deleteMaintenances(cutoff)
        queries.deleteRidePoints(cutoff)
        queries.deleteRides(cutoff)
        queries.deleteOdometerReadings(cutoff)
        queries.deleteRideFolders(cutoff)
        queries.deleteFavoriteRoutes(cutoff)
        queries.deleteLiveRideFoldersOfPurgedMotorcycles(cutoff)
        queries.deleteMotorcycles(cutoff)
    }

    /** Children before parents: repeats until a pass removes nothing. */
    private fun deleteFolderTrees(cutoff: String) {
        var remaining = database.folderQueries.countAll().executeAsOne()
        while (true) {
            queries.deleteLeafFolders(cutoff)
            val after = database.folderQueries.countAll().executeAsOne()
            if (after == remaining) return
            remaining = after
        }
    }

    private companion object {
        const val RETENTION_DAYS = 30L
    }
}

private data class ExpiredAttachment(val id: String, val fileName: String)
