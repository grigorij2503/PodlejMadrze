package pl.pointblank.podlejmadrze.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import pl.pointblank.podlejmadrze.R
import pl.pointblank.podlejmadrze.domain.AdaptiveWateringCalculator
import pl.pointblank.podlejmadrze.domain.Plant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoistureCheckBottomSheet(
    plant: Plant,
    calculator: AdaptiveWateringCalculator,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (Int, Boolean) -> Unit,
) {
    var moisture by rememberSaveable(plant.id) { mutableIntStateOf(0) }
    var watered by rememberSaveable(plant.id) { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = { if (!busy) onDismiss() }, sheetState = sheetState) {
        ContentColumn(Modifier.verticalScroll(rememberScrollState())) {
            Text(plant.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.report_soil), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(12.dp))
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..5).forEach { level ->
                    val selected = moisture == level
                    Surface(
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().selectable(selected, enabled = !busy, role = Role.RadioButton) {
                                moisture = level
                            }.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = selected, onClick = null, enabled = !busy)
                            Text(
                                stringResource(R.string.moisture_option, level, stringResource(moistureLabel(level))),
                                Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            }
            if (moisture > 0) {
                val tooWet = moisture > plant.preferredMoisture
                val content = if (tooWet) {
                    val days = calculator.followUpDays(moisture).toInt()
                    pluralStringResource(R.plurals.wet_advice, days, days)
                } else stringResource(R.string.soil_ready)
                Text(
                    content, Modifier.padding(top = 12.dp),
                    color = if (tooWet) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Row(
                Modifier.fillMaxWidth().toggleable(watered, enabled = !busy, role = Role.Switch) { watered = it }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.watered_today), Modifier.weight(1f).padding(end = 12.dp))
                Switch(checked = watered, onCheckedChange = null, enabled = !busy)
            }
            Button(
                onClick = { onSave(moisture, watered) }, enabled = moisture > 0 && !busy,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            ) {
                Text(stringResource(R.string.save_check))
            }
        }
    }
}
