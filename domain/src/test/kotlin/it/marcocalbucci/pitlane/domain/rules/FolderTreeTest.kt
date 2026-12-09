package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.fakes.testFolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderTreeTest {
    // sys (system) | a > a1 > a2 | b
    private val sys = testFolder("sys", name = "Manutenzioni", isSystem = true)
    private val a = testFolder("a", name = "Telaio")
    private val a1 = testFolder("a1", parentId = "a", name = "Forcella")
    private val a2 = testFolder("a2", parentId = "a1", name = "Steli")
    private val b = testFolder("b", name = "motore")
    private val tree = FolderTree(listOf(b, a2, sys, a, a1))

    @Test
    fun childrenPutTheSystemFolderFirstThenSortByNameIgnoringCase() {
        // "motore" (b) sorts before "Telaio" (a) once the case is ignored.
        assertEquals(listOf("sys", "b", "a"), tree.children(null).map { it.id })
    }

    @Test
    fun childrenOfAFolderAreItsDirectSubfolders() {
        assertEquals(listOf("a1"), tree.children("a").map { it.id })
        assertEquals(emptyList<String>(), tree.children("a2").map { it.id })
    }

    @Test
    fun pathGoesFromTheRootToTheFolder() {
        assertEquals(listOf("a", "a1", "a2"), tree.path("a2").map { it.id })
        assertEquals(listOf("sys"), tree.path("sys").map { it.id })
    }

    @Test
    fun pathOfAnUnknownFolderIsEmpty() {
        assertTrue(tree.path("missing").isEmpty())
    }

    @Test
    fun descendantsExcludeTheFolderItself() {
        assertEquals(setOf("a1", "a2"), tree.descendantIds("a"))
        assertTrue(tree.descendantIds("b").isEmpty())
    }

    @Test
    fun movingInsideItselfOrADescendantCreatesACycle() {
        assertTrue(tree.createsCycle("a", "a"))
        assertTrue(tree.createsCycle("a", "a2"))
        assertFalse(tree.createsCycle("a2", "a"))
        assertFalse(tree.createsCycle("a", "b"))
    }

    @Test
    fun aCycleAlreadyInTheDataNeverLoops() {
        val x = testFolder("x", parentId = "y")
        val y = testFolder("y", parentId = "x")
        val broken = FolderTree(listOf(x, y))

        assertEquals(listOf("y", "x"), broken.path("x").map { it.id })
        assertEquals(setOf("y"), broken.descendantIds("x"))
        assertTrue(broken.createsCycle("x", "y"))
    }

    @Test
    fun aFolderWhoseParentIsMissingStopsThePath() {
        val orphan = FolderTree(listOf(testFolder("o", parentId = "gone")))
        assertEquals(listOf("o"), orphan.path("o").map { it.id })
    }

    @Test
    fun destinationRulesAcceptOnlyAnotherFolderOfTheSameMotorcycle() {
        assertNull(FolderRules.destinationError("moto-1", a))
        assertEquals(DestinationError.NotFound, FolderRules.destinationError("moto-1", null))
        assertEquals(
            DestinationError.OtherMotorcycle,
            FolderRules.destinationError("moto-2", a),
        )
        assertEquals(DestinationError.SystemFolder, FolderRules.destinationError("moto-1", sys))
    }
}
