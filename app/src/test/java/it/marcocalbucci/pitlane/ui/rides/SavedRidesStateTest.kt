package it.marcocalbucci.pitlane.ui.rides

import it.marcocalbucci.pitlane.domain.model.FavoriteRoute
import it.marcocalbucci.pitlane.domain.model.SavedRide
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedRidesStateTest {

    private val system = testFolder("f-sys", "Senza cartella", isSystem = true)
    private val alpine = testFolder("f-alp", "alpi")
    private val zeta = testFolder("f-zeta", "Zeta")

    private val day1: Instant = BASE_INSTANT
    private val day3: Instant = BASE_INSTANT.plusSeconds(2 * 86_400L)

    private val r1 = testRide("r1", startedAt = day1, rideFolderId = "f-alp", favoriteRouteId = "v1")
    private val r2 = testRide("r2", startedAt = day3, rideFolderId = "f-sys", favoriteRouteId = "v1")
    private val r3 = testRide("r3", startedAt = day3, rideFolderId = "f-alp", favoriteRouteId = "v2")

    private val v1 = testFavorite("v1", "Colline")
    private val v2 = testFavorite("v2", "giro del lago")
    private val v3 = testFavorite("v3", "colline")

    private fun build(
        selection: RidesSelection = RidesSelection(),
        references: Map<String, SavedRide?> = emptyMap(),
        rides: List<SavedRide> = listOf(r1, r2, r3),
        favorites: List<FavoriteRoute> = listOf(v3, v1, v2),
    ): SavedRidesUiState = SavedRidesLogic.build(
        motorcycleId = "moto-1",
        rides = rides,
        folders = listOf(zeta, system, alpine),
        favorites = favorites,
        references = references,
        selection = selection,
    )

    // --- RidesSelection ---

    @Test
    fun startsOnTheRidesSectionWithNothingOpen() {
        val selection = RidesSelection()

        assertEquals(RidesSection.Rides, selection.section)
        assertNull(selection.folderId)
        assertNull(selection.favoriteId)
    }

    @Test
    fun changingSectionClosesAnOpenFolderOrFavorite() {
        val open = RidesSelection(section = RidesSection.Folders, folderId = "f-alp")

        assertEquals(RidesSelection(section = RidesSection.Rides), open.withSection(RidesSection.Rides))
        assertEquals(RidesSelection(section = RidesSection.Favorites), open.withSection(RidesSection.Favorites))
    }

    @Test
    fun openingAFolderSwitchesToFoldersAndForgetsTheFavorite() {
        val selection = RidesSelection(section = RidesSection.Favorites, favoriteId = "v1").withFolder("f-alp")

        assertEquals(RidesSelection(section = RidesSection.Folders, folderId = "f-alp"), selection)
    }

    @Test
    fun openingAFavoriteSwitchesToFavoritesAndForgetsTheFolder() {
        val selection = RidesSelection(section = RidesSection.Folders, folderId = "f-alp").withFavorite("v1")

        assertEquals(RidesSelection(section = RidesSection.Favorites, favoriteId = "v1"), selection)
    }

    @Test
    fun clearedKeepsTheSectionAndClosesTheOpenItem() {
        assertEquals(
            RidesSelection(section = RidesSection.Folders),
            RidesSelection(section = RidesSection.Folders, folderId = "f-alp").cleared(),
        )
        assertEquals(
            RidesSelection(section = RidesSection.Favorites),
            RidesSelection(section = RidesSection.Favorites, favoriteId = "v1").cleared(),
        )
    }

    @Test
    fun reconciledForgetsWhatNoLongerExists() {
        val selection = RidesSelection(section = RidesSection.Folders, folderId = "f-alp", favoriteId = "v1")

        val kept = selection.reconciled(folderIds = setOf("f-alp"), favoriteIds = emptySet())
        val gone = selection.reconciled(folderIds = emptySet(), favoriteIds = setOf("v1"))

        assertEquals("f-alp", kept.folderId)
        assertNull(kept.favoriteId)
        assertNull(gone.folderId)
        assertEquals("v1", gone.favoriteId)
        assertEquals(RidesSection.Folders, gone.section)
    }

    // --- Lists ---

    @Test
    fun ridesAreNewestFirstWithTiesBrokenByIdDescending() {
        val state = build(rides = listOf(r1, r3, r2))

        assertEquals(listOf("r3", "r2", "r1"), state.rides.map { it.id })
        assertEquals(listOf("r3", "r2", "r1"), state.visibleRides.map { it.id })
    }

    @Test
    fun foldersAreSystemFirstThenByNameIgnoringCaseWithTheirRideCount() {
        val state = build()

        assertEquals(listOf("f-sys", "f-alp", "f-zeta"), state.folders.map { it.folder.id })
        assertEquals(listOf(1, 2, 0), state.folders.map { it.rideCount })
    }

    @Test
    fun favoritesAreByNameIgnoringCaseThenIdWithTheirRideCount() {
        val state = build()

        assertEquals(listOf("v1", "v3", "v2"), state.favorites.map { it.favorite.id })
        assertEquals(listOf(2, 0, 1), state.favorites.map { it.rideCount })
    }

    @Test
    fun favoriteRowsCarryTheDerivedReferenceRideOrNull() {
        val state = build(references = mapOf("v1" to r1, "v2" to null))

        val byId = state.favorites.associateBy { it.favorite.id }
        assertEquals(r1, byId.getValue("v1").reference)
        assertNull(byId.getValue("v2").reference)
        assertNull(byId.getValue("v3").reference)
    }

    @Test
    fun namesAreLookedUpById() {
        val state = build()

        assertEquals("alpi", state.folderNames["f-alp"])
        assertEquals("Senza cartella", state.folderNames["f-sys"])
        assertEquals("giro del lago", state.favoriteNames["v2"])
        assertNull(state.favoriteNames["v-gone"])
    }

    @Test
    fun aDeletedFavoriteLeavesItsRidesWithoutAName() {
        val state = build(favorites = listOf(v2))

        assertNull(state.favoriteNames["v1"])
        assertEquals(1, state.favorites.size)
        assertEquals(1, state.favorites.single().rideCount)
    }

    // --- What is listed for each selection ---

    @Test
    fun ridesSectionListsEveryRide() {
        val state = build(selection = RidesSelection(section = RidesSection.Rides))

        assertEquals(listOf("r3", "r2", "r1"), state.visibleRides.map { it.id })
    }

    @Test
    fun foldersSectionListsNoRidesUntilAFolderIsOpened() {
        val state = build(selection = RidesSelection(section = RidesSection.Folders))

        assertTrue(state.visibleRides.isEmpty())
        assertNull(state.openFolder)
    }

    @Test
    fun anOpenFolderListsOnlyItsRides() {
        val state = build(selection = RidesSelection().withFolder("f-alp"))

        assertEquals("alpi", state.openFolder?.name)
        assertEquals(listOf("r3", "r1"), state.visibleRides.map { it.id })
    }

    @Test
    fun favoritesSectionListsNoRidesUntilAFavoriteIsOpened() {
        val state = build(selection = RidesSelection(section = RidesSection.Favorites))

        assertTrue(state.visibleRides.isEmpty())
        assertNull(state.openFavorite)
    }

    @Test
    fun anOpenFavoriteListsOnlyItsRides() {
        val state = build(selection = RidesSelection().withFavorite("v1"))

        assertEquals("v1", state.openFavorite?.favorite?.id)
        assertEquals(listOf("r2", "r1"), state.visibleRides.map { it.id })
    }

    @Test
    fun anOpenFolderThatWasDeletedIsClosed() {
        val state = build(selection = RidesSelection().withFolder("f-gone"))

        assertNull(state.selection.folderId)
        assertNull(state.openFolder)
        assertEquals(RidesSection.Folders, state.selection.section)
        assertTrue(state.visibleRides.isEmpty())
    }

    @Test
    fun anOpenFavoriteThatWasDeletedIsClosed() {
        val state = build(selection = RidesSelection().withFavorite("v-gone"))

        assertNull(state.selection.favoriteId)
        assertNull(state.openFavorite)
        assertTrue(state.visibleRides.isEmpty())
    }

    @Test
    fun anEmptyMotorcycleBuildsEmptyLists() {
        val state = SavedRidesLogic.build(
            motorcycleId = "moto-1",
            rides = emptyList(),
            folders = listOf(system),
            favorites = emptyList(),
            references = emptyMap(),
            selection = RidesSelection(),
        )

        assertTrue(state.rides.isEmpty())
        assertTrue(state.favorites.isEmpty())
        assertEquals(listOf(0), state.folders.map { it.rideCount })
    }
}
