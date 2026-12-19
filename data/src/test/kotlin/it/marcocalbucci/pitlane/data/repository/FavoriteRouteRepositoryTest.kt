package it.marcocalbucci.pitlane.data.repository

import it.marcocalbucci.pitlane.data.db.Fx
import it.marcocalbucci.pitlane.data.db.TestDatabase
import it.marcocalbucci.pitlane.domain.model.FavoriteRoute
import java.time.Instant
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FavoriteRouteRepositoryTest {
    private lateinit var t: TestDatabase
    private lateinit var repo: SqlDelightFavoriteRouteRepository

    private val created = Instant.parse("2026-12-01T10:00:00Z")
    private val now = Instant.parse("2026-12-02T08:00:00.250Z")

    @Before
    fun setUp() {
        t = TestDatabase.create()
        t.seedBase()
        repo = SqlDelightFavoriteRouteRepository(t.db, EmptyCoroutineContext)
    }

    @After
    fun tearDown() {
        t.close()
    }

    private fun favorite(id: String, name: String = "Preferito $id") = FavoriteRoute(id, name, created)

    private fun count(sql: String): Long = t.scalar(sql) ?: -1L

    @Test
    fun createFromRideInsertsTheFavoriteAndAssignsTheRide() {
        runBlocking {
            t.exec(Fx.ride())

            assertTrue(repo.createFromRide(favorite("fav1"), "r1", now))

            assertEquals("Preferito fav1", repo.find("fav1")?.name)
            assertEquals("fav1", t.scalarText("SELECT favorite_route_id FROM ride WHERE id = 'r1'"))
            assertEquals("2026-12-01T10:00:00.000Z", t.scalarText("SELECT created_at FROM favorite_route WHERE id = 'fav1'"))
            assertEquals("2026-12-02T08:00:00.250Z", t.scalarText("SELECT updated_at FROM ride WHERE id = 'r1'"))
        }
    }

    @Test
    fun createFromRideReplacesThePreviousFavoriteWhichStaysLive() {
        runBlocking {
            t.execAll(Fx.favorite(id = "'old'"), Fx.ride(favoriteRouteId = "'old'"))

            assertTrue(repo.createFromRide(favorite("new"), "r1", now))

            assertEquals("new", t.scalarText("SELECT favorite_route_id FROM ride WHERE id = 'r1'"))
            assertEquals("Giro del mare", repo.find("old")?.name)
        }
    }

    @Test
    fun createFromRideWritesNothingForMissingRecordingOrDeletedRides() {
        runBlocking {
            t.execAll(Fx.recordingRide(id = "'live'"), Fx.ride(id = "'gone'", deletedAt = Fx.TS))

            assertFalse(repo.createFromRide(favorite("a"), "live", now))
            assertFalse(repo.createFromRide(favorite("b"), "gone", now))
            assertFalse(repo.createFromRide(favorite("c"), "nope", now))

            assertEquals(0L, count("SELECT count(*) FROM favorite_route"))
        }
    }

    @Test
    fun createFromRideIsAtomicWhenTheInsertFails() {
        runBlocking {
            t.execAll(Fx.ride(), Fx.favorite(id = "'dup'"))

            val failed = runCatching { repo.createFromRide(favorite("dup"), "r1", now) }.isFailure

            assertTrue(failed)
            assertNull(t.scalarText("SELECT favorite_route_id FROM ride WHERE id = 'r1'"))
        }
    }

    @Test
    fun renameChangesTheNameOfALiveFavoriteOnly() {
        runBlocking {
            t.exec(Fx.favorite())

            assertTrue(repo.rename("fav1", "Costiera", now))
            assertEquals("Costiera", repo.find("fav1")?.name)
            assertEquals("2026-12-02T08:00:00.250Z", t.scalarText("SELECT updated_at FROM favorite_route WHERE id = 'fav1'"))

            assertFalse(repo.rename("nope", "x", now))
            t.exec("UPDATE favorite_route SET deleted_at = ${Fx.TS} WHERE id = 'fav1'")
            assertFalse(repo.rename("fav1", "y", now))
        }
    }

    @Test
    fun softDeleteKeepsTheRidesAndRemovesTheirAssignment() {
        runBlocking {
            t.execAll(
                Fx.favorite(),
                Fx.ride(id = "'r1'", favoriteRouteId = "'fav1'"),
                Fx.ride(id = "'r2'", favoriteRouteId = "'fav1'"),
                Fx.ride(id = "'r3'"),
            )

            assertTrue(repo.softDelete("fav1", now))

            assertNull(repo.find("fav1"))
            assertEquals("2026-12-02T08:00:00.250Z", t.scalarText("SELECT deleted_at FROM favorite_route WHERE id = 'fav1'"))
            assertEquals(3L, count("SELECT count(*) FROM ride WHERE deleted_at IS NULL"))
            assertEquals(0L, count("SELECT count(*) FROM ride WHERE favorite_route_id IS NOT NULL"))
            assertEquals("2026-12-02T08:00:00.250Z", t.scalarText("SELECT updated_at FROM ride WHERE id = 'r1'"))
            assertEquals(Fx.TS.trim('\''), t.scalarText("SELECT updated_at FROM ride WHERE id = 'r3'"))
            assertFalse(repo.softDelete("fav1", now))
            assertFalse(repo.softDelete("nope", now))
        }
    }

    @Test
    fun observeAllListsLiveFavoritesByName() {
        runBlocking {
            t.execAll(
                Fx.favorite(id = "'b'", name = "'Beta'"),
                Fx.favorite(id = "'a'", name = "'alfa'"),
                Fx.favorite(id = "'c'", name = "'Gamma'"),
            )
            t.exec("UPDATE favorite_route SET deleted_at = ${Fx.TS} WHERE id = 'c'")

            assertEquals(listOf("a", "b"), repo.observeAll().first().map { it.id })
        }
    }
}
