package it.marcocalbucci.pitlane.data.backup

import it.marcocalbucci.pitlane.domain.model.BackupProblemReason
import it.marcocalbucci.pitlane.domain.rules.AttachmentValidator
import java.time.LocalDate
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.Locale
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val TIMESTAMP = Regex("""\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{3}Z""")
private val DATE = Regex("""\d{4}-\d{2}-\d{2}""")

internal fun isTimestamp(value: String): Boolean =
    TIMESTAMP.matches(value) && parses { Instant.parse(value) }

private fun isDate(value: String): Boolean = DATE.matches(value) && parses { LocalDate.parse(value) }

private inline fun parses(parse: () -> Unit): Boolean =
    try {
        parse()
        true
    } catch (_: DateTimeParseException) {
        false
    }

/**
 * Checks the rows of `data.json` against the constraints of the schema (types, NOT NULL, CHECK,
 * unique keys, references), so that the import can never fail half way. It mirrors the `CREATE TABLE`
 * statements: a schema change must be repeated here.
 *
 * Three references may point to a record that is not in the backup, and the import clears them:
 * `maintenance_history.work_id`, `ride.favorite_route_id`, `ride.odometer_reading_id`.
 */
internal object BackupValidator {

    /** Throws [BackupRejected] at the first problem. The ride tables are checked if present. */
    fun validate(tables: Map<String, List<JsonObject>>) {
        fun rows(table: String): List<Row> = tables[table].orEmpty().map { Row(table, it) }

        val motorcycles = byId(rows("motorcycle")) { row ->
            row.text("name")
            row.optionalText("brand")
            row.optionalText("model")
            row.optionalText("plate")
            row.optionalLong("year")
            row.flag("uses_hours")
            row.stamps()
        }

        fun Row.motorcycle(): String = text("motorcycle_id").also {
            if (it !in motorcycles) broken("motorcycle_id")
        }

        /** A reference that must exist and, if [motorcycleId] is given, belong to the same motorcycle. */
        fun Row.parent(column: String, parents: Map<String, String>, motorcycleId: String? = null): String {
            val owner = parents[text(column)] ?: broken(column)
            if (motorcycleId != null && owner != motorcycleId) broken(column)
            return owner
        }

        byId(rows("odometer_reading")) { row ->
            row.motorcycle()
            row.date("reading_date")
            row.natural("km_m")
            row.optionalNatural("hours_s")
            row.optionalText("notes")
            row.oneOf("source", "manual", "gps")
            row.stamps()
        }

        val maintenances = owners(rows("maintenance")) { row ->
            val motorcycleId = row.motorcycle()
            row.notBlank("title")
            row.optionalText("notes")
            val status = row.oneOf("status", "open", "closed")
            val periodicity = row.oneOf("periodicity_state", "none", "active", "suspended")
            row.check("periodicity_state", periodicity != "active" || status == "open")
            row.check("periodicity_state", periodicity != "suspended" || status == "closed")
            row.flag("ask_keep_periodicity")
            row.stamps()
            motorcycleId
        }

        val liveDues = HashSet<Pair<String, String>>()
        byId(rows("maintenance_due")) { row ->
            row.parent("maintenance_id", maintenances)
            val unit = row.oneOf("unit", "date", "km", "hours")
            val targetDate = row.optionalDate("target_date")
            val targetAmount = row.optionalLong("target_amount")
            if (unit == "date") {
                row.check("target_date", targetDate != null && targetAmount == null)
            } else {
                row.check("target_amount", targetDate == null && targetAmount != null)
            }
            row.natural("warning")
            val interval = row.optionalLong("interval_amount")
            row.check("interval_amount", interval == null || interval > 0)
            val intervalUnit = row.optionalText("interval_date_unit")
            row.check("interval_date_unit", intervalUnit == null || intervalUnit in setOf("days", "months", "years"))
            row.check("interval_date_unit", (intervalUnit != null) == (unit == "date" && interval != null))
            if (!row.stamps() && !liveDues.add(row.text("maintenance_id") to unit)) row.duplicate("unit")
        }

        // Folders: the parents first of all, then the tree.
        val folderRows = rows("folder")
        val folders = owners(folderRows) { row -> row.motorcycle() }
        val folderParents = HashMap<String, String?>()
        val systemFolders = HashSet<String>()
        for (row in folderRows) {
            row.notBlank("name")
            val parentId = row.optionalText("parent_id")
            if (parentId != null) row.parent("parent_id", folders, row.text("motorcycle_id"))
            val system = row.flag("is_system")
            row.check("is_system", !system || parentId == null)
            if (!row.stamps() && system && !systemFolders.add(row.text("motorcycle_id"))) row.duplicate("is_system")
            folderParents[row.text("id")] = parentId
        }
        val rooted = HashSet<String>()
        for (row in folderRows) {
            val path = HashSet<String>()
            var current: String? = row.text("id")
            while (current != null && current !in rooted) {
                if (!path.add(current)) row.broken("parent_id")
                current = folderParents[current]
            }
            rooted += path
        }

        val works = owners(rows("work")) { row ->
            val motorcycleId = row.motorcycle()
            row.parent("folder_id", folders, motorcycleId)
            row.notBlank("title")
            row.optionalText("notes")
            row.oneOf("status", "todo", "in_progress", "done")
            row.natural("km_m")
            row.optionalNatural("hours_s")
            row.optionalDate("work_date")
            row.optionalTimestamp("archived_at")
            row.stamps()
            motorcycleId
        }

        byId(rows("maintenance_history")) { row ->
            val motorcycleId = row.motorcycle()
            row.parent("maintenance_id", maintenances, motorcycleId)
            row.text("title")
            row.date("closed_on")
            row.natural("km_m")
            row.optionalNatural("hours_s")
            val workId = row.optionalText("work_id")
            if (workId != null && workId in works) row.parent("work_id", works, motorcycleId)
            val hadWork = row.flag("had_linked_work")
            row.check("had_linked_work", workId == null || hadWork)
            row.oneOf("periodicity_choice", "not_periodic", "kept", "suspended")
            row.stamps()
        }

        byId(rows("work_attribute")) { row ->
            row.parent("work_id", works)
            val name = row.notBlank("name")
            row.check("name", name.trim(' ').lowercase(Locale.ROOT) !in setOf("km", "ore"))
            val type = row.oneOf("value_type", "date", "number", "text")
            val date = row.optionalDate("value_date")
            val number = row.optionalDouble("value_number")
            val text = row.optionalText("value_text")
            row.check(
                "value_type",
                when (type) {
                    "date" -> date != null && number == null && text == null
                    "number" -> number != null && date == null && text == null
                    else -> text != null && date == null && number == null
                },
            )
            row.optionalText("unit")
            row.natural("position")
            row.stamps()
        }

        byId(rows("work_checklist_item")) { row ->
            row.parent("work_id", works)
            row.notBlank("text")
            row.flag("is_done")
            row.natural("position")
            row.stamps()
        }

        val sections = owners(rows("disassembly_section")) { row ->
            val motorcycleId = row.parent("work_id", works)
            row.notBlank("title")
            row.natural("position")
            row.stamps()
            motorcycleId
        }

        val steps = owners(rows("disassembly_step")) { row ->
            val motorcycleId = row.parent("section_id", sections)
            row.notBlank("title")
            row.optionalText("notes")
            row.natural("position")
            row.stamps()
            motorcycleId
        }

        val fileNames = HashSet<String>()
        byId(rows("attachment")) { row ->
            val motorcycleId = row.motorcycle()
            val workId = row.optionalText("work_id")
            val stepId = row.optionalText("step_id")
            row.check("work_id", (workId == null) != (stepId == null))
            if (workId != null) row.parent("work_id", works, motorcycleId)
            if (stepId != null) row.parent("step_id", steps, motorcycleId)
            val kind = row.oneOf("kind", "photo", "video")
            val fileName = row.text("file_name")
            if (!AttachmentValidator.isValidFileName(fileName)) {
                rejectBackup(BackupProblemReason.AttachmentFile, "attachment", fileName)
            }
            if (!fileNames.add(fileName)) row.duplicate("file_name")
            row.text("mime_type")
            row.natural("size_bytes")
            row.check("width", row.optionalLong("width").let { it == null || it > 0 })
            row.check("height", row.optionalLong("height").let { it == null || it > 0 })
            val duration = row.optionalNatural("duration_s")
            row.check("duration_s", kind == "video" || duration == null)
            row.natural("position")
            row.stamps()
        }

        val settings = HashSet<String>()
        for (row in rows("app_setting")) {
            if (!settings.add(row.text("key"))) row.duplicate("key")
            row.text("value")
            row.timestamp("updated_at")
        }

        val systemRideFolders = HashSet<String>()
        val rideFolders = owners(rows("ride_folder")) { row ->
            val motorcycleId = row.motorcycle()
            row.notBlank("name")
            val system = row.flag("is_system")
            if (!row.stamps() && system && !systemRideFolders.add(motorcycleId)) row.duplicate("is_system")
            motorcycleId
        }

        byId(rows("favorite_route")) { row ->
            row.notBlank("name")
            row.stamps()
        }

        val rides = byId(rows("ride")) { row ->
            val motorcycleId = row.motorcycle()
            row.parent("ride_folder_id", rideFolders, motorcycleId)
            row.optionalText("favorite_route_id")
            // The ride being recorded is never exported.
            row.oneOf("status", "saved")
            val startedAt = row.timestamp("started_at")
            val endedAt = row.timestamp("ended_at")
            row.check("ended_at", endedAt >= startedAt)
            row.date("ride_date")
            row.natural("distance_m")
            val total = row.natural("total_s")
            val moving = row.natural("moving_s")
            row.check("moving_s", moving <= total)
            row.natural("elevation_gain_m")
            row.natural("point_count")
            row.check("max_speed_mps", row.double("max_speed_mps") >= 0)
            val updateOdometer = row.flag("update_odometer")
            val readingId = row.optionalText("odometer_reading_id")
            row.check("odometer_reading_id", readingId == null || updateOdometer)
            row.optionalText("notes")
            row.stamps()
        }

        val points = HashSet<Pair<String, Long>>()
        for (row in rows("ride_point")) {
            val rideId = row.text("ride_id")
            if (rideId !in rides) row.broken("ride_id")
            if (!points.add(rideId to row.natural("seq"))) row.duplicate("seq")
            row.natural("t_ms")
            row.check("lat", row.double("lat") in -90.0..90.0)
            row.check("lon", row.double("lon") in -180.0..180.0)
            row.optionalDouble("altitude_m")
            row.check("speed_mps", row.optionalDouble("speed_mps").let { it == null || it >= 0 })
            row.check("accuracy_m", row.optionalDouble("accuracy_m").let { it == null || it >= 0 })
        }
    }

    /** Runs [check] on every row and returns the ids, which must be unique. */
    private fun byId(rows: List<Row>, check: (Row) -> Unit): Set<String> =
        owners(rows) { row ->
            check(row)
            ""
        }.keys

    /** Like [byId], keeping what [check] returns for each id (the motorcycle that owns the row). */
    private fun owners(rows: List<Row>, check: (Row) -> String): Map<String, String> {
        val result = HashMap<String, String>(rows.size * 2)
        for (row in rows) {
            val id = row.notBlank("id")
            if (result.put(id, check(row)) != null) row.duplicate("id")
        }
        return result
    }

    /** Typed access to a row. A column that is absent counts as null. */
    private class Row(private val table: String, private val json: JsonObject) {

        fun optionalText(column: String): String? {
            val value = value(column) ?: return null
            if (!value.isString) fail(BackupProblemReason.WrongType, column)
            return value.content
        }

        fun optionalLong(column: String): Long? {
            val value = value(column) ?: return null
            return value.takeIf { !it.isString }?.content?.toLongOrNull()
                ?: fail(BackupProblemReason.WrongType, column)
        }

        fun optionalDouble(column: String): Double? {
            val value = value(column) ?: return null
            return value.takeIf { !it.isString }?.content?.toDoubleOrNull()?.takeIf { it.isFinite() }
                ?: fail(BackupProblemReason.WrongType, column)
        }

        fun text(column: String): String = optionalText(column) ?: missing(column)

        fun double(column: String): Double = optionalDouble(column) ?: missing(column)

        /** Like `length(trim(x)) > 0` in SQLite, which trims spaces only. */
        fun notBlank(column: String): String = text(column).also { check(column, it.trim(' ').isNotEmpty()) }

        fun oneOf(column: String, vararg allowed: String): String =
            text(column).also { check(column, it in allowed) }

        fun optionalNatural(column: String): Long? = optionalLong(column)?.also { check(column, it >= 0) }

        fun natural(column: String): Long = optionalNatural(column) ?: missing(column)

        fun flag(column: String): Boolean {
            val value = natural(column)
            check(column, value <= 1)
            return value == 1L
        }

        fun optionalDate(column: String): String? = optionalText(column)?.also { check(column, isDate(it)) }

        fun date(column: String): String = optionalDate(column) ?: missing(column)

        fun optionalTimestamp(column: String): String? =
            optionalText(column)?.also { check(column, isTimestamp(it)) }

        fun timestamp(column: String): String = optionalTimestamp(column) ?: missing(column)

        /** `created_at`, `updated_at`, `deleted_at`. True if the record is logically deleted. */
        fun stamps(): Boolean {
            timestamp("created_at")
            timestamp("updated_at")
            return optionalTimestamp("deleted_at") != null
        }

        fun check(column: String, condition: Boolean) {
            if (!condition) fail(BackupProblemReason.InvalidValue, column)
        }

        fun broken(column: String): Nothing = fail(BackupProblemReason.BrokenReference, column)

        fun duplicate(column: String): Nothing = fail(BackupProblemReason.DuplicateKey, column)

        private fun missing(column: String): Nothing = fail(BackupProblemReason.MissingValue, column)

        private fun value(column: String): JsonPrimitive? {
            val element = json[column]
            if (element == null || element === JsonNull) return null
            return element as? JsonPrimitive ?: fail(BackupProblemReason.WrongType, column)
        }

        private fun fail(reason: BackupProblemReason, column: String): Nothing =
            rejectBackup(reason, table, column)
    }
}
