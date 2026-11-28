package pl.pointblank.podlejmadrze.work

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import org.koin.core.context.GlobalContext
import pl.pointblank.podlejmadrze.MainActivity
import pl.pointblank.podlejmadrze.R
import pl.pointblank.podlejmadrze.domain.PlantRepository

class DailyCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val koin = GlobalContext.get()
        val repository = koin.get<PlantRepository>()
        val scheduler = koin.get<ReminderScheduler>()
        return try {
            val settings = repository.currentSettings()
            val now = ZonedDateTime.now()
            val today = now.toLocalDate()
            val target = today.atTime(settings.reminderTime).atZone(now.zone)
            if (settings.remindersEnabled && notificationsAllowed(applicationContext) &&
                settings.lastSummaryDay != today && !now.isBefore(target)
            ) {
                val due = repository.takeSummary(today, settings.reminderTime)
                if (due != null && due > 0) postSummary(due)
            }
            scheduler.sync()
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            android.util.Log.w("SoilSense", "Could not run soil summary", failure)
            Result.retry()
        }
    }

    @SuppressLint("MissingPermission") // Checked before the database claim and again before delivery.
    private fun postSummary(due: Int) {
        val context = applicationContext
        if (!notificationsAllowed(context)) return
        val openApp = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(context.resources.getQuantityString(R.plurals.notification_body, due, due))
            .setSmallIcon(R.drawable.ic_water)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}
