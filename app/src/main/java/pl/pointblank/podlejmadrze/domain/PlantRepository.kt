package pl.pointblank.podlejmadrze.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow

sealed interface PhotoChange {
    data object Keep : PhotoChange
    data object Remove : PhotoChange
    data class Import(val uri: String) : PhotoChange
}

sealed interface AddPlantResult {
    data class Added(val id: Long) : AddPlantResult
    data object AtLimit : AddPlantResult
}

data class WateringUndo(val plantId: Long, val checkId: Long, val previous: CareUpdate)

interface PlantRepository {
    fun observePlants(): Flow<List<Plant>>
    fun observeDetails(id: Long): Flow<PlantDetails?>
    val settings: Flow<Settings>

    suspend fun addPlant(draft: PlantDraft, photo: PhotoChange): AddPlantResult
    suspend fun editPlant(id: Long, name: String, location: String, notes: String, photo: PhotoChange)
    suspend fun deletePlant(id: Long)
    suspend fun checkPlant(id: Long, moisture: Int, watered: Boolean)
    suspend fun quickWaterPlant(id: Long): WateringUndo?
    suspend fun waterDuePlants(ids: Set<Long>): Int
    suspend fun undoWatering(watering: WateringUndo): Boolean
    suspend fun currentSettings(): Settings
    suspend fun setHemisphere(hemisphere: Hemisphere)
    suspend fun setPreferredWateringDay(day: DayOfWeek, enabled: Boolean)
    suspend fun setReminder(enabled: Boolean, time: LocalTime)
    suspend fun grantPro()
    suspend fun grantRewardSlot()
    suspend fun takeSummary(today: LocalDate, expectedTime: LocalTime): Int?
}
