package it.marcocalbucci.pitlane.domain.model

import java.time.Instant
import java.util.Locale

/**
 * A live (not deleted) folder of the works tree of one motorcycle. A null [parentId] means root.
 * [isSystem] marks the fixed "Manutenzioni" folder. The `require`s mirror the CHECKs of the schema.
 */
data class Folder(
    val id: String,
    val motorcycleId: String,
    val parentId: String?,
    val name: String,
    val isSystem: Boolean,
    val createdAt: Instant,
) {
    init {
        require(name.isNotBlank()) { "name is blank" }
        require(!isSystem || parentId == null) { "a system folder stays in the root" }
    }

    companion object {
        /** System folder first, then by name ignoring case, then by id. */
        val Order: Comparator<Folder> =
            compareByDescending<Folder> { it.isSystem }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.id }
    }
}
