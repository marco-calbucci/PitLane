package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.AttributeInput
import it.marcocalbucci.pitlane.domain.model.AttributeValue
import it.marcocalbucci.pitlane.domain.model.WorkInput
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkValidatorTest {
    private fun input(
        title: String = "Cambio olio",
        notes: String? = null,
        kmM: Long? = 5_000_000L,
        hoursS: Long? = null,
        workDate: LocalDate? = null,
        attributes: List<AttributeInput> = emptyList(),
    ) = WorkInput(title, notes, WorkStatus.Todo, kmM, hoursS, workDate, attributes)

    private fun attribute(
        name: String = "Olio",
        value: AttributeValue? = AttributeValue.TextValue("Castrol 10W-40"),
        unit: String? = null,
    ) = AttributeInput(name = name, value = value, unit = unit)

    private fun errorsOf(workInput: WorkInput, usesHours: Boolean = true): List<WorkError> {
        val result = WorkValidator.validate(workInput, usesHours)
        assertTrue("expected invalid but was $result", result is Validation.Invalid)
        return (result as Validation.Invalid).errors
    }

    private fun codesOf(workInput: WorkInput, usesHours: Boolean = true): List<WorkErrorCode> =
        errorsOf(workInput, usesHours).map { it.code }

    // --- Work fields ---

    @Test
    fun aValidInputIsNormalized() {
        val result = WorkValidator.validate(
            input(
                title = "  Cambio olio ",
                notes = "   ",
                attributes = listOf(
                    attribute(name = " Olio ", value = AttributeValue.TextValue("  Castrol "), unit = "  "),
                ),
            ),
            usesHours = false,
        )

        val valid = (result as Validation.Valid).value
        assertEquals("Cambio olio", valid.title)
        assertEquals(null, valid.notes)
        assertEquals("Olio", valid.attributes.single().name)
        assertEquals(AttributeValue.TextValue("Castrol"), valid.attributes.single().value)
        assertEquals(null, valid.attributes.single().unit)
    }

    @Test
    fun notesAreTrimmedAndHaveNoLimit() {
        val result = WorkValidator.validate(input(notes = "  " + "x".repeat(5_000) + " "), usesHours = false)
        assertEquals("x".repeat(5_000), (result as Validation.Valid).value.notes)
    }

    @Test
    fun theTitleIsMandatoryAndLimitedTo80Characters() {
        assertEquals(listOf(WorkErrorCode.TitleEmpty), codesOf(input(title = "   ")))
        assertEquals(listOf(WorkErrorCode.TitleTooLong), codesOf(input(title = "x".repeat(81))))
        assertTrue(WorkValidator.validate(input(title = "x".repeat(80)), true) is Validation.Valid)
    }

    @Test
    fun kmAreMandatoryNotNegativeAndLimited() {
        assertEquals(listOf(WorkErrorCode.KmMissing), codesOf(input(kmM = null)))
        assertEquals(listOf(WorkErrorCode.KmNegative), codesOf(input(kmM = -1L)))
        assertEquals(listOf(WorkErrorCode.KmTooHigh), codesOf(input(kmM = ReadingLimits.MAX_KM_M + 1)))
        assertTrue(WorkValidator.validate(input(kmM = 0L), true) is Validation.Valid)
        assertTrue(WorkValidator.validate(input(kmM = ReadingLimits.MAX_KM_M), true) is Validation.Valid)
    }

    @Test
    fun hoursAreAllowedOnlyWhenTheMotorcycleUsesThem() {
        assertEquals(listOf(WorkErrorCode.HoursNotAllowed), codesOf(input(hoursS = 3_600L), usesHours = false))
        assertTrue(WorkValidator.validate(input(hoursS = 3_600L), usesHours = true) is Validation.Valid)
        assertTrue(WorkValidator.validate(input(hoursS = null), usesHours = false) is Validation.Valid)
    }

    @Test
    fun hoursAreNotNegativeAndLimited() {
        assertEquals(listOf(WorkErrorCode.HoursNegative), codesOf(input(hoursS = -1L)))
        assertEquals(listOf(WorkErrorCode.HoursTooHigh), codesOf(input(hoursS = ReadingLimits.MAX_HOURS_S + 1)))
    }

    @Test
    fun theDateIsOptionalMayBeInTheFutureButMustBeInRange() {
        assertTrue(WorkValidator.validate(input(workDate = null), true) is Validation.Valid)
        assertTrue(WorkValidator.validate(input(workDate = LocalDate.of(2099, 1, 1)), true) is Validation.Valid)
        assertEquals(
            listOf(WorkErrorCode.DateOutOfRange),
            codesOf(input(workDate = LocalDate.of(0, 1, 1))),
        )
    }

    // --- Attributes ---

    @Test
    fun anAttributeNameIsMandatoryAndLimitedTo40Characters() {
        assertEquals(
            listOf(WorkError(WorkErrorCode.AttributeNameEmpty, 0)),
            errorsOf(input(attributes = listOf(attribute(name = "  ")))),
        )
        assertEquals(
            listOf(WorkError(WorkErrorCode.AttributeNameTooLong, 0)),
            errorsOf(input(attributes = listOf(attribute(name = "x".repeat(41))))),
        )
        assertTrue(
            WorkValidator.validate(input(attributes = listOf(attribute(name = "x".repeat(40)))), true)
                is Validation.Valid,
        )
    }

    @Test
    fun kmAndHoursAreReservedNamesIgnoringCaseAndSpaces() {
        for (name in listOf("km", "KM", " Ore ", "ore")) {
            assertEquals(
                "name=$name",
                listOf(WorkError(WorkErrorCode.AttributeNameReserved, 0)),
                errorsOf(input(attributes = listOf(attribute(name = name)))),
            )
        }
        assertTrue(
            WorkValidator.validate(input(attributes = listOf(attribute(name = "Km percorsi"))), true)
                is Validation.Valid,
        )
    }

    @Test
    fun anAttributeNeedsAValue() {
        assertEquals(
            listOf(WorkError(WorkErrorCode.AttributeValueMissing, 0)),
            errorsOf(input(attributes = listOf(attribute(value = null)))),
        )
    }

    @Test
    fun aTextValueIsNotBlankAndLimitedTo500Characters() {
        assertEquals(
            listOf(WorkError(WorkErrorCode.AttributeTextEmpty, 0)),
            errorsOf(input(attributes = listOf(attribute(value = AttributeValue.TextValue("   "))))),
        )
        assertEquals(
            listOf(WorkError(WorkErrorCode.AttributeTextTooLong, 0)),
            errorsOf(input(attributes = listOf(attribute(value = AttributeValue.TextValue("x".repeat(501)))))),
        )
        assertTrue(
            WorkValidator.validate(
                input(attributes = listOf(attribute(value = AttributeValue.TextValue("x".repeat(500))))),
                true,
            ) is Validation.Valid,
        )
    }

    @Test
    fun aNumberValueMustBeFinite() {
        for (bad in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertEquals(
                listOf(WorkError(WorkErrorCode.AttributeNumberNotFinite, 0)),
                errorsOf(input(attributes = listOf(attribute(value = AttributeValue.NumberValue(bad))))),
            )
        }
        assertTrue(
            WorkValidator.validate(
                input(attributes = listOf(attribute(value = AttributeValue.NumberValue(-3.5)))),
                true,
            ) is Validation.Valid,
        )
    }

    @Test
    fun aDateValueMustBeInRange() {
        assertEquals(
            listOf(WorkError(WorkErrorCode.AttributeDateOutOfRange, 0)),
            errorsOf(
                input(attributes = listOf(attribute(value = AttributeValue.DateValue(LocalDate.of(0, 1, 1))))),
            ),
        )
    }

    @Test
    fun aUnitIsLimitedTo20Characters() {
        assertEquals(
            listOf(WorkError(WorkErrorCode.AttributeUnitTooLong, 0)),
            errorsOf(input(attributes = listOf(attribute(unit = "x".repeat(21))))),
        )
        assertTrue(
            WorkValidator.validate(input(attributes = listOf(attribute(unit = "x".repeat(20)))), true)
                is Validation.Valid,
        )
    }

    @Test
    fun errorsPointAtTheAttributeThatCausedThem() {
        val errors = errorsOf(
            input(
                title = "",
                attributes = listOf(
                    attribute(),
                    attribute(name = "km"),
                    attribute(value = null),
                ),
            ),
        )

        assertEquals(
            listOf(
                WorkError(WorkErrorCode.TitleEmpty),
                WorkError(WorkErrorCode.AttributeNameReserved, 1),
                WorkError(WorkErrorCode.AttributeValueMissing, 2),
            ),
            errors,
        )
    }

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
