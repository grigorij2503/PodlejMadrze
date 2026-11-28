package pl.pointblank.podlejmadrze.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.time.LocalTime
import pl.pointblank.podlejmadrze.domain.Settings
import pl.pointblank.podlejmadrze.work.notificationsAllowed

private const val STARTUP_NOTIFICATION_HANDLED = "startup_notification_handled"

@Composable
internal fun StartupNotificationPermission(settings: Settings?, busy: Boolean, onReminder: (Boolean, LocalTime) -> Unit) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("permissions", Context.MODE_PRIVATE) }
    val permission = Manifest.permission.POST_NOTIFICATIONS
    var enableReminders by rememberSaveable { mutableStateOf(false) }
    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        enableReminders = granted && notificationsAllowed(context)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (!preferences.getBoolean(STARTUP_NOTIFICATION_HANDLED, false)) {
            preferences.edit { putBoolean(STARTUP_NOTIFICATION_HANDLED, true) }
            if (context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                requestPermission.launch(permission)
            }
        }
    }

    LaunchedEffect(enableReminders, settings, busy) {
        if (enableReminders && settings != null && !busy) {
            enableReminders = false
            if (!settings.remindersEnabled) onReminder(true, settings.reminderTime)
        }
    }
}
