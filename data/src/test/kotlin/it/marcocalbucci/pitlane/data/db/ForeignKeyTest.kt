package it.marcocalbucci.pitlane.data.db

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class ForeignKeyTest {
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
    fun odometerNeedsExistingMotorcycle() {
        t.fails("FOREIGN KEY", Fx.odometer(motorcycleId = "'missing'"))
        t.exec(Fx.motorcycle())
        t.exec(Fx.odometer())
    }

    @Test
    fun referencedRowCannotBeDeletedPhysically() {
        t.exec(Fx.motorcycle())
        t.exec(Fx.odometer())
        t.fails("FOREIGN KEY", "DELETE FROM motorcycle WHERE id = 'm1'")
        t.exec("DELETE FROM odometer_reading WHERE id = 'o1'")
        t.exec("DELETE FROM motorcycle WHERE id = 'm1'")
    }

    @Test
    fun folderParentMustExist() {
        t.exec(Fx.motorcycle())
        t.fails("FOREIGN KEY", Fx.folder(id = "'f2'", parentId = "'missing'"))
        t.exec(Fx.folder(id = "'f1'"))
        t.exec(Fx.folder(id = "'f2'", parentId = "'f1'"))
    }

    @Test
    fun workNeedsExistingFolder() {
        t.exec(Fx.motorcycle())
        t.fails("FOREIGN KEY", Fx.work(folderId = "'missing'"))
    }

    @Test
    fun maintenanceChildrenNeedExistingMaintenance() {
        t.exec(Fx.motorcycle())
        t.fails("FOREIGN KEY", Fx.maintenance(motorcycleId = "'missing'"))
        t.fails("FOREIGN KEY", Fx.due(maintenanceId = "'missing'"))
        t.fails("FOREIGN KEY", Fx.history(maintenanceId = "'missing'"))
    }

    @Test
    fun workChildrenNeedExistingWork() {
        t.exec(Fx.motorcycle())
        t.fails("FOREIGN KEY", Fx.attribute(workId = "'missing'"))
        t.fails("FOREIGN KEY", Fx.checklistItem(workId = "'missing'"))
        t.fails("FOREIGN KEY", Fx.section(workId = "'missing'"))
    }

    @Test
    fun stepNeedsExistingSection() {
        t.seedBase()
        t.fails("FOREIGN KEY", Fx.step(id = "'st2'", sectionId = "'missing'"))
    }

    @Test
    fun attachmentOwnersMustExist() {
        t.seedBase()
        t.fails("FOREIGN KEY", Fx.attachment(workId = "'missing'"))
        t.fails("FOREIGN KEY", Fx.attachment(workId = "NULL", stepId = "'missing'"))
        t.exec(Fx.attachment(id = "'at1'", fileName = "'a.jpg'"))
        t.exec(Fx.attachment(id = "'at2'", workId = "NULL", stepId = "'st1'", fileName = "'b.jpg'"))
    }

    @Test
    fun historyWorkIdMustExistAndClearWorkIdAllowsPurge() {
        t.seedBase()
        t.fails("FOREIGN KEY", Fx.history(workId = "'missing'", hadLinkedWork = "1"))
        t.exec(Fx.history(workId = "'w1'", hadLinkedWork = "1"))

        // work is still referenced by history and by its section
        t.fails("FOREIGN KEY", "DELETE FROM work WHERE id = 'w1'")

        t.exec("DELETE FROM disassembly_step WHERE id = 'st1'")
        t.exec("DELETE FROM disassembly_section WHERE id = 's1'")
        t.fails("FOREIGN KEY", "DELETE FROM work WHERE id = 'w1'")

        t.db.maintenanceHistoryQueries.clearWorkId("w1")
        t.exec("DELETE FROM work WHERE id = 'w1'")

        // history survives and keeps the "lavoro eliminato" flag
        assertEquals(1L, t.scalar("SELECT count(*) FROM maintenance_history WHERE work_id IS NULL AND had_linked_work = 1"))
    }

    @Test
    fun rideReferencesMustExist() {
        t.seedBase()
        t.fails("FOREIGN KEY", Fx.ride(rideFolderId = "'missing'"))
        t.fails("FOREIGN KEY", Fx.ride(favoriteRouteId = "'missing'"))
        t.fails("FOREIGN KEY", Fx.ride(odometerReadingId = "'missing'"))
        t.exec(Fx.favorite())
        t.exec(Fx.odometer())
        t.exec(Fx.ride(favoriteRouteId = "'fav1'", odometerReadingId = "'o1'"))
    }

    @Test
    fun ridePointNeedsExistingRide() {
        t.seedBase()
        t.fails("FOREIGN KEY", Fx.ridePoint(rideId = "'missing'"))
        t.exec(Fx.recordingRide())
        t.exec(Fx.ridePoint())
        t.fails("FOREIGN KEY", "DELETE FROM ride WHERE id = 'r1'")
        t.db.ridePointQueries.deleteByRide("r1")
        t.db.rideQueries.deleteRecording("r1")
        assertEquals(0L, t.db.rideQueries.countAll().executeAsOne())
    }
}
