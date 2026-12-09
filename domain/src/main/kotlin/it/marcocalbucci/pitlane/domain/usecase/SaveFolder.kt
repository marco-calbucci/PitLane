package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.repository.FolderRepository
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.rules.DestinationError
import it.marcocalbucci.pitlane.domain.rules.FolderError
import it.marcocalbucci.pitlane.domain.rules.FolderRules
import it.marcocalbucci.pitlane.domain.rules.FolderValidator
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.service.IdGenerator
import it.marcocalbucci.pitlane.domain.service.TimeProvider

sealed interface SaveFolderResult {
    data class Saved(val folder: Folder) : SaveFolderResult

    data class Invalid(val errors: List<FolderError>) : SaveFolderResult

    data object MotorcycleNotFound : SaveFolderResult

    data object FolderNotFound : SaveFolderResult

    /** The parent is missing, belongs to another motorcycle or is the system folder. */
    data class InvalidParent(val reason: DestinationError) : SaveFolderResult

    /** The system folder cannot be renamed. */
    data object NotAllowed : SaveFolderResult

    /** The database refused the write because the situation changed meanwhile; nothing was written. */
    data object Rejected : SaveFolderResult
}

/** Creates a folder in the root (null [parentId]) or inside another folder, except the system one. */
class CreateFolder(
    private val motorcycles: MotorcycleRepository,
    private val folders: FolderRepository,
    private val ids: IdGenerator,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(motorcycleId: String, parentId: String?, name: String): SaveFolderResult {
        if (motorcycles.find(motorcycleId) == null) return SaveFolderResult.MotorcycleNotFound
        val valid = when (val result = FolderValidator.validate(name)) {
            is Validation.Invalid -> return SaveFolderResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        if (parentId != null) {
            FolderRules.destinationError(motorcycleId, folders.find(parentId))?.let {
                return SaveFolderResult.InvalidParent(it)
            }
        }
        val now = time.now()
        val folder = Folder(
            id = ids.newId(),
            motorcycleId = motorcycleId,
            parentId = parentId,
            name = valid,
            isSystem = false,
            createdAt = now,
        )
        return if (folders.create(folder, now)) SaveFolderResult.Saved(folder) else SaveFolderResult.Rejected
    }
}

/** Renames a folder. The system folder cannot be renamed; an unchanged name writes nothing. */
class RenameFolder(
    private val folders: FolderRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(folderId: String, name: String): SaveFolderResult {
        val folder = folders.find(folderId) ?: return SaveFolderResult.FolderNotFound
        if (folder.isSystem) return SaveFolderResult.NotAllowed
        val valid = when (val result = FolderValidator.validate(name)) {
            is Validation.Invalid -> return SaveFolderResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        if (valid == folder.name) return SaveFolderResult.Saved(folder)
        return if (folders.rename(folderId, valid, time.now())) {
            SaveFolderResult.Saved(folder.copy(name = valid))
        } else {
            SaveFolderResult.FolderNotFound
        }
    }
}
