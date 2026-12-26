package it.marcocalbucci.pitlane.data.backup

import it.marcocalbucci.pitlane.data.db.PitlaneDatabase
import it.marcocalbucci.pitlane.domain.model.BackupFormat
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Rows of `data.json`, one array per table, with the column names as field names. The mappers are
 * positional: their parameters follow the column order of the `CREATE TABLE`.
 * Call inside a transaction to get a consistent snapshot.
 */
internal fun PitlaneDatabase.readBackupTables(includeRides: Boolean): Map<String, JsonArray> {
    val q = backupQueries
    val tables = LinkedHashMap<String, JsonArray>()
    fun table(name: String, rows: List<JsonObject>) {
        tables[name] = JsonArray(rows)
    }

    table("motorcycle", q.selectMotorcycles { id, name, brand, model, plate, year, usesHours, created, updated, deleted ->
        buildJsonObject {
            put("id", id); put("name", name); put("brand", brand); put("model", model); put("plate", plate)
            put("year", year); put("uses_hours", usesHours)
            put("created_at", created); put("updated_at", updated); put("deleted_at", deleted)
        }
    }.executeAsList())

    table("odometer_reading", q.selectOdometerReadings { id, motorcycleId, date, kmM, hoursS, notes, source, created, updated, deleted ->
        buildJsonObject {
            put("id", id); put("motorcycle_id", motorcycleId); put("reading_date", date)
            put("km_m", kmM); put("hours_s", hoursS); put("notes", notes); put("source", source)
            put("created_at", created); put("updated_at", updated); put("deleted_at", deleted)
        }
    }.executeAsList())

    table("maintenance", q.selectMaintenances { id, motorcycleId, title, notes, status, periodicity, askKeep, created, updated, deleted ->
        buildJsonObject {
            put("id", id); put("motorcycle_id", motorcycleId); put("title", title); put("notes", notes)
            put("status", status); put("periodicity_state", periodicity); put("ask_keep_periodicity", askKeep)
            put("created_at", created); put("updated_at", updated); put("deleted_at", deleted)
        }
    }.executeAsList())

    table("maintenance_due", q.selectMaintenanceDues { id, maintenanceId, unit, targetDate, targetAmount, warning, interval, intervalUnit, created, updated, deleted ->
        buildJsonObject {
            put("id", id); put("maintenance_id", maintenanceId); put("unit", unit)
            put("target_date", targetDate); put("target_amount", targetAmount); put("warning", warning)
            put("interval_amount", interval); put("interval_date_unit", intervalUnit)
            put("created_at", created); put("updated_at", updated); put("deleted_at", deleted)
        }
    }.executeAsList())

    table("maintenance_history", q.selectMaintenanceHistory { id, motorcycleId, maintenanceId, title, closedOn, kmM, hoursS, workId, hadWork, choice, created, updated, deleted ->
        buildJsonObject {
            put("id", id); put("motorcycle_id", motorcycleId); put("maintenance_id", maintenanceId)
            put("title", title); put("closed_on", closedOn); put("km_m", kmM); put("hours_s", hoursS)
            put("work_id", workId); put("had_linked_work", hadWork); put("periodicity_choice", choice)
            put("created_at", created); put("updated_at", updated); put("deleted_at", deleted)
        }
    }.executeAsList())

    table("folder", q.selectFolders { id, motorcycleId, parentId, name, isSystem, created, updated, deleted ->
        buildJsonObject {
            put("id", id); put("motorcycle_id", motorcycleId); put("parent_id", parentId)
            put("name", name); put("is_system", isSystem)
            put("created_at", created); put("updated_at", updated); put("deleted_at", deleted)
        }
    }.executeAsList())

    table("work", q.selectWorks { id, motorcycleId, folderId, title, notes, status, kmM, hoursS, workDate, archived, created, updated, deleted ->
        buildJsonObject {
            put("id", id); put("motorcycle_id", motorcycleId); put("folder_id", folderId)
            put("title", title); put("notes", notes); put("status", status)
            put("km_m", kmM); put("hours_s", hoursS); put("work_date", workDate); put("archived_at", archived)
            put("created_at", created); put("updated_at", updated); put("deleted_at", deleted)
        }
    }.executeAsList())

    table("work_attribute", q.selectWorkAttributes { id, workId, name, type, valueDate, valueNumber, valueText, unit, position, created, updated, deleted ->
        buildJsonObject {
            put("id", id); put("work_id", workId); put("name", name); put("value_type", type)
            put("value_date", valueDate); put("value_number", valueNumber); put("value_text", valueText)
            put("unit", unit); put("position", position)
            put("created_at", created); put("updated_at", updated); put("deleted_at", deleted)
        }
    }.executeAsList())

    table("work_checklist_item", q.selectChecklistItems { id, workId, text, isDone, position, created, updated, deleted ->
        buildJsonObject {
            put("id", id); put("work_id", workId); put("text", text); put("is_done", isDone)
            put("position", position)
            put("created_at", created); put("updated_at", updated); put("deleted_at", deleted)
        }
    }.executeAsList())

    table("disassembly_section", q.selectDisassemblySections { id, workId, title, position, created, updated, deleted ->
        buildJsonObject {
            put("id", id); put("work_id", workId); put("title", title); put("position", position)
            put("created_at", created); put("updated_at", updated); put("deleted_at", deleted)
        }
    }.executeAsList())

    table("disassembly_step", q.selectDisassemblySteps { id, sectionId, title, notes, position, created, updated, deleted ->
        buildJsonObject {
            put("id", id); put("section_id", sectionId); put("title", title); put("notes", notes)
            put("position", position)
            put("created_at", created); put("updated_at", updated); put("deleted_at", deleted)
        }
    }.executeAsList())

    table("attachment", q.selectAttachments { id, motorcycleId, workId, stepId, kind, fileName, mime, size, width, height, duration, position, created, updated, deleted ->
        buildJsonObject {
            put("id", id); put("motorcycle_id", motorcycleId); put("work_id", workId); put("step_id", stepId)
            put("kind", kind); put("file_name", fileName); put("mime_type", mime); put("size_bytes", size)
            put("width", width); put("height", height); put("duration_s", duration); put("position", position)
            put("created_at", created); put("updated_at", updated); put("deleted_at", deleted)
        }
    }.executeAsList())

    if (includeRides) {
        table("ride_folder", q.selectRideFolders { id, motorcycleId, name, isSystem, created, updated, deleted ->
            buildJsonObject {
                put("id", id); put("motorcycle_id", motorcycleId); put("name", name); put("is_system", isSystem)
                put("created_at", created); put("updated_at", updated); put("deleted_at", deleted)
            }
        }.executeAsList())

        table("favorite_route", q.selectFavoriteRoutes { id, name, created, updated, deleted ->
            buildJsonObject {
                put("id", id); put("name", name)
                put("created_at", created); put("updated_at", updated); put("deleted_at", deleted)
            }
        }.executeAsList())

        table("ride", q.selectSavedRides { id, motorcycleId, folderId, favoriteId, status, startedAt, endedAt, rideDate, distance, total, moving, elevation, points, maxSpeed, updateOdometer, readingId, notes, created, updated, deleted ->
            buildJsonObject {
                put("id", id); put("motorcycle_id", motorcycleId); put("ride_folder_id", folderId)
                put("favorite_route_id", favoriteId); put("status", status); put("started_at", startedAt)
                put("ended_at", endedAt); put("ride_date", rideDate); put("distance_m", distance)
                put("total_s", total); put("moving_s", moving); put("elevation_gain_m", elevation)
                put("point_count", points); put("max_speed_mps", maxSpeed)
                put("update_odometer", updateOdometer); put("odometer_reading_id", readingId); put("notes", notes)
                put("created_at", created); put("updated_at", updated); put("deleted_at", deleted)
            }
        }.executeAsList())

        table("ride_point", q.selectSavedRidePoints { rideId, seq, tMs, lat, lon, altitude, speed, accuracy ->
            buildJsonObject {
                put("ride_id", rideId); put("seq", seq); put("t_ms", tMs); put("lat", lat); put("lon", lon)
                put("altitude_m", altitude); put("speed_mps", speed); put("accuracy_m", accuracy)
            }
        }.executeAsList())
    }

    table("app_setting", q.selectAppSettings { key, value, updated ->
        buildJsonObject {
            put("key", key); put("value", value); put("updated_at", updated)
        }
    }.executeAsList())

    return tables
}

internal fun manifestJson(
    appVersion: String,
    exportedAt: String,
    includeRides: Boolean,
    counts: Map<String, Int>,
    missingAttachments: List<String>,
): JsonObject = buildJsonObject {
    put("format_version", BackupFormat.FORMAT_VERSION)
    put("schema_version", BackupFormat.SCHEMA_VERSION)
    put("app_version", appVersion)
    put("exported_at", exportedAt)
    put("include_rides", if (includeRides) 1 else 0)
    putJsonObject("counts") { counts.forEach { (table, rows) -> put(table, rows) } }
    putJsonArray("missing_attachments") { missingAttachments.forEach { add(it) } }
}
