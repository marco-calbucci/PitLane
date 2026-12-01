package it.marcocalbucci.pitlane.data.db

import org.junit.After
import org.junit.Before
import org.junit.Test

class PartialUniqueTest {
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

    private fun softDelete(table: String, id: String) =
        t.exec("UPDATE $table SET deleted_at = ${Fx.TS} WHERE id = '$id'")

    @Test
    fun dueAllowsOneLiveRowPerUnit() {
        t.exec(Fx.due(id = "'d1'", unit = "'km'"))
        t.fails("UNIQUE", Fx.due(id = "'d2'", unit = "'km'"))

        // other units are free
        t.exec(Fx.due(id = "'d3'", unit = "'hours'", targetAmount = "36000", warning = "18000"))
        t.exec(Fx.due(id = "'d4'", unit = "'date'", targetDate = Fx.DAY, targetAmount = "NULL"))

        // a soft-deleted row frees the slot
        softDelete("maintenance_due", "d1")
        t.exec(Fx.due(id = "'d2'", unit = "'km'"))
    }

    @Test
    fun dueUniquenessIsPerMaintenance() {
        t.exec(Fx.maintenance(id = "'mt2'"))
        t.exec(Fx.due(id = "'d1'", maintenanceId = "'mt1'", unit = "'km'"))
        t.exec(Fx.due(id = "'d2'", maintenanceId = "'mt2'", unit = "'km'"))
    }

    @Test
    fun onlyOneLiveSystemFolderPerMotorcycle() {
        t.exec(Fx.folder(id = "'fs1'", name = "'Manutenzioni'", isSystem = "1"))
        t.fails("UNIQUE", Fx.folder(id = "'fs2'", name = "'Manutenzioni'", isSystem = "1"))

        // non-system folders may repeat names and are not limited
        t.exec(Fx.folder(id = "'f2'", name = "'Garage'"))
        t.exec(Fx.folder(id = "'f3'", name = "'Garage'"))

        // another motorcycle has its own system folder
        t.exec(Fx.motorcycle(id = "'m2'"))
        t.exec(Fx.folder(id = "'fs3'", motorcycleId = "'m2'", name = "'Manutenzioni'", isSystem = "1"))

        softDelete("folder", "fs1")
        t.exec(Fx.folder(id = "'fs2'", name = "'Manutenzioni'", isSystem = "1"))
    }

    @Test
    fun onlyOneLiveSystemRideFolderPerMotorcycle() {
        t.exec(Fx.rideFolder(id = "'rfs1'", name = "'Senza cartella'", isSystem = "1"))
        t.fails("UNIQUE", Fx.rideFolder(id = "'rfs2'", name = "'Senza cartella'", isSystem = "1"))

        t.exec(Fx.rideFolder(id = "'rf2'", name = "'Mare'"))
        t.exec(Fx.rideFolder(id = "'rf3'", name = "'Mare'"))

        t.exec(Fx.motorcycle(id = "'m2'"))
        t.exec(Fx.rideFolder(id = "'rfs3'", motorcycleId = "'m2'", name = "'Senza cartella'", isSystem = "1"))

        softDelete("ride_folder", "rfs1")
        t.exec(Fx.rideFolder(id = "'rfs2'", name = "'Senza cartella'", isSystem = "1"))
    }

    @Test
    fun onlyOneRecordingRideInTotal() {
        t.exec(Fx.recordingRide(id = "'r1'"))
        t.fails("UNIQUE", Fx.recordingRide(id = "'r2'"))

        // even on another motorcycle
        t.exec(Fx.motorcycle(id = "'m2'"))
        t.exec(Fx.rideFolder(id = "'rf2'", motorcycleId = "'m2'"))
        t.fails("UNIQUE", Fx.recordingRide(id = "'r3'", motorcycleId = "'m2'", rideFolderId = "'rf2'"))

        // saved rides are unlimited
        t.exec(Fx.ride(id = "'r4'"))
        t.exec(Fx.ride(id = "'r5'"))

        // discarding the recording frees the slot
        t.db.rideQueries.deleteRecording("r1")
        t.exec(Fx.recordingRide(id = "'r2'"))
    }

    @Test
    fun attachmentFileNameIsUniqueEvenWhenDeleted() {
        t.exec(Fx.attachment(id = "'at1'", fileName = "'x.jpg'"))
        t.fails("UNIQUE", Fx.attachment(id = "'at2'", fileName = "'x.jpg'"))
        softDelete("attachment", "at1")
        t.fails("UNIQUE", Fx.attachment(id = "'at2'", fileName = "'x.jpg'"))
        t.exec(Fx.attachment(id = "'at2'", fileName = "'y.jpg'"))
    }
}
