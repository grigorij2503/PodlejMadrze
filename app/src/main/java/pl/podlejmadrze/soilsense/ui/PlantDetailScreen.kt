package pl.podlejmadrze.soilsense.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import pl.podlejmadrze.soilsense.R
import pl.podlejmadrze.soilsense.domain.AdaptiveWateringCalculator
import pl.podlejmadrze.soilsense.domain.MoistureCheck
import pl.podlejmadrze.soilsense.domain.PlantDetails
import pl.podlejmadrze.soilsense.domain.Species

@Composable
fun PlantDetailScreen(
    details: PlantDetails,
    species: Species?,
    garden: GardenState,
    calculator: AdaptiveWateringCalculator,
    busy: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onCheck: () -> Unit,
    onDelete: () -> Unit,
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val plant = details.plant
    val daysUntil = ChronoUnit.DAYS.between(garden.today, calculator.dueDate(plant, garden.today, garden.settings.hemisphere))

    Scaffold(
        topBar = {
            SoilTopBar(stringResource(R.string.my_plants), onBack) {
                IconButton(onClick = onEdit, enabled = !busy) {
                    Icon(Icons.Default.Edit, stringResource(R.string.edit_plant))
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = 640.dp).fillMaxSize().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    if (plant.photoName != null) {
                        PlantPhoto(plant.photoName, Modifier.fillMaxWidth().height(190.dp), stringResource(R.string.photo))
                        Spacer(Modifier.height(14.dp))
                    }
                    Text(plant.name, style = MaterialTheme.typography.headlineLarge)
                    if (species != null) {
                        Text(species.latinName, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.weight(1f)) { DuePill(daysUntil) }
                        Button(onClick = onCheck, enabled = !busy) {
                            Text(stringResource(R.string.check_soil))
                        }
                    }
                    SectionHeading(stringResource(R.string.care_details))
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            val learned = plant.learnedDays.roundToInt()
                            LabelValue(
                                stringResource(R.string.learned_interval),
                                pluralStringResource(R.plurals.days_interval, learned, learned),
                            )
                            if (calculator.isWinter(garden.today, garden.settings.hemisphere)) {
                                val winter = calculator.effectiveDays(plant, garden.today, garden.settings.hemisphere)
                                LabelValue(
                                    stringResource(R.string.seasonal_interval),
                                    pluralStringResource(R.plurals.days_interval, winter, winter),
                                )
                            }
                            LabelValue(stringResource(R.string.preferred_moisture), stringResource(moistureLabel(plant.preferredMoisture)))
                            if (species != null) {
                                LabelValue(stringResource(R.string.light_preference), stringResource(lightLabel(species.light)))
                            }
                            if (plant.location.isNotBlank()) LabelValue(stringResource(R.string.location), plant.location)
                        }
                    }
                    if (plant.notes.isNotBlank()) {
                        SectionHeading(stringResource(R.string.notes))
                        Text(plant.notes)
                    }
                    SectionHeading(stringResource(R.string.check_history))
                    if (details.history.isEmpty()) {
                        Text(stringResource(R.string.no_checks), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                items(details.history, key = MoistureCheck::id) { check ->
                    CheckHistoryRow(check)
                }
                item {
                    TextButton(onClick = { confirmDelete = true }, enabled = !busy, modifier = Modifier.padding(vertical = 12.dp)) {
                        Text(stringResource(R.string.delete_plant), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!busy) confirmDelete = false },
            title = { Text(stringResource(R.string.delete_plant_title, plant.name)) },
            text = { Text(stringResource(R.string.delete_plant_body)) },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }, enabled = !busy) { Text(stringResource(R.string.cancel)) }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }, enabled = !busy) {
                    Text(stringResource(R.string.delete_plant), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
}

@Composable
private fun CheckHistoryRow(check: MoistureCheck) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        LabelValue(
            displayDate(check.checkedOn),
            stringResource(R.string.moisture_option, check.moisture, stringResource(moistureLabel(check.moisture))),
        )
        Text(
            stringResource(if (check.watered) R.string.watered else R.string.not_watered),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(bottom = 4.dp),
        )
    }
}
