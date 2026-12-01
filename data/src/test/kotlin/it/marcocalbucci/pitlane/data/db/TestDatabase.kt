package it.marcocalbucci.pitlane.data.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue

/**
 * In-memory SQLite database (JDBC, runs on the PC) with the real schema.
 * `PRAGMA foreign_keys = ON` is executed and verified before the schema is created.
 */
class TestDatabase private constructor(
    val driver: SqlDriver,
    val db: PitlaneDatabase,
) : AutoCloseable {

    fun exec(sql: String) {
        driver.execute(null, sql, 0)
    }

    fun execAll(vararg statements: String) {
        statements.forEach { exec(it) }
    }

    fun scalar(sql: String): Long? =
        driver.executeQuery<Long?>(
            identifier = null,
            sql = sql,
            mapper = { cursor ->
                QueryResult.Value(if (cursor.next().value) cursor.getLong(0) else null)
            },
            parameters = 0,
        ).value

    fun scalarText(sql: String): String? =
        driver.executeQuery<String?>(
            identifier = null,
            sql = sql,
            mapper = { cursor ->
                QueryResult.Value(if (cursor.next().value) cursor.getString(0) else null)
            },
            parameters = 0,
        ).value

    /** Asserts that [sql] fails and that the error chain mentions [keyword] (case-insensitive). */
    fun fails(keyword: String, sql: String) {
        val error = runCatching { exec(sql) }.exceptionOrNull()
        assertNotNull("Expected a failure for: $sql", error)
        val text = generateSequence(error) { it.cause }.joinToString(" | ") { it.message.orEmpty() }
        assertTrue("Expected '$keyword' in error but got: $text", text.contains(keyword, ignoreCase = true))
    }

    /** Minimal valid graph: moto m1, folder f1, work w1, section s1, step st1, maintenance mt1, ride folder rf1. */
    fun seedBase() {
        execAll(
            Fx.motorcycle(),
            Fx.folder(),
            Fx.work(),
            Fx.section(),
            Fx.step(),
            Fx.maintenance(),
            Fx.rideFolder(),
        )
    }

    override fun close() {
        driver.close()
    }

    companion object {
        fun create(): TestDatabase {
            val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
            driver.execute(null, "PRAGMA foreign_keys = ON", 0)
            PitlaneDatabase.Schema.create(driver)
            val database = TestDatabase(driver, PitlaneDatabase(driver))
            check(database.scalar("PRAGMA foreign_keys") == 1L) { "foreign_keys is not ON" }
            return database
        }
    }
}

/**
 * Raw SQL fixtures. Every parameter is an SQL literal (already quoted), so tests can inject
 * invalid values and check which constraint rejects them.
 */
object Fx {
    const val TS = "'2026-11-30T10:00:00.000Z'"
    const val TS_LATER = "'2026-11-30T11:00:00.000Z'"
    const val DAY = "'2026-11-30'"

    fun motorcycle(
        id: String = "'m1'",
        usesHours: String = "1",
        createdAt: String = TS,
        deletedAt: String = "NULL",
    ) = "INSERT INTO motorcycle(id, name, brand, model, plate, year, uses_hours, created_at, updated_at, deleted_at) " +
        "VALUES ($id, 'RS 125', 'Aprilia', NULL, NULL, 2002, $usesHours, $createdAt, $TS, $deletedAt)"

    fun odometer(
        id: String = "'o1'",
        motorcycleId: String = "'m1'",
        readingDate: String = DAY,
        kmM: String = "1000",
        hoursS: String = "NULL",
        source: String = "'manual'",
        createdAt: String = TS,
    ) = "INSERT INTO odometer_reading(id, motorcycle_id, reading_date, km_m, hours_s, notes, source, created_at, updated_at, deleted_at) " +
        "VALUES ($id, $motorcycleId, $readingDate, $kmM, $hoursS, NULL, $source, $createdAt, $TS, NULL)"

    fun maintenance(
        id: String = "'mt1'",
        motorcycleId: String = "'m1'",
        title: String = "'Cambio olio'",
        status: String = "'open'",
        periodicityState: String = "'none'",
        askKeep: String = "1",
    ) = "INSERT INTO maintenance(id, motorcycle_id, title, notes, status, periodicity_state, ask_keep_periodicity, created_at, updated_at, deleted_at) " +
        "VALUES ($id, $motorcycleId, $title, NULL, $status, $periodicityState, $askKeep, $TS, $TS, NULL)"

    fun due(
        id: String = "'d1'",
        maintenanceId: String = "'mt1'",
        unit: String = "'km'",
        targetDate: String = "NULL",
        targetAmount: String = "5000000",
        warning: String = "500000",
        intervalAmount: String = "NULL",
        intervalDateUnit: String = "NULL",
    ) = "INSERT INTO maintenance_due(id, maintenance_id, unit, target_date, target_amount, warning, interval_amount, interval_date_unit, created_at, updated_at, deleted_at) " +
        "VALUES ($id, $maintenanceId, $unit, $targetDate, $targetAmount, $warning, $intervalAmount, $intervalDateUnit, $TS, $TS, NULL)"

    fun history(
        id: String = "'h1'",
        motorcycleId: String = "'m1'",
        maintenanceId: String = "'mt1'",
        title: String = "'Cambio olio'",
        closedOn: String = DAY,
        kmM: String = "1000",
        workId: String = "NULL",
        hadLinkedWork: String = "0",
        periodicityChoice: String = "'not_periodic'",
    ) = "INSERT INTO maintenance_history(id, motorcycle_id, maintenance_id, title, closed_on, km_m, hours_s, work_id, had_linked_work, periodicity_choice, created_at, updated_at, deleted_at) " +
        "VALUES ($id, $motorcycleId, $maintenanceId, $title, $closedOn, $kmM, NULL, $workId, $hadLinkedWork, $periodicityChoice, $TS, $TS, NULL)"

    fun folder(
        id: String = "'f1'",
        motorcycleId: String = "'m1'",
        parentId: String = "NULL",
        name: String = "'Garage'",
        isSystem: String = "0",
    ) = "INSERT INTO folder(id, motorcycle_id, parent_id, name, is_system, created_at, updated_at, deleted_at) " +
        "VALUES ($id, $motorcycleId, $parentId, $name, $isSystem, $TS, $TS, NULL)"

    fun work(
        id: String = "'w1'",
        motorcycleId: String = "'m1'",
        folderId: String = "'f1'",
        title: String = "'Catena'",
        status: String = "'todo'",
        kmM: String = "1000",
        hoursS: String = "NULL",
        workDate: String = "NULL",
        archivedAt: String = "NULL",
    ) = "INSERT INTO work(id, motorcycle_id, folder_id, title, notes, status, km_m, hours_s, work_date, archived_at, created_at, updated_at, deleted_at) " +
        "VALUES ($id, $motorcycleId, $folderId, $title, NULL, $status, $kmM, $hoursS, $workDate, $archivedAt, $TS, $TS, NULL)"

    fun attribute(
        id: String = "'a1'",
        workId: String = "'w1'",
        name: String = "'Coppia'",
        valueType: String = "'number'",
        valueDate: String = "NULL",
        valueNumber: String = "42.5",
        valueText: String = "NULL",
        position: String = "0",
    ) = "INSERT INTO work_attribute(id, work_id, name, value_type, value_date, value_number, value_text, unit, position, created_at, updated_at, deleted_at) " +
        "VALUES ($id, $workId, $name, $valueType, $valueDate, $valueNumber, $valueText, 'Nm', $position, $TS, $TS, NULL)"

    fun checklistItem(
        id: String = "'c1'",
        workId: String = "'w1'",
        text: String = "'Svitare'",
        isDone: String = "0",
        position: String = "0",
    ) = "INSERT INTO work_checklist_item(id, work_id, text, is_done, position, created_at, updated_at, deleted_at) " +
        "VALUES ($id, $workId, $text, $isDone, $position, $TS, $TS, NULL)"

    fun section(
        id: String = "'s1'",
        workId: String = "'w1'",
        title: String = "'Serbatoio'",
        position: String = "0",
    ) = "INSERT INTO disassembly_section(id, work_id, title, position, created_at, updated_at, deleted_at) " +
        "VALUES ($id, $workId, $title, $position, $TS, $TS, NULL)"

    fun step(
        id: String = "'st1'",
        sectionId: String = "'s1'",
        title: String = "'Togliere sella'",
        position: String = "0",
    ) = "INSERT INTO disassembly_step(id, section_id, title, notes, position, created_at, updated_at, deleted_at) " +
        "VALUES ($id, $sectionId, $title, NULL, $position, $TS, $TS, NULL)"

    fun attachment(
        id: String = "'at1'",
        motorcycleId: String = "'m1'",
        workId: String = "'w1'",
        stepId: String = "NULL",
        kind: String = "'photo'",
        fileName: String = "'a1.jpg'",
        sizeBytes: String = "1000",
        width: String = "100",
        height: String = "100",
        durationS: String = "NULL",
        position: String = "0",
    ) = "INSERT INTO attachment(id, motorcycle_id, work_id, step_id, kind, file_name, mime_type, size_bytes, width, height, duration_s, position, created_at, updated_at, deleted_at) " +
        "VALUES ($id, $motorcycleId, $workId, $stepId, $kind, $fileName, 'image/jpeg', $sizeBytes, $width, $height, $durationS, $position, $TS, $TS, NULL)"

    fun rideFolder(
        id: String = "'rf1'",
        motorcycleId: String = "'m1'",
        name: String = "'Senza cartella'",
        isSystem: String = "0",
    ) = "INSERT INTO ride_folder(id, motorcycle_id, name, is_system, created_at, updated_at, deleted_at) " +
        "VALUES ($id, $motorcycleId, $name, $isSystem, $TS, $TS, NULL)"

    fun favorite(
        id: String = "'fav1'",
        name: String = "'Giro del mare'",
    ) = "INSERT INTO favorite_route(id, name, created_at, updated_at, deleted_at) " +
        "VALUES ($id, $name, $TS, $TS, NULL)"

    /** A saved ride by default; override fields to break a rule. */
    fun ride(
        id: String = "'r1'",
        motorcycleId: String = "'m1'",
        rideFolderId: String = "'rf1'",
        favoriteRouteId: String = "NULL",
        status: String = "'saved'",
        startedAt: String = TS,
        endedAt: String = TS_LATER,
        rideDate: String = DAY,
        distanceM: String = "50000",
        totalS: String = "3600",
        movingS: String = "3000",
        elevationGainM: String = "120",
        pointCount: String = "10",
        maxSpeedMps: String = "33.5",
        updateOdometer: String = "1",
        odometerReadingId: String = "NULL",
        deletedAt: String = "NULL",
    ) = "INSERT INTO ride(id, motorcycle_id, ride_folder_id, favorite_route_id, status, started_at, ended_at, ride_date, distance_m, total_s, moving_s, elevation_gain_m, point_count, max_speed_mps, update_odometer, odometer_reading_id, notes, created_at, updated_at, deleted_at) " +
        "VALUES ($id, $motorcycleId, $rideFolderId, $favoriteRouteId, $status, $startedAt, $endedAt, $rideDate, $distanceM, $totalS, $movingS, $elevationGainM, $pointCount, $maxSpeedMps, $updateOdometer, $odometerReadingId, NULL, $TS, $TS, $deletedAt)"

    fun recordingRide(
        id: String = "'r1'",
        motorcycleId: String = "'m1'",
        rideFolderId: String = "'rf1'",
        distanceM: String = "NULL",
        deletedAt: String = "NULL",
    ) =
        ride(
            id = id,
            motorcycleId = motorcycleId,
            rideFolderId = rideFolderId,
            deletedAt = deletedAt,
            status = "'recording'",
            endedAt = "NULL",
            distanceM = distanceM,
            totalS = "NULL",
            movingS = "NULL",
            elevationGainM = "NULL",
            pointCount = "NULL",
            maxSpeedMps = "NULL",
        )

    fun ridePoint(
        rideId: String = "'r1'",
        seq: String = "0",
        tMs: String = "0",
        lat: String = "44.06",
        lon: String = "12.57",
        speedMps: String = "NULL",
        accuracyM: String = "NULL",
    ) = "INSERT INTO ride_point(ride_id, seq, t_ms, lat, lon, altitude_m, speed_mps, accuracy_m) " +
        "VALUES ($rideId, $seq, $tMs, $lat, $lon, NULL, $speedMps, $accuracyM)"
}
