package pl.pointblank.podlejmadrze.ui

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.pointblank.podlejmadrze.R
import pl.pointblank.podlejmadrze.domain.AdaptiveWateringCalculator
import pl.pointblank.podlejmadrze.domain.AddPlantResult
import pl.pointblank.podlejmadrze.domain.Hemisphere
import pl.pointblank.podlejmadrze.domain.PhotoChange
import pl.pointblank.podlejmadrze.domain.Plant
import pl.pointblank.podlejmadrze.domain.PlantDraft
import pl.pointblank.podlejmadrze.domain.PlantRepository
import pl.pointblank.podlejmadrze.domain.Settings
import pl.pointblank.podlejmadrze.domain.Species
import pl.pointblank.podlejmadrze.domain.WateringUndo

data class UpcomingPlant(val plant: Plant, val daysUntil: Long)

data class GardenState(val plants: List<UpcomingPlant>, val settings: Settings, val today: LocalDate) {
    val duePlants: List<UpcomingPlant> = plants.takeWhile { it.daysUntil <= 0 }
    val dueCount: Int get() = duePlants.size
    val full: Boolean get() = plants.size >= settings.plantLimit
}

data class CatalogueState(val entries: List<Species> = emptyList(), val loading: Boolean = true, val failed: Boolean = false)

sealed interface GardenEvent {
    data class Added(val id: Long) : GardenEvent
    data class Edited(val id: Long) : GardenEvent
    data class Deleted(val id: Long) : GardenEvent
    data object AtLimit : GardenEvent
    data object CheckSaved : GardenEvent
    data class QuickWatered(val undo: WateringUndo) : GardenEvent
    data class BatchWatered(val count: Int) : GardenEvent
    data object WateringUndone : GardenEvent
    data class Failure(@param:StringRes val string: Int) : GardenEvent
}

open class PlantsViewModel(
    private val repository: PlantRepository,
    val calculator: AdaptiveWateringCalculator,
    private val loadCatalogue: suspend () -> List<Species>,
    private val syncReminders: suspend () -> Unit,
    initializeGarden: suspend () -> Unit = {},
) : ViewModel() {
    private val today = MutableStateFlow(LocalDate.now())
    private val _catalogue = MutableStateFlow(CatalogueState())
    val species = _catalogue.asStateFlow()
    private val eventsChannel = Channel<GardenEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val _gardenFailed = MutableStateFlow(false)
    val gardenFailed = _gardenFailed.asStateFlow()

    private val upcomingPlants = combine(repository.observePlants(), repository.settings, today) { plants, settings, date ->
        val upcoming = plants.map { plant ->
            val due = calculator.dueDate(plant, date, settings)
            UpcomingPlant(plant, ChronoUnit.DAYS.between(date, due))
        }.sortedWith(compareBy<UpcomingPlant> { it.daysUntil }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.plant.name })
        GardenState(upcoming, settings, date)
    }
    val garden = flow {
        _gardenFailed.value = false
        initializeGarden()
        emitAll(upcomingPlants)
    }.catch { failure ->
        android.util.Log.w("SoilSense", "Could not load the garden", failure)
        _gardenFailed.value = true
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            try {
                _catalogue.value = CatalogueState(loadCatalogue(), loading = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _catalogue.value = CatalogueState(loading = false, failed = true)
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(30_000)
                today.value = LocalDate.now()
            }
        }
    }

    fun details(id: Long) = repository.observeDetails(id)

    fun onForeground() {
        today.value = LocalDate.now()
        viewModelScope.launch {
            try {
                syncReminders()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                android.util.Log.w("SoilSense", "Could not refresh summary schedule", failure)
            }
        }
    }

    fun addPlant(draft: PlantDraft, photo: PhotoChange) = change(photo is PhotoChange.Import) {
        when (val result = repository.addPlant(draft, photo)) {
            AddPlantResult.AtLimit -> GardenEvent.AtLimit
            is AddPlantResult.Added -> GardenEvent.Added(result.id)
        }
    }

    fun editPlant(id: Long, name: String, location: String, notes: String, photo: PhotoChange) =
        change(photo is PhotoChange.Import) {
            repository.editPlant(id, name, location, notes, photo)
            GardenEvent.Edited(id)
        }

    fun deletePlant(id: Long) = change {
        repository.deletePlant(id)
        GardenEvent.Deleted(id)
    }

    fun saveCheck(id: Long, moisture: Int, watered: Boolean) = change {
        repository.checkPlant(id, moisture, watered)
        today.value = LocalDate.now()
        GardenEvent.CheckSaved
    }

    fun quickWaterPlant(id: Long) = change {
        val undo = repository.quickWaterPlant(id)
        today.value = LocalDate.now()
        if (undo != null) GardenEvent.QuickWatered(undo) else GardenEvent.Failure(R.string.plant_missing)
    }

    fun waterDuePlants(selectedIds: Set<Long>) = change {
        val dueIds = garden.value?.duePlants.orEmpty().mapNotNullTo(mutableSetOf()) {
            it.plant.id.takeIf(selectedIds::contains)
        }
        if (dueIds.isEmpty()) return@change null
        val count = repository.waterDuePlants(dueIds)
        today.value = LocalDate.now()
        if (count > 0) GardenEvent.BatchWatered(count) else GardenEvent.Failure(R.string.no_selected_plants_due)
    }

    fun undoWatering(watering: WateringUndo) {
        viewModelScope.launch {
            busy.first { !it }
            change {
                if (repository.undoWatering(watering)) GardenEvent.WateringUndone
                else GardenEvent.Failure(R.string.watering_undo_unavailable)
            }
        }
    }

    fun setPreferredWateringDay(day: DayOfWeek, enabled: Boolean) = change {
        repository.setPreferredWateringDay(day, enabled)
        today.value = LocalDate.now()
        null
    }

    fun setHemisphere(hemisphere: Hemisphere) = change {
        repository.setHemisphere(hemisphere)
        null
    }

    fun setReminder(enabled: Boolean, time: LocalTime) = change {
        repository.setReminder(enabled, time)
        syncReminders()
        null
    }

    private fun change(importingPhoto: Boolean = false, operation: suspend () -> GardenEvent?) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                operation()?.let { eventsChannel.send(it) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val message = if (importingPhoto && (failure is IOException || failure is SecurityException)) {
                    R.string.photo_could_not_save
                } else {
                    R.string.save_error
                }
                eventsChannel.send(GardenEvent.Failure(message))
            } finally {
                _busy.value = false
            }
        }
    }
}
