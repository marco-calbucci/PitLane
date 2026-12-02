package it.marcocalbucci.pitlane.domain.model

import java.time.Instant

/** A live (not deleted) motorcycle. Optional registry fields are null when not provided. */
data class Motorcycle(
    val id: String,
    val name: String,
    val brand: String?,
    val model: String?,
    val plate: String?,
    val year: Int?,
    val usesHours: Boolean,
)

/** Editable fields of a motorcycle. Used as form input and, once validated, as normalized data. */
data class MotorcycleDetails(
    val name: String,
    val brand: String? = null,
    val model: String? = null,
    val plate: String? = null,
    val year: Int? = null,
    val usesHours: Boolean,
)

/**
 * Names of the two system folders created with every motorcycle.
 * They come from the app layer (string resources): no user-facing text lives in the domain.
 */
data class SystemFolderNames(
    val maintenance: String,
    val rides: String,
)

/**
 * Everything the repository needs to create a motorcycle together with its two system folders
 * (`folder` "Manutenzioni" and `ride_folder` "Senza cartella", both `is_system = 1`)
 * in a single transaction. Ids and time are decided by the domain.
 */
data class NewMotorcycle(
    val id: String,
    val details: MotorcycleDetails,
    val maintenanceFolderId: String,
    val ridesFolderId: String,
    val folderNames: SystemFolderNames,
    val createdAt: Instant,
)
