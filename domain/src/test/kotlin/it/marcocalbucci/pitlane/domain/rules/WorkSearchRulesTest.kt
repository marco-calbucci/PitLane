package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.fakes.TEST_NOW
import it.marcocalbucci.pitlane.domain.fakes.testChecklistItem
import it.marcocalbucci.pitlane.domain.fakes.testFolder
import it.marcocalbucci.pitlane.domain.fakes.testSection
import it.marcocalbucci.pitlane.domain.fakes.testStep
import it.marcocalbucci.pitlane.domain.fakes.testWork
import it.marcocalbucci.pitlane.domain.model.AttributeValue
import it.marcocalbucci.pitlane.domain.model.SearchableWork
import it.marcocalbucci.pitlane.domain.model.SectionWithSteps
import it.marcocalbucci.pitlane.domain.model.WorkAttribute
import it.marcocalbucci.pitlane.domain.model.WorkSearchFilter
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkSearchRulesTest {
    // sys (system) > m1 | a > a1 > a2 | b
    private val sys = testFolder("sys", name = "Manutenzioni", isSystem = true)
    private val m1 = testFolder("m1", parentId = "sys", name = "Tagliando")
    private val a = testFolder("a", name = "Telaio")
    private val a1 = testFolder("a1", parentId = "a", name = "Forcella")
    private val a2 = testFolder("a2", parentId = "a1", name = "Steli")
    private val b = testFolder("b", name = "Motore")
    private val tree = FolderTree(listOf(sys, m1, a, a1, a2, b))

    private fun item(
        id: String,
        folderId: String = "b",
        title: String = "Lavoro $id",
        notes: String? = null,
        status: WorkStatus = WorkStatus.Todo,
        archived: Boolean = false,
        createdAt: Instant = TEST_NOW,
        attributes: List<WorkAttribute> = emptyList(),
        checklist: List<Pair<String, Boolean>> = emptyList(),
        sections: List<SectionWithSteps> = emptyList(),
    ): SearchableWork = SearchableWork(
        work = testWork(
            id,
            folderId,
            title = title,
            status = status,
            archivedAt = if (archived) TEST_NOW else null,
            createdAt = createdAt,
        ).copy(notes = notes),
        attributes = attributes,
        checklist = checklist.mapIndexed { index, (text, done) ->
            testChecklistItem("$id-c$index", id, index, text = text, isDone = done)
        },
        sections = sections,
    )

    private fun attribute(workId: String, name: String, value: AttributeValue) =
        WorkAttribute("at-$name", workId, name, value, null, 0)

    private fun section(workId: String, title: String, vararg steps: Pair<String, String?>) =
        SectionWithSteps(
            testSection("s-$title", workId, 0, title = title),
            steps.mapIndexed { index, (stepTitle, notes) ->
                testStep("st-$title-$index", "s-$title", index, title = stepTitle, notes = notes)
            },
        )

    private fun ids(items: List<SearchableWork>, filter: WorkSearchFilter): List<String> =
        WorkSearchRules.search(items, filter, tree).map { it.id }

    private fun text(query: String) = WorkSearchFilter(query = query)

    // --- Empty filter ---

    @Test
    fun aFilterWithNothingSetGivesNoResults() {
        val items = listOf(item("w1"))
        assertTrue(WorkSearchRules.isEmpty(WorkSearchFilter()))
        assertTrue(ids(items, WorkSearchFilter()).isEmpty())
        assertTrue(ids(items, text("   ")).isEmpty())
    }

    @Test
    fun aFolderOrAStatusAloneIsAValidSearch() {
        assertTrue(!WorkSearchRules.isEmpty(WorkSearchFilter(folderId = "a")))
        assertTrue(!WorkSearchRules.isEmpty(WorkSearchFilter(statuses = setOf(WorkStatus.Done))))
    }

    // --- Text ---

    @Test
    fun aWordMatchesThePartOfAWordIgnoringCase() {
        val items = listOf(item("w1", title = "Sostituzione CATENA"), item("w2", title = "Olio motore"))
        assertEquals(listOf("w1"), ids(items, text("caten")))
        assertEquals(listOf("w1"), ids(items, text("catena")))
    }

    @Test
    fun accentsAreIgnoredOnBothSides() {
        val items = listOf(item("w1", title = "Perché non parte"), item("w2", title = "Candela perche"))
        assertEquals(setOf("w1", "w2"), ids(items, text("PERCHE")).toSet())
        assertEquals(setOf("w1", "w2"), ids(items, text("perché")).toSet())
    }

    @Test
    fun everyWordMustBePresent() {
        val items = listOf(
            item("w1", title = "Testa cilindro", notes = "guarnizione nuova"),
            item("w2", title = "Testa pistone"),
        )
        assertEquals(listOf("w1"), ids(items, text("testa cilindro")))
        assertEquals(setOf("w1", "w2"), ids(items, text("testa")).toSet())
    }

    @Test
    fun wordsCanFallInDifferentFields() {
        val items = listOf(item("w1", title = "Testa cilindro", notes = "guarnizione nuova"))
        assertEquals(listOf("w1"), ids(items, text("guarnizione CILINDRO")))
    }

    @Test
    fun aMissingWordExcludesTheWork() {
        val items = listOf(item("w1", title = "Testa cilindro", notes = "guarnizione nuova"))
        assertTrue(ids(items, text("guarnizione pistone")).isEmpty())
    }

    @Test
    fun notesAreSearched() {
        val items = listOf(item("w1", notes = "Serrare a 25 Nm"), item("w2"))
        assertEquals(listOf("w1"), ids(items, text("serrare")))
    }

    // --- Attributes ---

    @Test
    fun theNameAndTheTextValueOfAnAttributeAreSearched() {
        val items = listOf(
            item("w1", attributes = listOf(attribute("w1", "Marca", AttributeValue.TextValue("Brembo")))),
            item("w2"),
        )
        assertEquals(listOf("w1"), ids(items, text("marca")))
        assertEquals(listOf("w1"), ids(items, text("brembo")))
        assertEquals(listOf("w1"), ids(items, text("marca brembo")))
    }

    @Test
    fun numberAndDateValuesOfAnAttributeAreNotSearched() {
        val items = listOf(
            item(
                "w1",
                attributes = listOf(
                    attribute("w1", "Coppia", AttributeValue.NumberValue(4242.0)),
                    attribute("w1", "Data", AttributeValue.DateValue(LocalDate.of(2026, 11, 5))),
                ),
            ),
        )
        assertTrue(ids(items, text("4242")).isEmpty())
        assertTrue(ids(items, text("2026")).isEmpty())
        assertEquals(listOf("w1"), ids(items, text("coppia")))
    }

    // --- Archived ---

    @Test
    fun archivedWorksAreIncluded() {
        val items = listOf(item("w1", title = "Frizione", archived = true), item("w2", title = "Frizione"))
        assertEquals(setOf("w1", "w2"), ids(items, text("frizione")).toSet())
    }

    // --- Checklist ---

    @Test
    fun checklistItemsAreSearchedDoneOrNot() {
        val items = listOf(
            item("w1", checklist = listOf("Sgrassare pignone" to false)),
            item("w2", checklist = listOf("Controllare tensione" to true)),
            item("w3", checklist = listOf("Altro" to false)),
        )
        assertEquals(listOf("w1"), ids(items, text("sgrassare")))
        assertEquals(listOf("w2"), ids(items, text("tensione")))
    }

    // --- Disassembly ---

    @Test
    fun sectionTitlesAreSearched() {
        val items = listOf(item("w1", sections = listOf(section("w1", "Frizione"))), item("w2"))
        assertEquals(listOf("w1"), ids(items, text("frizione")))
    }

    @Test
    fun stepTitlesAndStepNotesAreSearched() {
        val items = listOf(
            item(
                "w1",
                sections = listOf(
                    section("w1", "Cilindro", "Togliere dado" to "chiave da 13", "Estrarre pistone" to null),
                ),
            ),
            item("w2"),
        )
        assertEquals(listOf("w1"), ids(items, text("dado")))
        assertEquals(listOf("w1"), ids(items, text("pistone")))
        assertEquals(listOf("w1"), ids(items, text("chiave")))
        assertEquals(listOf("w1"), ids(items, text("cilindro chiave pistone")))
    }

    // --- Folders ---

    @Test
    fun theFolderFilterIncludesTheFolderAndEveryDescendant() {
        val items = listOf(
            item("in-a", folderId = "a"),
            item("in-a1", folderId = "a1"),
            item("in-a2", folderId = "a2"),
            item("in-b", folderId = "b"),
        )
        assertEquals(setOf("in-a", "in-a1", "in-a2"), ids(items, WorkSearchFilter(folderId = "a")).toSet())
        assertEquals(setOf("in-a1", "in-a2"), ids(items, WorkSearchFilter(folderId = "a1")).toSet())
        assertEquals(listOf("in-a2"), ids(items, WorkSearchFilter(folderId = "a2")))
    }

    @Test
    fun theMaintenanceFolderIncludesItsSubfolders() {
        val items = listOf(item("in-m1", folderId = "m1"), item("in-a", folderId = "a"))
        assertEquals(listOf("in-m1"), ids(items, WorkSearchFilter(folderId = "sys")))
    }

    @Test
    fun anUnknownFolderGivesNoResults() {
        val items = listOf(item("w1", folderId = "a"))
        assertTrue(ids(items, WorkSearchFilter(query = "lavoro", folderId = "missing")).isEmpty())
    }

    @Test
    fun theFolderFilterIsCombinedWithTheText() {
        val items = listOf(
            item("w1", folderId = "a1", title = "Olio forcella"),
            item("w2", folderId = "b", title = "Olio motore"),
            item("w3", folderId = "a2", title = "Paraoli"),
        )
        assertEquals(listOf("w1"), ids(items, WorkSearchFilter(query = "olio", folderId = "a")))
    }

    // --- Status ---

    @Test
    fun aSingleStatusKeepsOnlyThoseWorks() {
        val items = listOf(
            item("todo", status = WorkStatus.Todo),
            item("doing", status = WorkStatus.InProgress),
            item("done", status = WorkStatus.Done),
        )
        assertEquals(listOf("done"), ids(items, WorkSearchFilter(statuses = setOf(WorkStatus.Done))))
    }

    @Test
    fun severalStatusesAreAnyOfThem() {
        val items = listOf(
            item("todo", status = WorkStatus.Todo),
            item("doing", status = WorkStatus.InProgress),
            item("done", status = WorkStatus.Done),
        )
        val filter = WorkSearchFilter(statuses = setOf(WorkStatus.Todo, WorkStatus.InProgress))
        assertEquals(setOf("todo", "doing"), ids(items, filter).toSet())
    }

    @Test
    fun textFolderAndStatusAreCombinedInAnd() {
        val items = listOf(
            item("ok", folderId = "a1", title = "Olio forcella", status = WorkStatus.Done, archived = true),
            item("wrong-status", folderId = "a1", title = "Olio forcella", status = WorkStatus.Todo),
            item("wrong-folder", folderId = "b", title = "Olio forcella", status = WorkStatus.Done),
            item("wrong-text", folderId = "a1", title = "Paraoli", status = WorkStatus.Done),
        )
        val filter = WorkSearchFilter(
            query = "OLIO",
            folderId = "a",
            statuses = setOf(WorkStatus.Done),
        )
        assertEquals(listOf("ok"), ids(items, filter))
    }

    // --- Order ---

    @Test
    fun resultsComeNewestFirstThenByIdDescending() {
        val older = TEST_NOW
        val newer = TEST_NOW.plusSeconds(60)
        val items = listOf(
            item("w1", createdAt = older),
            item("w2", createdAt = newer),
            item("w3", createdAt = newer),
        )
        assertEquals(listOf("w3", "w2", "w1"), ids(items, text("lavoro")))
    }
}
