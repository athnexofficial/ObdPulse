package com.obdpulse.app.data

import android.content.Context
import android.content.SharedPreferences
import com.obdpulse.app.model.AdapterType
import com.obdpulse.app.model.AlertPreferences
import com.obdpulse.app.model.AlertRule
import com.obdpulse.app.model.AlertRuleType
import com.obdpulse.app.model.CustomEvCanConfig
import com.obdpulse.app.model.EvRegenLevel
import com.obdpulse.app.model.EvUdsProfile
import com.obdpulse.app.model.ObdProtocolOption
import com.obdpulse.app.model.PollingSpeed
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehiclePowertrainMode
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

    fun loadPowertrainMode(): VehiclePowertrainMode {
        val raw = prefs.getString(KEY_POWERTRAIN_MODE, VehiclePowertrainMode.AUTO.name)
        return runCatching { VehiclePowertrainMode.valueOf(raw ?: VehiclePowertrainMode.AUTO.name) }
            .getOrDefault(VehiclePowertrainMode.AUTO)
    }

    fun savePowertrainMode(mode: VehiclePowertrainMode) {
        prefs.edit().putString(KEY_POWERTRAIN_MODE, mode.name).apply()
    }

    fun loadEvUdsProfile(): EvUdsProfile {
        val raw = prefs.getString(KEY_EV_UDS_PROFILE, EvUdsProfile.AUTO_GENERIC_EV.name)
        return runCatching { EvUdsProfile.valueOf(raw ?: EvUdsProfile.AUTO_GENERIC_EV.name) }
            .getOrDefault(EvUdsProfile.AUTO_GENERIC_EV)
    }

    fun saveEvUdsProfile(profile: EvUdsProfile) {
        prefs.edit().putString(KEY_EV_UDS_PROFILE, profile.name).apply()
    }

    fun loadCustomEvCanConfig(): CustomEvCanConfig {
        return CustomEvCanConfig(
            txHeader = prefs.getString(KEY_EV_CAN_TX, "7E4") ?: "7E4",
            rxFilter = prefs.getString(KEY_EV_CAN_RX, "7EC") ?: "7EC",
            pollCommand = prefs.getString(KEY_EV_CAN_CMD, "220101") ?: "220101"
        )
    }

    fun saveCustomEvCanConfig(config: CustomEvCanConfig) {
        prefs.edit()
            .putString(KEY_EV_CAN_TX, config.txHeader.trim().uppercase())
            .putString(KEY_EV_CAN_RX, config.rxFilter.trim().uppercase())
            .putString(KEY_EV_CAN_CMD, config.pollCommand.trim().uppercase())
            .apply()
    }

    fun loadEvRegenLevel(): EvRegenLevel {
        val raw = prefs.getString(KEY_EV_REGEN_LEVEL, EvRegenLevel.LEVEL_2.name)
        return runCatching { EvRegenLevel.valueOf(raw ?: EvRegenLevel.LEVEL_2.name) }
            .getOrDefault(EvRegenLevel.LEVEL_2)
    }

    fun saveEvRegenLevel(level: EvRegenLevel) {
        prefs.edit().putString(KEY_EV_REGEN_LEVEL, level.name).apply()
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
            voiceAlertsEnabled = prefs.getBoolean(KEY_ALERT_VOICE, true),
            predictiveAlertsEnabled = prefs.getBoolean(KEY_ALERT_PREDICTIVE, true),
            systemNotificationsEnabled = prefs.getBoolean(KEY_ALERT_NOTIFS, true),
            backgroundMonitoringEnabled = prefs.getBoolean(KEY_BG_MONITOR, true)
        )
    }

    fun saveAlertPreferences(alertPrefs: AlertPreferences) {
        prefs.edit()
            .putBoolean(KEY_ALERT_SOUND, alertPrefs.soundEnabled)
            .putBoolean(KEY_ALERT_VIBRATION, alertPrefs.vibrationEnabled)
            .putBoolean(KEY_ALERT_VOICE, alertPrefs.voiceAlertsEnabled)
            .putBoolean(KEY_ALERT_PREDICTIVE, alertPrefs.predictiveAlertsEnabled)
            .putBoolean(KEY_ALERT_NOTIFS, alertPrefs.systemNotificationsEnabled)
            .putBoolean(KEY_BG_MONITOR, alertPrefs.backgroundMonitoringEnabled)
            .apply()
    }

    fun loadGpsLoggingEnabled(): Boolean =
        prefs.getBoolean(KEY_GPS_LOGGING, false)

    fun saveGpsLoggingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GPS_LOGGING, enabled).apply()
    }

    fun loadTelemetryBridgeConfig(): com.obdpulse.app.model.TelemetryBridgeConfig {
        return com.obdpulse.app.model.TelemetryBridgeConfig(
            abrpEnabled = prefs.getBoolean(KEY_ABRP_ENABLED, false),
            abrpToken = prefs.getString(KEY_ABRP_TOKEN, "") ?: "",
            abrpCarModel = prefs.getString(KEY_ABRP_MODEL, "") ?: "",
            webhookEnabled = prefs.getBoolean(KEY_WEBHOOK_ENABLED, false),
            webhookUrl = prefs.getString(
                KEY_WEBHOOK_URL,
                "http://192.168.1.100:8123/api/webhook/obdpulse"
            ) ?: "http://192.168.1.100:8123/api/webhook/obdpulse",
            intervalSeconds = prefs.getInt(KEY_BRIDGE_INTERVAL, 5).coerceIn(2, 60)
        )
    }

    fun saveTelemetryBridgeConfig(config: com.obdpulse.app.model.TelemetryBridgeConfig) {
        prefs.edit()
            .putBoolean(KEY_ABRP_ENABLED, config.abrpEnabled)
            .putString(KEY_ABRP_TOKEN, config.abrpToken.trim())
            .putString(KEY_ABRP_MODEL, config.abrpCarModel.trim())
            .putBoolean(KEY_WEBHOOK_ENABLED, config.webhookEnabled)
            .putString(KEY_WEBHOOK_URL, config.webhookUrl.trim())
            .putInt(KEY_BRIDGE_INTERVAL, config.intervalSeconds.coerceIn(2, 60))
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
        private const val KEY_POWERTRAIN_MODE = "powertrain_mode"
        private const val KEY_EV_UDS_PROFILE = "ev_uds_profile"
        private const val KEY_EV_CAN_TX = "ev_can_tx"
        private const val KEY_EV_CAN_RX = "ev_can_rx"
        private const val KEY_EV_CAN_CMD = "ev_can_cmd"
        private const val KEY_EV_REGEN_LEVEL = "ev_regen_level"
        private const val KEY_WIFI_HOST = "wifi_host"
        private const val KEY_WIFI_PORT = "wifi_port"
        private const val KEY_POLLING_SPEED = "polling_speed"
        private const val KEY_PROTOCOL = "obd_protocol"
        private const val KEY_ALERT_SOUND = "alert_sound"
        private const val KEY_ALERT_VIBRATION = "alert_vibration"
        private const val KEY_ALERT_VOICE = "alert_voice"
        private const val KEY_ALERT_PREDICTIVE = "alert_predictive"
        private const val KEY_ALERT_NOTIFS = "alert_notifs"
        private const val KEY_BG_MONITOR = "bg_monitor"
        private const val KEY_GPS_LOGGING = "gps_logging_enabled"
        private const val KEY_ABRP_ENABLED = "abrp_enabled"
        private const val KEY_ABRP_TOKEN = "abrp_token"
        private const val KEY_ABRP_MODEL = "abrp_car_model"
        private const val KEY_WEBHOOK_ENABLED = "webhook_enabled"
        private const val KEY_WEBHOOK_URL = "webhook_url"
        private const val KEY_BRIDGE_INTERVAL = "bridge_interval_seconds"
    }
}
