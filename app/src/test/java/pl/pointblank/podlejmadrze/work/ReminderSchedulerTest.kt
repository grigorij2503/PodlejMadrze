package pl.pointblank.podlejmadrze.work

import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.pointblank.podlejmadrze.domain.Settings

class ReminderSchedulerTest {
    private val zone = ZoneId.of("Europe/Warsaw")
    private val before = ZonedDateTime.of(2026, 11, 27, 8, 0, 0, 0, zone)

    @Test
    fun scheduleRespectsPreferredLocalTime() {
        assertEquals(before.withHour(9), nextReminder(Settings(), before))
        assertEquals(before.withHour(18).withMinute(30), nextReminder(Settings(reminderTime = LocalTime.of(18, 30)), before))
    }

    @Test
    fun missedSummaryCanRunToday() {
        val now = before.withHour(12)
        assertEquals(now, nextReminder(Settings(), now))
    }

    @Test
    fun claimedDaySchedulesTheNextMorning() {
        val settings = Settings(lastSummaryDay = before.toLocalDate())
        assertEquals(before.plusDays(1).withHour(9), nextReminder(settings, before.withHour(12)))
    }

    @Test
    fun springClockChangeKeepsLocalReminderTime() {
        val now = ZonedDateTime.of(2026, 3, 28, 10, 0, 0, 0, zone)
        val next = nextReminder(Settings(lastSummaryDay = now.toLocalDate()), now)
        assertEquals(LocalTime.of(9, 0), next.toLocalTime())
        assertEquals(now.toLocalDate().plusDays(1), next.toLocalDate())
        assertEquals(2 * 3600, next.offset.totalSeconds)
    }
}
