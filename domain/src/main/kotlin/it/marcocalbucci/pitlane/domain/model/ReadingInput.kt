package it.marcocalbucci.pitlane.domain.model

import java.time.LocalDate

/**
 * Data entered by the user for a new manual reading (already converted to meters / seconds).
 * Whole kilometers and hours with one decimal are rules of the input form, not limits of this type.
 */
data class ReadingInput(
    val readingDate: LocalDate,
    val kmM: Long,
    val hoursS: Long? = null,
    val notes: String? = null,
)

/** What to do when readings already exist on the chosen date. */
enum class SameDateChoice { Add, Overwrite }
