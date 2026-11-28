package pl.pointblank.podlejmadrze.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import kotlinx.coroutines.CancellationException
import org.koin.compose.koinInject
import pl.pointblank.podlejmadrze.R
import pl.pointblank.podlejmadrze.data.PlantPhotoIdentifier
import pl.pointblank.podlejmadrze.data.PlantPhotoMatches
import pl.pointblank.podlejmadrze.data.searchWords
import pl.pointblank.podlejmadrze.domain.Species

private sealed interface RecognitionResult {
    data class Matches(val result: PlantPhotoMatches) : RecognitionResult
    data object Failed : RecognitionResult
}

@Composable
internal fun PlantRecognitionScreen(
    catalogue: List<Species>,
    photoUri: String?,
    picker: PlantPhotoPicker,
    onRemove: () -> Unit,
    onBack: () -> Unit,
    onSpecies: (String) -> Unit,
    onCustom: (String) -> Unit,
) {
    val identifier = koinInject<PlantPhotoIdentifier>()
    val locale = currentLocale()
    val byName = remember(catalogue) {
        buildMap {
            catalogue.forEach { species ->
                species.scientificNames.forEach { name -> put(name.searchWords(), species) }
            }
        }
    }
    var result by remember(photoUri) { mutableStateOf<RecognitionResult?>(null) }
    LaunchedEffect(photoUri) {
        if (photoUri != null) {
            result = try {
                RecognitionResult.Matches(identifier.identify(photoUri.toUri()))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                RecognitionResult.Failed
            } catch (_: LinkageError) {
                RecognitionResult.Failed
            }
        }
    }

    Scaffold(topBar = { SoilTopBar(stringResource(R.string.identify_plant_photo), onBack) }) { padding ->
        ContentColumn(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            if (photoUri == null) {
                Text(stringResource(R.string.identify_photo_hint), style = MaterialTheme.typography.bodyLarge)
            } else {
                PlantPhoto(null, Modifier.fillMaxWidth().height(190.dp), stringResource(R.string.photo), pickedUri = photoUri)
            }
            PlantPhotoButtons(picker, onRemove = if (photoUri != null) onRemove else null)

            if (photoUri != null) {
                when (val photoResult = result) {
                    null -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text(stringResource(R.string.identifying_plant))
                    }
                    RecognitionResult.Failed -> Text(
                        stringResource(R.string.identify_failed), color = MaterialTheme.colorScheme.error,
                    )
                    is RecognitionResult.Matches -> if (photoResult.result.names.isEmpty()) {
                        Text(stringResource(R.string.identify_no_match))
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(stringResource(R.string.identify_matches), style = MaterialTheme.typography.titleMedium)
                            if (photoResult.result.uncertain) {
                                Text(stringResource(R.string.identify_uncertain), style = MaterialTheme.typography.bodyMedium)
                            }
                            photoResult.result.names.forEach { name ->
                                val species = byName[name.searchWords()]
                                if (species != null) {
                                    PlantSpeciesOption(species.commonName(locale), species.latinName) { onSpecies(species.id) }
                                } else {
                                    Column {
                                        PlantSpeciesOption(name, stringResource(R.string.identify_custom_match)) { onCustom(name) }
                                        ReportMissingPlantButton(name, enabled = !picker.busy)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            TextButton(onClick = onBack, enabled = !picker.busy, modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(R.string.identify_choose_manually))
            }
            Text(
                stringResource(R.string.identify_model_credit), Modifier.padding(bottom = 16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
