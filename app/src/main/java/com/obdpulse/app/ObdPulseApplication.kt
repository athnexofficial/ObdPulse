package com.obdpulse.app

import android.app.Application
import com.obdpulse.app.alerts.AlertNotifier
import com.obdpulse.app.data.SettingsRepository
import com.obdpulse.app.obd.ObdSessionManager
import com.obdpulse.app.obd.transport.BluetoothDeviceScanner

class ObdPulseApplication : Application() {

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var alertNotifier: AlertNotifier
        private set

    lateinit var bluetoothScanner: BluetoothDeviceScanner
        private set

    lateinit var sessionManager: ObdSessionManager
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        alertNotifier = AlertNotifier(this).apply {
            createNotificationChannels()
        }
        bluetoothScanner = BluetoothDeviceScanner(this)
        sessionManager = ObdSessionManager(
            appContext = this,
            settingsRepository = settingsRepository,
            alertNotifier = alertNotifier,
            bluetoothScanner = bluetoothScanner
        )
    }
}
