package it.marcocalbucci.pitlane.data.backup

import it.marcocalbucci.pitlane.data.db.IsoTimestamps
import it.marcocalbucci.pitlane.data.db.PitlaneDatabase
import it.marcocalbucci.pitlane.data.files.AttachmentFileStore
import it.marcocalbucci.pitlane.domain.model.BackupImportOutcome
import it.marcocalbucci.pitlane.domain.model.BackupImportPreview
import it.marcocalbucci.pitlane.domain.model.BackupInspection
import it.marcocalbucci.pitlane.domain.model.SystemFolderNames
import it.marcocalbucci.pitlane.domain.repository.BackupImporter
import java.io.InputStream
import java.time.Instant
import java.util.UUID
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Imports a backup by replacement: see `_ai/modello-dati.md`, "Flussi Backup", "Sostituzione". */
class BackupReplacer(
    private val database: PitlaneDatabase,
    private val fileStore: AttachmentFileStore,
    private val now: () -> Instant = Instant::now,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) : BackupImporter {

    private val reader = ZipBackupReader(ioContext)

    override suspend fun inspect(input: InputStream): BackupInspection = reader.inspect(input)

    override suspend fun preview(input: InputStream, activeMotorcycleId: String?): BackupImportOutcome =
        withContext(ioContext) {
            try {
                val content = reader.read(input)
                database.transactionWithResult<BackupImportOutcome> {
                    if (isRiding()) {
                        BackupImportOutcome.RideInProgress
                    } else {
                        // The names only matter for the rows that are written.
                        val plan = plan(content, activeMotorcycleId, SystemFolderNames("-", "-"))
                        BackupImportOutcome.Ready(plan.preview)
                    }
                }
            } catch (rejected: BackupRejected) {
                BackupImportOutcome.Rejected(rejected.outcome)
            }
        }

    override suspend fun replace(
        input: InputStream,
        activeMotorcycleId: String?,
        systemFolderNames: SystemFolderNames,
    ): BackupImportOutcome = withContext(ioContext) {
        input.use { stream ->
            val staging = fileStore.newImportStaging()
            try {
                val content = reader.read(stream, staging::write)
                val plan = database.transactionWithResult<ImportPlan?> {
                    if (isRiding()) {
                        null
                    } else {
                        plan(content, activeMotorcycleId, systemFolderNames).also(::write)
                    }
                }
                if (plan == null) {
                    BackupImportOutcome.RideInProgress
                } else {
                    // Once committed, the files are not left half way.
                    val missing = withContext(NonCancellable) {
                        plan.fileNames.filterNot { staging.moveIn(it) }
                    }
                    BackupImportOutcome.Done(plan.preview, missing)
                }
            } catch (rejected: BackupRejected) {
                BackupImportOutcome.Rejected(rejected.outcome)
            } finally {
                staging.discard()
            }
        }
    }

    private fun isRiding(): Boolean = database.importQueries.countRecordingRides().executeAsOne() > 0

    /** Call inside the transaction that also writes the plan. */
    private fun plan(content: BackupContent, activeId: String?, names: SystemFolderNames): ImportPlan =
        ImportPlanner(
            local = database.readBackupTables(includeRides = true),
            content = content,
            activeId = activeId,
            now = IsoTimestamps.format(now()),
            names = names,
        ).plan()

    /** Parents before children: the foreign keys are checked at every statement. */
    private fun write(plan: ImportPlan) {
        val q = database.importQueries
        for ((row, insert) in plan.rows("motorcycle")) row.run {
            if (insert) {
                q.insertMotorcycle(s("id"), s("name"), sn("brand"), sn("model"), sn("plate"), ln("year"), l("uses_hours"), s("created_at"), s("updated_at"), sn("deleted_at"))
            } else {
                q.updateMotorcycle(s("name"), sn("brand"), sn("model"), sn("plate"), ln("year"), l("uses_hours"), s("created_at"), s("updated_at"), sn("deleted_at"), s("id"))
            }
        }
        for ((row, insert) in plan.rows("odometer_reading")) row.run {
            if (insert) {
                q.insertOdometerReading(s("id"), s("motorcycle_id"), s("reading_date"), l("km_m"), ln("hours_s"), sn("notes"), s("source"), s("created_at"), s("updated_at"), sn("deleted_at"))
            } else {
                q.updateOdometerReading(s("motorcycle_id"), s("reading_date"), l("km_m"), ln("hours_s"), sn("notes"), s("source"), s("created_at"), s("updated_at"), sn("deleted_at"), s("id"))
            }
        }
        for ((row, insert) in plan.rows("maintenance")) row.run {
            if (insert) {
                q.insertMaintenance(s("id"), s("motorcycle_id"), s("title"), sn("notes"), s("status"), s("periodicity_state"), l("ask_keep_periodicity"), s("created_at"), s("updated_at"), sn("deleted_at"))
            } else {
                q.updateMaintenance(s("motorcycle_id"), s("title"), sn("notes"), s("status"), s("periodicity_state"), l("ask_keep_periodicity"), s("created_at"), s("updated_at"), sn("deleted_at"), s("id"))
            }
        }
        for ((row, insert) in plan.rows("maintenance_due")) row.run {
            if (insert) {
                q.insertMaintenanceDue(s("id"), s("maintenance_id"), s("unit"), sn("target_date"), ln("target_amount"), l("warning"), ln("interval_amount"), sn("interval_date_unit"), s("created_at"), s("updated_at"), sn("deleted_at"))
            } else {
                q.updateMaintenanceDue(s("maintenance_id"), s("unit"), sn("target_date"), ln("target_amount"), l("warning"), ln("interval_amount"), sn("interval_date_unit"), s("created_at"), s("updated_at"), sn("deleted_at"), s("id"))
            }
        }
        for ((row, insert) in plan.rows("folder")) row.run {
            if (insert) {
                q.insertFolder(s("id"), s("motorcycle_id"), sn("parent_id"), s("name"), l("is_system"), s("created_at"), s("updated_at"), sn("deleted_at"))
            } else {
                q.updateFolder(s("motorcycle_id"), sn("parent_id"), s("name"), l("is_system"), s("created_at"), s("updated_at"), sn("deleted_at"), s("id"))
            }
        }
        for ((row, insert) in plan.rows("work")) row.run {
            if (insert) {
                q.insertWork(s("id"), s("motorcycle_id"), s("folder_id"), s("title"), sn("notes"), s("status"), l("km_m"), ln("hours_s"), sn("work_date"), sn("archived_at"), s("created_at"), s("updated_at"), sn("deleted_at"))
            } else {
                q.updateWork(s("motorcycle_id"), s("folder_id"), s("title"), sn("notes"), s("status"), l("km_m"), ln("hours_s"), sn("work_date"), sn("archived_at"), s("created_at"), s("updated_at"), sn("deleted_at"), s("id"))
            }
        }
        for ((row, insert) in plan.rows("work_attribute")) row.run {
            if (insert) {
                q.insertWorkAttribute(s("id"), s("work_id"), s("name"), s("value_type"), sn("value_date"), dn("value_number"), sn("value_text"), sn("unit"), l("position"), s("created_at"), s("updated_at"), sn("deleted_at"))
            } else {
                q.updateWorkAttribute(s("work_id"), s("name"), s("value_type"), sn("value_date"), dn("value_number"), sn("value_text"), sn("unit"), l("position"), s("created_at"), s("updated_at"), sn("deleted_at"), s("id"))
            }
        }
        for ((row, insert) in plan.rows("work_checklist_item")) row.run {
            if (insert) {
                q.insertChecklistItem(s("id"), s("work_id"), s("text"), l("is_done"), l("position"), s("created_at"), s("updated_at"), sn("deleted_at"))
            } else {
                q.updateChecklistItem(s("work_id"), s("text"), l("is_done"), l("position"), s("created_at"), s("updated_at"), sn("deleted_at"), s("id"))
            }
        }
        for ((row, insert) in plan.rows("disassembly_section")) row.run {
            if (insert) {
                q.insertSection(s("id"), s("work_id"), s("title"), l("position"), s("created_at"), s("updated_at"), sn("deleted_at"))
            } else {
                q.updateSection(s("work_id"), s("title"), l("position"), s("created_at"), s("updated_at"), sn("deleted_at"), s("id"))
            }
        }
        for ((row, insert) in plan.rows("disassembly_step")) row.run {
            if (insert) {
                q.insertStep(s("id"), s("section_id"), s("title"), sn("notes"), l("position"), s("created_at"), s("updated_at"), sn("deleted_at"))
            } else {
                q.updateStep(s("section_id"), s("title"), sn("notes"), l("position"), s("created_at"), s("updated_at"), sn("deleted_at"), s("id"))
            }
        }
        for ((row, insert) in plan.rows("attachment")) row.run {
            if (insert) {
                q.insertAttachment(s("id"), s("motorcycle_id"), sn("work_id"), sn("step_id"), s("kind"), s("file_name"), s("mime_type"), l("size_bytes"), ln("width"), ln("height"), ln("duration_s"), l("position"), s("created_at"), s("updated_at"), sn("deleted_at"))
            } else {
                q.updateAttachment(s("motorcycle_id"), sn("work_id"), sn("step_id"), s("kind"), s("file_name"), s("mime_type"), l("size_bytes"), ln("width"), ln("height"), ln("duration_s"), l("position"), s("created_at"), s("updated_at"), sn("deleted_at"), s("id"))
            }
        }
        for ((row, insert) in plan.rows("maintenance_history")) row.run {
            if (insert) {
                q.insertMaintenanceHistory(s("id"), s("motorcycle_id"), s("maintenance_id"), s("title"), s("closed_on"), l("km_m"), ln("hours_s"), sn("work_id"), l("had_linked_work"), s("periodicity_choice"), s("created_at"), s("updated_at"), sn("deleted_at"))
            } else {
                q.updateMaintenanceHistory(s("motorcycle_id"), s("maintenance_id"), s("title"), s("closed_on"), l("km_m"), ln("hours_s"), sn("work_id"), l("had_linked_work"), s("periodicity_choice"), s("created_at"), s("updated_at"), sn("deleted_at"), s("id"))
            }
        }
        for ((row, insert) in plan.rows("ride_folder")) row.run {
            if (insert) {
                q.insertRideFolder(s("id"), s("motorcycle_id"), s("name"), l("is_system"), s("created_at"), s("updated_at"), sn("deleted_at"))
            } else {
                q.updateRideFolder(s("motorcycle_id"), s("name"), l("is_system"), s("created_at"), s("updated_at"), sn("deleted_at"), s("id"))
            }
        }
        for ((row, insert) in plan.rows("favorite_route")) row.run {
            if (insert) {
                q.insertFavoriteRoute(s("id"), s("name"), s("created_at"), s("updated_at"), sn("deleted_at"))
            } else {
                q.updateFavoriteRoute(s("name"), s("created_at"), s("updated_at"), sn("deleted_at"), s("id"))
            }
        }
        for ((row, insert) in plan.rows("ride")) row.run {
            if (insert) {
                q.insertRide(s("id"), s("motorcycle_id"), s("ride_folder_id"), sn("favorite_route_id"), s("status"), s("started_at"), sn("ended_at"), s("ride_date"), ln("distance_m"), ln("total_s"), ln("moving_s"), ln("elevation_gain_m"), ln("point_count"), dn("max_speed_mps"), l("update_odometer"), sn("odometer_reading_id"), sn("notes"), s("created_at"), s("updated_at"), sn("deleted_at"))
            } else {
                q.updateRide(s("motorcycle_id"), s("ride_folder_id"), sn("favorite_route_id"), s("status"), s("started_at"), sn("ended_at"), s("ride_date"), ln("distance_m"), ln("total_s"), ln("moving_s"), ln("elevation_gain_m"), ln("point_count"), dn("max_speed_mps"), l("update_odometer"), sn("odometer_reading_id"), sn("notes"), s("created_at"), s("updated_at"), sn("deleted_at"), s("id"))
            }
        }
        for ((rideId, points) in plan.points) {
            q.deletePointsOfRide(rideId)
            for (point in points) point.run {
                q.insertRidePoint(rideId, l("seq"), l("t_ms"), d("lat"), d("lon"), dn("altitude_m"), dn("speed_mps"), dn("accuracy_m"))
            }
        }
        for ((row, insert) in plan.rows("app_setting")) row.run {
            if (insert) {
                q.insertSetting(s("key"), s("value"), s("updated_at"))
            } else {
                q.updateSetting(s("value"), s("updated_at"), s("key"))
            }
        }
        plan.removedSettings.forEach { q.deleteSetting(it) }
    }
}

// The rows come from the validator or from the database: the types are already right.
private fun JsonObject.sn(column: String): String? =
    (this[column] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

private fun JsonObject.s(column: String): String = checkNotNull(sn(column)) { column }

private fun JsonObject.ln(column: String): Long? = sn(column)?.toLong()

private fun JsonObject.l(column: String): Long = s(column).toLong()

private fun JsonObject.dn(column: String): Double? = sn(column)?.toDouble()

private fun JsonObject.d(column: String): Double = s(column).toDouble()

private fun JsonObject.isLive(): Boolean = sn("deleted_at") == null

private fun JsonObject.isSystem(): Boolean = sn("is_system") == "1"

private data class RowWrite(val row: JsonObject, val insert: Boolean)

private class ImportPlan(
    private val writes: Map<String, List<RowWrite>>,
    /** Ride id to the points that replace the stored ones. */
    val points: Map<String, List<JsonObject>>,
    val removedSettings: List<String>,
    /** Files of the attachments of the imported motorcycles. */
    val fileNames: List<String>,
    val preview: BackupImportPreview,
) {
    fun rows(table: String): List<RowWrite> = writes[table].orEmpty()
}

/** Decides what to write, comparing the backup with the [local] rows. Touches nothing. */
private class ImportPlanner(
    private val local: Map<String, JsonArray>,
    private val content: BackupContent,
    private val activeId: String?,
    private val now: String,
    private val names: SystemFolderNames,
) {
    private val writes = LinkedHashMap<String, MutableList<RowWrite>>()

    /** Ids of the records that are logically deleted after the import. */
    private val deletedIds = HashSet<String>()

    /** System folder of the backup to the one already on the device. */
    private val remap = HashMap<String, String>()

    private var added = 0
    private var updated = 0
    private var deleted = 0

    private val backupOwners = owners(content.tables)
    private val localOwners = owners(local.mapValues { entry -> entry.value.map { it as JsonObject } })

    private val localMotorcycles = localRows("motorcycle").associateBy { it.s("id") }

    /** The motorcycles the backup is written for: the active one, the new ones and the deleted ones. */
    private val scope: Set<String> = backupRows("motorcycle").map { it.s("id") }.filter { id ->
        val here = localMotorcycles[id]
        here == null || !here.isLive() || id == activeId
    }.toSet()

    private fun localRows(table: String): List<JsonObject> = local[table].orEmpty().map { it as JsonObject }

    private fun backupRows(table: String): List<JsonObject> = content.tables[table].orEmpty()

    /** Id of every record to the id of its motorcycle. */
    private fun owners(tables: Map<String, List<JsonObject>>): Map<String, String> {
        val result = HashMap<String, String>()
        for ((table, parentColumn) in OWNER_PATH) {
            for (row in tables[table].orEmpty()) {
                val owner = if (table == "motorcycle") {
                    row.s("id")
                } else {
                    row.sn("motorcycle_id") ?: parentColumn?.let { result[row.sn(it)] }
                }
                if (owner != null) result[row.s("id")] = owner
            }
        }
        return result
    }

    fun plan(): ImportPlan {
        val includeRides = content.info.includesRides
        if (includeRides) planFavorites()
        remapSystemFolders("folder")
        if (includeRides) remapSystemFolders("ride_folder")

        for (table in TABLES) {
            if (!includeRides && table in RIDE_TABLES) continue
            planTable(table)
        }
        addSystemFolders()

        val points = if (includeRides) planPoints() else emptyMap()
        val (removedSettings, invalidSettings) = planSettings()

        val backupMotorcycles = backupRows("motorcycle").filter { it.isLive() }
        val replaced = backupRows("motorcycle")
            .firstOrNull { it.s("id") == activeId && localMotorcycles[activeId]?.isLive() == true }
        val preview = BackupImportPreview(
            info = content.info,
            replacedMotorcycle = replaced?.s("name"),
            deletesActiveMotorcycle = replaced != null && !replaced.isLive(),
            addedMotorcycles = backupMotorcycles
                .filter { it.s("id") in scope && it !== replaced }
                .map { it.s("name") },
            skippedMotorcycles = backupMotorcycles.filter { it.s("id") !in scope }.map { it.s("name") },
            added = added,
            updated = updated,
            deleted = deleted,
            invalidSettings = invalidSettings,
        )
        val fileNames = backupRows("attachment")
            .filter { backupOwners[it.s("id")] in scope }
            .map { it.s("file_name") }
        return ImportPlan(writes, points, removedSettings, fileNames, preview)
    }

    private fun write(table: String, row: JsonObject, here: JsonObject?) {
        if (here != null && here.keys.all { (row[it] ?: JsonNull) == here[it] }) return
        writes.getOrPut(table) { mutableListOf() } += RowWrite(row, insert = here == null)
        when {
            here == null -> if (row.isLive()) added++
            here.isLive() && !row.isLive() -> deleted++
            else -> updated++
        }
    }

    private fun JsonObject.with(vararg fields: Pair<String, String?>): JsonObject =
        JsonObject(this + fields.map { (key, value) -> key to (value?.let(::JsonPrimitive) ?: JsonNull) })

    /** A device never has two live system folders for one motorcycle: the local one wins. */
    private fun remapSystemFolders(table: String) {
        val here = localRows(table)
            .filter { it.isSystem() && it.isLive() }
            .associateBy { it.s("motorcycle_id") }
        for (row in backupRows(table)) {
            val motorcycleId = row.s("motorcycle_id")
            if (motorcycleId !in scope || !row.isSystem() || !row.isLive()) continue
            val localFolder = here[motorcycleId] ?: continue
            if (localFolder.s("id") == row.s("id")) continue
            remap[row.s("id")] = localFolder.s("id")
            // The ride folder keeps the most recent of the two names.
            if (table == "ride_folder" && row.s("updated_at") > localFolder.s("updated_at")) {
                write(table, localFolder.with("name" to row.s("name"), "updated_at" to row.s("updated_at")), localFolder)
            }
        }
    }

    private fun planTable(table: String) {
        val here = localRows(table).associateBy { it.s("id") }
        val incoming = backupRows(table)
        val incomingIds = incoming.mapTo(HashSet()) { it.s("id") }

        // First what the backup does not have, so that no unique key is taken twice.
        // The motorcycle itself is in the backup by definition; system folders are never removed.
        for (row in here.values) {
            val id = row.s("id")
            if (localOwners[id] !in scope || !row.isLive() || id in incomingIds || row.isSystem()) continue
            deletedIds += id
            write(table, row.with("deleted_at" to now, "updated_at" to now), row)
        }

        var rows = incoming
            .filter { backupOwners[it.s("id")] in scope && it.s("id") !in remap }
            .sortedBy { it.isLive() }
        if (table == "folder") rows = rows.sortedBy(depthIn(incoming))

        for (original in rows) {
            var row = repair(table, remapped(original))
            val orphan = row.isLive() && PARENTS.getValue(table).any { row.sn(it) in deletedIds }
            if (orphan) row = row.with("deleted_at" to now, "updated_at" to now)
            if (!row.isLive()) deletedIds += row.s("id")
            write(table, row, here[row.s("id")])
        }
    }

    private fun depthIn(folders: List<JsonObject>): (JsonObject) -> Int {
        val parents = folders.associate { it.s("id") to it.sn("parent_id") }
        return { folder ->
            var depth = 0
            var parent = folder.sn("parent_id")
            while (parent != null) {
                depth++
                parent = parents[parent]
            }
            depth
        }
    }

    private fun remapped(row: JsonObject): JsonObject {
        var result = row
        for (column in listOf("parent_id", "folder_id", "ride_folder_id")) {
            val target = remap[result.sn(column)] ?: continue
            result = result.with(column to target)
        }
        return result
    }

    /** Clears the three references that may point to a record the device will not have. */
    private fun repair(table: String, row: JsonObject): JsonObject {
        var result = row
        fun clear(column: String, target: String) {
            val id = result.sn(column) ?: return
            val exists = localRows(target).any { it.s("id") == id } ||
                writes[target].orEmpty().any { it.row.s("id") == id }
            if (!exists) result = result.with(column to null)
        }
        if (table == "maintenance_history") clear("work_id", "work")
        if (table == "ride") {
            clear("favorite_route_id", "favorite_route")
            clear("odometer_reading_id", "odometer_reading")
        }
        return result
    }

    /** Favorites belong to no motorcycle: they are merged, the most recent wins. */
    private fun planFavorites() {
        val here = localRows("favorite_route").associateBy { it.s("id") }
        for (row in backupRows("favorite_route")) {
            val localRow = here[row.s("id")]
            if (localRow == null || row.s("updated_at") > localRow.s("updated_at")) {
                write("favorite_route", row, localRow)
            }
        }
    }

    /** A live motorcycle without its system folders gets them. */
    private fun addSystemFolders() {
        for (motorcycle in backupRows("motorcycle")) {
            val id = motorcycle.s("id")
            if (id !in scope || !motorcycle.isLive()) continue
            for ((table, name) in listOf("folder" to names.maintenance, "ride_folder" to names.rides)) {
                val present = (localRows(table) + writes[table].orEmpty().map { it.row })
                    .any { it.s("motorcycle_id") == id && it.isSystem() && it.isLive() }
                if (present) continue
                var row = JsonObject(emptyMap()).with(
                    "id" to UUID.randomUUID().toString(),
                    "motorcycle_id" to id,
                    "name" to name,
                    "created_at" to now,
                    "updated_at" to now,
                    "deleted_at" to null,
                )
                row = JsonObject(row + ("is_system" to JsonPrimitive(1)))
                writes.getOrPut(table) { mutableListOf() } += RowWrite(row, insert = true)
            }
        }
    }

    private fun planPoints(): Map<String, List<JsonObject>> {
        val here = localRows("ride_point").groupBy { it.s("ride_id") }
        return backupRows("ride_point")
            .groupBy { it.s("ride_id") }
            .filter { (rideId, points) -> backupOwners[rideId] in scope && points != here[rideId] }
    }

    /** Returns the keys to remove (back to the default) and the keys with a value that is not allowed. */
    private fun planSettings(): Pair<List<String>, List<String>> {
        val here = localRows("app_setting").associateBy { it.s("key") }
        val invalid = mutableListOf<String>()
        val incoming = backupRows("app_setting")
        for (row in incoming) {
            val key = row.s("key")
            val allowed = SETTINGS[key] ?: continue
            if (!allowed(row.s("value"))) {
                invalid += key
                continue
            }
            val localRow = here[key]
            if (localRow == null || localRow.sn("value") != row.sn("value")) {
                writes.getOrPut("app_setting") { mutableListOf() } += RowWrite(row, insert = localRow == null)
            }
        }
        val keys = incoming.mapTo(HashSet()) { it.s("key") }
        return here.keys.filter { it !in keys } to invalid
    }

    private companion object {
        /** Tables with an id, parents first. Favorites, points and settings are planned apart. */
        val TABLES = listOf(
            "motorcycle", "odometer_reading", "maintenance", "maintenance_due", "folder", "work",
            "work_attribute", "work_checklist_item", "disassembly_section", "disassembly_step",
            "attachment", "maintenance_history", "ride_folder", "ride",
        )
        val RIDE_TABLES = setOf("ride_folder", "ride")

        /** Tables in the order that resolves the motorcycle, with the column that leads to it. */
        val OWNER_PATH: List<Pair<String, String?>> = listOf(
            "motorcycle" to null,
            "odometer_reading" to null,
            "maintenance" to null,
            "maintenance_due" to "maintenance_id",
            "maintenance_history" to null,
            "folder" to null,
            "work" to null,
            "work_attribute" to "work_id",
            "work_checklist_item" to "work_id",
            "disassembly_section" to "work_id",
            "disassembly_step" to "section_id",
            "attachment" to null,
            "ride_folder" to null,
            "ride" to null,
        )

        /** A live record under a deleted one is deleted too. */
        val PARENTS: Map<String, List<String>> = mapOf(
            "motorcycle" to emptyList(),
            "odometer_reading" to listOf("motorcycle_id"),
            "maintenance" to listOf("motorcycle_id"),
            "maintenance_due" to listOf("maintenance_id"),
            "folder" to listOf("motorcycle_id", "parent_id"),
            "work" to listOf("motorcycle_id", "folder_id"),
            "work_attribute" to listOf("work_id"),
            "work_checklist_item" to listOf("work_id"),
            "disassembly_section" to listOf("work_id"),
            "disassembly_step" to listOf("section_id"),
            "attachment" to listOf("motorcycle_id", "work_id", "step_id"),
            "maintenance_history" to listOf("motorcycle_id", "maintenance_id"),
            "ride_folder" to listOf("motorcycle_id"),
            "ride" to listOf("motorcycle_id", "ride_folder_id"),
        )

        private fun natural(value: String): Boolean = (value.toLongOrNull() ?: -1) >= 0

        private fun flag(value: String): Boolean = value == "0" || value == "1"

        /** The settings of the format v1; unknown keys are ignored. */
        val SETTINGS: Map<String, (String) -> Boolean> = mapOf(
            "maintenance.default_warning_days" to ::natural,
            "maintenance.default_warning_km_m" to ::natural,
            "maintenance.default_warning_hours_s" to ::natural,
            "odometer.stale_threshold_days" to ::natural,
            "units.distance" to { value -> value == "km" || value == "mi" },
            "rides.gps_interval_ms" to { value -> (value.toLongOrNull() ?: 0) > 0 },
            "rides.gps_min_distance_m" to ::natural,
            "backup.include_rides" to ::flag,
            "attachments.video_compression" to ::flag,
            "work.suggested_attributes" to { value ->
                try {
                    Json.parseToJsonElement(value) is JsonArray
                } catch (_: IllegalArgumentException) {
                    false
                }
            },
        )
    }
}
