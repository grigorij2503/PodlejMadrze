package pl.pointblank.podlejmadrze.domain

import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

data class CareUpdate(
    val learnedDays: Double,
    val lastWatered: LocalDate?,
    val followUp: LocalDate?,
)

class AdaptiveWateringCalculator(private val clock: Clock = Clock.systemDefaultZone()) {
    companion object {
        const val MIN_DAYS = 2
        const val MAX_DAYS = 60
        const val MATCH_WEIGHT = 0.25
    }

    fun isWinter(on: LocalDate, hemisphere: Hemisphere): Boolean = when (hemisphere) {
        Hemisphere.NORTH -> on.monthValue >= 11 || on.monthValue <= 2
        Hemisphere.SOUTH -> on.monthValue in 5..8
    }

    fun effectiveDays(plant: Plant, on: LocalDate, hemisphere: Hemisphere): Int =
        (plant.learnedDays * seasonalFactor(plant, on, hemisphere))
            .roundToInt()
            .coerceIn(MIN_DAYS, MAX_DAYS)

    fun dueDate(plant: Plant, today: LocalDate, hemisphere: Hemisphere): LocalDate =
        plant.followUp ?: plant.lastWatered?.plusDays(effectiveDays(plant, today, hemisphere).toLong())
        ?: plant.createdOn

    fun dueDate(plant: Plant, today: LocalDate, settings: Settings): LocalDate {
        val ideal = dueDate(plant, today, settings.hemisphere)
        if (settings.preferredWateringDays.isEmpty() || (plant.lastWatered == null && plant.followUp == null)) return ideal

        // Keep a missed check due as the calendar advances. A new care cycle may
        // start snapping tomorrow, and a new preference takes effect today.
        val lastCareDay = if (plant.followUp != null) plant.lastCheckedOn else plant.lastWatered
        val firstEligibleDay = maxOf(
            (lastCareDay ?: plant.createdOn).plusDays(1),
            settings.preferredWateringDaysSince ?: today,
        )
        return snapToPreferredDay(
            ideal, plant.category ?: PlantCategory.SUCCULENT, settings.preferredWateringDays, firstEligibleDay,
        )
    }

    fun snapToPreferredDay(
        idealDate: LocalDate,
        category: PlantCategory,
        preferredDays: Set<DayOfWeek>,
        today: LocalDate = LocalDate.now(clock),
    ): LocalDate {
        if (preferredDays.isEmpty()) return idealDate
        fun forward(from: LocalDate): LocalDate =
            from.plusDays(preferredDays.minOf { (it.value - from.dayOfWeek.value + 7) % 7 }.toLong())

        return when (category) {
            PlantCategory.SUCCULENT, PlantCategory.CACTUS -> forward(idealDate)
            PlantCategory.FERN, PlantCategory.HERB, PlantCategory.TROPICAL, PlantCategory.FLOWERING -> {
                val distance = preferredDays.minOf { (idealDate.dayOfWeek.value - it.value + 7) % 7 }
                val earlier = idealDate.minusDays(distance.toLong())
                if (earlier.isBefore(today)) forward(maxOf(idealDate, today)) else earlier
            }
        }
    }

    fun followUpDays(moisture: Int): Long = if (moisture >= 4) 3 else 2

    fun recordCheck(
        plant: Plant,
        moisture: Int,
        watered: Boolean,
        today: LocalDate,
        hemisphere: Hemisphere,
    ): CareUpdate {
        require(moisture in 1..5)
        require(plant.preferredMoisture in 1..3)
        val difference = moisture - plant.preferredMoisture
        val learnedDays = when {
            difference > 0 -> {
                val increase = when (difference) {
                    1 -> 0.15
                    2 -> 0.20
                    else -> 0.25
                }
                plant.learnedDays * (1 + increase)
            }
            difference < 0 -> plant.learnedDays * 0.85
            else -> {
                // A scheduled check date never participates in learning.
                val elapsed = plant.lastWatered?.let { ChronoUnit.DAYS.between(it, today) } ?: 0
                if (elapsed <= 0) {
                    plant.learnedDays
                } else {
                    val observed = (elapsed / seasonalFactor(plant, today, hemisphere))
                        .coerceIn(MIN_DAYS.toDouble(), MAX_DAYS.toDouble())
                    plant.learnedDays + MATCH_WEIGHT * (observed - plant.learnedDays)
                }
            }
        }.coerceIn(MIN_DAYS.toDouble(), MAX_DAYS.toDouble())

        val followUp = when {
            watered -> null
            difference > 0 -> today.plusDays(followUpDays(moisture))
            else -> today.plusDays(1)
        }
        return CareUpdate(learnedDays, if (watered) today else plant.lastWatered, followUp)
    }

    private fun seasonalFactor(plant: Plant, today: LocalDate, hemisphere: Hemisphere): Double =
        if (isWinter(today, hemisphere)) plant.winterMultiplier else 1.0
}
