package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.usecase.FolderContent
import it.marcocalbucci.pitlane.ui.components.BadgeStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class WorksExplorerStateTest {

    private val created = Instant.parse("2026-12-13T10:00:00.000Z")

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

    private fun work(id: String) = Work(
        id = id,
        motorcycleId = "moto",
        folderId = "b",
        title = id,
        notes = null,
        status = WorkStatus.Todo,
        kmM = 0L,
        hoursS = null,
        workDate = null,
        archivedAt = null,
        createdAt = created,
    )

    private fun content(
        path: List<Folder> = emptyList(),
        subfolders: List<Folder> = emptyList(),
        works: List<Work> = emptyList(),
    ) = FolderContent(folder = path.lastOrNull(), path = path, subfolders = subfolders, works = works)

    @Test
    fun theRootHasOneCrumbAndNoParent() {
        val state = explorerStateOf("moto", content())

        assertEquals(listOf(Crumb(null, null)), state.crumbs)
        assertNull(state.folderId)
        assertNull(state.parentId)
        assertFalse(state.canGoUp)
    }

    @Test
    fun theBreadcrumbGoesFromTheRootToTheCurrentFolder() {
        val path = listOf(folder("a", name = "Motore"), folder("b", parentId = "a", name = "Cilindro"))

        assertEquals(
            listOf(Crumb(null, null), Crumb("a", "Motore"), Crumb("b", "Cilindro")),
            breadcrumbOf(path),
        )
    }

    @Test
    fun aNestedFolderGoesUpToItsParent() {
        val state = explorerStateOf("moto", content(path = listOf(folder("a"), folder("b", parentId = "a"))))

        assertEquals("b", state.folderId)
        assertEquals("a", state.parentId)
        assertTrue(state.canGoUp)
    }

    @Test
    fun aFirstLevelFolderGoesUpToTheRoot() {
        val state = explorerStateOf("moto", content(path = listOf(folder("a"))))

        assertNull(state.parentId)
        assertTrue(state.canGoUp)
    }

    @Test
    fun aFolderIsEmptyOnlyWithoutSubfoldersAndWorks() {
        assertTrue(explorerStateOf("moto", content()).isEmpty)
        assertFalse(explorerStateOf("moto", content(subfolders = listOf(folder("a")))).isEmpty)
        assertFalse(explorerStateOf("moto", content(works = listOf(work("w")))).isEmpty)
    }

    @Test
    fun theOrderOfTheUseCaseIsKept() {
        val state = explorerStateOf(
            "moto",
            content(subfolders = listOf(folder("z"), folder("a")), works = listOf(work("2"), work("1"))),
        )

        assertEquals(listOf("z", "a"), state.folders.map { it.id })
        assertEquals(listOf("2", "1"), state.works.map { it.id })
    }

    @Test
    fun theRootAllowsCreationAndHasNoCurrentFolderToModify() {
        val state = explorerStateOf("moto", content())

        assertNull(state.currentFolder)
        assertTrue(state.canCreateHere)
        assertFalse(state.canModifyCurrent)
    }

    @Test
    fun theSystemRootAllowsNeitherCreationNorChanges() {
        val state = explorerStateOf("moto", content(path = listOf(folder("system", isSystem = true))))

        assertFalse(state.canCreateHere)
        assertFalse(state.canModifyCurrent)
    }

    @Test
    fun aSubfolderOfTheSystemFolderIsANormalOne() {
        val path = listOf(folder("system", isSystem = true), folder("sub", parentId = "system"))
        val state = explorerStateOf("moto", content(path = path))

        assertEquals("sub", state.currentFolder?.id)
        assertTrue(state.canCreateHere)
        assertTrue(state.canModifyCurrent)
    }

    @Test
    fun theFolderIsKeptForTheSameMotorcycle() {
        assertEquals("a", keptFolderId("moto", "a", "moto"))
    }

    @Test
    fun aChangeOfMotorcycleGoesBackToTheRoot() {
        assertNull(keptFolderId("moto", "a", "other"))
        assertNull(keptFolderId("moto", "a", null))
        assertNull(keptFolderId(null, null, "moto"))
    }

    @Test
    fun everyWorkStatusHasItsBadge() {
        assertEquals(
            listOf(BadgeStatus.WorkTodo, BadgeStatus.WorkInProgress, BadgeStatus.WorkDone),
            WorkStatus.entries.map { it.toBadge() },
        )
    }

    @Test
    fun theRootMenuHasOnlyTheArchive() {
        assertEquals(listOf(WorksMenuItem.Archive), worksMenuItemsOf(null))
    }

    @Test
    fun theSystemFolderMenuHasOnlyTheArchive() {
        assertEquals(listOf(WorksMenuItem.Archive), worksMenuItemsOf(folder("system", isSystem = true)))
    }

    @Test
    fun aNormalFolderMenuHasTheArchiveFirstAndTheFolderActions() {
        assertEquals(
            listOf(WorksMenuItem.Archive, WorksMenuItem.Rename, WorksMenuItem.Move, WorksMenuItem.Delete),
            worksMenuItemsOf(folder("a")),
        )
    }

    @Test
    fun aSubfolderOfTheSystemFolderHasTheFolderActions() {
        assertEquals(
            listOf(WorksMenuItem.Archive, WorksMenuItem.Rename, WorksMenuItem.Move, WorksMenuItem.Delete),
            worksMenuItemsOf(folder("sub", parentId = "system")),
        )
    }
}
