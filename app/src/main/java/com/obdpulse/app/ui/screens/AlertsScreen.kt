package com.obdpulse.app.ui.screens

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obdpulse.app.model.AlertPreferences
import com.obdpulse.app.model.AlertRule
import com.obdpulse.app.model.AlertRuleType
import com.obdpulse.app.model.AlertSeverity
import com.obdpulse.app.model.LiveAlertEvent
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.ui.theme.AmberWarn
import com.obdpulse.app.ui.theme.CockpitBorder
import com.obdpulse.app.ui.theme.CockpitSurface
import com.obdpulse.app.ui.theme.CrimsonAlert
import com.obdpulse.app.ui.theme.ElectricCyan
import com.obdpulse.app.ui.theme.EmeraldOk
import com.obdpulse.app.ui.theme.TextPrimary
import com.obdpulse.app.ui.theme.TextSecondary
import java.util.Date
import kotlin.math.roundToInt

@Composable
fun AlertsScreen(
    activeAlerts: List<LiveAlertEvent>,
    alertHistory: List<LiveAlertEvent>,
    alertRules: List<AlertRule>,
    alertPreferences: AlertPreferences,
    detectedVehicleType: ResolvedVehicleType,
    unitSystem: UnitSystem,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onAcknowledgeAlert: (String) -> Unit,
    onAcknowledgeAll: () -> Unit,
    onClearResolvedHistory: () -> Unit,
    onUpdatePreferences: ((AlertPreferences) -> AlertPreferences) -> Unit,
    onUpdateRule: (AlertRule) -> Unit
) {
    var selectedSegment by remember { mutableIntStateOf(0) }
    var showAllPowertrainRules by remember { mutableStateOf(false) }

    val displayedRules = remember(alertRules, detectedVehicleType, showAllPowertrainRules) {
        if (showAllPowertrainRules) {
            alertRules
        } else {
            alertRules.filter { it.type.isRelevantFor(detectedVehicleType) }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            SegmentedButton(
                selected = selectedSegment == 0,
                onClick = { selectedSegment = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = ElectricCyan.copy(alpha = 0.2f),
                    activeContentColor = ElectricCyan,
                    inactiveContainerColor = CockpitSurface,
                    inactiveContentColor = TextSecondary
                )
            ) {
                Text("Live Feed (${activeAlerts.size})", fontWeight = FontWeight.SemiBold)
            }
            SegmentedButton(
                selected = selectedSegment == 1,
                onClick = { selectedSegment = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = ElectricCyan.copy(alpha = 0.2f),
                    activeContentColor = ElectricCyan,
                    inactiveContainerColor = CockpitSurface,
                    inactiveContentColor = TextSecondary
                )
            ) {
                Text("Rules (${displayedRules.count { it.enabled }})", fontWeight = FontWeight.SemiBold)
            }
        }

        if (selectedSegment == 0) {
            AlertFeedTab(
                activeAlerts = activeAlerts,
                alertHistory = alertHistory,
                onAcknowledgeAlert = onAcknowledgeAlert,
                onAcknowledgeAll = onAcknowledgeAll,
                onClearResolvedHistory = onClearResolvedHistory
            )
        } else {
            AlertRulesTab(
                alertRules = displayedRules,
                alertPreferences = alertPreferences,
                detectedVehicleType = detectedVehicleType,
                showAllPowertrainRules = showAllPowertrainRules,
                onToggleShowAllRules = { showAllPowertrainRules = !showAllPowertrainRules },
                unitSystem = unitSystem,
                hasNotificationPermission = hasNotificationPermission,
                onRequestNotificationPermission = onRequestNotificationPermission,
                onUpdatePreferences = onUpdatePreferences,
                onUpdateRule = onUpdateRule
            )
        }
    }
}

@Composable
private fun AlertFeedTab(
    activeAlerts: List<LiveAlertEvent>,
    alertHistory: List<LiveAlertEvent>,
    onAcknowledgeAlert: (String) -> Unit,
    onAcknowledgeAll: () -> Unit,
    onClearResolvedHistory: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (activeAlerts.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ACTIVE ALERTS (${activeAlerts.size})",
                        color = CrimsonAlert,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    TextButton(onClick = onAcknowledgeAll) {
                        Text("Acknowledge All", color = ElectricCyan, fontSize = 12.sp)
                    }
                }
            }

            items(activeAlerts, key = { "active_${it.id}" }) { event ->
                AlertEventCard(
                    event = event,
                    onAcknowledge = { onAcknowledgeAlert(event.id) }
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ALERT TIMELINE (${alertHistory.size})",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                if (alertHistory.any { !it.isActive }) {
                    TextButton(
                        onClick = onClearResolvedHistory,
                        colors = ButtonDefaults.textButtonColors(contentColor = TextSecondary)
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear Resolved", fontSize = 12.sp)
                    }
                }
            }
        }

        if (alertHistory.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = CockpitSurface,
                    border = BorderStroke(1.dp, CockpitBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldOk,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "No Live Alerts Recorded",
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Thermal, battery/HV pack, overspeed, and new DTC warnings triggered while driving appear here in real time.",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        } else {
            items(alertHistory, key = { "hist_${it.id}" }) { event ->
                AlertEventCard(
                    event = event,
                    onAcknowledge = { onAcknowledgeAlert(event.id) }
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun AlertEventCard(
    event: LiveAlertEvent,
    onAcknowledge: () -> Unit
) {
    val sevColor = when {
        !event.isActive -> EmeraldOk
        event.severity == AlertSeverity.CRITICAL -> CrimsonAlert
        else -> AmberWarn
    }
    val timeStr = remember(event.timestampMillis) {
        DateFormat.format("HH:mm:ss", Date(event.timestampMillis)).toString()
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (event.isActive) sevColor.copy(alpha = 0.12f) else CockpitSurface,
        border = BorderStroke(1.dp, if (event.isActive) sevColor else CockpitBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = when {
                            !event.isActive -> Icons.Filled.CheckCircle
                            event.severity == AlertSeverity.CRITICAL -> Icons.Filled.NotificationsActive
                            else -> Icons.Filled.Warning
                        },
                        contentDescription = null,
                        tint = sevColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = event.title,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = sevColor.copy(alpha = 0.18f)
                ) {
                    Text(
                        text = if (event.isActive) event.severity.label.uppercase() else "RESOLVED",
                        color = sevColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(text = event.message, color = TextPrimary, fontSize = 12.sp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$timeStr · Value: ${event.currentValueLabel} (Limit: ${event.thresholdLabel})",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                if (event.isActive && !event.acknowledged) {
                    TextButton(onClick = onAcknowledge) {
                        Text("Ack", color = sevColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertRulesTab(
    alertRules: List<AlertRule>,
    alertPreferences: AlertPreferences,
    detectedVehicleType: ResolvedVehicleType,
    showAllPowertrainRules: Boolean,
    onToggleShowAllRules: () -> Unit,
    unitSystem: UnitSystem,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onUpdatePreferences: ((AlertPreferences) -> AlertPreferences) -> Unit,
    onUpdateRule: (AlertRule) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!hasNotificationPermission) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = AmberWarn.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, AmberWarn)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Enable Notification permission so background driving alerts appear as pop-ups.",
                            color = TextPrimary,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onRequestNotificationPermission,
                            border = BorderStroke(1.dp, AmberWarn)
                        ) {
                            Text("Grant", color = AmberWarn, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Delivery Channels Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = CockpitSurface,
                border = BorderStroke(1.dp, CockpitBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "ALERT CO-PILOT & BACKGROUND SERVICE",
                        color = ElectricCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    PreferenceSwitchRow(
                        icon = Icons.Filled.RecordVoiceOver,
                        title = "Voice Alert Co-Pilot (TTS)",
                        subtitle = "Speaks critical & warning alerts aloud over car Bluetooth/speaker",
                        checked = alertPreferences.voiceAlertsEnabled,
                        onCheckedChange = { v -> onUpdatePreferences { it.copy(voiceAlertsEnabled = v) } }
                    )
                    PreferenceSwitchRow(
                        icon = Icons.Filled.AutoAwesome,
                        title = "Predictive Health Diagnostics",
                        subtitle = "Detects fuel trim drift, slow warmup, 12V sag & EV cell spread early",
                        checked = alertPreferences.predictiveAlertsEnabled,
                        onCheckedChange = { v -> onUpdatePreferences { it.copy(predictiveAlertsEnabled = v) } }
                    )
                    PreferenceSwitchRow(
                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                        title = "Audible Warning Tones",
                        subtitle = "Play alert chimes inside cockpit / speaker",
                        checked = alertPreferences.soundEnabled,
                        onCheckedChange = { v -> onUpdatePreferences { it.copy(soundEnabled = v) } }
                    )
                    PreferenceSwitchRow(
                        icon = Icons.Filled.Vibration,
                        title = "Haptic Vibration",
                        subtitle = "Vibrate on critical & warning triggers",
                        checked = alertPreferences.vibrationEnabled,
                        onCheckedChange = { v -> onUpdatePreferences { it.copy(vibrationEnabled = v) } }
                    )
                    PreferenceSwitchRow(
                        icon = Icons.Filled.Notifications,
                        title = "System Pop-Up Notifications",
                        subtitle = "Show urgent heads-up notification while navigating",
                        checked = alertPreferences.systemNotificationsEnabled,
                        onCheckedChange = { v -> onUpdatePreferences { it.copy(systemNotificationsEnabled = v) } }
                    )
                    PreferenceSwitchRow(
                        icon = Icons.Filled.Schedule,
                        title = "Background Foreground Service",
                        subtitle = "Keep OBD-II live monitoring running when screen is off or in Maps",
                        checked = alertPreferences.backgroundMonitoringEnabled,
                        onCheckedChange = { v -> onUpdatePreferences { it.copy(backgroundMonitoringEnabled = v) } }
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (showAllPowertrainRules) {
                        "ALL POWERTRAIN RULES (${alertRules.size})"
                    } else {
                        "${detectedVehicleType.badge} ALERT RULES (${alertRules.size})"
                    },
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                FilterChip(
                    selected = showAllPowertrainRules,
                    onClick = onToggleShowAllRules,
                    label = { Text(if (showAllPowertrainRules) "Active Car Only" else "Show All", fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                        selectedLabelColor = ElectricCyan
                    )
                )
            }
        }

        items(alertRules, key = { it.type.name }) { rule ->
            AlertRuleCard(
                rule = rule,
                unitSystem = unitSystem,
                onUpdateRule = onUpdateRule
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun PreferenceSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
            Column {
                Text(title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(subtitle, color = TextSecondary, fontSize = 11.sp)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF002026),
                checkedTrackColor = ElectricCyan
            )
        )
    }
}

@Composable
private fun AlertRuleCard(
    rule: AlertRule,
    unitSystem: UnitSystem,
    onUpdateRule: (AlertRule) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CockpitSurface,
        border = BorderStroke(1.dp, if (rule.enabled) CockpitBorder else CockpitBorder.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = rule.type.title,
                        color = if (rule.enabled) TextPrimary else TextSecondary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = rule.type.description,
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = rule.enabled,
                    onCheckedChange = { enabled -> onUpdateRule(rule.copy(enabled = enabled)) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF002026),
                        checkedTrackColor = ElectricCyan
                    )
                )
            }

            if (rule.enabled && rule.type.isThresholdConfigurable) {
                Spacer(Modifier.height(4.dp))
                val min = rule.type.minSlider.toFloat()
                val max = rule.type.maxSlider.toFloat()

                Text(
                    text = "Warning Threshold: ${formatRuleValue(rule.type, rule.warningThreshold, unitSystem)}",
                    color = AmberWarn,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
                Slider(
                    value = rule.warningThreshold.toFloat().coerceIn(min, max),
                    onValueChange = { newWarn ->
                        val w = newWarn.toDouble()
                        val crit = if (rule.type.isLessThanRule) {
                            rule.criticalThreshold.coerceAtMost(w)
                        } else {
                            rule.criticalThreshold.coerceAtLeast(w)
                        }
                        onUpdateRule(rule.copy(warningThreshold = w, criticalThreshold = crit))
                    },
                    valueRange = min..max,
                    colors = SliderDefaults.colors(thumbColor = AmberWarn, activeTrackColor = AmberWarn)
                )

                Text(
                    text = "Critical Threshold: ${formatRuleValue(rule.type, rule.criticalThreshold, unitSystem)}",
                    color = CrimsonAlert,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
                Slider(
                    value = rule.criticalThreshold.toFloat().coerceIn(min, max),
                    onValueChange = { newCrit ->
                        val c = newCrit.toDouble()
                        val warn = if (rule.type.isLessThanRule) {
                            rule.warningThreshold.coerceAtLeast(c)
                        } else {
                            rule.warningThreshold.coerceAtMost(c)
                        }
                        onUpdateRule(rule.copy(warningThreshold = warn, criticalThreshold = c))
                    },
                    valueRange = min..max,
                    colors = SliderDefaults.colors(thumbColor = CrimsonAlert, activeTrackColor = CrimsonAlert)
                )
            }
        }
    }
}

private fun formatRuleValue(type: AlertRuleType, rawMetricVal: Double, unitSystem: UnitSystem): String {
    return when (type) {
        AlertRuleType.COOLANT_OVERHEAT,
        AlertRuleType.HIGH_OIL_TEMP,
        AlertRuleType.HV_BATTERY_OVERHEAT,
        AlertRuleType.MOTOR_INVERTER_OVERHEAT -> unitSystem.formatTemp(rawMetricVal)
        AlertRuleType.LOW_BATTERY, AlertRuleType.OVERVOLTAGE -> "${"%.1f".format(rawMetricVal)} V"
        AlertRuleType.HIGH_RPM -> "${rawMetricVal.roundToInt()} RPM"
        AlertRuleType.OVERSPEED -> "${unitSystem.formatSpeed(rawMetricVal)} ${unitSystem.speedUnit()}"
        AlertRuleType.HIGH_ENGINE_LOAD, AlertRuleType.LOW_FUEL, AlertRuleType.HV_LOW_SOC -> "${rawMetricVal.roundToInt()}%"
        AlertRuleType.HV_CELL_IMBALANCE -> "${rawMetricVal.roundToInt()} mV"
        AlertRuleType.CHECK_ENGINE_DTC, AlertRuleType.CONNECTION_LOST -> "Enabled"
    }
}
