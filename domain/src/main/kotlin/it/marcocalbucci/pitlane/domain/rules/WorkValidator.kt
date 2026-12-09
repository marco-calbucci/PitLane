package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.AttributeInput
import it.marcocalbucci.pitlane.domain.model.AttributeValue
import it.marcocalbucci.pitlane.domain.model.WorkAttribute
import it.marcocalbucci.pitlane.domain.model.WorkInput

enum class WorkErrorCode {
    TitleEmpty,
    TitleTooLong,
    KmMissing,
    KmNegative,
    KmTooHigh,
    HoursNotAllowed,
    HoursNegative,
    HoursTooHigh,
    DateOutOfRange,
    AttributeNameEmpty,
    AttributeNameTooLong,
    AttributeNameReserved,
    AttributeValueMissing,
    AttributeTextEmpty,
    AttributeTextTooLong,
    AttributeNumberNotFinite,
    AttributeDateOutOfRange,
    AttributeUnitTooLong,
}

/** [attributeIndex] is the attribute the error refers to, null for the fields of the work. */
data class WorkError(val code: WorkErrorCode, val attributeIndex: Int? = null)

object WorkValidator {
    const val TITLE_MAX_LENGTH = 80
    const val ATTRIBUTE_NAME_MAX_LENGTH = 40
    const val ATTRIBUTE_TEXT_MAX_LENGTH = 500
    const val ATTRIBUTE_UNIT_MAX_LENGTH = 20

    /**
     * Normalizes (trimmed text, blank notes and units = null) and checks the input. Km are
     * mandatory; hours are optional and allowed only when the motorcycle uses them; the work date
     * is optional and may be in the future (planned work). Notes have no limit.
     */
    fun validate(input: WorkInput, usesHours: Boolean): Validation<WorkInput, WorkError> {
        val normalized = input.copy(
            title = input.title.trim(),
            notes = input.notes?.trim()?.takeIf { it.isNotEmpty() },
            attributes = input.attributes.map(::normalize),
        )
        val errors = buildList {
            if (normalized.title.isEmpty()) {
                add(WorkError(WorkErrorCode.TitleEmpty))
            } else if (normalized.title.length > TITLE_MAX_LENGTH) {
                add(WorkError(WorkErrorCode.TitleTooLong))
            }
            val km = normalized.kmM
            if (km == null) {
                add(WorkError(WorkErrorCode.KmMissing))
            } else if (km < 0) {
                add(WorkError(WorkErrorCode.KmNegative))
            } else if (km > ReadingLimits.MAX_KM_M) {
                add(WorkError(WorkErrorCode.KmTooHigh))
            }
            val hours = normalized.hoursS
            if (hours != null) {
                if (!usesHours) {
                    add(WorkError(WorkErrorCode.HoursNotAllowed))
                } else if (hours < 0) {
                    add(WorkError(WorkErrorCode.HoursNegative))
                } else if (hours > ReadingLimits.MAX_HOURS_S) {
                    add(WorkError(WorkErrorCode.HoursTooHigh))
                }
            }
            val date = normalized.workDate
            if (date != null && date.year !in 1..9999) add(WorkError(WorkErrorCode.DateOutOfRange))
            normalized.attributes.forEachIndexed { index, attribute ->
                checkAttribute(attribute).forEach { add(WorkError(it, index)) }
            }
        }
        return if (errors.isEmpty()) Validation.Valid(normalized) else Validation.Invalid(errors)
    }

    private fun normalize(attribute: AttributeInput): AttributeInput {
        val value = attribute.value
        return attribute.copy(
            name = attribute.name.trim(),
            value = if (value is AttributeValue.TextValue) AttributeValue.TextValue(value.text.trim()) else value,
            unit = attribute.unit?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    private fun checkAttribute(attribute: AttributeInput): List<WorkErrorCode> = buildList {
        if (attribute.name.isEmpty()) {
            add(WorkErrorCode.AttributeNameEmpty)
        } else if (attribute.name.length > ATTRIBUTE_NAME_MAX_LENGTH) {
            add(WorkErrorCode.AttributeNameTooLong)
        } else if (WorkAttribute.isReservedName(attribute.name)) {
            add(WorkErrorCode.AttributeNameReserved)
        }
        when (val value = attribute.value) {
            null -> add(WorkErrorCode.AttributeValueMissing)
            is AttributeValue.TextValue ->
                if (value.text.isEmpty()) {
                    add(WorkErrorCode.AttributeTextEmpty)
                } else if (value.text.length > ATTRIBUTE_TEXT_MAX_LENGTH) {
                    add(WorkErrorCode.AttributeTextTooLong)
                }
            is AttributeValue.NumberValue ->
                if (!value.number.isFinite()) add(WorkErrorCode.AttributeNumberNotFinite)
            is AttributeValue.DateValue ->
                if (value.date.year !in 1..9999) add(WorkErrorCode.AttributeDateOutOfRange)
        }
        if ((attribute.unit?.length ?: 0) > ATTRIBUTE_UNIT_MAX_LENGTH) add(WorkErrorCode.AttributeUnitTooLong)
    }
}
