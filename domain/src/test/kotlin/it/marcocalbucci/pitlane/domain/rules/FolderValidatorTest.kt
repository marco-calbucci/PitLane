package it.marcocalbucci.pitlane.domain.rules

import org.junit.Assert.assertEquals
import org.junit.Test

class FolderValidatorTest {
    @Test
    fun folderNamesAreTrimmedMandatoryAndLimitedTo80Characters() {
        assertEquals(Validation.Valid("Telaio"), FolderValidator.validate("  Telaio "))
        assertEquals(Validation.Invalid(listOf(FolderError.NameEmpty)), FolderValidator.validate("   "))
        assertEquals(
            Validation.Invalid(listOf(FolderError.NameTooLong)),
            FolderValidator.validate("x".repeat(81)),
        )
        assertEquals(Validation.Valid("x".repeat(80)), FolderValidator.validate("x".repeat(80)))
    }
}
