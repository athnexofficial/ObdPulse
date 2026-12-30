package com.obdpulse.app.data

import android.content.Context
import android.content.SharedPreferences
import com.obdpulse.app.model.AdapterType
import com.obdpulse.app.model.AlertPreferences
import com.obdpulse.app.model.AlertRule
import com.obdpulse.app.model.AlertRuleType
import com.obdpulse.app.model.ObdProtocolOption
import com.obdpulse.app.model.PollingSpeed
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.WifiConfig

class SettingsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("obd_pulse_prefs", Context.MODE_PRIVATE)

    fun loadUnitSystem(): UnitSystem {
        val raw = prefs.getString(KEY_UNIT_SYSTEM, UnitSystem.METRIC.name)
        return runCatching { UnitSystem.valueOf(raw ?: UnitSystem.METRIC.name) }
            .getOrDefault(UnitSystem.METRIC)
    }

    fun saveUnitSystem(unitSystem: UnitSystem) {
        prefs.edit().putString(KEY_UNIT_SYSTEM, unitSystem.name).apply()
    }

    fun loadAdapterType(): AdapterType {
        val raw = prefs.getString(KEY_ADAPTER_TYPE, AdapterType.SIMULATOR.name)
        return runCatching { AdapterType.valueOf(raw ?: AdapterType.SIMULATOR.name) }
            .getOrDefault(AdapterType.SIMULATOR)
    }

    fun saveAdapterType(adapterType: AdapterType) {
        prefs.edit().putString(KEY_ADAPTER_TYPE, adapterType.name).apply()
    }

    fun loadWifiConfig(): WifiConfig {
        val host = prefs.getString(KEY_WIFI_HOST, "192.168.0.10") ?: "192.168.0.10"
        val port = prefs.getInt(KEY_WIFI_PORT, 35000)
        return WifiConfig(host = host, port = port)
    }

    fun saveWifiConfig(config: WifiConfig) {
        prefs.edit()
            .putString(KEY_WIFI_HOST, config.host)
            .putInt(KEY_WIFI_PORT, config.port)
            .apply()
    }

    fun loadPollingSpeed(): PollingSpeed {
        val raw = prefs.getString(KEY_POLLING_SPEED, PollingSpeed.BALANCED_500MS.name)
        return runCatching { PollingSpeed.valueOf(raw ?: PollingSpeed.BALANCED_500MS.name) }
            .getOrDefault(PollingSpeed.BALANCED_500MS)
    }

    fun savePollingSpeed(speed: PollingSpeed) {
        prefs.edit().putString(KEY_POLLING_SPEED, speed.name).apply()
    }

    fun loadProtocol(): ObdProtocolOption {
        val raw = prefs.getString(KEY_PROTOCOL, ObdProtocolOption.AUTO.name)
        return runCatching { ObdProtocolOption.valueOf(raw ?: ObdProtocolOption.AUTO.name) }
            .getOrDefault(ObdProtocolOption.AUTO)
    }

    fun saveProtocol(protocol: ObdProtocolOption) {
        prefs.edit().putString(KEY_PROTOCOL, protocol.name).apply()
    }

    fun loadAlertPreferences(): AlertPreferences {
        return AlertPreferences(
            soundEnabled = prefs.getBoolean(KEY_ALERT_SOUND, true),
            vibrationEnabled = prefs.getBoolean(KEY_ALERT_VIBRATION, true),
            systemNotificationsEnabled = prefs.getBoolean(KEY_ALERT_NOTIFS, true),
            backgroundMonitoringEnabled = prefs.getBoolean(KEY_BG_MONITOR, true)
        )
    }

    fun saveAlertPreferences(alertPrefs: AlertPreferences) {
        prefs.edit()
            .putBoolean(KEY_ALERT_SOUND, alertPrefs.soundEnabled)
            .putBoolean(KEY_ALERT_VIBRATION, alertPrefs.vibrationEnabled)
            .putBoolean(KEY_ALERT_NOTIFS, alertPrefs.systemNotificationsEnabled)
            .putBoolean(KEY_BG_MONITOR, alertPrefs.backgroundMonitoringEnabled)
            .apply()
    }

    fun loadAlertRules(): List<AlertRule> {
        return AlertRuleType.entries.map { type ->
            val prefix = "rule_${type.name}_"
            val enabled = prefs.getBoolean("${prefix}enabled", type.defaultEnabled)
            val warning = prefs.getFloat("${prefix}warn", type.defaultWarningThreshold.toFloat()).toDouble()
            val critical = prefs.getFloat("${prefix}crit", type.defaultCriticalThreshold.toFloat()).toDouble()
            AlertRule(
                type = type,
                enabled = enabled,
                warningThreshold = warning,
                criticalThreshold = critical
            )
        }
    }

    fun saveAlertRule(rule: AlertRule) {
        val prefix = "rule_${rule.type.name}_"
        prefs.edit()
            .putBoolean("${prefix}enabled", rule.enabled)
            .putFloat("${prefix}warn", rule.warningThreshold.toFloat())
            .putFloat("${prefix}crit", rule.criticalThreshold.toFloat())
            .apply()
    }

    companion object {
        private const val KEY_UNIT_SYSTEM = "unit_system"
        private const val KEY_ADAPTER_TYPE = "adapter_type"
        private const val KEY_WIFI_HOST = "wifi_host"
        private const val KEY_WIFI_PORT = "wifi_port"
        private const val KEY_POLLING_SPEED = "polling_speed"
        private const val KEY_PROTOCOL = "obd_protocol"
        private const val KEY_ALERT_SOUND = "alert_sound"
        private const val KEY_ALERT_VIBRATION = "alert_vibration"
        private const val KEY_ALERT_NOTIFS = "alert_notifs"
        private const val KEY_BG_MONITOR = "bg_monitor"
    }
}
