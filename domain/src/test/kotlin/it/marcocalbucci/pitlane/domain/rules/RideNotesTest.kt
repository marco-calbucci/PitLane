package it.marcocalbucci.pitlane.domain.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RideNotesTest {
    @Test
    fun nullEmptyAndBlankNotesBecomeNull() {
        assertNull(RideNotes.normalize(null))
        assertNull(RideNotes.normalize(""))
        assertNull(RideNotes.normalize("   "))
        assertNull(RideNotes.normalize(" \n\t \n "))
    }

    @Test
    fun notesAreTrimmed() {
        assertEquals("Strada chiusa a Verucchio", RideNotes.normalize("  Strada chiusa a Verucchio \n"))
    }

    @Test
    fun innerLineBreaksAreKept() {
        assertEquals("Riga 1\nRiga 2\n\nRiga 4", RideNotes.normalize("\n Riga 1\nRiga 2\n\nRiga 4 \n"))
    }
}
