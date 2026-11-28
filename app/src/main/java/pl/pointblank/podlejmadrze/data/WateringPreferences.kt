package pl.pointblank.podlejmadrze.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import pl.pointblank.podlejmadrze.domain.Settings

private val Context.wateringDataStore by preferencesDataStore("watering_preferences")
private val daysKey = stringSetPreferencesKey("preferred_watering_days")
private val sinceKey = longPreferencesKey("preferred_watering_days_since")

internal interface WateringPreferences {
    val schedule: Flow<WateringSchedule>
    suspend fun setDay(day: DayOfWeek, enabled: Boolean)
}

internal class StoredWateringPreferences(context: Context) : WateringPreferences {
    private val store = context.wateringDataStore
    override val schedule = store.data.map { preferences ->
        WateringSchedule(
            DayOfWeek.entries.filterTo(mutableSetOf()) { it.name in preferences[daysKey].orEmpty() },
            preferences[sinceKey]?.let(LocalDate::ofEpochDay),
        )
    }

    override suspend fun setDay(day: DayOfWeek, enabled: Boolean) {
        store.edit { preferences ->
            val days = preferences[daysKey].orEmpty()
            val updated = if (enabled) days + day.name else days - day.name
            if (days == updated) return@edit
            preferences[daysKey] = updated
            if (updated.isEmpty()) preferences.remove(sinceKey)
            else preferences[sinceKey] = LocalDate.now().toEpochDay()
        }
    }
}

internal class DemoWateringPreferences : WateringPreferences {
    override val schedule = MutableStateFlow(WateringSchedule(emptySet(), null))

    override suspend fun setDay(day: DayOfWeek, enabled: Boolean) {
        schedule.update { current ->
            val days = if (enabled) current.days + day else current.days - day
            if (days == current.days) current else WateringSchedule(days, LocalDate.now().takeIf { days.isNotEmpty() })
        }
    }
}

internal data class WateringSchedule(val days: Set<DayOfWeek>, val since: LocalDate?) {
    fun applyTo(settings: Settings) = settings.copy(
        preferredWateringDays = days,
        preferredWateringDaysSince = since,
    )
}
