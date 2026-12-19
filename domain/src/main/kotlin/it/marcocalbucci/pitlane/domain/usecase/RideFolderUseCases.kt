package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.RideFolder
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.repository.RideFolderRepository
import it.marcocalbucci.pitlane.domain.repository.RideRepository
import it.marcocalbucci.pitlane.domain.rules.RideFolderError
import it.marcocalbucci.pitlane.domain.rules.RideFolderValidator
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.service.IdGenerator
import it.marcocalbucci.pitlane.domain.service.TimeProvider
import kotlinx.coroutines.flow.first

sealed interface SaveRideFolderResult {
    data class Saved(val folder: RideFolder) : SaveRideFolderResult

    data class Invalid(val errors: List<RideFolderError>) : SaveRideFolderResult

    data object MotorcycleNotFound : SaveRideFolderResult

    data object RideFolderNotFound : SaveRideFolderResult

    /** The database refused the write because the situation changed meanwhile; nothing was written. */
    data object Rejected : SaveRideFolderResult
}

/** Creates a user ride folder (never the system one). Duplicate names are allowed. */
class CreateRideFolder(
    private val motorcycles: MotorcycleRepository,
    private val rideFolders: RideFolderRepository,
    private val ids: IdGenerator,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(motorcycleId: String, name: String): SaveRideFolderResult {
        if (motorcycles.find(motorcycleId) == null) return SaveRideFolderResult.MotorcycleNotFound
        val valid = when (val result = RideFolderValidator.validate(name)) {
            is Validation.Invalid -> return SaveRideFolderResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        val now = time.now()
        val folder = RideFolder(
            id = ids.newId(),
            motorcycleId = motorcycleId,
            name = valid,
            isSystem = false,
            createdAt = now,
        )
        return if (rideFolders.create(folder, now)) SaveRideFolderResult.Saved(folder) else SaveRideFolderResult.Rejected
    }
}

/**
 * Renames a ride folder. The system folder can be renamed too (confirmed decision D1); an
 * unchanged name writes nothing.
 */
class RenameRideFolder(
    private val rideFolders: RideFolderRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(rideFolderId: String, name: String): SaveRideFolderResult {
        val folder = rideFolders.find(rideFolderId) ?: return SaveRideFolderResult.RideFolderNotFound
        val valid = when (val result = RideFolderValidator.validate(name)) {
            is Validation.Invalid -> return SaveRideFolderResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        if (valid == folder.name) return SaveRideFolderResult.Saved(folder)
        return if (rideFolders.rename(rideFolderId, valid, time.now())) {
            SaveRideFolderResult.Saved(folder.copy(name = valid))
        } else {
            SaveRideFolderResult.Rejected
        }
    }
}

sealed interface DeleteRideFolderResult {
    data object Deleted : DeleteRideFolderResult

    data object RideFolderNotFound : DeleteRideFolderResult

    /** The system folder cannot be deleted. */
    data object NotAllowed : DeleteRideFolderResult

    /** Live saved rides found inside; [recording] tells whether the ride in progress is inside too. */
    data class NotEmpty(val savedRides: Int, val recording: Boolean) : DeleteRideFolderResult

    /** The database refused the write because the situation changed meanwhile; nothing was written. */
    data object Rejected : DeleteRideFolderResult
}

/**
 * Logically deletes an empty ride folder. Saved rides and the ride in `recording` both count as
 * content. The system folder is never deleted, even when empty.
 */
class DeleteRideFolder(
    private val rideFolders: RideFolderRepository,
    private val rides: RideRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(rideFolderId: String): DeleteRideFolderResult {
        val folder = rideFolders.find(rideFolderId) ?: return DeleteRideFolderResult.RideFolderNotFound
        if (folder.isSystem) return DeleteRideFolderResult.NotAllowed
        val savedRides = rides.observeSavedByFolder(rideFolderId).first().size
        val recording = rides.findRecording()?.rideFolderId == rideFolderId
        if (savedRides > 0 || recording) return DeleteRideFolderResult.NotEmpty(savedRides, recording)
        return if (rideFolders.softDeleteIfEmpty(rideFolderId, time.now())) {
            DeleteRideFolderResult.Deleted
        } else {
            DeleteRideFolderResult.Rejected
        }
    }
}
