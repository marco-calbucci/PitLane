package it.marcocalbucci.pitlane.data.db

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SchemaTest {
    private lateinit var t: TestDatabase

    @Before
    fun setUp() {
        t = TestDatabase.create()
    }

    @After
    fun tearDown() {
        t.close()
    }

    @Test
    fun schemaVersionIsOne() {
        assertEquals(1L, PitlaneDatabase.Schema.version)
    }

    @Test
    fun foreignKeysAreOn() {
        assertEquals(1L, t.scalar("PRAGMA foreign_keys"))
    }

    @Test
    fun allSeventeenTablesExist() {
        val expected = listOf(
            "motorcycle", "odometer_reading", "maintenance", "maintenance_due", "maintenance_history",
            "folder", "work", "work_attribute", "work_checklist_item", "disassembly_section",
            "disassembly_step", "attachment", "ride_folder", "favorite_route", "ride", "ride_point",
            "app_setting",
        )
        val names = expected.joinToString(",") { "'$it'" }
        assertEquals(
            17L,
            t.scalar("SELECT count(*) FROM sqlite_master WHERE type = 'table' AND name IN ($names)"),
        )
        assertEquals(
            17L,
            t.scalar("SELECT count(*) FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'"),
        )
    }

    @Test
    fun partialUniqueIndexesExist() {
        val partial = listOf(
            "maintenance_due_unit_unique", "folder_system_unique",
            "ride_folder_system_unique", "ride_single_recording",
        )
        partial.forEach { name ->
            val sql = t.scalarText("SELECT sql FROM sqlite_master WHERE type = 'index' AND name = '$name'")
            assertTrue("Missing partial index $name", sql != null)
            assertTrue("Index $name is not partial", sql!!.contains("WHERE", ignoreCase = true))
            assertTrue("Index $name is not unique", sql.contains("UNIQUE", ignoreCase = true))
        }
    }

    @Test
    fun ridePointIsWithoutRowId() {
        val sql = t.scalarText("SELECT sql FROM sqlite_master WHERE name = 'ride_point'")
        assertTrue(sql!!.contains("WITHOUT ROWID", ignoreCase = true))
    }

    @Test
    fun noForeignKeyUsesCascade() {
        assertEquals(
            0L,
            t.scalar("SELECT count(*) FROM sqlite_master WHERE sql LIKE '%ON DELETE CASCADE%'"),
        )
    }

    @Test
    fun emptyDatabaseHasNoRows() {
        assertEquals(0L, t.db.motorcycleQueries.countAll().executeAsOne())
        assertEquals(0L, t.db.rideQueries.countAll().executeAsOne())
        assertEquals(0L, t.db.appSettingQueries.countAll().executeAsOne())
    }

    @Test
    fun appSettingUpsertReplacesValue() {
        val q = t.db.appSettingQueries
        q.upsert("units.distance", "km", "2026-11-30T10:00:00.000Z")
        q.upsert("units.distance", "mi", "2026-11-30T11:00:00.000Z")
        assertEquals(1L, q.countAll().executeAsOne())
        assertEquals("mi", q.selectValue("units.distance").executeAsOne())
    }
}
