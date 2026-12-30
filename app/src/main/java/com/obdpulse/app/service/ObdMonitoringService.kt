package com.obdpulse.app.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.obdpulse.app.MainActivity
import com.obdpulse.app.ObdPulseApplication
import com.obdpulse.app.R
import com.obdpulse.app.alerts.AlertNotifier
import com.obdpulse.app.model.ConnectionStatus
import com.obdpulse.app.model.ResolvedVehicleType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class ObdMonitoringService : Service() {

    companion object {
        const val ACTION_START = "com.obdpulse.app.service.START"
        const val ACTION_STOP = "com.obdpulse.app.service.STOP"
        const val ACTION_DISCONNECT = "com.obdpulse.app.service.DISCONNECT"
        private const val FOREGROUND_NOTIFICATION_ID = 2001
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        acquireWakeLock()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as ObdPulseApplication
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_DISCONNECT -> {
                app.sessionManager.disconnect()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val initialNotification = buildStatusNotification(
            title = "OBD Pulse Monitoring Active",
            content = "Connected to ${app.sessionManager.connectedDeviceLabel.value}"
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                startForeground(
                    FOREGROUND_NOTIFICATION_ID,
                    initialNotification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            }.onFailure {
                startForeground(FOREGROUND_NOTIFICATION_ID, initialNotification)
            }
        } else {
            startForeground(FOREGROUND_NOTIFICATION_ID, initialNotification)
        }

        observeTelemetryUpdates(app)
        return START_STICKY
    }

    private fun observeTelemetryUpdates(app: ObdPulseApplication) {
        if (monitorJob?.isActive == true) return
        val notificationManager = getSystemService(NotificationManager::class.java)
        val manager = app.sessionManager

        monitorJob = serviceScope.launch {
            combine(
                manager.connectionStatus,
                manager.telemetry,
                manager.activeAlerts,
                manager.unitSystem
            ) { status, telemetry, alerts, unit ->
                val activeCount = alerts.size
                val badge = telemetry.detectedVehicleType.badge
                val title = when {
                    activeCount > 0 -> "OBD Pulse ($badge) · $activeCount Live Alert(s)"
                    status == ConnectionStatus.CONNECTED -> "OBD Pulse ($badge) · Live Monitoring"
                    else -> "OBD Pulse · ${status.label}"
                }

                val speedStr = "${unit.formatSpeed(telemetry.speedKmh)} ${unit.speedUnit()}"
                val voltStr = telemetry.batteryVoltage?.let { "${"%.1f".format(it)}V" } ?: "--V"

                val summaryMetrics = if (telemetry.detectedVehicleType == ResolvedVehicleType.EV) {
                    val socStr = telemetry.hvSocPct?.let { "SoC ${it.roundToInt()}%" } ?: "SoC --%"
                    val kwStr = telemetry.hvPowerKw?.let { "${"%+.1f".format(it)}kW" } ?: "--kW"
                    val packStr = "Pack ${unit.formatTemp(telemetry.hvBatteryMaxTempC)}"
                    "$socStr · $kwStr · $speedStr · $packStr · $voltStr"
                } else {
                    val rpmStr = telemetry.rpm?.let { "${it.roundToInt()} RPM" } ?: "-- RPM"
                    val tempStr = "Coolant ${unit.formatTemp(telemetry.coolantTempC)}"
                    "$rpmStr · $speedStr · $tempStr · $voltStr"
                }

                val body = if (activeCount > 0) {
                    "${alerts.first().title} · $summaryMetrics"
                } else {
                    summaryMetrics
                }
                title to body
            }.collect { (title, body) ->
                val updated = buildStatusNotification(title, body)
                runCatching {
                    notificationManager?.notify(FOREGROUND_NOTIFICATION_ID, updated)
                }
            }
        }
    }

    private fun buildStatusNotification(title: String, content: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val disconnectIntent = Intent(this, ObdMonitoringService::class.java).apply {
            action = ACTION_DISCONNECT
        }
        val disconnectPendingIntent = PendingIntent.getService(
            this,
            1,
            disconnectIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, AlertNotifier.CHANNEL_MONITORING)
            .setSmallIcon(R.drawable.ic_notification_obd)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPendingIntent)
            .addAction(0, "Disconnect", disconnectPendingIntent)
            .build()
    }

    private fun acquireWakeLock() {
        runCatching {
            val pm = getSystemService(PowerManager::class.java) ?: return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ObdPulse::LiveMonitorLock").apply {
                setReferenceCounted(false)
                acquire(4 * 60 * 60 * 1000L)
            }
        }
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        super.onDestroy()
    }
}
