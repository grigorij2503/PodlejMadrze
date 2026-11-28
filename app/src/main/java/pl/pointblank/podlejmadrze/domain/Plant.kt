package pl.pointblank.podlejmadrze.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

enum class PlantCategory { SUCCULENT, TROPICAL, FERN, CACTUS, HERB, FLOWERING }
enum class LightPreference { LOW, MEDIUM, BRIGHT_INDIRECT, DIRECT_SUN }
enum class Hemisphere { NORTH, SOUTH }

data class Species(
    val id: String,
    val latinName: String,
    val commonNameEn: String,
    val commonNamePl: String,
    val commonNameDe: String,
    val category: PlantCategory,
    val baseIntervalDays: Int,
    val preferredMoisture: Int,
    val light: LightPreference,
    val winterMultiplier: Double,
    val latinAliases: List<String> = emptyList(),
) {
    val scientificNames: List<String> get() = listOf(latinName) + latinAliases

    fun commonName(locale: Locale): String = when (locale.language) {
        "pl" -> commonNamePl
        "de" -> commonNameDe
        else -> commonNameEn
    }
}

data class Plant(
    val id: Long,
    val speciesId: String?,
    val name: String,
    val location: String,
    val notes: String,
    val photoName: String?,
    val preferredMoisture: Int,
    val winterMultiplier: Double,
    val learnedDays: Double,
    val lastWatered: LocalDate?,
    val followUp: LocalDate?,
    val createdOn: LocalDate,
    val category: PlantCategory? = null,
    val lastCheckedOn: LocalDate? = null,
)

data class PlantDraft(
    val species: Species?,
    val name: String,
    val location: String,
    val notes: String,
    val startingDays: Int,
    val preferredMoisture: Int,
)

data class MoistureCheck(
    val id: Long,
    val recordedAt: Instant,
    val checkedOn: LocalDate,
    val moisture: Int,
    val watered: Boolean,
    val learnedDays: Double,
)

data class PlantDetails(val plant: Plant, val history: List<MoistureCheck>)

data class Settings(
    val hemisphere: Hemisphere = Hemisphere.NORTH,
    val remindersEnabled: Boolean = false,
    val reminderTime: LocalTime = LocalTime.of(9, 0),
    val lastSummaryDay: LocalDate? = null,
    val pro: Boolean = false,
    val rewardedSlots: Int = 0,
    val preferredWateringDays: Set<DayOfWeek> = emptySet(),
    val preferredWateringDaysSince: LocalDate? = null,
) {
    val plantLimit: Int get() = if (pro) Int.MAX_VALUE else 6 + rewardedSlots
}
