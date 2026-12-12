package it.marcocalbucci.pitlane.data.repository

/** A live row of an ordered list with the position it has now. */
internal data class PositionedId(val id: String, val position: Int)

/**
 * Compaction after a deletion: [rows] are the remaining live rows ordered by `position, id`. Calls
 * [move] only for the rows whose position is not their index, so rows that keep their position
 * keep their `updated_at`.
 */
internal inline fun compactPositions(rows: List<PositionedId>, move: (id: String, position: Int) -> Unit) {
    rows.forEachIndexed { index, row -> if (row.position != index) move(row.id, index) }
}

/**
 * Reordering: false, writing nothing, unless [orderedIds] is exactly the set of ids of [rows], each
 * once. Otherwise calls [move] only for the rows whose position changes.
 */
internal inline fun applyOrder(
    rows: List<PositionedId>,
    orderedIds: List<String>,
    move: (id: String, position: Int) -> Unit,
): Boolean {
    if (orderedIds.size != rows.size || orderedIds.toSet() != rows.map { it.id }.toSet()) return false
    val current = rows.associate { it.id to it.position }
    orderedIds.forEachIndexed { index, id -> if (current.getValue(id) != index) move(id, index) }
    return true
}
