package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.AttributeValue
import it.marcocalbucci.pitlane.domain.model.SearchableWork
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkSearchFilter
import java.text.Normalizer
import java.util.Locale

/** The one way to compare search text: no letter case, no accents. */
object SearchText {
    private val Marks = Regex("\\p{Mn}+")
    private val Spaces = Regex("\\s+")

    fun normalize(text: String): String =
        Marks.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase(Locale.ROOT)

    /** The normalized words of [query], without blanks and duplicates. */
    fun tokens(query: String): List<String> =
        normalize(query).split(Spaces).filter { it.isNotEmpty() }.distinct()
}

object WorkSearchRules {
    /** True if the filter has no text, no folder and no status: there is nothing to search. */
    fun isEmpty(filter: WorkSearchFilter): Boolean =
        SearchText.tokens(filter.query).isEmpty() && filter.folderId == null && filter.statuses.isEmpty()

    /**
     * Works that satisfy every condition of [filter], the newest first. Archived works are included.
     *
     * - Text: every word must appear (as a part of a word) somewhere in the text of the work, which
     *   is title, notes, name and text value of the attributes, checklist items, disassembly
     *   section titles, step titles and step notes. Words may fall in different fields.
     * - Folder: the folder and all its descendants, "Manutenzioni" included. A folder that is not in
     *   [tree] gives no result.
     * - Status: the work status is one of [WorkSearchFilter.statuses], if any.
     */
    fun search(items: List<SearchableWork>, filter: WorkSearchFilter, tree: FolderTree): List<Work> {
        if (isEmpty(filter)) return emptyList()
        val folderIds: Set<String>? = filter.folderId?.let { id ->
            if (tree.find(id) == null) return emptyList()
            tree.descendantIds(id) + id
        }
        val words = SearchText.tokens(filter.query)
        return items.asSequence()
            .filter { folderIds == null || it.work.folderId in folderIds }
            .filter { filter.statuses.isEmpty() || it.work.status in filter.statuses }
            .filter { words.isEmpty() || containsAll(searchableText(it), words) }
            .map { it.work }
            .sortedWith(Work.NewestFirst)
            .toList()
    }

    private fun containsAll(text: String, words: List<String>): Boolean = words.all { it in text }

    /** All the searchable text of the work, normalized and separated by line breaks. */
    internal fun searchableText(item: SearchableWork): String {
        val parts = ArrayList<String>()
        parts.add(item.work.title)
        item.work.notes?.let { parts.add(it) }
        item.attributes.forEach { attribute ->
            parts.add(attribute.name)
            (attribute.value as? AttributeValue.TextValue)?.let { parts.add(it.text) }
        }
        item.checklist.forEach { parts.add(it.text) }
        item.sections.forEach { entry ->
            parts.add(entry.section.title)
            entry.steps.forEach { step ->
                parts.add(step.title)
                step.notes?.let { parts.add(it) }
            }
        }
        return SearchText.normalize(parts.joinToString("\n"))
    }
}
