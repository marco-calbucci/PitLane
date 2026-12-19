package it.marcocalbucci.pitlane.data.repository

import it.marcocalbucci.pitlane.data.db.Fx
import it.marcocalbucci.pitlane.data.db.TestDatabase
import it.marcocalbucci.pitlane.domain.model.MotorcycleDetails
import it.marcocalbucci.pitlane.domain.model.NewMotorcycle
import it.marcocalbucci.pitlane.domain.model.SystemFolderNames
import java.time.Instant
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MotorcycleRepositoryTest {
    private lateinit var t: TestDatabase
    private lateinit var repo: SqlDelightMotorcycleRepository

    private val created = Instant.parse("2026-12-01T10:00:00Z")
    private val later = Instant.parse("2026-12-02T08:00:00.250Z")
    private val names = SystemFolderNames(maintenance = "Manutenzioni", rides = "Senza cartella")

    @Before
    fun setUp() {
        t = TestDatabase.create()
        repo = SqlDelightMotorcycleRepository(t.db, EmptyCoroutineContext)
    }

    @After
    fun tearDown() {
        t.close()
    }

    private fun newMotorcycle(
        id: String = "m1",
        name: String = "Aprilia RS 125",
        createdAt: Instant = created,
        usesHours: Boolean = true,
        folderNames: SystemFolderNames = names,
    ) = NewMotorcycle(
        id = id,
        details = MotorcycleDetails(
            name = name,
            brand = "Aprilia",
            model = null,
            plate = "AB123CD",
            year = 2002,
            usesHours = usesHours,
        ),
        maintenanceFolderId = "$id-fm",
        ridesFolderId = "$id-fr",
        folderNames = folderNames,
        createdAt = createdAt,
    )

    private fun count(sql: String): Long = t.scalar(sql) ?: -1L

    private suspend fun awaitSize(list: List<*>, size: Int) = withTimeout(5_000) {
        while (list.size < size) yield()
    }

    @Test
    fun createWritesTheMotorcycleAndItsTwoSystemFolders() = runBlocking {
        repo.createWithSystemFolders(newMotorcycle())

        val found = repo.find("m1")
        assertEquals("Aprilia RS 125", found?.name)
        assertEquals("Aprilia", found?.brand)
        assertNull(found?.model)
        assertEquals("AB123CD", found?.plate)
        assertEquals(2002, found?.year)
        assertEquals(true, found?.usesHours)

        assertEquals("2026-12-01T10:00:00.000Z", t.scalarText("SELECT created_at FROM motorcycle WHERE id = 'm1'"))
        assertEquals("2026-12-01T10:00:00.000Z", t.scalarText("SELECT updated_at FROM motorcycle WHERE id = 'm1'"))

        assertEquals("Manutenzioni", t.scalarText("SELECT name FROM folder WHERE id = 'm1-fm' AND is_system = 1 AND parent_id IS NULL"))
        assertEquals("m1", t.scalarText("SELECT motorcycle_id FROM folder WHERE id = 'm1-fm'"))
        assertEquals("Senza cartella", t.scalarText("SELECT name FROM ride_folder WHERE id = 'm1-fr' AND is_system = 1"))
        assertEquals("m1", t.scalarText("SELECT motorcycle_id FROM ride_folder WHERE id = 'm1-fr'"))
    }

    @Test
    fun createIsAtomicWhenASystemFolderIsRejected() = runBlocking {
        // A blank folder name violates a CHECK on the second insert: the motorcycle row must roll back.
        val failed = runCatching {
            repo.createWithSystemFolders(newMotorcycle(folderNames = SystemFolderNames("   ", "Senza cartella")))
        }.isFailure

        assertTrue(failed)
        assertEquals(0L, count("SELECT count(*) FROM motorcycle"))
        assertEquals(0L, count("SELECT count(*) FROM folder"))
        assertEquals(0L, count("SELECT count(*) FROM ride_folder"))
    }

    @Test
    fun eachMotorcycleGetsItsOwnSystemFolders() = runBlocking {
        repo.createWithSystemFolders(newMotorcycle(id = "m1"))
        repo.createWithSystemFolders(newMotorcycle(id = "m2"))

        assertEquals(2L, count("SELECT count(*) FROM folder WHERE is_system = 1"))
        assertEquals(2L, count("SELECT count(*) FROM ride_folder WHERE is_system = 1"))
    }

    @Test
    fun listIsOrderedByCreationThenIdAndFindIgnoresMissingOnes() = runBlocking {
        repo.createWithSystemFolders(newMotorcycle(id = "m-b", createdAt = created))
        repo.createWithSystemFolders(newMotorcycle(id = "m-a", createdAt = created))
        repo.createWithSystemFolders(newMotorcycle(id = "m-0", createdAt = created.minusSeconds(60)))

        assertEquals(listOf("m-0", "m-a", "m-b"), repo.listAll().map { it.id })
        assertNull(repo.find("nope"))
    }

    @Test
    fun updateChangesTheDetailsAndUpdatedAtButNotCreatedAt() = runBlocking {
        repo.createWithSystemFolders(newMotorcycle())

        repo.update(
            "m1",
            MotorcycleDetails(name = "Nuovo nome", brand = null, model = "RS", plate = null, year = null, usesHours = false),
            later,
        )

        val found = repo.find("m1")
        assertEquals("Nuovo nome", found?.name)
        assertNull(found?.brand)
        assertEquals("RS", found?.model)
        assertNull(found?.year)
        assertEquals(false, found?.usesHours)
        assertEquals("2026-12-01T10:00:00.000Z", t.scalarText("SELECT created_at FROM motorcycle WHERE id = 'm1'"))
        assertEquals("2026-12-02T08:00:00.250Z", t.scalarText("SELECT updated_at FROM motorcycle WHERE id = 'm1'"))
    }

    @Test
    fun softDeleteCascadeDeletesEveryChildOfTheMotorcycleAndNothingElse() = runBlocking {
        repo.createWithSystemFolders(newMotorcycle(id = "m1"))
        repo.createWithSystemFolders(newMotorcycle(id = "m2"))
        t.execAll(
            Fx.folder(),
            Fx.work(),
            Fx.attribute(),
            Fx.checklistItem(),
            Fx.section(),
            Fx.step(),
            Fx.attachment(),
            Fx.attachment(id = "'at2'", workId = "NULL", stepId = "'st1'", fileName = "'b.jpg'"),
            Fx.maintenance(),
            Fx.due(),
            Fx.history(),
            Fx.odometer(),
            Fx.rideFolder(),
            Fx.ride(),
            Fx.favorite(),
            Fx.odometer(id = "'o2'", motorcycleId = "'m2'"),
        )

        repo.softDeleteCascade("m1", later)

        val deletedAt = "2026-12-02T08:00:00.250Z"
        fun live(table: String, where: String = "1 = 1") =
            count("SELECT count(*) FROM $table WHERE deleted_at IS NULL AND $where")

        // Tables with a motorcycle column.
        assertEquals(0L, live("motorcycle", "id = 'm1'"))
        for (table in listOf("folder", "work", "attachment", "maintenance", "maintenance_history", "odometer_reading", "ride_folder", "ride")) {
            assertEquals("live rows left in $table", 0L, live(table, "motorcycle_id = 'm1'"))
        }
        // Tables reached through a parent.
        for (table in listOf("work_attribute", "work_checklist_item", "disassembly_section", "disassembly_step", "maintenance_due")) {
            assertEquals("live rows left in $table", 0L, live(table))
        }
        assertEquals(deletedAt, t.scalarText("SELECT deleted_at FROM motorcycle WHERE id = 'm1'"))
        assertEquals(deletedAt, t.scalarText("SELECT deleted_at FROM disassembly_step WHERE id = 'st1'"))
        assertEquals(deletedAt, t.scalarText("SELECT deleted_at FROM attachment WHERE id = 'at2'"))
        assertEquals(deletedAt, t.scalarText("SELECT deleted_at FROM maintenance_due WHERE id = 'd1'"))

        // The other motorcycle and the global favorite routes are untouched.
        assertEquals(1L, live("motorcycle", "id = 'm2'"))
        assertEquals(1L, live("folder", "motorcycle_id = 'm2'"))
        assertEquals(1L, live("ride_folder", "motorcycle_id = 'm2'"))
        assertEquals(1L, live("odometer_reading", "motorcycle_id = 'm2'"))
        assertEquals(1L, live("favorite_route"))

        assertNull(repo.find("m1"))
        assertEquals(listOf("m2"), repo.listAll().map { it.id })
    }

    @Test
    fun softDeleteCascadeDiscardsTheRecordingRideAndItsPointsOfThatMotorcycleOnly() = runBlocking {
        repo.createWithSystemFolders(newMotorcycle(id = "m1"))
        repo.createWithSystemFolders(newMotorcycle(id = "m2"))
        t.execAll(
            Fx.recordingRide(id = "'rec1'", motorcycleId = "'m1'", rideFolderId = "'m1-fr'"),
            Fx.ridePoint(rideId = "'rec1'", seq = "0"),
            Fx.ridePoint(rideId = "'rec1'", seq = "1"),
            Fx.ride(id = "'saved1'", motorcycleId = "'m1'", rideFolderId = "'m1-fr'"),
            Fx.ridePoint(rideId = "'saved1'", seq = "0"),
            Fx.ride(id = "'saved2'", motorcycleId = "'m2'", rideFolderId = "'m2-fr'"),
        )

        repo.softDeleteCascade("m1", later)

        assertEquals(0L, count("SELECT count(*) FROM ride WHERE id = 'rec1'"))
        assertEquals(0L, count("SELECT count(*) FROM ride_point WHERE ride_id = 'rec1'"))
        // The saved ride is deleted logically, with the same timestamp, and keeps its points.
        assertEquals("2026-12-02T08:00:00.250Z", t.scalarText("SELECT deleted_at FROM ride WHERE id = 'saved1'"))
        assertEquals(1L, count("SELECT count(*) FROM ride_point WHERE ride_id = 'saved1'"))
        assertEquals(1L, count("SELECT count(*) FROM ride WHERE id = 'saved2' AND deleted_at IS NULL"))
    }

    @Test
    fun softDeleteCascadeLeavesTheRecordingRideOfAnotherMotorcycle() = runBlocking {
        repo.createWithSystemFolders(newMotorcycle(id = "m1"))
        repo.createWithSystemFolders(newMotorcycle(id = "m2"))
        t.execAll(
            Fx.recordingRide(id = "'rec1'", motorcycleId = "'m1'", rideFolderId = "'m1-fr'"),
            Fx.ridePoint(rideId = "'rec1'", seq = "0"),
        )

        repo.softDeleteCascade("m2", later)

        assertEquals(1L, count("SELECT count(*) FROM ride WHERE id = 'rec1' AND status = 'recording'"))
        assertEquals(1L, count("SELECT count(*) FROM ride_point WHERE ride_id = 'rec1'"))
    }

    @Test
    fun softDeleteCascadeOnAnAlreadyDeletedOrMissingMotorcycleChangesNothing() = runBlocking {
        repo.createWithSystemFolders(newMotorcycle(id = "m1"))
        repo.softDeleteCascade("m1", later)

        repo.softDeleteCascade("m1", later.plusSeconds(3600))
        repo.softDeleteCascade("missing", later)

        assertEquals("2026-12-02T08:00:00.250Z", t.scalarText("SELECT deleted_at FROM motorcycle WHERE id = 'm1'"))
        assertEquals("2026-12-02T08:00:00.250Z", t.scalarText("SELECT deleted_at FROM folder WHERE id = 'm1-fm'"))
    }

    @Test
    fun observeAllEmitsAgainWhenAMotorcycleIsCreatedAndDeleted() = runBlocking {
        val emissions = mutableListOf<List<String>>()
        val job = launch(Dispatchers.Unconfined) {
            repo.observeAll().toList(emissions.let { sink -> MappingList(sink) })
        }
        awaitSize(emissions, 1)

        repo.createWithSystemFolders(newMotorcycle(id = "m1"))
        awaitSize(emissions, 2)

        repo.softDeleteCascade("m1", later)
        awaitSize(emissions, 3)
        job.cancel()

        assertEquals(listOf(emptyList(), listOf("m1"), emptyList()), emissions)
    }

    /** Collects the observed lists as lists of ids, so assertions stay short. */
    private class MappingList(
        private val sink: MutableList<List<String>>,
    ) : AbstractMutableList<List<it.marcocalbucci.pitlane.domain.model.Motorcycle>>() {
        private val raw = mutableListOf<List<it.marcocalbucci.pitlane.domain.model.Motorcycle>>()
        override val size: Int get() = raw.size
        override fun get(index: Int) = raw[index]
        override fun set(index: Int, element: List<it.marcocalbucci.pitlane.domain.model.Motorcycle>) = raw.set(index, element)
        override fun removeAt(index: Int) = raw.removeAt(index)
        override fun add(index: Int, element: List<it.marcocalbucci.pitlane.domain.model.Motorcycle>) {
            raw.add(index, element)
            sink.add(element.map { it.id })
        }
    }
}
