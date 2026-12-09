package it.marcocalbucci.pitlane.domain.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReorderTest {
    private val list = listOf("a", "b", "c")

    @Test
    fun anElementInTheMiddleMovesUpAndDown() {
        assertEquals(listOf("b", "a", "c"), Reorder.move(list, 1, MoveDirection.Up))
        assertEquals(listOf("a", "c", "b"), Reorder.move(list, 1, MoveDirection.Down))
    }

    @Test
    fun theFirstAndLastElementsMoveInward() {
        assertEquals(listOf("b", "a", "c"), Reorder.move(list, 0, MoveDirection.Down))
        assertEquals(listOf("a", "c", "b"), Reorder.move(list, 2, MoveDirection.Up))
    }

    @Test
    fun movesPastTheEdgesAreNotPossible() {
        assertNull(Reorder.move(list, 0, MoveDirection.Up))
        assertNull(Reorder.move(list, 2, MoveDirection.Down))
    }

    @Test
    fun anIndexOutOfRangeIsNotPossible() {
        assertNull(Reorder.move(list, -1, MoveDirection.Down))
        assertNull(Reorder.move(list, 3, MoveDirection.Up))
        assertNull(Reorder.move(emptyList<String>(), 0, MoveDirection.Up))
    }

    @Test
    fun aSingleElementNeverMoves() {
        assertNull(Reorder.move(listOf("a"), 0, MoveDirection.Up))
        assertNull(Reorder.move(listOf("a"), 0, MoveDirection.Down))
    }

    @Test
    fun theInputListIsNotModified() {
        val input = mutableListOf("a", "b", "c")
        Reorder.move(input, 1, MoveDirection.Up)
        assertEquals(listOf("a", "b", "c"), input)
    }
}
