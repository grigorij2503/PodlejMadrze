package pl.podlejmadrze.soilsense.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pl.podlejmadrze.soilsense.R
import pl.podlejmadrze.soilsense.monetization.AdsManager
import pl.podlejmadrze.soilsense.monetization.BannerAd

@Composable
fun PlantListScreen(
    garden: GardenState?,
    ads: AdsManager,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    onDetails: (Long) -> Unit,
    onCheck: (Long) -> Unit,
) {
    Scaffold(
        topBar = {
            SoilTopBar(stringResource(R.string.app_name)) {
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
                        if (!garden.settings.pro) BannerAd(ads)
                    }
                }
            }
        },
    ) { padding ->
        if (garden == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    Modifier.widthIn(max = 640.dp).fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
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
                    items(garden.plants, key = { it.plant.id }) { item ->
                        PlantRow(item, onDetails = { onDetails(item.plant.id) }, onCheck = { onCheck(item.plant.id) })
                    }
                }
            }
        }
    }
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

@Composable
private fun PlantRow(item: UpcomingPlant, onDetails: () -> Unit, onCheck: () -> Unit) {
    val plant = item.plant
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(onClick = onDetails, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    PlantPhoto(plant.photoName, Modifier.size(56.dp), previewSize = 180)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(plant.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (plant.location.isNotBlank()) {
                            Text(
                                plant.location, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { DuePill(item.daysUntil) }
                FilledTonalButton(onClick = onCheck) {
                    Icon(painterResource(R.drawable.ic_water), contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(stringResource(R.string.check_soil), Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}
