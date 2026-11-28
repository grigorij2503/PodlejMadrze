package pl.pointblank.podlejmadrze.domain

import java.time.Clock
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveWateringCalculatorTest {
    private val calculator = AdaptiveWateringCalculator()
    private val today = LocalDate.of(2026, 4, 15)
    private val plant = Plant(
        id = 1, speciesId = "monstera_deliciosa", name = "Monstera", location = "", notes = "",
        photoName = null, preferredMoisture = 2, winterMultiplier = 1.5, learnedDays = 10.0,
        lastWatered = today.minusDays(10), followUp = null, createdOn = today.minusDays(30),
    )

    @Test
    fun mildWetnessRaisesIntervalByFifteenPercentAndRechecksInTwoDays() {
        val update = calculator.recordCheck(plant, 3, false, today, Hemisphere.NORTH)
        assertEquals(11.5, update.learnedDays, 1e-9)
        assertEquals(today.plusDays(2), update.followUp)
        assertEquals(plant.lastWatered, update.lastWatered)
    }

    @Test
    fun wetnessTwoStepsAbovePreferenceRaisesIntervalByTwentyPercent() {
        val update = calculator.recordCheck(plant, 4, false, today, Hemisphere.NORTH)
        assertEquals(12.0, update.learnedDays, 1e-9)
        assertEquals(today.plusDays(3), update.followUp)
    }

    @Test
    fun soakedSoilRaisesIntervalByTwentyFivePercent() {
        val update = calculator.recordCheck(plant, 5, false, today, Hemisphere.NORTH)
        assertEquals(12.5, update.learnedDays, 1e-9)
        assertEquals(today.plusDays(3), update.followUp)
    }

    @Test
    fun dryingTooFastShortensIntervalByFifteenPercent() {
        val update = calculator.recordCheck(plant, 1, false, today, Hemisphere.NORTH)
        assertEquals(8.5, update.learnedDays, 1e-9)
        assertEquals(today.plusDays(1), update.followUp)
        assertEquals(plant.lastWatered, update.lastWatered)
    }

    @Test
    fun recordingWateringWinsOverFollowUpEvenOnWetSoil() {
        val withFollowUp = plant.copy(followUp = today.plusDays(3))
        val update = calculator.recordCheck(withFollowUp, 5, true, today, Hemisphere.NORTH)
        assertEquals(12.5, update.learnedDays, 1e-9)
        assertEquals(today, update.lastWatered)
        assertNull(update.followUp)
    }

    @Test
    fun matchedSoilMovesOneQuarterTowardTheObservedCycle() {
        val early = plant.copy(lastWatered = today.minusDays(6))
        val late = plant.copy(lastWatered = today.minusDays(14))
        assertEquals(9.0, calculator.recordCheck(early, 2, true, today, Hemisphere.NORTH).learnedDays, 1e-9)
        assertEquals(11.0, calculator.recordCheck(late, 2, true, today, Hemisphere.NORTH).learnedDays, 1e-9)
        assertEquals(10.0, calculator.recordCheck(plant, 2, true, today, Hemisphere.NORTH).learnedDays, 1e-9)
    }

    @Test
    fun matchingWithoutACompletedCycleKeepsTheLearnedInterval() {
        listOf(null, today, today.plusDays(1)).forEach { lastWatered ->
            val update = calculator.recordCheck(plant.copy(lastWatered = lastWatered), 2, false, today, Hemisphere.NORTH)
            assertEquals(10.0, update.learnedDays, 1e-9)
            assertEquals(today.plusDays(1), update.followUp)
        }
    }

    @Test
    fun bothLearnedAndEffectiveIntervalsAreClamped() {
        val dry = calculator.recordCheck(plant.copy(learnedDays = 2.0), 1, true, today, Hemisphere.NORTH)
        val wet = calculator.recordCheck(plant.copy(learnedDays = 59.0), 5, false, today, Hemisphere.NORTH)
        assertEquals(2.0, dry.learnedDays, 1e-9)
        assertEquals(60.0, wet.learnedDays, 1e-9)
        assertEquals(60, calculator.effectiveDays(plant.copy(learnedDays = 50.0), today.withMonth(11), Hemisphere.NORTH))
    }

    @Test
    fun outlierObservationsCannotMoveTheAverageOutsideTheInputRange() {
        val recent = plant.copy(lastWatered = today.minusDays(1))
        val veryOld = plant.copy(lastWatered = today.minusDays(250))
        assertEquals(8.0, calculator.recordCheck(recent, 2, true, today, Hemisphere.NORTH).learnedDays, 1e-9)
        assertEquals(22.5, calculator.recordCheck(veryOld, 2, true, today, Hemisphere.NORTH).learnedDays, 1e-9)
    }

    @Test
    fun northernWinterIncludesNovemberThroughFebruary() {
        listOf(11, 12, 1, 2).forEach { assertTrue(calculator.isWinter(today.withMonth(it), Hemisphere.NORTH)) }
        listOf(3, 10).forEach { assertFalse(calculator.isWinter(today.withMonth(it), Hemisphere.NORTH)) }
    }

    @Test
    fun southernWinterIsShiftedBySixMonths() {
        (5..8).forEach { assertTrue(calculator.isWinter(today.withMonth(it), Hemisphere.SOUTH)) }
        listOf(4, 9, 12).forEach { assertFalse(calculator.isWinter(today.withMonth(it), Hemisphere.SOUTH)) }
    }

    @Test
    fun winterDoesNotCompoundTheLearnedBaseline() {
        val winter = today.withMonth(12)
        val winterPlant = plant.copy(lastWatered = winter.minusDays(15))
        val update = calculator.recordCheck(winterPlant, 2, true, winter, Hemisphere.NORTH)
        assertEquals(10.0, update.learnedDays, 1e-9)
        assertEquals(15, calculator.effectiveDays(winterPlant, winter, Hemisphere.NORTH))
        assertEquals(10, calculator.effectiveDays(winterPlant, winter, Hemisphere.SOUTH))
        assertEquals(10, calculator.effectiveDays(winterPlant, today, Hemisphere.NORTH))
    }

    @Test
    fun dueDateUsesFollowUpBeforeSeasonalScheduleAndNewPlantsAreDueOnCreation() {
        val winter = today.withMonth(11)
        val watered = plant.copy(lastWatered = winter.minusDays(1))
        assertEquals(winter.plusDays(14), calculator.dueDate(watered, winter, Hemisphere.NORTH))
        assertEquals(winter.plusDays(9), calculator.dueDate(watered, winter, Hemisphere.SOUTH))
        assertEquals(winter.plusDays(2), calculator.dueDate(watered.copy(followUp = winter.plusDays(2)), winter, Hemisphere.NORTH))
        val newPlant = plant.copy(lastWatered = null, createdOn = winter)
        assertEquals(winter, calculator.dueDate(newPlant, winter, Hemisphere.NORTH))
    }

    @Test
    fun emptyPreferredDaysKeepsTheIdealDateEvenIfItIsPast() {
        val ideal = today.minusDays(2)
        assertEquals(ideal, calculator.snapToPreferredDay(ideal, PlantCategory.FERN, emptySet(), today))
    }

    @Test
    fun succulentsAndCactiUseTheNearestPreferredDayOnOrAfterTheIdealDate() {
        val ideal = today.plusDays(2) // Friday
        listOf(PlantCategory.SUCCULENT, PlantCategory.CACTUS).forEach { category ->
            assertEquals(ideal.plusDays(2), calculator.snapToPreferredDay(ideal, category, setOf(MONDAY, SUNDAY, THURSDAY), today))
        }
    }

    @Test
    fun moistureSensitivePlantsUseTheClosestEarlierPreferredDay() {
        val ideal = today.plusDays(3) // Saturday
        listOf(PlantCategory.FERN, PlantCategory.HERB, PlantCategory.TROPICAL, PlantCategory.FLOWERING).forEach { category ->
            assertEquals(ideal.minusDays(1), calculator.snapToPreferredDay(ideal, category, setOf(THURSDAY, FRIDAY, SUNDAY), today))
        }
    }

    @Test
    fun backwardSnapCanLandOnToday() {
        val friday = today.plusDays(2)
        val clock = Clock.fixed(friday.atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC)
        val calculator = AdaptiveWateringCalculator(clock)
        assertEquals(friday, calculator.snapToPreferredDay(friday.plusDays(1), PlantCategory.FERN, setOf(FRIDAY)))
    }

    @Test
    fun backwardSnapFallsForwardWhenThePreviousPreferredDayIsPast() {
        val saturday = today.plusDays(3)
        assertEquals(saturday.plusDays(6), calculator.snapToPreferredDay(saturday, PlantCategory.FERN, setOf(FRIDAY), saturday))
    }

    @Test
    fun fallbackSkipsPastPreferredDaysWhenTheIdealDateIsAlsoPast() {
        val saturday = today.plusDays(3)
        assertEquals(saturday.plusDays(2), calculator.snapToPreferredDay(today.minusDays(2), PlantCategory.FERN, setOf(MONDAY), saturday))
    }

    @Test
    fun everyCategoryKeepsAnIdealDateThatAlreadyMatches() {
        val saturday = today.plusDays(3)
        PlantCategory.entries.forEach { category ->
            assertEquals(saturday, calculator.snapToPreferredDay(saturday, category, setOf(FRIDAY, SATURDAY, SUNDAY), saturday))
        }
    }

    @Test
    fun aSnappedCheckStaysDueIfMissedAndLearningUsesTheActualWateringDay() {
        val friday = today.plusDays(2)
        val fern = plant.copy(category = PlantCategory.FERN, lastWatered = today.minusDays(2), learnedDays = 5.0)
        val settings = Settings(preferredWateringDays = setOf(FRIDAY), preferredWateringDaysSince = today)
        assertEquals(friday, calculator.dueDate(fern, today, settings))
        assertEquals(friday, calculator.dueDate(fern, friday.plusDays(2), settings))
        assertEquals(friday.plusDays(1), calculator.dueDate(fern, today, Settings()))

        val watered = calculator.recordCheck(fern, fern.preferredMoisture, true, friday.plusDays(2), settings.hemisphere)
        assertEquals(5.25, watered.learnedDays, 1e-9)
    }

    @Test
    fun aFollowUpCanSnapButNeverToTheDayTheCheckWasRecorded() {
        val friday = today.plusDays(2)
        val fern = plant.copy(category = PlantCategory.FERN, lastCheckedOn = friday, followUp = friday.plusDays(1))
        val settings = Settings(preferredWateringDays = setOf(FRIDAY), preferredWateringDaysSince = today)
        assertEquals(friday.plusWeeks(1), calculator.dueDate(fern, friday, settings))
    }

    @Test
    fun aNewPlantIsImmediatelyDueEvenWithPreferredDays() {
        val fresh = plant.copy(category = PlantCategory.FERN, lastWatered = null, createdOn = today)
        val settings = Settings(preferredWateringDays = setOf(FRIDAY), preferredWateringDaysSince = today)
        assertEquals(today, calculator.dueDate(fresh, today, settings))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidMoistureReports() {
        calculator.recordCheck(plant, 6, false, today, Hemisphere.NORTH)
    }
}
