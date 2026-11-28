package pl.pointblank.podlejmadrze

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import androidx.room.withTransaction
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import pl.pointblank.podlejmadrze.data.DemoWateringPreferences
import pl.pointblank.podlejmadrze.data.MoistureLog
import pl.pointblank.podlejmadrze.data.PlantCatalogue
import pl.pointblank.podlejmadrze.data.PlantPhotoStore
import pl.pointblank.podlejmadrze.data.RoomPlantRepository
import pl.pointblank.podlejmadrze.data.SettingsRow
import pl.pointblank.podlejmadrze.data.SoilDatabase
import pl.pointblank.podlejmadrze.data.UserPlant
import pl.pointblank.podlejmadrze.domain.AdaptiveWateringCalculator
import pl.pointblank.podlejmadrze.domain.Hemisphere
import pl.pointblank.podlejmadrze.domain.Species
import pl.pointblank.podlejmadrze.ui.LocalPlantPhotoDirectory
import pl.pointblank.podlejmadrze.ui.PlantsViewModel
import pl.pointblank.podlejmadrze.ui.SoilApp
import pl.pointblank.podlejmadrze.ui.SoilTheme

class ProDemoActivity : ComponentActivity() {
    private val catalogue by inject<PlantCatalogue>()
    private val calculator by inject<AdaptiveWateringCalculator>()
    private val appScope by inject<CoroutineScope>()
    private val demoModel by viewModels<ProDemoViewModel> {
        viewModelFactory {
            initializer {
                val locale = resources.configuration.locales[0] ?: Locale.getDefault()
                val garden = ProDemoGarden(applicationContext, catalogue, calculator, locale)
                ProDemoViewModel(garden, catalogue, calculator, appScope)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val model = demoModel
        setContent {
            SoilTheme {
                // Navigation state belongs to this garden and its sample plant IDs.
                key(model.photoDirectory.name) {
                    CompositionLocalProvider(LocalPlantPhotoDirectory provides model.photoDirectory) {
                        SoilApp(viewModel = model, onExitDemo = ::finish)
                    }
                }
            }
        }
    }
}

private class ProDemoViewModel(
    garden: ProDemoGarden,
    catalogue: PlantCatalogue,
    calculator: AdaptiveWateringCalculator,
    cleanupScope: CoroutineScope,
) : PlantsViewModel(garden.repository, calculator, catalogue::load, syncReminders = {}, initializeGarden = garden::seed) {
    val photoDirectory = garden.photoDirectory

    init {
        viewModelScope.coroutineContext.job.invokeOnCompletion {
            cleanupScope.launch(Dispatchers.IO) { garden.close() }
        }
    }
}

private class ProDemoGarden(
    context: Context,
    private val catalogue: PlantCatalogue,
    private val calculator: AdaptiveWateringCalculator,
    private val locale: Locale,
) {
    val photoDirectory = File(context.cacheDir, "pro_demo/${UUID.randomUUID()}")
    private val database = Room.inMemoryDatabaseBuilder(context, SoilDatabase::class.java).build()
    val repository = RoomPlantRepository(
        database, PlantPhotoStore(context, photoDirectory), calculator, catalogue, DemoWateringPreferences(),
    )

    suspend fun seed() {
        val speciesById = catalogue.load().associateBy(Species::id)
        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()
        database.withTransaction {
            if (database.preferences().get() != null) return@withTransaction
            val plants = database.plants()
            sampleSpecies.forEachIndexed { index, id ->
                val species = speciesById.getValue(id)
                val sample = UserPlant(
                    speciesId = id,
                    name = species.commonName(locale).substringBefore(','),
                    location = "",
                    notes = "",
                    photoName = null,
                    preferredMoisture = species.preferredMoisture,
                    winterMultiplier = species.winterMultiplier,
                    learnedDays = species.baseIntervalDays.toDouble(),
                    createdDay = today.toEpochDay(),
                )
                val interval = calculator.effectiveDays(sample.toDomain(), today, Hemisphere.NORTH)
                val wateredOn = today.minusDays((interval + 1 - index).coerceAtLeast(0).toLong())
                val plantId = plants.insert(sample.copy(
                    lastWateredDay = wateredOn.toEpochDay(),
                    createdDay = wateredOn.minusDays(7).toEpochDay(),
                ))
                plants.insertCheck(MoistureLog(
                    plantId = plantId,
                    checkedAtMillis = wateredOn.atStartOfDay(zone).toInstant().toEpochMilli(),
                    checkedDay = wateredOn.toEpochDay(),
                    moisture = sample.preferredMoisture,
                    watered = true,
                    learnedDays = sample.learnedDays,
                ))
            }
            database.preferences().save(SettingsRow(pro = true))
        }
    }

    fun close() {
        database.close()
        photoDirectory.deleteRecursively()
    }
}

private val sampleSpecies = listOf(
    "monstera_deliciosa", "epipremnum_aureum", "spathiphyllum_wallisii", "chlorophytum_comosum",
    "sansevieria_trifasciata", "zamioculcas_zamiifolia", "echeveria_elegans",
)
