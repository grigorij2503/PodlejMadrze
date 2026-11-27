package pl.podlejmadrze.soilsense.ui

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.podlejmadrze.soilsense.R
import pl.podlejmadrze.soilsense.data.PlantCatalogue
import pl.podlejmadrze.soilsense.domain.AdaptiveWateringCalculator
import pl.podlejmadrze.soilsense.domain.AddPlantResult
import pl.podlejmadrze.soilsense.domain.Hemisphere
import pl.podlejmadrze.soilsense.domain.PhotoChange
import pl.podlejmadrze.soilsense.domain.Plant
import pl.podlejmadrze.soilsense.domain.PlantDraft
import pl.podlejmadrze.soilsense.domain.PlantRepository
import pl.podlejmadrze.soilsense.domain.Settings
import pl.podlejmadrze.soilsense.domain.Species
import pl.podlejmadrze.soilsense.work.ReminderScheduler

data class UpcomingPlant(val plant: Plant, val daysUntil: Long)

data class GardenState(val plants: List<UpcomingPlant>, val settings: Settings, val today: LocalDate) {
    val dueCount: Int get() = plants.count { it.daysUntil <= 0 }
    val full: Boolean get() = plants.size >= settings.plantLimit
}

data class CatalogueState(val entries: List<Species> = emptyList(), val loading: Boolean = true, val failed: Boolean = false)

sealed interface GardenEvent {
    data class Added(val id: Long) : GardenEvent
    data class Edited(val id: Long) : GardenEvent
    data class Deleted(val id: Long) : GardenEvent
    data object AtLimit : GardenEvent
    data object CheckSaved : GardenEvent
    data class Failure(@param:StringRes val string: Int) : GardenEvent
}

class PlantsViewModel(
    private val repository: PlantRepository,
    private val catalogue: PlantCatalogue,
    val calculator: AdaptiveWateringCalculator,
    private val reminders: ReminderScheduler,
) : ViewModel() {
    private val today = MutableStateFlow(LocalDate.now())
    private val _catalogue = MutableStateFlow(CatalogueState())
    val species = _catalogue.asStateFlow()
    private val eventsChannel = Channel<GardenEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    val garden = combine(repository.observePlants(), repository.settings, today) { plants, settings, date ->
        val upcoming = plants.map { plant ->
            val due = calculator.dueDate(plant, date, settings.hemisphere)
            UpcomingPlant(plant, ChronoUnit.DAYS.between(date, due))
        }.sortedWith(compareBy<UpcomingPlant> { it.daysUntil }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.plant.name })
        GardenState(upcoming, settings, date)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            try {
                _catalogue.value = CatalogueState(catalogue.load(), loading = false)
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
                reminders.sync()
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

    fun setHemisphere(hemisphere: Hemisphere) = change {
        repository.setHemisphere(hemisphere)
        null
    }

    fun setReminder(enabled: Boolean, time: LocalTime) = change {
        repository.setReminder(enabled, time)
        reminders.sync()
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
