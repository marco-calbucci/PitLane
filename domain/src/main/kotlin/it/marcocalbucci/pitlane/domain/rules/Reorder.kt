package it.marcocalbucci.pitlane.domain.rules

import java.util.Collections

enum class MoveDirection { Up, Down }

/** Up / down moves for ordered lists (checklist, sections, steps). The new position is the index. */
object Reorder {
    /**
     * The list with the element at [index] swapped with its neighbour, or null when the move is not
     * possible (first up, last down, index out of range). The input list is not modified.
     */
    fun <T> move(list: List<T>, index: Int, direction: MoveDirection): List<T>? {
        if (index !in list.indices) return null
        val target = when (direction) {
            MoveDirection.Up -> index - 1
            MoveDirection.Down -> index + 1
        }
        if (target !in list.indices) return null
        val result = list.toMutableList()
        Collections.swap(result, index, target)
        return result
    }
}
