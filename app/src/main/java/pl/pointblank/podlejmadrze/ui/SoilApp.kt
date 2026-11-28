package pl.pointblank.podlejmadrze.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import pl.pointblank.podlejmadrze.ProDemoActivity
import pl.pointblank.podlejmadrze.R
import pl.pointblank.podlejmadrze.domain.PlantDetails
import pl.pointblank.podlejmadrze.monetization.AdsManager
import pl.pointblank.podlejmadrze.monetization.BillingManager
import pl.pointblank.podlejmadrze.monetization.BillingNotice
import pl.pointblank.podlejmadrze.monetization.RewardResult

private const val GARDEN = "garden"
private const val CATALOGUE = "catalogue"
private const val CUSTOM = "form/custom?photo={photo}&name={name}"
private const val SPECIES_FORM = "form/species/{speciesId}?photo={photo}"
private const val DETAILS = "plant/{id}"
private const val EDIT = "plant/{id}/edit"
private const val SETTINGS = "settings"

@Composable
fun SoilApp(
    viewModel: PlantsViewModel = koinViewModel(),
    onExitDemo: (() -> Unit)? = null,
) {
    val demo = onExitDemo != null
    val ads = if (demo) null else koinInject<AdsManager>()
    val billing = if (demo) null else koinInject<BillingManager>()
    val nav = rememberNavController()
    val context = LocalContext.current
    val resources = LocalResources.current
    val activity = context.hostActivity()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val garden by viewModel.garden.collectAsStateWithLifecycle()
    val catalogue by viewModel.species.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val gardenFailed by viewModel.gardenFailed.collectAsStateWithLifecycle()
    val billingBusy = billing?.busy?.collectAsStateWithLifecycle()?.value ?: false
    val rewardBusy = ads?.rewardBusy?.collectAsStateWithLifecycle()?.value ?: false
    val billingNotice = billing?.notice?.collectAsStateWithLifecycle()?.value
    var checkId by rememberSaveable { mutableStateOf<Long?>(null) }
    var limitDialog by rememberSaveable { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onForeground()
        billing?.restore(silent = true)
    }
    LaunchedEffect(garden?.full) {
        if (garden?.full == false) limitDialog = false
    }
    LaunchedEffect(billingNotice, context) {
        billingNotice?.let { notice ->
            val string = when (notice) {
                BillingNotice.UNAVAILABLE -> R.string.billing_unavailable
                BillingNotice.PURCHASED -> R.string.billing_purchased
                BillingNotice.RESTORED -> R.string.billing_restored
                BillingNotice.NO_PURCHASE -> R.string.billing_none
                BillingNotice.PENDING -> R.string.billing_pending
            }
            scope.launch { snackbar.showSnackbar(context.getString(string)) }
            billing.acknowledgeNotice()
        }
    }
    LaunchedEffect(viewModel, nav, context, resources) {
        viewModel.events.collect { event ->
            when (event) {
                is GardenEvent.Added -> {
                    if (nav.currentDestination?.route == CUSTOM || nav.currentDestination?.route == SPECIES_FORM) {
                        nav.navigate("plant/${event.id}") { popUpTo(GARDEN) }
                    }
                }
                is GardenEvent.Edited -> {
                    if (nav.currentDestination?.route == EDIT &&
                        nav.currentBackStackEntry?.arguments?.getLong("id") == event.id
                    ) nav.popBackStack()
                }
                is GardenEvent.Deleted -> {
                    if (nav.currentDestination?.route == DETAILS &&
                        nav.currentBackStackEntry?.arguments?.getLong("id") == event.id
                    ) nav.popBackStack(GARDEN, inclusive = false)
                }
                GardenEvent.AtLimit -> limitDialog = true
                GardenEvent.CheckSaved -> {
                    checkId = null
                    scope.launch { snackbar.showSnackbar(context.getString(R.string.saved_check)) }
                }
                is GardenEvent.QuickWatered -> {
                    snackbar.currentSnackbarData?.dismiss()
                    scope.launch {
                        val result = snackbar.showSnackbar(
                            message = context.getString(R.string.watering_saved),
                            actionLabel = context.getString(R.string.undo),
                            withDismissAction = true,
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) viewModel.undoWatering(event.undo)
                    }
                }
                is GardenEvent.BatchWatered -> scope.launch {
                    snackbar.showSnackbar(resources.getQuantityString(R.plurals.batch_watered, event.count, event.count))
                }
                GardenEvent.WateringUndone -> scope.launch {
                    snackbar.showSnackbar(context.getString(R.string.watering_undone))
                }
                is GardenEvent.Failure -> scope.launch { snackbar.showSnackbar(context.getString(event.string)) }
            }
        }
    }

    val onBack: () -> Unit = { nav.popBackStack() }
    val buy: () -> Unit = {
        if (activity != null) billing?.purchase(activity)
    }
    val openDemo: (() -> Unit)? = if (demo) null else {
        { context.startActivity(Intent(context, ProDemoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
    }
    Box(Modifier.fillMaxSize()) {
        NavHost(nav, startDestination = GARDEN) {
            composable(GARDEN) {
                PlantListScreen(
                    garden, ads, busy,
                    gardenFailed = gardenFailed,
                    onExitDemo = onExitDemo,
                    onAdd = {
                        if (garden?.full == true) limitDialog = true
                        else nav.navigate(CATALOGUE) { launchSingleTop = true }
                    },
                    onSettings = { nav.navigate(SETTINGS) { launchSingleTop = true } },
                    onDetails = { nav.navigate("plant/$it") { launchSingleTop = true } },
                    onCheck = { checkId = it },
                    onQuickWater = viewModel::quickWaterPlant,
                    onBatchWater = viewModel::waterDuePlants,
                )
            }
            composable(CATALOGUE) {
                AddPlantScreen(
                    catalogue, onBack,
                    onSpecies = { id, photo ->
                        nav.navigate(plantFormRoute("form/species/${Uri.encode(id)}", photo)) { launchSingleTop = true }
                    },
                    onCustom = { photo, name ->
                        nav.navigate(plantFormRoute("form/custom", photo, name)) { launchSingleTop = true }
                    },
                )
            }
            composable(CUSTOM, arguments = listOf(optionalFormArgument("photo"), optionalFormArgument("name"))) { entry ->
                PlantFormScreen(
                    null, null, busy, onBack,
                    initialPhoto = entry.arguments?.getString("photo"),
                    initialName = entry.arguments?.getString("name"),
                    onSave = viewModel::addPlant,
                )
            }
            composable(SPECIES_FORM, arguments = listOf(optionalFormArgument("photo"))) { entry ->
                val species = catalogue.entries.find { it.id == entry.arguments?.getString("speciesId") }
                if (species != null) {
                    PlantFormScreen(
                        species, null, busy, onBack, initialPhoto = entry.arguments?.getString("photo"),
                        onSave = viewModel::addPlant,
                    )
                } else {
                    WaitingScreen(R.string.add_plant, onBack, if (!catalogue.loading) R.string.catalogue_error else null)
                }
            }
            composable(DETAILS, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val id = requireNotNull(entry.arguments).getLong("id")
                val loaded = observePlant(viewModel, id)
                val details = loaded?.details
                val state = garden
                if (details != null && state != null) {
                    PlantDetailScreen(
                        details, catalogue.entries.find { it.id == details.plant.speciesId }, state, viewModel.calculator,
                        busy, onBack,
                        onEdit = { nav.navigate("plant/$id/edit") { launchSingleTop = true } },
                        onCheck = { checkId = id },
                        onDelete = { viewModel.deletePlant(id) },
                    )
                } else {
                    WaitingScreen(R.string.my_plants, onBack, if (loaded != null && details == null) R.string.plant_missing else null)
                }
            }
            composable(EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val id = requireNotNull(entry.arguments).getLong("id")
                val loaded = observePlant(viewModel, id)
                val plant = loaded?.details?.plant
                if (plant != null) {
                    PlantFormScreen(null, plant, busy, onBack) { draft, photo ->
                        viewModel.editPlant(id, draft.name, draft.location, draft.notes, photo)
                    }
                } else {
                    WaitingScreen(R.string.edit_plant, onBack, if (loaded != null) R.string.plant_missing else null)
                }
            }
            composable(SETTINGS) {
                val state = garden
                if (state != null) {
                    SettingsScreen(
                        state, busy, billingBusy, onBack,
                        onReminder = if (demo) null else viewModel::setReminder,
                        onHemisphere = viewModel::setHemisphere,
                        onPreferredWateringDay = viewModel::setPreferredWateringDay,
                        onPro = buy, onRestore = { billing?.restore() }, onOpenDemo = openDemo,
                    )
                } else WaitingScreen(R.string.settings, onBack)
            }
        }
        SnackbarHost(
            snackbar,
            Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 60.dp, start = 16.dp, end = 16.dp),
        )
    }

    checkId?.let { id ->
        val plant = garden?.plants?.firstOrNull { it.plant.id == id }?.plant
        if (plant != null) {
            MoistureCheckBottomSheet(
                plant, viewModel.calculator, busy, onDismiss = { checkId = null },
                onSave = { moisture, watered -> viewModel.saveCheck(id, moisture, watered) },
            )
        }
    }
    val state = garden
    if (!demo) StartupNotificationPermission(state?.settings, busy, viewModel::setReminder)
    if (limitDialog && state != null && ads != null) {
        PlantLimitDialog(
            state, billingBusy, rewardBusy, onDismiss = { limitDialog = false }, onPro = buy,
            onReward = {
                if (activity != null) ads.watchForSlot(activity) { result ->
                    val message = when (result) {
                        RewardResult.EARNED -> R.string.reward_granted
                        RewardResult.UNAVAILABLE -> R.string.reward_unavailable
                        RewardResult.DISMISSED -> null
                    }
                    if (message != null) scope.launch { snackbar.showSnackbar(context.getString(message)) }
                }
            },
        )
    }
}

private fun plantFormRoute(path: String, photo: String?, name: String? = null): String =
    Uri.parse(path).buildUpon().apply {
        if (photo != null) appendQueryParameter("photo", photo)
        if (name != null) appendQueryParameter("name", name)
    }.build().toString()

private fun optionalFormArgument(argument: String) = navArgument(argument) {
    type = NavType.StringType
    nullable = true
    defaultValue = null
}

private data class LoadedDetails(val details: PlantDetails?)

@Composable
private fun observePlant(viewModel: PlantsViewModel, id: Long): LoadedDetails? {
    val flow = remember(viewModel, id) { viewModel.details(id).map { LoadedDetails(it) } }
    return flow.collectAsStateWithLifecycle(initialValue = null).value
}

@Composable
private fun WaitingScreen(title: Int, onBack: () -> Unit, message: Int? = null) {
    Scaffold(topBar = { SoilTopBar(stringResource(title), onBack) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            if (message == null) CircularProgressIndicator() else Text(stringResource(message), Modifier.padding(20.dp))
        }
    }
}
