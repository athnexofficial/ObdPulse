package com.obdpulse.app

import android.app.Application
import com.obdpulse.app.alerts.AlertNotifier
import com.obdpulse.app.alerts.VoiceAlertSpeaker
import com.obdpulse.app.data.SettingsRepository
import com.obdpulse.app.data.VehicleHistoryRepository
import com.obdpulse.app.obd.ObdSessionManager
import com.obdpulse.app.obd.transport.BluetoothDeviceScanner

class ObdPulseApplication : Application() {

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var historyRepository: VehicleHistoryRepository
        private set

    lateinit var alertNotifier: AlertNotifier
        private set

    lateinit var voiceAlertSpeaker: VoiceAlertSpeaker
        private set

    lateinit var bluetoothScanner: BluetoothDeviceScanner
        private set

    lateinit var sessionManager: ObdSessionManager
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        historyRepository = VehicleHistoryRepository(this)
        alertNotifier = AlertNotifier(this).apply {
            createNotificationChannels()
        }
        voiceAlertSpeaker = VoiceAlertSpeaker(this)
        bluetoothScanner = BluetoothDeviceScanner(this)
        sessionManager = ObdSessionManager(
            appContext = this,
            settingsRepository = settingsRepository,
            historyRepository = historyRepository,
            alertNotifier = alertNotifier,
            voiceAlertSpeaker = voiceAlertSpeaker,
            bluetoothScanner = bluetoothScanner
        )
    }

    override fun onTerminate() {
        voiceAlertSpeaker.shutdown()
        super.onTerminate()
    }
}
