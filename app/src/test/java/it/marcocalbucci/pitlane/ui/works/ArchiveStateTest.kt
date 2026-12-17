package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.rules.FolderTree
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class ArchiveStateTest {

    private val created = Instant.parse("2026-12-13T10:00:00.000Z")
    private val archived = Instant.parse("2026-12-17T10:00:00.000Z")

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
        archivedAt = archived,
        createdAt = created,
    )

    private fun content(state: ArchiveState): List<ArchivedWorkItem> =
        (state as ArchiveState.Content).items

    @Test
    fun noArchivedWorksIsEmpty() {
        assertEquals(ArchiveState.Empty, archiveStateOf(emptyList(), FolderTree(listOf(folder("a")))))
    }

    @Test
    fun theOrderOfTheUseCaseIsKept() {
        val items = content(
            archiveStateOf(listOf(work("2"), work("3"), work("1")), FolderTree(listOf(folder("a")))),
        )

        assertEquals(listOf("2", "3", "1"), items.map { it.id })
    }

    @Test
    fun aRowCarriesTitleAndStatus() {
        val item = content(
            archiveStateOf(listOf(work("w", status = WorkStatus.Done)), FolderTree(listOf(folder("a")))),
        ).single()

        assertEquals("Lavoro w", item.title)
        assertEquals(WorkStatus.Done, item.status)
    }

    @Test
    fun theRootIsNotPartOfThePath() {
        val item = content(
            archiveStateOf(listOf(work("w", folderId = "a")), FolderTree(listOf(folder("a", name = "Motore")))),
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
        val item = content(archiveStateOf(listOf(work("w", folderId = "b")), tree)).single()

        assertEquals(listOf("Motore", "Cilindro"), item.path)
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
        val item = content(archiveStateOf(listOf(work("w", folderId = "sub")), tree)).single()

        assertEquals("Manutenzioni › Catena", item.pathLabel)
    }

    @Test
    fun anUnknownFolderGivesNoPath() {
        val item = content(archiveStateOf(listOf(work("w", folderId = "gone")), FolderTree(emptyList()))).single()

        assertEquals(emptyList<String>(), item.path)
        assertNull(item.pathLabel)
    }

    @Test
    fun worksOfDifferentFoldersEachGetTheirOwnPath() {
        val tree = FolderTree(listOf(folder("a", name = "Motore"), folder("b", name = "Ruote")))
        val items = content(
            archiveStateOf(listOf(work("1", folderId = "b"), work("2", folderId = "a")), tree),
        )

        assertEquals(listOf("Ruote", "Motore"), items.map { it.pathLabel })
    }
}
