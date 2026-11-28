package pl.pointblank.podlejmadrze.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PlantPhotoIdentifierTest {
    private val labels = listOf("Epipremnum aureum", "Monstera deliciosa", "Spathiphyllum wallisii")

    @Test
    fun ranksModelOutputsByTheirOriginalLabelIndex() {
        val matches = rankPlantPhotoMatches(labels, floatArrayOf(0.18f, 0.79f, 0.03f))

        assertEquals(PlantPhotoMatches(listOf("Monstera deliciosa", "Epipremnum aureum"), uncertain = false), matches)
    }

    @Test
    fun marksModerateScoresAsUncertain() {
        val matches = rankPlantPhotoMatches(labels, floatArrayOf(0.09f, 0.62f, 0.29f))

        assertEquals(PlantPhotoMatches(listOf("Monstera deliciosa", "Spathiphyllum wallisii"), uncertain = true), matches)
    }

    @Test
    fun leavesPhotosWithLowScoresWithoutAMatch() {
        val matches = rankPlantPhotoMatches(labels, floatArrayOf(0.33f, 0.33f, 0.34f))

        assertEquals(PlantPhotoMatches(emptyList(), uncertain = true), matches)
    }
}
