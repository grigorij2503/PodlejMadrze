package pl.pointblank.podlejmadrze.data

import androidx.room.withTransaction
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import pl.pointblank.podlejmadrze.domain.AdaptiveWateringCalculator
import pl.pointblank.podlejmadrze.domain.AddPlantResult
import pl.pointblank.podlejmadrze.domain.CareUpdate
import pl.pointblank.podlejmadrze.domain.Hemisphere
import pl.pointblank.podlejmadrze.domain.PhotoChange
import pl.pointblank.podlejmadrze.domain.PlantCategory
import pl.pointblank.podlejmadrze.domain.PlantDraft
import pl.pointblank.podlejmadrze.domain.PlantRepository
import pl.pointblank.podlejmadrze.domain.Settings
import pl.pointblank.podlejmadrze.domain.WateringUndo

internal class RoomPlantRepository(
    private val database: SoilDatabase,
    private val photos: PlantPhotoStore,
    private val calculator: AdaptiveWateringCalculator,
    private val catalogue: PlantCatalogue,
    private val wateringPreferences: WateringPreferences,
) : PlantRepository {
    private val plants = database.plants()
    private val prefs = database.preferences()

    override fun observePlants() = plants.observeAll().map { rows ->
        val categories = categories()
        rows.map { it.toDomain(categories) }
    }
    override fun observeDetails(id: Long) = plants.observeDetails(id).map { row ->
        row?.toDomain(categories()[row.plant.speciesId])
    }
    override val settings: Flow<Settings> = combine(prefs.observe(), wateringPreferences.schedule) { row, schedule ->
        schedule.applyTo((row ?: SettingsRow()).toDomain())
    }

    override suspend fun addPlant(draft: PlantDraft, photo: PhotoChange): AddPlantResult =
        withContext(NonCancellable) {
            require(draft.name.isNotBlank())
            if (plants.count() >= roomSettings().plantLimit) return@withContext AddPlantResult.AtLimit
            val imported = importPhoto(photo)
            try {
                val result = database.withTransaction {
                    if (plants.count() >= roomSettings().plantLimit) return@withTransaction AddPlantResult.AtLimit
                    val species = draft.species
                    val id = plants.insert(
                        UserPlant(
                            speciesId = species?.id,
                            name = draft.name.trim(),
                            location = draft.location.trim(),
                            notes = draft.notes.trim(),
                            photoName = imported,
                            preferredMoisture = species?.preferredMoisture ?: draft.preferredMoisture.coerceIn(1, 3),
                            winterMultiplier = species?.winterMultiplier ?: 1.2,
                            learnedDays = (species?.baseIntervalDays ?: draft.startingDays)
                                .coerceIn(AdaptiveWateringCalculator.MIN_DAYS, AdaptiveWateringCalculator.MAX_DAYS)
                                .toDouble(),
                            createdDay = LocalDate.now().toEpochDay(),
                        )
                    )
                    AddPlantResult.Added(id)
                }
                if (result == AddPlantResult.AtLimit) photos.delete(imported)
                else if (photo is PhotoChange.Import) photos.discardCapture(photo.uri)
                result
            } catch (failure: Exception) {
                photos.delete(imported)
                throw failure
            }
        }

    override suspend fun editPlant(id: Long, name: String, location: String, notes: String, photo: PhotoChange) {
        withContext(NonCancellable) {
            require(name.isNotBlank())
            val imported = importPhoto(photo)
            val previous = try {
                database.withTransaction {
                    val old = checkNotNull(plants.find(id))
                    val file = if (photo == PhotoChange.Keep) old.photoName else imported
                    plants.update(old.copy(name = name.trim(), location = location.trim(), notes = notes.trim(), photoName = file))
                    old.photoName.takeIf { it != file }
                }
            } catch (failure: Exception) {
                photos.delete(imported)
                throw failure
            }
            photos.delete(previous)
            if (photo is PhotoChange.Import) photos.discardCapture(photo.uri)
        }
    }

    override suspend fun deletePlant(id: Long) {
        withContext(NonCancellable) {
            val oldPhoto = database.withTransaction {
                val plant = plants.find(id)
                plants.delete(id)
                plant?.photoName
            }
            photos.delete(oldPhoto)
        }
    }

    override suspend fun checkPlant(id: Long, moisture: Int, watered: Boolean) {
        database.withTransaction {
            val plant = checkNotNull(plants.find(id))
            saveCheck(plant, moisture, watered, LocalDate.now(), roomSettings().hemisphere)
        }
    }

    override suspend fun quickWaterPlant(id: Long): WateringUndo? = database.withTransaction {
        val row = plants.find(id) ?: return@withTransaction null
        val plant = row.toDomain()
        val checkId = saveCheck(row, plant.preferredMoisture, true, LocalDate.now(), roomSettings().hemisphere)
        WateringUndo(id, checkId, CareUpdate(plant.learnedDays, plant.lastWatered, plant.followUp))
    }

    override suspend fun waterDuePlants(ids: Set<Long>): Int {
        if (ids.isEmpty()) return 0
        val schedule = wateringPreferences.schedule.first()
        val categories = categories()
        return database.withTransaction {
            val today = LocalDate.now()
            val settings = schedule.applyTo(roomSettings())
            val selected = plants.all().filter {
                it.plant.id in ids && !calculator.dueDate(it.toDomain(categories), today, settings).isAfter(today)
            }
            selected.forEach { row ->
                saveCheck(row.plant, row.plant.preferredMoisture, true, today, settings.hemisphere)
            }
            selected.size
        }
    }

    override suspend fun undoWatering(watering: WateringUndo): Boolean = database.withTransaction {
        val plant = plants.find(watering.plantId) ?: return@withTransaction false
        if (plants.latestCheckId(plant.id) != watering.checkId) return@withTransaction false
        plants.update(plant.withCare(watering.previous))
        plants.deleteCheck(watering.checkId)
        true
    }

    private suspend fun saveCheck(
        plant: UserPlant, moisture: Int, watered: Boolean, today: LocalDate, hemisphere: Hemisphere,
    ): Long {
        val result = calculator.recordCheck(plant.toDomain(), moisture, watered, today, hemisphere)
        plants.update(plant.withCare(result))
        return plants.insertCheck(MoistureLog(
            plantId = plant.id,
            checkedAtMillis = Instant.now().toEpochMilli(),
            checkedDay = today.toEpochDay(),
            moisture = moisture,
            watered = watered,
            learnedDays = result.learnedDays,
        ))
    }

    private fun UserPlant.withCare(result: CareUpdate) = copy(
        learnedDays = result.learnedDays,
        lastWateredDay = result.lastWatered?.toEpochDay(),
        followUpDay = result.followUp?.toEpochDay(),
    )

    override suspend fun currentSettings() = wateringPreferences.schedule.first().applyTo(roomSettings())

    private suspend fun roomSettings() = (prefs.get() ?: SettingsRow()).toDomain()

    override suspend fun setHemisphere(hemisphere: Hemisphere) = updateSettings { it.copy(hemisphere = hemisphere.name) }
    override suspend fun setPreferredWateringDay(day: DayOfWeek, enabled: Boolean) = wateringPreferences.setDay(day, enabled)
    override suspend fun setReminder(enabled: Boolean, time: LocalTime) = updateSettings {
        it.copy(remindersEnabled = enabled, reminderMinuteOfDay = time.hour * 60 + time.minute)
    }
    override suspend fun grantPro() = updateSettings { it.copy(pro = true) }
    override suspend fun grantRewardSlot() = updateSettings {
        if (it.pro) it else it.copy(rewardedSlots = (it.rewardedSlots + 1).coerceAtMost(Int.MAX_VALUE - 6))
    }

    override suspend fun takeSummary(today: LocalDate, expectedTime: LocalTime): Int? {
        val schedule = wateringPreferences.schedule.first()
        val categories = categories()
        return database.withTransaction {
            val row = prefs.get() ?: SettingsRow()
            val settings = schedule.applyTo(row.toDomain())
            if (!settings.remindersEnabled || settings.lastSummaryDay == today ||
                settings.reminderTime != expectedTime
            ) return@withTransaction null
            val due = plants.all().count {
                !calculator.dueDate(it.toDomain(categories), today, settings).isAfter(today)
            }
            prefs.save(row.copy(lastSummaryDay = today.toEpochDay()))
            due
        }
    }

    private suspend fun categories(): Map<String, PlantCategory> = try {
        catalogue.load().associate { it.id to it.category }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        emptyMap()
    }

    private suspend fun importPhoto(photo: PhotoChange): String? =
        if (photo is PhotoChange.Import) photos.import(photo.uri) else null

    private suspend fun updateSettings(update: (SettingsRow) -> SettingsRow) = database.withTransaction {
        prefs.save(update(prefs.get() ?: SettingsRow()))
    }
}
