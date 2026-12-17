package it.marcocalbucci.pitlane.domain.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTextTest {
    @Test
    fun normalizeIgnoresLetterCase() {
        assertEquals("catena e pignone", SearchText.normalize("CaTeNa E PIGNONE"))
    }

    @Test
    fun normalizeRemovesAccents() {
        assertEquals("perche", SearchText.normalize("Perché"))
        assertEquals("a e i o u", SearchText.normalize("à è ì ò ù"))
        assertEquals("e", SearchText.normalize("E\u0301"))
    }

    @Test
    fun normalizeKeepsLettersWithoutAccents() {
        assertEquals("cilindro 125", SearchText.normalize("Cilindro 125"))
    }

    @Test
    fun tokensSplitOnAnySpaceAndDropBlanks() {
        assertEquals(listOf("cilindro", "testa"), SearchText.tokens("  Cilindro \t  TESTA \n"))
    }

    @Test
    fun tokensRemoveDuplicatesAndAccents() {
        assertEquals(listOf("perche", "candela"), SearchText.tokens("perché PERCHE candela"))
    }

    @Test
    fun aBlankQueryHasNoTokens() {
        assertTrue(SearchText.tokens("").isEmpty())
        assertTrue(SearchText.tokens("   \n ").isEmpty())
    }
}
