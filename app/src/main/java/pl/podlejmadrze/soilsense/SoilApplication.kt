package pl.podlejmadrze.soilsense

import android.app.Application
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import pl.podlejmadrze.soilsense.data.PlantCatalogue
import pl.podlejmadrze.soilsense.data.PlantPhotoStore
import pl.podlejmadrze.soilsense.data.RoomPlantRepository
import pl.podlejmadrze.soilsense.data.SoilDatabase
import pl.podlejmadrze.soilsense.data.WateringPreferences
import pl.podlejmadrze.soilsense.domain.AdaptiveWateringCalculator
import pl.podlejmadrze.soilsense.domain.PlantRepository
import pl.podlejmadrze.soilsense.monetization.AdsManager
import pl.podlejmadrze.soilsense.monetization.BillingManager
import pl.podlejmadrze.soilsense.ui.PlantsViewModel
import pl.podlejmadrze.soilsense.work.ReminderScheduler
import pl.podlejmadrze.soilsense.work.createReminderChannel

class SoilApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@SoilApplication)
            modules(appModule)
        }
        createReminderChannel(this)
    }
}

private val appModule = module {
    single { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    single { Room.databaseBuilder(androidContext(), SoilDatabase::class.java, "soil_sense.db").build() }
    single { AdaptiveWateringCalculator() }
    single { PlantCatalogue(androidContext()) }
    single { PlantPhotoStore(androidContext()) }
    single { WateringPreferences(androidContext()) }
    single<PlantRepository> { RoomPlantRepository(get(), get(), get(), get(), get()) }
    single { ReminderScheduler(androidContext(), get()) }
    single { AdsManager(androidContext(), get(), get()) }
    single { BillingManager(androidContext(), get(), get()) }
    viewModel { PlantsViewModel(get(), get(), get<PlantCatalogue>()::load, get<ReminderScheduler>()::sync) }
}
