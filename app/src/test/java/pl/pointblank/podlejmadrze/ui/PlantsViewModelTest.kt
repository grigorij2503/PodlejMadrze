package pl.pointblank.podlejmadrze.ui

import androidx.lifecycle.viewModelScope
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.pointblank.podlejmadrze.R
import pl.pointblank.podlejmadrze.domain.AdaptiveWateringCalculator
import pl.pointblank.podlejmadrze.domain.Hemisphere
import pl.pointblank.podlejmadrze.domain.PhotoChange
import pl.pointblank.podlejmadrze.domain.Plant
import pl.pointblank.podlejmadrze.domain.PlantDraft
import pl.pointblank.podlejmadrze.domain.PlantRepository
import pl.pointblank.podlejmadrze.domain.Settings
import pl.pointblank.podlejmadrze.domain.WateringUndo

@OptIn(ExperimentalCoroutinesApi::class)
class PlantsViewModelTest {
    @Test
    fun batchSubmitsSelectedDueAndOverduePlantsOnly() = withViewModel { model, repository, events ->
        assertEquals(listOf(1L, 2L, 3L), model.garden.value?.duePlants?.map { it.plant.id })

        model.waterDuePlants(setOf(1, 2, 4, 5, 999))
        runCurrent()

        assertEquals(listOf(setOf(1L, 2L)), repository.batches)
        assertEquals(listOf(GardenEvent.BatchWatered(2)), events)
        assertFalse(model.busy.value)
    }

    @Test
    fun batchSkipsEmptyAndFutureOnlySelections() = withViewModel { model, repository, events ->
        model.waterDuePlants(emptySet())
        runCurrent()
        model.waterDuePlants(setOf(4, 5))
        runCurrent()

        assertTrue(repository.batches.isEmpty())
        assertTrue(events.isEmpty())
        assertFalse(model.busy.value)
    }

    @Test
    fun batchAcceptsOneRemainingSelectionAndReportsActualSavedCount() = withViewModel { model, repository, events ->
        model.waterDuePlants(setOf(1))
        runCurrent()
        repository.saveBatch = { 1 }
        model.waterDuePlants(setOf(1, 2))
        runCurrent()

        assertEquals(listOf(setOf(1L), setOf(1L, 2L)), repository.batches)
        assertEquals(listOf(GardenEvent.BatchWatered(1), GardenEvent.BatchWatered(1)), events)
    }

    @Test
    fun batchReportsWhenAllSelectedPlantsHaveBecomeIneligible() = withViewModel { model, repository, events ->
        repository.saveBatch = { 0 }
        model.waterDuePlants(setOf(1, 2))
        runCurrent()

        assertEquals(listOf(GardenEvent.Failure(R.string.no_selected_plants_due)), events)
        assertFalse(model.busy.value)
    }

    @Test
    fun batchIgnoresRepeatWhileSavingAndAllowsRetryAfterFailure() = withViewModel { model, repository, events ->
        val firstSave = CompletableDeferred<Int>()
        repository.saveBatch = { firstSave.await() }
        model.waterDuePlants(setOf(1, 2))
        runCurrent()
        assertTrue(model.busy.value)
        model.waterDuePlants(setOf(1, 2))
        runCurrent()
        assertEquals(1, repository.batches.size)

        firstSave.completeExceptionally(IllegalStateException("Could not save"))
        runCurrent()
        assertEquals(listOf(GardenEvent.Failure(R.string.save_error)), events)
        assertFalse(model.busy.value)

        repository.saveBatch = { it.size }
        model.waterDuePlants(setOf(1, 2))
        runCurrent()
        assertEquals(GardenEvent.BatchWatered(2), events.last())
    }

    private fun withViewModel(
        test: suspend TestScope.(PlantsViewModel, BatchRepository, List<GardenEvent>) -> Unit,
    ) = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val repository = BatchRepository()
        val model = PlantsViewModel(repository, AdaptiveWateringCalculator(), loadCatalogue = { emptyList() }, syncReminders = {})
        val events = mutableListOf<GardenEvent>()
        val gardenCollector = backgroundScope.launch { model.garden.collect {} }
        val eventCollector = backgroundScope.launch { model.events.collect { events += it } }
        try {
            runCurrent()
            test(model, repository, events)
        } finally {
            gardenCollector.cancel()
            eventCollector.cancel()
            model.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    private class BatchRepository : PlantRepository {
        private val today = LocalDate.now()
        private val plants = MutableStateFlow(listOf(plant(1, -1), plant(2, 0), plant(3, 0), plant(4, 1), plant(5, 2)))
        override val settings = MutableStateFlow(Settings())
        val batches = mutableListOf<Set<Long>>()
        var saveBatch: suspend (Set<Long>) -> Int = { it.size }

        override fun observePlants() = plants
        override suspend fun waterDuePlants(ids: Set<Long>): Int {
            batches += ids
            return saveBatch(ids)
        }

        override fun observeDetails(id: Long) = error("Unused in batch tests")
        override suspend fun addPlant(draft: PlantDraft, photo: PhotoChange) = error("Unused in batch tests")
        override suspend fun editPlant(id: Long, name: String, location: String, notes: String, photo: PhotoChange) = error("Unused in batch tests")
        override suspend fun deletePlant(id: Long) = error("Unused in batch tests")
        override suspend fun checkPlant(id: Long, moisture: Int, watered: Boolean) = error("Unused in batch tests")
        override suspend fun quickWaterPlant(id: Long) = error("Unused in batch tests")
        override suspend fun undoWatering(watering: WateringUndo) = error("Unused in batch tests")
        override suspend fun currentSettings() = settings.value
        override suspend fun setHemisphere(hemisphere: Hemisphere) = error("Unused in batch tests")
        override suspend fun setPreferredWateringDay(day: DayOfWeek, enabled: Boolean) = error("Unused in batch tests")
        override suspend fun setReminder(enabled: Boolean, time: LocalTime) = error("Unused in batch tests")
        override suspend fun grantPro() = error("Unused in batch tests")
        override suspend fun grantRewardSlot() = error("Unused in batch tests")
        override suspend fun takeSummary(today: LocalDate, expectedTime: LocalTime) = error("Unused in batch tests")

        private fun plant(id: Long, daysUntil: Long) = Plant(
            id = id, speciesId = null, name = "Plant $id", location = "", notes = "", photoName = null,
            preferredMoisture = 2, winterMultiplier = 1.2, learnedDays = 7.0,
            lastWatered = today.minusWeeks(1), followUp = today.plusDays(daysUntil), createdOn = today.minusWeeks(2),
        )
    }
}
