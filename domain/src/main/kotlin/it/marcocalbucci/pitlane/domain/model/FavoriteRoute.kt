package it.marcocalbucci.pitlane.domain.model

import java.time.Instant

/**
 * A live (not deleted) favorite route. Favorite routes are global: they belong to no motorcycle
 * and no folder. The `require` mirrors the CHECK of the schema.
 */
data class FavoriteRoute(
    val id: String,
    val name: String,
    val createdAt: Instant,
) {
    init {
        require(name.isNotBlank()) { "name is blank" }
    }
}
