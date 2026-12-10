package it.marcocalbucci.pitlane.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import it.marcocalbucci.pitlane.data.db.IsoTimestamps
import it.marcocalbucci.pitlane.data.db.PitlaneDatabase
import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.repository.FolderRepository
import it.marcocalbucci.pitlane.domain.rules.FolderRules
import it.marcocalbucci.pitlane.domain.rules.FolderTree
import java.time.Instant
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * SQLDelight implementation of [FolderRepository]. Only live rows are returned.
 *
 * Every write that returns a Boolean is one `transactionWithResult` that repeats the checks of the
 * use cases (live motorcycle, valid parent, system folder rules, cycles, emptiness) and returns
 * `false`, writing nothing, if they no longer hold. The reads those checks need run inside the same
 * transaction; `observeAll`, `listAll` and `find` are single queries outside any transaction.
 * An SQL exception (foreign key, CHECK, primary key) rolls everything back and is rethrown.
 *
 * A system folder is never created, renamed, moved or deleted here: it is born with the motorcycle
 * ([SqlDelightMotorcycleRepository.createWithSystemFolders]). A subfolder directly inside it is
 * refused too; only the closure with "Crea lavoro" may create one (`applyClosure`, step 6b-3).
 */
class SqlDelightFolderRepository(
    private val database: PitlaneDatabase,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) : FolderRepository {
    private val queries = database.folderQueries

    override fun observeAll(motorcycleId: String): Flow<List<Folder>> =
        queries.selectLiveByMotorcycle(motorcycleId, ::toFolder).asFlow().mapToList(ioContext)

    override suspend fun listAll(motorcycleId: String): List<Folder> = withContext(ioContext) {
        queries.selectLiveByMotorcycle(motorcycleId, ::toFolder).executeAsList()
    }

    override suspend fun find(id: String): Folder? = withContext(ioContext) {
        queries.selectLiveById(id, ::toFolder).executeAsOneOrNull()
    }

    override suspend fun create(folder: Folder, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            if (folder.isSystem) return@transactionWithResult false
            if (database.motorcycleQueries.selectLiveById(folder.motorcycleId).executeAsOneOrNull() == null) {
                return@transactionWithResult false
            }
            if (!isValidContainer(folder.motorcycleId, folder.parentId)) return@transactionWithResult false
            queries.insert(
                folder.id,
                folder.motorcycleId,
                folder.parentId,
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
            val folder = queries.selectLiveById(id, ::toFolder).executeAsOneOrNull()
            if (folder == null || folder.isSystem) return@transactionWithResult false
            queries.rename(name, timestamp, id)
            true
        }
    }

    /**
     * A null [parentId] is the root. The cycle check loads every live folder of the motorcycle
     * inside the transaction and uses [FolderTree], which also survives cycles already in the data.
     * Moving a folder under its current parent writes nothing and returns `true`.
     */
    override suspend fun move(id: String, parentId: String?, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            val folder = queries.selectLiveById(id, ::toFolder).executeAsOneOrNull()
            if (folder == null || folder.isSystem) return@transactionWithResult false
            if (!isValidContainer(folder.motorcycleId, parentId)) return@transactionWithResult false
            if (folder.parentId == parentId) return@transactionWithResult true
            if (parentId != null) {
                val tree = FolderTree(queries.selectLiveByMotorcycle(folder.motorcycleId, ::toFolder).executeAsList())
                if (tree.createsCycle(id, parentId)) return@transactionWithResult false
            }
            queries.move(parentId, timestamp, id)
            true
        }
    }

    override suspend fun softDeleteIfEmpty(id: String, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            val folder = queries.selectLiveById(id, ::toFolder).executeAsOneOrNull()
            if (folder == null || folder.isSystem) return@transactionWithResult false
            if (queries.countLiveChildren(id).executeAsOne() > 0L) return@transactionWithResult false
            // Archived works count as content: the query only skips deleted ones.
            if (database.workQueries.countByFolder(id).executeAsOne() > 0L) return@transactionWithResult false
            queries.softDelete(timestamp, id)
            true
        }
    }

    /** The root (null) or a live folder of the same motorcycle that is not a system folder. */
    private fun isValidContainer(motorcycleId: String, parentId: String?): Boolean {
        if (parentId == null) return true
        val parent = queries.selectLiveById(parentId, ::toFolder).executeAsOneOrNull()
        return FolderRules.destinationError(motorcycleId, parent) == null
    }
}

/**
 * Row mapper for `SELECT * FROM folder`; the generated row type is never named here. Internal:
 * [SqlDelightWorkRepository] uses it to validate the destination folder.
 */
@Suppress("LongParameterList", "UNUSED_PARAMETER")
internal fun toFolder(
    id: String,
    motorcycleId: String,
    parentId: String?,
    name: String,
    isSystem: Long,
    createdAt: String,
    updatedAt: String,
    deletedAt: String?,
): Folder = Folder(
    id = id,
    motorcycleId = motorcycleId,
    parentId = parentId,
    name = name,
    isSystem = isSystem != 0L,
    createdAt = IsoTimestamps.parse(createdAt),
)
