package pl.pointblank.podlejmadrze

import android.app.Application
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import pl.pointblank.podlejmadrze.data.PlantCatalogue
import pl.pointblank.podlejmadrze.data.PlantPhotoIdentifier
import pl.pointblank.podlejmadrze.data.PlantPhotoStore
import pl.pointblank.podlejmadrze.data.RoomPlantRepository
import pl.pointblank.podlejmadrze.data.SoilDatabase
import pl.pointblank.podlejmadrze.data.StoredWateringPreferences
import pl.pointblank.podlejmadrze.data.WateringPreferences
import pl.pointblank.podlejmadrze.domain.AdaptiveWateringCalculator
import pl.pointblank.podlejmadrze.domain.PlantRepository
import pl.pointblank.podlejmadrze.monetization.AdsManager
import pl.pointblank.podlejmadrze.monetization.BillingManager
import pl.pointblank.podlejmadrze.ui.PlantsViewModel
import pl.pointblank.podlejmadrze.work.ReminderScheduler
import pl.pointblank.podlejmadrze.work.createReminderChannel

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
    single { PlantPhotoIdentifier(androidContext()) }
    single { PlantPhotoStore(androidContext()) }
    single<WateringPreferences> { StoredWateringPreferences(androidContext()) }
    single<PlantRepository> { RoomPlantRepository(get(), get(), get(), get(), get()) }
    single { ReminderScheduler(androidContext(), get()) }
    single { AdsManager(androidContext(), get(), get()) }
    single { BillingManager(androidContext(), get(), get()) }
    viewModel { PlantsViewModel(get(), get(), get<PlantCatalogue>()::load, get<ReminderScheduler>()::sync) }
}
