package pl.pointblank.podlejmadrze.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.await
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.core.context.GlobalContext
import pl.pointblank.podlejmadrze.R
import pl.pointblank.podlejmadrze.domain.PlantRepository
import pl.pointblank.podlejmadrze.domain.Settings

internal const val CHANNEL = "soil_checks"
internal const val NOTIFICATION_ID = 101
private const val WORK_NAME = "daily-soil-summary"

class ReminderScheduler(private val context: Context, private val repository: PlantRepository) {
    private val mutex = Mutex()

    suspend fun sync() = mutex.withLock {
        val settings = repository.currentSettings()
        val work = WorkManager.getInstance(context)
        if (!settings.remindersEnabled || !notificationsAllowed(context)) {
            work.cancelUniqueWork(WORK_NAME).await()
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
            return@withLock
        }
        val nextRun = nextReminder(settings, ZonedDateTime.now())
        val request = PeriodicWorkRequestBuilder<DailyCheckWorker>(24, TimeUnit.HOURS)
            .setNextScheduleTimeOverride(nextRun.toInstant().toEpochMilli())
            .build()
        work.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request).await()
    }
}

internal fun nextReminder(settings: Settings, now: ZonedDateTime): ZonedDateTime {
    val today = now.toLocalDate()
    if (settings.lastSummaryDay == today) {
        return today.plusDays(1).atTime(settings.reminderTime).atZone(now.zone)
    }
    val target = today.atTime(settings.reminderTime).atZone(now.zone)
    return maxOf(target, now)
}

fun notificationsAllowed(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
    ) return false
    val channel = context.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL)
    return NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        channel?.importance != NotificationManager.IMPORTANCE_NONE
}

fun createReminderChannel(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(
        NotificationChannel(CHANNEL, context.getString(R.string.notification_channel), NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = context.getString(R.string.notification_channel_description) }
    )
}

class ReminderTimeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_TIME_CHANGED && intent.action != Intent.ACTION_TIMEZONE_CHANGED) return
        val koin = GlobalContext.get()
        val pending = goAsync()
        koin.get<CoroutineScope>().launch {
            try {
                koin.get<ReminderScheduler>().sync()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                android.util.Log.w("SoilSense", "Could not update summary schedule", failure)
            } finally {
                pending.finish()
            }
        }
    }
}
