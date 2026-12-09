package it.marcocalbucci.pitlane.domain.model

import java.time.Instant
import java.time.LocalDate
import java.util.Locale

enum class WorkStatus { Todo, InProgress, Done }

/**
 * A live (not deleted) work. Km are in meters and hours in seconds. [archivedAt] hides the work
 * from the folder lists and is not a deletion. The `require`s mirror the CHECKs of the schema.
 */
data class Work(
    val id: String,
    val motorcycleId: String,
    val folderId: String,
    val title: String,
    val notes: String?,
    val status: WorkStatus,
    val kmM: Long,
    val hoursS: Long?,
    val workDate: LocalDate?,
    val archivedAt: Instant?,
    val createdAt: Instant,
) {
    init {
        require(title.isNotBlank()) { "title is blank" }
        require(kmM >= 0)
        require(hoursS == null || hoursS >= 0)
    }

    val archived: Boolean get() = archivedAt != null

    companion object {
        /** `created_at DESC, id DESC`. */
        val NewestFirst: Comparator<Work> =
            compareByDescending<Work> { it.createdAt }.thenByDescending { it.id }

        /** `archived_at DESC, id DESC`, for the archive. */
        val LastArchivedFirst: Comparator<Work> =
            compareByDescending<Work> { it.archivedAt }.thenByDescending { it.id }
    }
}

/** The value of an attribute: exactly one of the three types, as in the schema. */
sealed interface AttributeValue {
    data class DateValue(val date: LocalDate) : AttributeValue

    /** A free parameter: it does not follow the meters / seconds rule. */
    data class NumberValue(val number: Double) : AttributeValue

    data class TextValue(val text: String) : AttributeValue
}

/** A live attribute of a work. [position] is sequential from 0. */
data class WorkAttribute(
    val id: String,
    val workId: String,
    val name: String,
    val value: AttributeValue,
    val unit: String?,
    val position: Int,
) {
    init {
        require(name.isNotBlank()) { "name is blank" }
        require(!isReservedName(name)) { "reserved name" }
        require(position >= 0)
    }

    companion object {
        private val ReservedNames = setOf("km", "ore")

        /** Km and hours are fields of the work, never attributes. */
        fun isReservedName(name: String): Boolean = name.trim().lowercase(Locale.ROOT) in ReservedNames
    }
}

data class WorkWithAttributes(
    val work: Work,
    val attributes: List<WorkAttribute>,
) {
    val id: String get() = work.id
}

/** An attribute as entered. A null [id] is a new attribute. Not validated. */
data class AttributeInput(
    val id: String? = null,
    val name: String,
    val value: AttributeValue? = null,
    val unit: String? = null,
)

/** Data of the work form. [kmM] is nullable only to report a missing value. Not validated. */
data class WorkInput(
    val title: String,
    val notes: String? = null,
    val status: WorkStatus = WorkStatus.Todo,
    val kmM: Long?,
    val hoursS: Long? = null,
    val workDate: LocalDate? = null,
    val attributes: List<AttributeInput> = emptyList(),
)
