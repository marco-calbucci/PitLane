package it.marcocalbucci.pitlane.domain.fakes

import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import it.marcocalbucci.pitlane.domain.repository.FolderRepository
import it.marcocalbucci.pitlane.domain.repository.WorkDeletionPlan
import it.marcocalbucci.pitlane.domain.repository.WorkRepository
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

fun testFolder(
    id: String,
    parentId: String? = null,
    name: String = "Cartella $id",
    isSystem: Boolean = false,
    motorcycleId: String = "moto-1",
): Folder = Folder(
    id = id,
    motorcycleId = motorcycleId,
    parentId = parentId,
    name = name,
    isSystem = isSystem,
    createdAt = TEST_NOW,
)

fun testWork(
    id: String,
    folderId: String,
    title: String = "Lavoro $id",
    status: WorkStatus = WorkStatus.Todo,
    kmM: Long = 5_000_000L,
    hoursS: Long? = null,
    workDate: LocalDate? = null,
    archivedAt: Instant? = null,
    motorcycleId: String = "moto-1",
    createdAt: Instant = TEST_NOW,
): Work = Work(
    id = id,
    motorcycleId = motorcycleId,
    folderId = folderId,
    title = title,
    notes = null,
    status = status,
    kmM = kmM,
    hoursS = hoursS,
    workDate = workDate,
    archivedAt = archivedAt,
    createdAt = createdAt,
)

/**
 * In-memory folders. Only the checks the use cases rely on are repeated here. [hasLiveWorks] tells
 * whether a folder holds live works; [rejectWrites] makes every conditional write return false.
 */
class FakeFolderRepository(
    initial: List<Folder> = emptyList(),
    private val hasLiveWorks: (String) -> Boolean = { false },
) : FolderRepository {
    private val folders = MutableStateFlow(initial)

    val all: List<Folder> get() = folders.value

    /** One entry per write that was applied, like "create:f1". */
    val writes = mutableListOf<String>()

    var rejectWrites = false

    /** A folder written by another transaction, like the one of a closure. */
    fun insert(folder: Folder) {
        folders.value = folders.value + folder
    }

    override fun observeAll(motorcycleId: String): Flow<List<Folder>> =
        folders.map { list -> list.filter { it.motorcycleId == motorcycleId } }

    override suspend fun listAll(motorcycleId: String): List<Folder> =
        folders.value.filter { it.motorcycleId == motorcycleId }

    override suspend fun find(id: String): Folder? = folders.value.firstOrNull { it.id == id }

    override suspend fun create(folder: Folder, now: Instant): Boolean {
        if (rejectWrites) return false
        writes.add("create:${folder.id}")
        folders.value = folders.value + folder
        return true
    }

    override suspend fun rename(id: String, name: String, now: Instant): Boolean {
        if (rejectWrites || find(id) == null) return false
        writes.add("rename:$id")
        folders.value = folders.value.map { if (it.id == id) it.copy(name = name) else it }
        return true
    }

    override suspend fun move(id: String, parentId: String?, now: Instant): Boolean {
        if (rejectWrites || find(id) == null) return false
        writes.add("move:$id")
        folders.value = folders.value.map { if (it.id == id) it.copy(parentId = parentId) else it }
        return true
    }

    override suspend fun softDeleteIfEmpty(id: String, now: Instant): Boolean {
        val folder = find(id)
        if (rejectWrites || folder == null || folder.isSystem) return false
        if (folders.value.any { it.parentId == id } || hasLiveWorks(id)) return false
        writes.add("delete:$id")
        folders.value = folders.value.filterNot { it.id == id }
        return true
    }
}

/**
 * In-memory works. [update] keeps folder, archive and creation time of the stored work, as the
 * port contract says. Readings sent to [create] are also inserted in [odometer], if given, and
 * [softDeleteCascade] reopens in [maintenances], if given. Children of a work are not modeled.
 */
class FakeWorkRepository(
    initial: List<WorkWithAttributes> = emptyList(),
    private val odometer: FakeOdometerRepository? = null,
    private val maintenances: FakeMaintenanceRepository? = null,
) : WorkRepository {
    private val works = MutableStateFlow(initial)

    val all: List<WorkWithAttributes> get() = works.value

    /** One entry per write that was applied, like "create:w1". */
    val writes = mutableListOf<String>()

    /** Readings received by [create]. */
    val createdReadings = mutableListOf<OdometerReading>()

    var rejectWrites = false

    /** A work written by another transaction, like the one of a closure. */
    fun insert(entry: WorkWithAttributes) {
        works.value = works.value + entry
    }

    override suspend fun softDeleteCascade(plan: WorkDeletionPlan): Boolean {
        if (rejectWrites || works.value.none { it.id == plan.workId }) return false
        if (maintenances?.applyWorkDeletion(plan) == false) return false
        writes.add("delete:${plan.workId}")
        works.value = works.value.filterNot { it.id == plan.workId }
        return true
    }

    private fun live(motorcycleId: String) = works.value.filter { it.work.motorcycleId == motorcycleId }

    override fun observeByFolder(folderId: String): Flow<List<Work>> =
        works.map { list -> list.map { it.work }.filter { it.folderId == folderId && !it.archived } }

    override fun observeArchived(motorcycleId: String): Flow<List<Work>> =
        works.map { _ -> live(motorcycleId).map { it.work }.filter { it.archived } }

    override fun observePending(motorcycleId: String): Flow<List<Work>> =
        works.map { _ ->
            live(motorcycleId).map { it.work }.filter { !it.archived && it.status != WorkStatus.Done }
        }

    override fun observeDetail(id: String): Flow<WorkWithAttributes?> =
        works.map { list -> list.firstOrNull { it.id == id } }

    override suspend fun find(id: String): WorkWithAttributes? = works.value.firstOrNull { it.id == id }

    override suspend fun countLiveInFolder(folderId: String): Int =
        works.value.count { it.work.folderId == folderId }

    override suspend fun create(entry: WorkWithAttributes, reading: OdometerReading?, now: Instant): Boolean {
        if (rejectWrites) return false
        writes.add("create:${entry.id}")
        works.value = works.value + entry
        if (reading != null) {
            createdReadings.add(reading)
            odometer?.insert(reading)
        }
        return true
    }

    override suspend fun update(entry: WorkWithAttributes, now: Instant): Boolean {
        val old = find(entry.id)
        if (rejectWrites || old == null) return false
        writes.add("update:${entry.id}")
        val merged = entry.work.copy(
            folderId = old.work.folderId,
            motorcycleId = old.work.motorcycleId,
            archivedAt = old.work.archivedAt,
            createdAt = old.work.createdAt,
        )
        works.value = works.value.map { if (it.id == entry.id) entry.copy(work = merged) else it }
        return true
    }

    override suspend fun setStatus(id: String, status: WorkStatus, now: Instant): Boolean =
        change(id, "status") { it.copy(status = status) }

    override suspend fun move(id: String, folderId: String, now: Instant): Boolean =
        change(id, "move") { it.copy(folderId = folderId) }

    override suspend fun setArchived(id: String, archivedAt: Instant?, now: Instant): Boolean =
        change(id, "archive") { it.copy(archivedAt = archivedAt) }

    private fun change(id: String, label: String, transform: (Work) -> Work): Boolean {
        if (rejectWrites || works.value.none { it.id == id }) return false
        writes.add("$label:$id")
        works.value = works.value.map { if (it.id == id) it.copy(work = transform(it.work)) else it }
        return true
    }
}
