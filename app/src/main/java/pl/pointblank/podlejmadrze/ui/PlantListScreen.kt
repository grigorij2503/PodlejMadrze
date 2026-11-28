package pl.pointblank.podlejmadrze.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pl.pointblank.podlejmadrze.R
import pl.pointblank.podlejmadrze.monetization.AdsManager
import pl.pointblank.podlejmadrze.monetization.BannerAd

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlantListScreen(
    garden: GardenState?,
    ads: AdsManager?,
    busy: Boolean,
    gardenFailed: Boolean,
    onExitDemo: (() -> Unit)?,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    onDetails: (Long) -> Unit,
    onCheck: (Long) -> Unit,
    onQuickWater: (Long) -> Unit,
    onBatchWater: (Set<Long>) -> Unit,
) {
    var groupByLocation by rememberSaveable { mutableStateOf(false) }
    var soonExpanded by rememberSaveable { mutableStateOf(true) }
    var batchIds by rememberSaveable { mutableStateOf<LongArray?>(null) }
    var selectedIds by rememberSaveable { mutableStateOf(longArrayOf()) }

    Scaffold(
        topBar = {
            SoilTopBar(
                stringResource(if (onExitDemo == null) R.string.app_name else R.string.pro_demo_title),
                onBack = onExitDemo,
            ) {
                IconButton(onClick = onSettings) {
                    Icon(Icons.Default.Settings, stringResource(R.string.settings))
                }
            }
        },
        bottomBar = {
            if (garden != null) {
                Surface {
                    Column(
                        Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Button(
                            onClick = onAdd,
                            modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                            Text(stringResource(R.string.add_plant), Modifier.padding(start = 8.dp, top = 5.dp, bottom = 5.dp))
                        }
                        if (ads != null && !garden.settings.pro) BannerAd(ads)
                    }
                }
            }
        },
    ) { padding ->
        if (garden == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                if (gardenFailed) Text(stringResource(R.string.garden_load_failed)) else CircularProgressIndicator()
            }
        } else {
            val due = garden.duePlants
            val upcoming = garden.plants.drop(due.size)
            val soon = if (due.isEmpty()) emptyList() else upcoming.takeWhile { it.daysUntil <= 2 }
            val later = upcoming.drop(soon.size)
            val plantCard: @Composable (UpcomingPlant) -> Unit = { item ->
                val id = item.plant.id
                PlantRow(item, busy, { onDetails(id) }, { onCheck(id) }, { onQuickWater(id) })
            }
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    Modifier.widthIn(max = 640.dp).fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        if (onExitDemo != null) {
                            Text(
                                stringResource(R.string.pro_demo_sample_garden),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(bottom = 10.dp),
                            )
                        }
                        GardenSummary(garden)
                        Spacer(Modifier.height(24.dp))
                        Text(stringResource(R.string.my_plants), style = MaterialTheme.typography.headlineMedium)
                        Text(
                            if (garden.settings.pro) {
                                pluralStringResource(R.plurals.plants_count, garden.plants.size, garden.plants.size)
                            } else stringResource(R.string.slots_used, garden.plants.size, garden.settings.plantLimit),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
                        )
                    }
                    if (garden.plants.isNotEmpty()) {
                        item {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (due.size >= 2) {
                                    AssistChip(enabled = !busy, onClick = {
                                        val ids = due.map { it.plant.id }.toLongArray()
                                        selectedIds = ids
                                        batchIds = ids
                                    }, label = { Text(stringResource(R.string.water_due, due.size)) })
                                }
                                FilterChip(
                                    selected = groupByLocation,
                                    onClick = { groupByLocation = !groupByLocation },
                                    label = { Text(stringResource(R.string.group_by_location)) },
                                )
                            }
                        }
                    }
                    if (due.isNotEmpty()) {
                        item { SectionHeading(stringResource(R.string.due_today_heading)) }
                        plantRows("due", due, groupByLocation, plantCard)
                    }
                    if (soon.isNotEmpty()) {
                        item { DueSoonHeading(soonExpanded) { soonExpanded = it } }
                        if (soonExpanded) plantRows("soon", soon, groupByLocation, plantCard)
                    }
                    if (later.isNotEmpty()) {
                        if (due.isNotEmpty()) item { SectionHeading(stringResource(R.string.upcoming_checks)) }
                        plantRows("later", later, groupByLocation, plantCard)
                    }
                }
            }
            batchIds?.let { ids ->
                val candidates = ids.toSet()
                val plants = due.filter { it.plant.id in candidates }
                val selected = selectedIds.toSet()
                BatchWaterDialog(
                    plants, selected, busy,
                    onToggle = { id, checked -> selectedIds = (if (checked) selected + id else selected - id).toLongArray() },
                    onDismiss = { batchIds = null },
                    onSave = {
                        batchIds = null
                        onBatchWater(it)
                    },
                )
            }
        }
    }
}

private fun LazyListScope.plantRows(
    section: String,
    plants: List<UpcomingPlant>,
    groupByLocation: Boolean,
    plantCard: @Composable (UpcomingPlant) -> Unit,
) {
    if (groupByLocation) {
        plants.groupBy { it.plant.location.trim().lowercase() }.forEach { (location, group) ->
            item(key = "$section:$location") {
                val label = group.first().plant.location.trim().ifBlank { stringResource(R.string.no_location) }
                Text(label, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall)
            }
            items(group, key = { it.plant.id }, itemContent = { plantCard(it) })
        }
    } else {
        items(plants, key = { it.plant.id }, itemContent = { plantCard(it) })
    }
}

@Composable
private fun DueSoonHeading(expanded: Boolean, onToggle: (Boolean) -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(
            Modifier.fillMaxWidth().toggleable(expanded, role = Role.Button, onValueChange = onToggle).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.due_soon), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.check_while_here),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
        }
    }
}

@Composable
private fun BatchWaterDialog(
    plants: List<UpcomingPlant>,
    selected: Set<Long>,
    busy: Boolean,
    onToggle: (Long, Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSave: (Set<Long>) -> Unit,
) {
    val checkedIds = plants.mapNotNullTo(mutableSetOf()) { it.plant.id.takeIf(selected::contains) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.water_due_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (plants.isEmpty()) {
                    Text(stringResource(R.string.no_selected_plants_due))
                } else {
                    Text(stringResource(R.string.water_due_description))
                    LazyColumn(Modifier.heightIn(max = 300.dp)) {
                        items(plants, key = { it.plant.id }) { item ->
                            val plant = item.plant
                            val checked = plant.id in selected
                            Row(
                                Modifier.fillMaxWidth()
                                    .toggleable(checked, enabled = !busy, role = Role.Checkbox) { onToggle(plant.id, it) }
                                    .heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Checkbox(checked, onCheckedChange = null, enabled = !busy)
                                Column(Modifier.weight(1f)) {
                                    Text(plant.name)
                                    if (plant.location.isNotBlank()) {
                                        Text(plant.location, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = checkedIds.isNotEmpty() && !busy, onClick = { onSave(checkedIds) }) {
                Text(stringResource(R.string.save_selected, checkedIds.size))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun GardenSummary(garden: GardenState) {
    val (heading, body) = when {
        garden.plants.isEmpty() -> stringResource(R.string.empty_heading) to stringResource(R.string.empty_body)
        garden.dueCount > 0 -> stringResource(R.string.due_today_heading) to
            pluralStringResource(R.plurals.due_count, garden.dueCount, garden.dueCount)
        else -> {
            val first = garden.plants.first()
            val date = displayDate(garden.today.plusDays(first.daysUntil))
            stringResource(R.string.caught_up) to stringResource(R.string.next_check, date)
        }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF203B28), Color(0xFF3C5A39))))
            .padding(start = 20.dp, top = 16.dp, end = 8.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1.6f).padding(end = 2.dp)) {
            Text(heading, color = Color(0xFFF4F8EA), style = MaterialTheme.typography.headlineSmall)
            Text(body, Modifier.padding(top = 8.dp), color = Color(0xFFD8E6D2), style = MaterialTheme.typography.bodyMedium)
        }
        Image(
            painterResource(R.drawable.garden_illustration), contentDescription = null,
            modifier = Modifier.weight(1f).height(136.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlantRow(item: UpcomingPlant, busy: Boolean, onDetails: () -> Unit, onCheck: () -> Unit, onWater: () -> Unit) {
    val plant = item.plant
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    onClick = onCheck, enabled = !busy, modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PlantPhoto(plant.photoName, Modifier.size(56.dp), previewSize = 180)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(plant.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (plant.location.isNotBlank()) {
                                Text(
                                    plant.location, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            DuePill(item.daysUntil)
                        }
                    }
                }
                IconButton(onClick = onDetails) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.plant_details, plant.name))
                }
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(onClick = onCheck, enabled = !busy) {
                    Text(stringResource(R.string.check_soil))
                }
                FilledTonalButton(onClick = onWater, enabled = !busy) {
                    Icon(painterResource(R.drawable.ic_water), contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(stringResource(R.string.quick_water), Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}
