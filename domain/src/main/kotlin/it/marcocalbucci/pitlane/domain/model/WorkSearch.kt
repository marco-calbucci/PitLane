package it.marcocalbucci.pitlane.domain.model

/**
 * What the person typed and chose in the works search. A blank [query] means no text condition, a
 * null [folderId] means every folder, an empty [statuses] means every status. The conditions are
 * combined in AND. There is no attribute filter. Not validated.
 */
data class WorkSearchFilter(
    val query: String = "",
    val folderId: String? = null,
    val statuses: Set<WorkStatus> = emptySet(),
)

/**
 * A live work with the live children that carry searchable text: attributes, checklist items and
 * disassembly sections with their steps. Archived works are included.
 */
data class SearchableWork(
    val work: Work,
    val attributes: List<WorkAttribute> = emptyList(),
    val checklist: List<ChecklistItem> = emptyList(),
    val sections: List<SectionWithSteps> = emptyList(),
)
