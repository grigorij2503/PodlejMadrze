package pl.podlejmadrze.soilsense.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

data class CareUpdate(
    val learnedDays: Double,
    val lastWatered: LocalDate?,
    val followUp: LocalDate?,
)

class AdaptiveWateringCalculator {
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
