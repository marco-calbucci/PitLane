package it.marcocalbucci.pitlane.domain.repository

import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.model.MotorcycleDetails
import it.marcocalbucci.pitlane.domain.model.NewMotorcycle
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/** Persistence port for motorcycles. Lists contain only live rows, ordered by creation (then id). */
interface MotorcycleRepository {
    fun observeAll(): Flow<List<Motorcycle>>

    suspend fun listAll(): List<Motorcycle>

    /** Returns null if the motorcycle does not exist or is logically deleted. */
    suspend fun find(id: String): Motorcycle?

    /**
     * Creates the motorcycle, its `folder` "Manutenzioni" and its `ride_folder` "Senza cartella"
     * (both `is_system = 1`) in one transaction: on any error nothing is written.
     */
    suspend fun createWithSystemFolders(newMotorcycle: NewMotorcycle)

    suspend fun update(id: String, details: MotorcycleDetails, now: Instant)

    /**
     * Logical deletion of the motorcycle and of all its children in one transaction
     * (folders, works and their children, maintenance and its children, readings, ride folders, rides).
     * Global `favorite_route` rows are not touched.
     */
    suspend fun softDeleteCascade(id: String, now: Instant)
}
