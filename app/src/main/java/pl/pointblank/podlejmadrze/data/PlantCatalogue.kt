package pl.pointblank.podlejmadrze.data

import android.content.Context
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import pl.pointblank.podlejmadrze.domain.LightPreference
import pl.pointblank.podlejmadrze.domain.PlantCategory
import pl.pointblank.podlejmadrze.domain.Species

class PlantCatalogue(private val context: Context) {
    private val mutex = Mutex()
    private var entries: List<Species>? = null

    suspend fun load(): List<Species> = withContext(Dispatchers.IO) {
        mutex.withLock {
            entries ?: readAsset().also { entries = it }
        }
    }

    private fun readAsset(): List<Species> {
        val json = context.assets.open("plants_db.json").bufferedReader().use { JSONArray(it.readText()) }
        return List(json.length()) { index ->
            val record = json.getJSONObject(index)
            Species(
                id = record.getString("id"),
                latinName = record.getString("latinName"),
                commonNameEn = record.getString("commonNameEn"),
                commonNamePl = record.getString("commonNamePl"),
                commonNameDe = record.getString("commonNameDe"),
                category = PlantCategory.valueOf(record.getString("category")),
                baseIntervalDays = record.getInt("baseIntervalDays"),
                preferredMoisture = record.getInt("preferredMoistureBeforeWatering"),
                light = LightPreference.valueOf(record.getString("lightPreference")),
                winterMultiplier = record.getDouble("winterMultiplier"),
                latinAliases = record.optJSONArray("latinAliases")?.let { aliases ->
                    List(aliases.length(), aliases::getString)
                }.orEmpty(),
            )
        }
    }
}

private val accents = Regex("\\p{M}+")
private val separators = Regex("[^\\p{L}\\p{N}]+")

internal fun String.searchWords(): List<String> =
    accents.replace(Normalizer.normalize(lowercase(Locale.ROOT), Normalizer.Form.NFKD), "")
        .replace("ł", "l")
        .replace("ß", "ss")
        .split(separators)
        .filter(String::isNotEmpty)
