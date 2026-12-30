package com.obdpulse.app.model

enum class AlertSeverity(val label: String) {
    WARNING("Warning"),
    CRITICAL("Critical")
}

enum class AlertRuleType(
    val title: String,
    val description: String,
    val isThresholdConfigurable: Boolean,
    val defaultEnabled: Boolean,
    val defaultWarningThreshold: Double,
    val defaultCriticalThreshold: Double,
    val minSlider: Double,
    val maxSlider: Double,
    val isLessThanRule: Boolean = false
) {
    COOLANT_OVERHEAT(
        title = "Coolant Overheat",
        description = "Alerts if engine coolant temperature rises above safe operating limits",
        isThresholdConfigurable = true,
        defaultEnabled = true,
        defaultWarningThreshold = 100.0,
        defaultCriticalThreshold = 108.0,
        minSlider = 85.0,
        maxSlider = 125.0
    ),
    LOW_BATTERY(
        title = "Low Battery / Charging Fault",
        description = "Alerts when system voltage drops below healthy alternator/battery range",
        isThresholdConfigurable = true,
        defaultEnabled = true,
        defaultWarningThreshold = 11.8,
        defaultCriticalThreshold = 11.2,
        minSlider = 10.5,
        maxSlider = 12.6,
        isLessThanRule = true
    ),
    OVERVOLTAGE(
        title = "Alternator Overvoltage",
        description = "Alerts if charging voltage exceeds safe regulator limit",
        isThresholdConfigurable = true,
        defaultEnabled = true,
        defaultWarningThreshold = 15.0,
        defaultCriticalThreshold = 15.6,
        minSlider = 14.4,
        maxSlider = 16.5
    ),
    HIGH_RPM(
        title = "High Engine RPM",
        description = "Alerts when engine speed enters warning or redline RPM zone",
        isThresholdConfigurable = true,
        defaultEnabled = true,
        defaultWarningThreshold = 5500.0,
        defaultCriticalThreshold = 6500.0,
        minSlider = 3500.0,
        maxSlider = 8000.0
    ),
    OVERSPEED(
        title = "Vehicle Overspeed",
        description = "Alerts when speed exceeds your configured driving threshold",
        isThresholdConfigurable = true,
        defaultEnabled = true,
        defaultWarningThreshold = 120.0,
        defaultCriticalThreshold = 140.0,
        minSlider = 60.0,
        maxSlider = 200.0
    ),
    HIGH_ENGINE_LOAD(
        title = "Sustained High Engine Load",
        description = "Alerts when calculated engine load exceeds threshold",
        isThresholdConfigurable = true,
        defaultEnabled = false,
        defaultWarningThreshold = 90.0,
        defaultCriticalThreshold = 97.0,
        minSlider = 70.0,
        maxSlider = 100.0
    ),
    LOW_FUEL(
        title = "Low Fuel Level",
        description = "Alerts when remaining tank fuel percentage drops below threshold",
        isThresholdConfigurable = true,
        defaultEnabled = true,
        defaultWarningThreshold = 15.0,
        defaultCriticalThreshold = 8.0,
        minSlider = 5.0,
        maxSlider = 30.0,
        isLessThanRule = true
    ),
    HIGH_OIL_TEMP(
        title = "High Engine Oil Temperature",
        description = "Alerts when engine oil temperature runs dangerously hot",
        isThresholdConfigurable = true,
        defaultEnabled = true,
        defaultWarningThreshold = 120.0,
        defaultCriticalThreshold = 132.0,
        minSlider = 95.0,
        maxSlider = 150.0
    ),
    CHECK_ENGINE_DTC(
        title = "Live Check Engine / New DTC",
        description = "Triggers immediately if MIL activates or a new fault code appears mid-drive",
        isThresholdConfigurable = false,
        defaultEnabled = true,
        defaultWarningThreshold = 1.0,
        defaultCriticalThreshold = 1.0,
        minSlider = 1.0,
        maxSlider = 1.0
    ),
    CONNECTION_LOST(
        title = "Adapter Disconnected",
        description = "Notifies if the OBD-II link drops unexpectedly during monitoring",
        isThresholdConfigurable = false,
        defaultEnabled = true,
        defaultWarningThreshold = 1.0,
        defaultCriticalThreshold = 1.0,
        minSlider = 1.0,
        maxSlider = 1.0
    )
}

data class AlertRule(
    val type: AlertRuleType,
    val enabled: Boolean = type.defaultEnabled,
    val warningThreshold: Double = type.defaultWarningThreshold,
    val criticalThreshold: Double = type.defaultCriticalThreshold,
    val cooldownSeconds: Int = 25
)

data class LiveAlertEvent(
    val id: String,
    val ruleType: AlertRuleType,
    val title: String,
    val message: String,
    val severity: AlertSeverity,
    val currentValueLabel: String,
    val thresholdLabel: String,
    val timestampMillis: Long,
    val acknowledged: Boolean = false,
    val isActive: Boolean = true,
    val resolvedAtMillis: Long? = null
)

data class AlertPreferences(
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val systemNotificationsEnabled: Boolean = true,
    val backgroundMonitoringEnabled: Boolean = true
)
