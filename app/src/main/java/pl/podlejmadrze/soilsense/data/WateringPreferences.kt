package pl.podlejmadrze.soilsense.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.flow.map
import pl.podlejmadrze.soilsense.domain.Settings

private val Context.wateringDataStore by preferencesDataStore("watering_preferences")
private val daysKey = stringSetPreferencesKey("preferred_watering_days")
private val sinceKey = longPreferencesKey("preferred_watering_days_since")

internal class WateringPreferences(context: Context) {
    private val store = context.wateringDataStore
    val schedule = store.data.map { preferences ->
        WateringSchedule(
            DayOfWeek.entries.filterTo(mutableSetOf()) { it.name in preferences[daysKey].orEmpty() },
            preferences[sinceKey]?.let(LocalDate::ofEpochDay),
        )
    }

    suspend fun setDay(day: DayOfWeek, enabled: Boolean) {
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

internal data class WateringSchedule(val days: Set<DayOfWeek>, val since: LocalDate?) {
    fun applyTo(settings: Settings) = settings.copy(
        preferredWateringDays = days,
        preferredWateringDaysSince = since,
    )
}
