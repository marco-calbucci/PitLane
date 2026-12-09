package it.marcocalbucci.pitlane.domain.model

/**
 * A live item of the checklist of a work. [position] is sequential from 0 within the work.
 * Checking an item never changes the status of the work. The `require`s mirror the CHECKs of the schema.
 */
data class ChecklistItem(
    val id: String,
    val workId: String,
    val text: String,
    val isDone: Boolean,
    val position: Int,
) {
    init {
        require(text.isNotBlank()) { "text is blank" }
        require(position >= 0)
    }
}
