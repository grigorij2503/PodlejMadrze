package pl.pointblank.podlejmadrze.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
import android.provider.Settings.EXTRA_APP_PACKAGE
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Calendar
import pl.pointblank.podlejmadrze.R
import pl.pointblank.podlejmadrze.domain.Hemisphere
import pl.pointblank.podlejmadrze.domain.Settings
import pl.pointblank.podlejmadrze.work.notificationsAllowed

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    garden: GardenState,
    busy: Boolean,
    billingBusy: Boolean,
    onBack: () -> Unit,
    onReminder: ((Boolean, LocalTime) -> Unit)?,
    onHemisphere: (Hemisphere) -> Unit,
    onPreferredWateringDay: (DayOfWeek, Boolean) -> Unit,
    onPro: () -> Unit,
    onRestore: () -> Unit,
    onOpenDemo: (() -> Unit)?,
) {
    val uriHandler = LocalUriHandler.current
    val privacyPolicyUrl = stringResource(R.string.privacy_policy_url)
    val settings = garden.settings
    Scaffold(topBar = { SoilTopBar(stringResource(R.string.settings), onBack) }) { padding ->
        ContentColumn(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            if (onReminder != null) ReminderSettings(settings, busy, onReminder)

            SectionHeading(stringResource(R.string.preferred_watering_days))
            Text(
                stringResource(R.string.preferred_watering_days_description),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            )
            val locale = currentLocale()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DayOfWeek.entries.forEach { day ->
                    val selected = day in settings.preferredWateringDays
                    FilterChip(
                        selected = selected,
                        onClick = { onPreferredWateringDay(day, !selected) },
                        enabled = !busy,
                        label = {
                            Text(
                                stringResource(weekdayLabel(day)),
                                Modifier.semantics { contentDescription = day.getDisplayName(TextStyle.FULL_STANDALONE, locale) },
                            )
                        },
                    )
                }
            }

            SectionHeading(stringResource(R.string.seasons))
            Text(stringResource(R.string.hemisphere))
            FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.hemisphere == Hemisphere.NORTH, onClick = { onHemisphere(Hemisphere.NORTH) },
                    enabled = !busy, label = { Text(stringResource(R.string.hemisphere_north)) },
                )
                FilterChip(
                    selected = settings.hemisphere == Hemisphere.SOUTH, onClick = { onHemisphere(Hemisphere.SOUTH) },
                    enabled = !busy, label = { Text(stringResource(R.string.hemisphere_south)) },
                )
            }
            Text(
                stringResource(if (settings.hemisphere == Hemisphere.NORTH) R.string.north_winter else R.string.south_winter),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            )

            SectionHeading(stringResource(R.string.plant_plan))
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Text(stringResource(R.string.pro_name), style = MaterialTheme.typography.titleLarge)
                    if (settings.pro) {
                        Text(stringResource(R.string.pro_enabled), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text(
                            stringResource(R.string.slots_used, garden.plants.size, settings.plantLimit),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 5.dp),
                        )
                        Text(stringResource(R.string.pro_description), Modifier.padding(vertical = 8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onPro, enabled = !billingBusy) { Text(stringResource(R.string.unlock_pro)) }
                            TextButton(onClick = onRestore, enabled = !billingBusy) { Text(stringResource(R.string.restore_pro)) }
                        }
                    }
                    if (onOpenDemo != null) {
                        OutlinedButton(onClick = onOpenDemo, enabled = !busy) {
                            Text(stringResource(R.string.try_pro_demo))
                        }
                    }
                }
            }
            TextButton(
                onClick = { uriHandler.openUri(privacyPolicyUrl) },
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Text(stringResource(R.string.privacy_policy))
            }
            Text(
                stringResource(R.string.app_subtitle), Modifier.padding(bottom = 24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun ReminderSettings(settings: Settings, busy: Boolean, onReminder: (Boolean, LocalTime) -> Unit) {
    val context = LocalContext.current
    var requested by rememberSaveable { mutableStateOf(false) }
    var permission by rememberSaveable { mutableStateOf(notificationsAllowed(context)) }
    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permission = granted && notificationsAllowed(context)
        if (permission) onReminder(true, settings.reminderTime)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { permission = notificationsAllowed(context) }

    SectionHeading(stringResource(R.string.reminders))
    val remindersOn = settings.remindersEnabled && permission
    Row(
        Modifier.fillMaxWidth().toggleable(remindersOn, enabled = !busy, role = Role.Switch) { enabled ->
            if (!enabled || permission) {
                onReminder(enabled, settings.reminderTime)
            } else {
                requested = true
                if (Build.VERSION.SDK_INT >= 33) requestPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.daily_summary), Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = remindersOn, enabled = !busy, onCheckedChange = null)
    }
    Text(
        stringResource(R.string.daily_summary_description),
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
    )
    if (!permission && (requested || settings.remindersEnabled)) {
        Text(stringResource(R.string.notification_permission), Modifier.padding(top = 12.dp))
        TextButton(onClick = {
            context.startActivity(Intent(ACTION_APP_NOTIFICATION_SETTINGS).putExtra(EXTRA_APP_PACKAGE, context.packageName))
        }) {
            Text(stringResource(R.string.open_notification_settings))
        }
    }
    val time = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, settings.reminderTime.hour)
        set(Calendar.MINUTE, settings.reminderTime.minute)
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.summary_time), Modifier.weight(1f))
        OutlinedButton(enabled = !busy, onClick = {
            TimePickerDialog(
                context,
                { _, hour, minute -> onReminder(settings.remindersEnabled, LocalTime.of(hour, minute)) },
                settings.reminderTime.hour, settings.reminderTime.minute, DateFormat.is24HourFormat(context),
            ).show()
        }) {
            Text(DateFormat.getTimeFormat(context).format(time.time))
        }
    }
}

private fun weekdayLabel(day: DayOfWeek): Int = when (day) {
    DayOfWeek.MONDAY -> R.string.weekday_mon
    DayOfWeek.TUESDAY -> R.string.weekday_tue
    DayOfWeek.WEDNESDAY -> R.string.weekday_wed
    DayOfWeek.THURSDAY -> R.string.weekday_thu
    DayOfWeek.FRIDAY -> R.string.weekday_fri
    DayOfWeek.SATURDAY -> R.string.weekday_sat
    DayOfWeek.SUNDAY -> R.string.weekday_sun
}

@Composable
fun PlantLimitDialog(
    garden: GardenState,
    billingBusy: Boolean,
    rewardBusy: Boolean,
    onDismiss: () -> Unit,
    onPro: () -> Unit,
    onReward: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.limit_reached)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.slots_used, garden.plants.size, garden.settings.plantLimit))
                Text(stringResource(R.string.pro_description))
                OutlinedButton(onClick = onReward, enabled = !rewardBusy && !billingBusy, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(if (rewardBusy) R.string.loading_ad else R.string.watch_reward))
                }
            }
        },
        confirmButton = {
            Button(onClick = onPro, enabled = !billingBusy && !rewardBusy) { Text(stringResource(R.string.unlock_pro)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
