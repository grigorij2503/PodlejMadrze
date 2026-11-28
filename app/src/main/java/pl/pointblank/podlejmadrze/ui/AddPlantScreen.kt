package pl.pointblank.podlejmadrze.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import java.text.Collator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.pointblank.podlejmadrze.R
import pl.pointblank.podlejmadrze.data.createCameraFile
import pl.pointblank.podlejmadrze.data.discardCameraFile
import pl.pointblank.podlejmadrze.data.searchWords
import pl.pointblank.podlejmadrze.domain.PhotoChange
import pl.pointblank.podlejmadrze.domain.Plant
import pl.pointblank.podlejmadrze.domain.PlantDraft
import pl.pointblank.podlejmadrze.domain.Species

@Composable
fun AddPlantScreen(
    catalogue: CatalogueState,
    onBack: () -> Unit,
    onSpecies: (String) -> Unit,
    onCustom: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val locale = currentLocale()
    val index = remember(catalogue.entries, locale) {
        val collator = Collator.getInstance(locale)
        catalogue.entries.sortedWith { first, second ->
            collator.compare(first.commonName(locale), second.commonName(locale))
        }.map { species ->
            species to listOf(species.commonNameEn, species.commonNamePl, species.commonNameDe, species.latinName)
                .flatMap(String::searchWords)
        }
    }
    val filtered = remember(index, query) {
        val terms = query.searchWords()
        index.filter { (_, nameWords) -> terms.all { term -> nameWords.any { term in it } } }.map { it.first }
    }

    Scaffold(topBar = { SoilTopBar(stringResource(R.string.add_plant), onBack) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxSize().padding(horizontal = 20.dp)) {
                Text(stringResource(R.string.browse_catalogue), style = MaterialTheme.typography.headlineMedium)
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                    label = { Text(stringResource(R.string.search_species)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = if (query.isEmpty()) null else {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Clear, stringResource(R.string.clear_search))
                            }
                        }
                    },
                )
                OutlinedButton(onClick = onCustom, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text(stringResource(R.string.custom_plant), Modifier.padding(start = 8.dp))
                }
                when {
                    catalogue.loading -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                    catalogue.failed -> Text(stringResource(R.string.catalogue_error), color = MaterialTheme.colorScheme.error)
                    filtered.isEmpty() -> Text(stringResource(R.string.no_species), Modifier.padding(top = 12.dp))
                    else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(filtered, key = Species::id) { species ->
                            Surface(
                                onClick = { onSpecies(species.id) },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                            ) {
                                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                                    Text(species.commonName(locale), style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        species.latinName, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                        item { Spacer(Modifier.height(12.dp)) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlantFormScreen(
    species: Species?,
    existing: Plant?,
    busy: Boolean,
    onBack: () -> Unit,
    onSave: (PlantDraft, PhotoChange) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locale = currentLocale()
    val defaultName = species?.commonName(locale)?.substringBefore(',').orEmpty()
    var name by rememberSaveable { mutableStateOf(existing?.name ?: defaultName) }
    var location by rememberSaveable { mutableStateOf(existing?.location.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(existing?.notes.orEmpty()) }
    var interval by rememberSaveable { mutableStateOf((species?.baseIntervalDays ?: 7).toString()) }
    var preferred by rememberSaveable { mutableIntStateOf(species?.preferredMoisture ?: 2) }
    var photoUri by rememberSaveable { mutableStateOf<String?>(null) }
    var removePhoto by rememberSaveable { mutableStateOf(false) }
    var pendingCapture by rememberSaveable { mutableStateOf<String?>(null) }
    var preparingCapture by remember { mutableStateOf(false) }
    var cameraError by rememberSaveable { mutableStateOf<Int?>(null) }

    fun selectPhoto(uri: String?) {
        val previous = photoUri
        photoUri = uri
        removePhoto = uri == null
        if (previous != null && previous != uri) scope.launch { discardCameraFile(context, previous.toUri()) }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) selectPhoto(uri.toString())
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        val uri = pendingCapture
        pendingCapture = null
        if (uri != null) {
            if (captured) selectPhoto(uri)
            else scope.launch { discardCameraFile(context, uri.toUri()) }
        }
    }

    fun openCamera() {
        if (preparingCapture || pendingCapture != null || busy) return
        cameraError = null
        preparingCapture = true
        scope.launch {
            try {
                val uri = createCameraFile(context)
                pendingCapture = uri.toString()
                takePicture.launch(uri)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                val uri = pendingCapture
                pendingCapture = null
                cameraError = R.string.camera_launch_failed
                if (uri != null) discardCameraFile(context, uri.toUri())
            } finally {
                preparingCapture = false
            }
        }
    }

    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) openCamera() else cameraError = R.string.camera_permission_needed
    }
    val leaveForm: () -> Unit = {
        val uri = photoUri
        if (uri != null && !busy) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                withContext(NonCancellable) { discardCameraFile(context, uri.toUri()) }
            }
        }
        onBack()
    }
    BackHandler(enabled = !busy && photoUri != null, onBack = leaveForm)

    val photoBusy = busy || preparingCapture || pendingCapture != null
    val shownPhoto = existing?.photoName?.takeUnless { removePhoto }
    val hasPhoto = photoUri != null || shownPhoto != null
    val custom = species == null && existing == null
    val intervalValue = interval.toIntOrNull()
    val intervalValid = intervalValue != null && intervalValue in 2..60
    val title = when {
        existing != null -> R.string.edit_plant
        custom -> R.string.custom_plant
        else -> R.string.add_plant
    }

    Scaffold(topBar = { SoilTopBar(stringResource(title), leaveForm) }) { padding ->
        ContentColumn(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            if (species != null) {
                Text(species.commonName(locale), style = MaterialTheme.typography.headlineSmall)
                Text(species.latinName, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    stringResource(categoryLabel(species.category)), Modifier.padding(top = 4.dp),
                    color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelLarge,
                )
                Spacer(Modifier.height(12.dp))
            }
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(80) }, enabled = !busy,
                modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.plant_name)) }, singleLine = true,
            )
            OutlinedTextField(
                value = location, onValueChange = { location = it.take(120) },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp), enabled = !busy,
                label = { Text(stringResource(R.string.location)) }, singleLine = true,
                placeholder = { Text(stringResource(R.string.location_hint)) },
            )
            OutlinedTextField(
                value = notes, onValueChange = { notes = it.take(4000) },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp), enabled = !busy,
                label = { Text(stringResource(R.string.notes)) }, minLines = 2,
            )
            if (custom) {
                OutlinedTextField(
                    value = interval, onValueChange = { interval = it.filter(Char::isDigit).take(2) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    singleLine = true, enabled = !busy, isError = interval.isNotEmpty() && !intervalValid,
                    label = { Text(stringResource(R.string.starting_interval)) },
                    supportingText = { Text(stringResource(R.string.starting_interval_hint)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Text(stringResource(R.string.preferred_moisture), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..3).forEach { level ->
                        FilterChip(
                            selected = preferred == level, onClick = { preferred = level }, enabled = !busy,
                            label = { Text(stringResource(moistureLabel(level))) },
                        )
                    }
                }
            }
            if (hasPhoto) {
                PlantPhoto(
                    shownPhoto, Modifier.fillMaxWidth().padding(top = 14.dp).height(160.dp),
                    label = stringResource(R.string.photo), pickedUri = photoUri,
                )
            }
            FlowRow(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
                    OutlinedButton(enabled = !photoBusy, onClick = {
                        if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                            openCamera()
                        } else {
                            cameraPermission.launch(Manifest.permission.CAMERA)
                        }
                    }) {
                        Text(stringResource(R.string.take_photo))
                    }
                }
                OutlinedButton(enabled = !photoBusy, onClick = {
                    cameraError = null
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) {
                    Text(stringResource(R.string.choose_from_gallery))
                }
                if (hasPhoto) {
                    TextButton(enabled = !photoBusy, onClick = { selectPhoto(null) }) {
                        Text(stringResource(R.string.remove_photo))
                    }
                }
            }
            cameraError?.let { message ->
                Text(stringResource(message), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                if (message == R.string.camera_permission_needed) {
                    TextButton(onClick = {
                        context.startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    }) { Text(stringResource(R.string.open_app_settings)) }
                }
            }
            Button(
                enabled = !photoBusy && name.isNotBlank() && (!custom || intervalValid),
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                onClick = {
                    val photo = photoUri?.let(PhotoChange::Import)
                        ?: if (removePhoto) PhotoChange.Remove else PhotoChange.Keep
                    onSave(PlantDraft(species, name, location, notes, intervalValue ?: 7, preferred), photo)
                },
            ) {
                Text(stringResource(if (existing == null) R.string.save_plant else R.string.save_changes))
            }
        }
    }
}
