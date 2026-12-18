package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.rules.FolderTree
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SearchStateTest {

    private val created = Instant.parse("2026-12-13T10:00:00.000Z")
    private val archivedAt = Instant.parse("2026-12-17T10:00:00.000Z")

    private fun folder(
        id: String,
        parentId: String? = null,
        name: String = id,
        isSystem: Boolean = false,
    ) = Folder(
        id = id,
        motorcycleId = "moto",
        parentId = parentId,
        name = name,
        isSystem = isSystem,
        createdAt = created,
    )

    private fun work(
        id: String,
        folderId: String = "a",
        status: WorkStatus = WorkStatus.Todo,
        archived: Boolean = false,
    ) = Work(
        id = id,
        motorcycleId = "moto",
        folderId = folderId,
        title = "Lavoro $id",
        notes = null,
        status = status,
        kmM = 0L,
        hoursS = null,
        workDate = null,
        archivedAt = if (archived) archivedAt else null,
        createdAt = created,
    )

    private fun results(state: SearchState): List<SearchResultItem> = (state as SearchState.Results).items

    // --- The form -------------------------------------------------------------------------------

    @Test
    fun anEmptyFormIsNotActive() {
        assertFalse(SearchForm().isActive)
    }

    @Test
    fun blankTextAloneIsNotActive() {
        assertFalse(SearchForm(query = "   ").isActive)
    }

    @Test
    fun textAloneIsActive() {
        assertTrue(SearchForm(query = "catena").isActive)
    }

    @Test
    fun aFolderAloneIsActive() {
        assertTrue(SearchForm(folderId = "a").isActive)
    }

    @Test
    fun aStatusAloneIsActive() {
        assertTrue(SearchForm(statuses = setOf(WorkStatus.Done)).isActive)
    }

    @Test
    fun theFilterCarriesTheThreeConditions() {
        val filter = SearchForm(
            query = "olio motore",
            folderId = "a",
            statuses = setOf(WorkStatus.Todo, WorkStatus.InProgress),
        ).toFilter()

        assertEquals("olio motore", filter.query)
        assertEquals("a", filter.folderId)
        assertEquals(setOf(WorkStatus.Todo, WorkStatus.InProgress), filter.statuses)
    }

    @Test
    fun togglingAStatusAddsItThenRemovesIt() {
        val on = SearchForm().toggleStatus(WorkStatus.InProgress)
        assertEquals(setOf(WorkStatus.InProgress), on.statuses)

        val both = on.toggleStatus(WorkStatus.Done)
        assertEquals(setOf(WorkStatus.InProgress, WorkStatus.Done), both.statuses)

        val off = both.toggleStatus(WorkStatus.InProgress)
        assertEquals(setOf(WorkStatus.Done), off.statuses)
    }

    @Test
    fun theStatusesStayCombinableAndAllOffMeansEveryStatus() {
        val form = SearchForm(query = "x").toggleStatus(WorkStatus.Todo).toggleStatus(WorkStatus.Todo)

        assertTrue(form.statuses.isEmpty())
        assertTrue(form.isActive)
    }

    @Test
    fun aFolderThatDisappearsIsDroppedAndTheRestStays() {
        val form = SearchForm(query = "x", folderId = "gone", statuses = setOf(WorkStatus.Done))

        val updated = form.withTree(FolderTree(listOf(folder("a"))))

        assertNull(updated.folderId)
        assertEquals("x", updated.query)
        assertEquals(setOf(WorkStatus.Done), updated.statuses)
    }

    @Test
    fun aFolderThatStillExistsIsKept() {
        val form = SearchForm(folderId = "a")

        assertEquals(form, form.withTree(FolderTree(listOf(folder("a")))))
    }

    @Test
    fun droppingTheOnlyConditionMakesTheFormInactive() {
        val updated = SearchForm(folderId = "gone").withTree(FolderTree(emptyList()))

        assertFalse(updated.isActive)
    }

    // --- The results ----------------------------------------------------------------------------

    @Test
    fun noWorksIsNoResults() {
        assertEquals(SearchState.NoResults, searchResultsOf(emptyList(), FolderTree(listOf(folder("a")))))
    }

    @Test
    fun theOrderOfTheUseCaseIsKept() {
        val items = results(
            searchResultsOf(listOf(work("2"), work("3"), work("1")), FolderTree(listOf(folder("a")))),
        )

        assertEquals(listOf("2", "3", "1"), items.map { it.id })
    }

    @Test
    fun aRowCarriesTitleAndStatus() {
        val item = results(
            searchResultsOf(listOf(work("w", status = WorkStatus.InProgress)), FolderTree(listOf(folder("a")))),
        ).single()

        assertEquals("Lavoro w", item.title)
        assertEquals(WorkStatus.InProgress, item.status)
    }

    @Test
    fun anArchivedWorkIsFlagged() {
        val items = results(
            searchResultsOf(listOf(work("1", archived = true), work("2")), FolderTree(listOf(folder("a")))),
        )

        assertEquals(listOf(true, false), items.map { it.archived })
    }

    @Test
    fun theRootIsNotPartOfThePath() {
        val item = results(
            searchResultsOf(listOf(work("w", folderId = "a")), FolderTree(listOf(folder("a", name = "Motore")))),
        ).single()

        assertEquals(listOf("Motore"), item.path)
        assertEquals("Motore", item.pathLabel)
    }

    @Test
    fun aNestedFolderGivesAPathFromTheFirstLevel() {
        val tree = FolderTree(
            listOf(
                folder("a", name = "Motore"),
                folder("b", parentId = "a", name = "Cilindro"),
            ),
        )
        val item = results(searchResultsOf(listOf(work("w", folderId = "b")), tree)).single()

        assertEquals("Motore › Cilindro", item.pathLabel)
    }

    @Test
    fun theSystemFolderIsPartOfThePath() {
        val tree = FolderTree(
            listOf(
                folder("system", name = "Manutenzioni", isSystem = true),
                folder("sub", parentId = "system", name = "Catena"),
            ),
        )
        val item = results(searchResultsOf(listOf(work("w", folderId = "sub")), tree)).single()

        assertEquals("Manutenzioni › Catena", item.pathLabel)
    }

    @Test
    fun anUnknownFolderGivesNoPath() {
        val item = results(searchResultsOf(listOf(work("w", folderId = "gone")), FolderTree(emptyList()))).single()

        assertEquals(emptyList<String>(), item.path)
        assertNull(item.pathLabel)
    }

    // --- The folder filter ----------------------------------------------------------------------

    @Test
    fun everyFolderIsAlwaysTheFirstOption() {
        val options = searchFolderOptions(FolderTree(emptyList()))

        val first = options.single()
        assertNull(first.folderId)
        assertNull(first.name)
        assertEquals(DestinationKind.Selectable, first.kind)
    }

    @Test
    fun theTreeFollowsWithItsDepth() {
        val tree = FolderTree(
            listOf(
                folder("a", name = "Motore"),
                folder("b", parentId = "a", name = "Cilindro"),
                folder("c", name = "Ruote"),
            ),
        )

        val options = searchFolderOptions(tree)

        assertEquals(listOf(null, "a", "b", "c"), options.map { it.folderId })
        assertEquals(listOf(0, 1, 2, 1), options.map { it.depth })
    }

    @Test
    fun theSystemFolderIsSelectableAndItsSubfoldersFollow() {
        val tree = FolderTree(
            listOf(
                folder("system", name = "Manutenzioni", isSystem = true),
                folder("sub", parentId = "system", name = "Catena"),
            ),
        )

        val options = searchFolderOptions(tree)

        assertEquals(listOf(null, "system", "sub"), options.map { it.folderId })
        assertTrue(options.all { it.kind == DestinationKind.Selectable })
    }
}
