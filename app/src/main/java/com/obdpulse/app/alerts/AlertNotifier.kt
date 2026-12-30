package com.obdpulse.app.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.obdpulse.app.MainActivity
import com.obdpulse.app.R
import com.obdpulse.app.model.AlertPreferences
import com.obdpulse.app.model.AlertSeverity
import com.obdpulse.app.model.LiveAlertEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AlertNotifier(private val context: Context) {

    companion object {
        const val CHANNEL_MONITORING = "obd_monitoring"
        const val CHANNEL_ALERTS = "obd_live_alerts"
        private const val ALERT_NOTIFICATION_BASE_ID = 3100
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun createNotificationChannels() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val monitoringChannel = NotificationChannel(
            CHANNEL_MONITORING,
            context.getString(R.string.notification_channel_monitoring),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notification_channel_monitoring_desc)
            setShowBadge(false)
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            context.getString(R.string.notification_channel_alerts),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_alerts_desc)
            enableVibration(true)
            enableLights(true)
        }

        manager.createNotificationChannels(listOf(monitoringChannel, alertsChannel))
    }

    fun notifyAlerts(events: List<LiveAlertEvent>, prefs: AlertPreferences) {
        if (events.isEmpty()) return

        val hasCritical = events.any { it.severity == AlertSeverity.CRITICAL }

        if (prefs.soundEnabled) {
            playAlertTone(isCritical = hasCritical)
        }
        if (prefs.vibrationEnabled) {
            triggerVibration(isCritical = hasCritical)
        }
        if (prefs.systemNotificationsEnabled) {
            events.forEach { event ->
                postSystemNotification(event)
            }
        }
    }

    private fun postSystemNotification(event: LiveAlertEvent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_NAV_TARGET, "alerts")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            event.ruleType.ordinal,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val priority = if (event.severity == AlertSeverity.CRITICAL) {
            NotificationCompat.PRIORITY_HIGH
        } else {
            NotificationCompat.PRIORITY_DEFAULT
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification_obd)
            .setContentTitle("${event.severity.label.uppercase()}: ${event.title}")
            .setContentText(event.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(event.message))
            .setPriority(priority)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context)
                .notify(ALERT_NOTIFICATION_BASE_ID + event.ruleType.ordinal, notification)
        }
    }

    private fun playAlertTone(isCritical: Boolean) {
        scope.launch {
            runCatching {
                val toneGen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)
                try {
                    if (isCritical) {
                        toneGen.startTone(ToneGenerator.TONE_SUP_ERROR, 180)
                        delay(240L)
                        toneGen.startTone(ToneGenerator.TONE_SUP_ERROR, 180)
                        delay(240L)
                        toneGen.startTone(ToneGenerator.TONE_SUP_ERROR, 250)
                        delay(280L)
                    } else {
                        toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 220)
                        delay(260L)
                    }
                } finally {
                    toneGen.release()
                }
            }
        }
    }

    private fun triggerVibration(isCritical: Boolean) {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }

            if (vibrator == null || !vibrator.hasVibrator()) return

            val timings = if (isCritical) {
                longArrayOf(0L, 250L, 120L, 250L, 120L, 350L)
            } else {
                longArrayOf(0L, 180L, 100L, 180L)
            }
            vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
        }
    }
}
