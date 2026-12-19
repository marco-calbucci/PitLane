package it.marcocalbucci.pitlane.domain.model

import java.time.Instant
import java.util.Locale

/**
 * A live (not deleted) folder of the rides of one motorcycle. Ride folders are flat: no parent.
 * [isSystem] marks the fixed "no folder" folder that collects the rides without a chosen folder.
 * The `require` mirrors the CHECK of the schema.
 */
data class RideFolder(
    val id: String,
    val motorcycleId: String,
    val name: String,
    val isSystem: Boolean,
    val createdAt: Instant,
) {
    init {
        require(name.isNotBlank()) { "name is blank" }
    }

    companion object {
        /** System folder first, then by name ignoring case, then by id. */
        val Order: Comparator<RideFolder> =
            compareByDescending<RideFolder> { it.isSystem }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.id }
    }
}
