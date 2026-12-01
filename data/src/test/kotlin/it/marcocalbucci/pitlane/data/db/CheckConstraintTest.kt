package it.marcocalbucci.pitlane.data.db

import org.junit.After
import org.junit.Before
import org.junit.Test

class CheckConstraintTest {
    private lateinit var t: TestDatabase

    @Before
    fun setUp() {
        t = TestDatabase.create()
        t.seedBase()
    }

    @After
    fun tearDown() {
        t.close()
    }

    private fun check(sql: String) = t.fails("CHECK", sql)

    // ---- Flags, timestamps and dates -------------------------------------------------------

    @Test
    fun flagsAcceptOnlyZeroOrOne() {
        check(Fx.motorcycle(id = "'m2'", usesHours = "2"))
        check(Fx.maintenance(id = "'mt2'", askKeep = "2"))
        check(Fx.folder(id = "'f2'", isSystem = "3"))
        check(Fx.checklistItem(isDone = "5"))
        check(Fx.rideFolder(id = "'rf2'", isSystem = "2"))
        check(Fx.history(hadLinkedWork = "2"))
        check(Fx.ride(id = "'r2'", updateOdometer = "2"))
    }

    @Test
    fun timestampsMustBe24Characters() {
        check(Fx.motorcycle(id = "'m2'", createdAt = "'2026-11-30'"))
        check(Fx.motorcycle(id = "'m2'", createdAt = "'2026-11-30T10:00:00Z'"))
        check(Fx.motorcycle(id = "'m2'", deletedAt = "'x'"))
        check("INSERT INTO app_setting(key, value, updated_at) VALUES ('units.distance', 'km', '2026-11-30')")
        t.exec(Fx.motorcycle(id = "'m2'", deletedAt = Fx.TS))
    }

    @Test
    fun datesMustBe10Characters() {
        check(Fx.odometer(readingDate = "'2026-11-3'"))
        check(Fx.history(closedOn = "'2026-11-30T10'"))
        check(Fx.work(id = "'w2'", workDate = "'2026-11-3'"))
        check(Fx.due(id = "'d9'", unit = "'date'", targetDate = "'2026-11-3'", targetAmount = "NULL"))
        check(Fx.attribute(valueType = "'date'", valueDate = "'30-11-26x'", valueNumber = "NULL"))
        check(Fx.ride(id = "'r2'", rideDate = "'2026-11-3'"))
    }

    @Test
    fun nullableDatesAcceptNullOrExactLength() {
        t.exec(Fx.work(id = "'w2'", workDate = "NULL", archivedAt = "NULL"))
        t.exec(Fx.work(id = "'w3'", workDate = Fx.DAY, archivedAt = Fx.TS))
        check(Fx.work(id = "'w4'", archivedAt = "'2026-11-30'"))
    }

    // ---- Odometer -------------------------------------------------------------------------

    @Test
    fun odometerRules() {
        check(Fx.odometer(kmM = "-1"))
        check(Fx.odometer(hoursS = "-5"))
        check(Fx.odometer(source = "'wifi'"))
        t.exec(Fx.odometer(id = "'o2'", source = "'gps'", hoursS = "36000"))
    }

    // ---- Maintenance ----------------------------------------------------------------------

    @Test
    fun maintenanceRules() {
        check(Fx.maintenance(id = "'mt2'", title = "'   '"))
        check(Fx.maintenance(id = "'mt2'", status = "'pending'"))
        check(Fx.maintenance(id = "'mt2'", periodicityState = "'always'"))
        check(Fx.maintenance(id = "'mt2'", status = "'closed'", periodicityState = "'active'"))
        check(Fx.maintenance(id = "'mt2'", status = "'open'", periodicityState = "'suspended'"))
        t.exec(Fx.maintenance(id = "'mt2'", status = "'open'", periodicityState = "'active'"))
        t.exec(Fx.maintenance(id = "'mt3'", status = "'closed'", periodicityState = "'suspended'"))
        t.exec(Fx.maintenance(id = "'mt4'", status = "'closed'", periodicityState = "'none'"))
    }

    @Test
    fun dueUnitCoherence() {
        check(Fx.due(id = "'d9'", unit = "'weeks'"))
        // date: needs target_date and no amount
        check(Fx.due(id = "'d9'", unit = "'date'", targetDate = "NULL", targetAmount = "NULL"))
        check(Fx.due(id = "'d9'", unit = "'date'", targetDate = Fx.DAY, targetAmount = "100"))
        // km / hours: need amount and no date
        check(Fx.due(id = "'d9'", unit = "'km'", targetDate = Fx.DAY, targetAmount = "NULL"))
        check(Fx.due(id = "'d9'", unit = "'km'", targetDate = "NULL", targetAmount = "NULL"))
        check(Fx.due(id = "'d9'", unit = "'hours'", targetDate = Fx.DAY, targetAmount = "100"))
        t.exec(Fx.due(id = "'d1'", unit = "'date'", targetDate = Fx.DAY, targetAmount = "NULL"))
        t.exec(Fx.due(id = "'d2'", unit = "'km'"))
        t.exec(Fx.due(id = "'d3'", unit = "'hours'", targetAmount = "36000", warning = "18000"))
    }

    @Test
    fun dueWarningAndIntervalRules() {
        check(Fx.due(id = "'d9'", warning = "-1"))
        check(Fx.due(id = "'d9'", intervalAmount = "0"))
        // interval_date_unit only for unit = date with an interval
        check(Fx.due(id = "'d9'", unit = "'km'", intervalAmount = "5000000", intervalDateUnit = "'days'"))
        check(Fx.due(id = "'d9'", unit = "'date'", targetDate = Fx.DAY, targetAmount = "NULL", intervalAmount = "6", intervalDateUnit = "NULL"))
        check(Fx.due(id = "'d9'", unit = "'date'", targetDate = Fx.DAY, targetAmount = "NULL", intervalAmount = "NULL", intervalDateUnit = "'months'"))
        check(Fx.due(id = "'d9'", unit = "'date'", targetDate = Fx.DAY, targetAmount = "NULL", intervalAmount = "6", intervalDateUnit = "'weeks'"))
        t.exec(Fx.due(id = "'d1'", unit = "'date'", targetDate = Fx.DAY, targetAmount = "NULL", intervalAmount = "6", intervalDateUnit = "'months'"))
        t.exec(Fx.due(id = "'d2'", unit = "'km'", intervalAmount = "5000000"))
    }

    @Test
    fun historyRules() {
        check(Fx.history(periodicityChoice = "'maybe'"))
        check(Fx.history(kmM = "-1"))
        // work_id set but had_linked_work = 0
        check(Fx.history(workId = "'w1'", hadLinkedWork = "0"))
        t.exec(Fx.history(id = "'h1'", workId = "'w1'", hadLinkedWork = "1"))
        t.exec(Fx.history(id = "'h2'", workId = "NULL", hadLinkedWork = "1"))
        t.exec(Fx.history(id = "'h3'", workId = "NULL", hadLinkedWork = "0"))
    }

    // ---- Folders and works ----------------------------------------------------------------

    @Test
    fun folderRules() {
        check(Fx.folder(id = "'f2'", name = "'  '"))
        // a system folder must be a root
        check(Fx.folder(id = "'f2'", parentId = "'f1'", isSystem = "1"))
        t.exec(Fx.folder(id = "'f2'", parentId = "'f1'", isSystem = "0"))
        t.exec(Fx.folder(id = "'f3'", isSystem = "1", name = "'Manutenzioni'"))
    }

    @Test
    fun workRules() {
        check(Fx.work(id = "'w2'", title = "' '"))
        check(Fx.work(id = "'w2'", status = "'finished'"))
        check(Fx.work(id = "'w2'", kmM = "-1"))
        check(Fx.work(id = "'w2'", hoursS = "-1"))
        t.exec(Fx.work(id = "'w2'", status = "'in_progress'"))
        t.exec(Fx.work(id = "'w3'", status = "'done'", hoursS = "3600"))
    }

    @Test
    fun attributeRules() {
        check(Fx.attribute(name = "'   '"))
        check(Fx.attribute(name = "'km'"))
        check(Fx.attribute(name = "'Km'"))
        check(Fx.attribute(name = "' ORE '"))
        check(Fx.attribute(valueType = "'bool'"))
        check(Fx.attribute(position = "-1"))
        // exactly one value, matching value_type
        check(Fx.attribute(valueType = "'text'", valueNumber = "1", valueText = "'x'"))
        check(Fx.attribute(valueType = "'number'", valueNumber = "NULL"))
        check(Fx.attribute(valueType = "'number'", valueNumber = "1", valueText = "'x'"))
        check(Fx.attribute(valueType = "'date'", valueDate = "NULL", valueNumber = "NULL"))
        check(Fx.attribute(valueType = "'text'", valueNumber = "NULL", valueText = "NULL"))
        t.exec(Fx.attribute(id = "'a1'", valueType = "'number'", valueNumber = "42.5"))
        t.exec(Fx.attribute(id = "'a2'", valueType = "'text'", valueNumber = "NULL", valueText = "'Motul'"))
        t.exec(Fx.attribute(id = "'a3'", valueType = "'date'", valueDate = Fx.DAY, valueNumber = "NULL"))
    }

    @Test
    fun checklistAndDisassemblyRules() {
        check(Fx.checklistItem(text = "' '"))
        check(Fx.checklistItem(position = "-1"))
        check(Fx.section(id = "'s2'", title = "' '"))
        check(Fx.section(id = "'s2'", position = "-1"))
        check(Fx.step(id = "'st2'", title = "' '"))
        check(Fx.step(id = "'st2'", position = "-1"))
    }

    // ---- Rides ----------------------------------------------------------------------------

    @Test
    fun rideFolderAndFavoriteNames() {
        check(Fx.rideFolder(id = "'rf2'", name = "' '"))
        check(Fx.favorite(name = "' '"))
    }

    // ---- App settings ---------------------------------------------------------------------

    @Test
    fun appSettingAcceptsValidRow() {
        t.exec("INSERT INTO app_setting(key, value, updated_at) VALUES ('units.distance', 'km', ${Fx.TS})")
    }
}
