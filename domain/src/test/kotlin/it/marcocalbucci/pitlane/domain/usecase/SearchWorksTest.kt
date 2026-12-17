package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.fakes.FakeFolderRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeWorkSearchRepository
import it.marcocalbucci.pitlane.domain.fakes.testFolder
import it.marcocalbucci.pitlane.domain.fakes.testWork
import it.marcocalbucci.pitlane.domain.model.SearchableWork
import it.marcocalbucci.pitlane.domain.model.WorkSearchFilter
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** SearchWorks with in-memory repositories. */
class SearchWorksTest {
    private val folders = FakeFolderRepository(
        listOf(
            testFolder("a"),
            testFolder("a1", parentId = "a"),
            testFolder("b"),
            testFolder("x", motorcycleId = "moto-2"),
        ),
    )

    private val data = FakeWorkSearchRepository(
        listOf(
            SearchableWork(testWork("w-a1", "a1", title = "Olio forcella")),
            SearchableWork(testWork("w-b", "b", title = "Olio motore", status = WorkStatus.Done)),
            SearchableWork(testWork("w-x", "x", title = "Olio forcella", motorcycleId = "moto-2")),
        ),
    )

    private val searchWorks = SearchWorks(data, folders)

    @Test
    fun findsWorksByTextOfTheGivenMotorcycleOnly() = runBlocking {
        val result = searchWorks("moto-1", WorkSearchFilter(query = "olio"))

        assertEquals(setOf("w-a1", "w-b"), result.map { it.id }.toSet())
    }

    @Test
    fun appliesTheFolderFilterWithDescendants() = runBlocking {
        val result = searchWorks("moto-1", WorkSearchFilter(query = "olio", folderId = "a"))

        assertEquals(listOf("w-a1"), result.map { it.id })
    }

    @Test
    fun appliesTheStatusFilter() = runBlocking {
        val result = searchWorks("moto-1", WorkSearchFilter(statuses = setOf(WorkStatus.Done)))

        assertEquals(listOf("w-b"), result.map { it.id })
    }

    @Test
    fun aFolderOfAnotherMotorcycleGivesNoResults() = runBlocking {
        val result = searchWorks("moto-1", WorkSearchFilter(query = "olio", folderId = "x"))

        assertTrue(result.isEmpty())
    }

    @Test
    fun anEmptyFilterGivesNoResultsAndReadsNothing() = runBlocking {
        val result = searchWorks("moto-1", WorkSearchFilter(query = "  "))

        assertTrue(result.isEmpty())
        assertEquals(0, data.reads)
    }
}
