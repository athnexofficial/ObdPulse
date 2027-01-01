package com.obdpulse.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.EvStation
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obdpulse.app.model.AdapterType
import com.obdpulse.app.model.AlertRule
import com.obdpulse.app.model.AlertRuleType
import com.obdpulse.app.model.AlertSeverity
import com.obdpulse.app.model.ChartMetric
import com.obdpulse.app.model.ConnectionStatus
import com.obdpulse.app.model.DriveMetricsState
import com.obdpulse.app.model.EvRegenLevel
import com.obdpulse.app.model.LiveAlertEvent
import com.obdpulse.app.model.PredictiveInsight
import com.obdpulse.app.model.RegenRangeCoaching
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.TelemetrySample
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehicleTelemetry
import com.obdpulse.app.model.ZeroToTargetState
import com.obdpulse.app.obd.transport.SimulatorFaultControls
import com.obdpulse.app.ui.components.LiveAlertBanner
import com.obdpulse.app.ui.components.LiveTrendChart
import com.obdpulse.app.ui.components.RadialGauge
import com.obdpulse.app.ui.components.SensorMetricCard
import com.obdpulse.app.ui.theme.AmberWarn
import com.obdpulse.app.ui.theme.CockpitBorder
import com.obdpulse.app.ui.theme.CockpitSurface
import com.obdpulse.app.ui.theme.CockpitSurfaceElevated
import com.obdpulse.app.ui.theme.CrimsonAlert
import com.obdpulse.app.ui.theme.ElectricCyan
import com.obdpulse.app.ui.theme.EmeraldOk
import com.obdpulse.app.ui.theme.TextPrimary
import com.obdpulse.app.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    connectionStatus: ConnectionStatus,
    adapterType: AdapterType,
    telemetry: VehicleTelemetry,
    history: List<TelemetrySample>,
    unitSystem: UnitSystem,
    selectedChartMetric: ChartMetric,
    activeAlerts: List<LiveAlertEvent>,
    alertRules: List<AlertRule>,
    driveMetrics: DriveMetricsState,
    evRegenLevel: EvRegenLevel,
    simulatorFaults: SimulatorFaultControls,
    isShowingCachedData: Boolean,
    cachedTimestampMillis: Long,
    cachedDeviceLabel: String?,
    savedTripsCount: Int,
    autoReconnectStatus: String?,
    customPidReadings: List<com.obdpulse.app.model.CustomPidReading> = emptyList(),
    onSelectChartMetric: (ChartMetric) -> Unit,
    onSelectEvRegenLevel: (EvRegenLevel) -> Unit,
    onAcknowledgeAllAlerts: () -> Unit,
    onOpenHud: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenUsedCarAudit: () -> Unit = {},
    onOpenHistory: () -> Unit,
    onOpenConnect: () -> Unit,
    onClearCachedMemory: () -> Unit,
    onResetSprintTimer: () -> Unit,
    onLaunchSimulator: (ResolvedVehicleType) -> Unit,
    onSetSimVehicleType: (ResolvedVehicleType) -> Unit,
    onToggleSimOverheat: () -> Unit,
    onToggleSimLowBattery: () -> Unit,
    onToggleSimHighRpm: () -> Unit,
    onToggleSimLowFuel: () -> Unit,
    onToggleSimEvPackOverheat: () -> Unit,
    onToggleSimEvCellImbalance: () -> Unit,
    onToggleSimEvLowSoc: () -> Unit,
    onToggleSimEvCharging: () -> Unit,
    onInjectSimDtc: () -> Unit,
    onClearSimFaults: () -> Unit
) {
    val activeRuleTypes = activeAlerts.map { it.ruleType }.toSet()
    val vehicleType = telemetry.detectedVehicleType
    val isEv = vehicleType == ResolvedVehicleType.EV
    val isHybrid = vehicleType == ResolvedVehicleType.HYBRID

    val rpmRule = alertRules.firstOrNull { it.type == AlertRuleType.HIGH_RPM }
    val speedRule = alertRules.firstOrNull { it.type == AlertRuleType.OVERSPEED }

    val availableMetrics = ChartMetric.entries.filter { it.isRelevantFor(vehicleType) }
    val activeChartMetric = if (selectedChartMetric in availableMetrics) {
        selectedChartMetric
    } else {
        availableMetrics.firstOrNull() ?: ChartMetric.SPEED
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!autoReconnectStatus.isNullOrBlank()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = ElectricCyan.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ElectricCyan)
                ) {
                    Text(
                        text = autoReconnectStatus,
                        color = ElectricCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        if (activeAlerts.isNotEmpty()) {
            item {
                LiveAlertBanner(
                    activeAlerts = activeAlerts,
                    onAcknowledgeAll = onAcknowledgeAllAlerts,
                    onOpenAlerts = onOpenAlerts
                )
            }
        }

        if (connectionStatus == ConnectionStatus.DISCONNECTED || connectionStatus == ConnectionStatus.ERROR) {
            item {
                QuickConnectWelcomeCard(
                    connectionStatus = connectionStatus,
                    onLaunchIceSimulator = { onLaunchSimulator(ResolvedVehicleType.ICE) },
                    onLaunchEvSimulator = { onLaunchSimulator(ResolvedVehicleType.EV) },
                    onOpenConnect = onOpenConnect
                )
            }

            if (isShowingCachedData) {
                item {
                    val timeLabel = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
                        .format(Date(cachedTimestampMillis))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = CockpitSurface,
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.History,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "SAVED ${vehicleType.badge} DATA IN MEMORY",
                                        color = ElectricCyan,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.7.sp
                                    )
                                    Text(
                                        text = "Last synced $timeLabel · ${cachedDeviceLabel ?: "Vehicle"}",
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = onOpenHistory) {
                                    Text(
                                        text = "Trips ($savedTripsCount)",
                                        color = ElectricCyan,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                TextButton(onClick = onClearCachedMemory) {
                                    Text("Clear", color = TextSecondary, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top Cockpit Bar: Powertrain Mode Badge + HUD Mode Button + Health Score
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.clickable { onOpenConnect() },
                        shape = RoundedCornerShape(10.dp),
                        color = CockpitSurface,
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "${vehicleType.badge} · ${adapterType.title.substringBefore(" ")}",
                            color = ElectricCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CockpitSurface,
                        border = BorderStroke(
                            1.dp,
                            if (driveMetrics.healthScore >= 85) EmeraldOk.copy(alpha = 0.5f) else AmberWarn.copy(alpha = 0.6f)
                        )
                    ) {
                        Text(
                            text = "Health ${driveMetrics.healthScore}%",
                            color = if (driveMetrics.healthScore >= 85) EmeraldOk else AmberWarn,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenHud,
                    border = BorderStroke(1.dp, ElectricCyan),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Filled.Flip, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("HUD Mode", color = ElectricCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Quick-Launch Card for Used-Car Buyer Audit Mode
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenUsedCarAudit),
                shape = RoundedCornerShape(14.dp),
                color = CockpitSurface,
                border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DirectionsCar,
                            contentDescription = null,
                            tint = AmberWarn,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Used-Car Buyer Audit Mode",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Audit Main HV + 12V batteries, ECU odometer rollback & BS3/BS4/BS6 faults",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AmberWarn.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "Open Audit",
                            color = AmberWarn,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Hero Gauges adapted dynamically by Car Type (EV vs ICE/Hybrid)
        item {
            val speedDisplay = telemetry.speedKmh?.let { unitSystem.convertSpeed(it).toFloat() }
            val speedWarn = speedRule?.takeIf { it.enabled }?.let { unitSystem.convertSpeed(it.warningThreshold).toFloat() }
            val speedCrit = speedRule?.takeIf { it.enabled }?.let { unitSystem.convertSpeed(it.criticalThreshold).toFloat() }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isEv) {
                    RadialGauge(
                        title = if (telemetry.isCharging) "HV SoC (Charging)" else "HV Battery SoC",
                        value = telemetry.hvSocPct?.toFloat(),
                        maxValue = 100f,
                        unitLabel = "%",
                        accentColor = if ((telemetry.hvSocPct ?: 100.0) <= 18.0) AmberWarn else EmeraldOk,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    RadialGauge(
                        title = "Engine RPM",
                        value = telemetry.rpm?.toFloat(),
                        maxValue = 8000f,
                        unitLabel = "RPM",
                        warningThreshold = rpmRule?.takeIf { it.enabled }?.warningThreshold?.toFloat(),
                        criticalThreshold = rpmRule?.takeIf { it.enabled }?.criticalThreshold?.toFloat(),
                        accentColor = ElectricCyan,
                        modifier = Modifier.weight(1f)
                    )
                }

                RadialGauge(
                    title = "Vehicle Speed",
                    value = speedDisplay,
                    maxValue = unitSystem.maxDisplaySpeed(),
                    unitLabel = unitSystem.speedUnit(),
                    warningThreshold = speedWarn,
                    criticalThreshold = speedCrit,
                    accentColor = if (isEv) ElectricCyan else EmeraldOk,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Adaptive Quick Vital Strip
        item {
            val batteryAlert = AlertRuleType.LOW_BATTERY in activeRuleTypes || AlertRuleType.OVERVOLTAGE in activeRuleTypes
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isEv) {
                    val packTempAlert = AlertRuleType.HV_BATTERY_OVERHEAT in activeRuleTypes
                    val powerKw = telemetry.hvPowerKw
                    val powerColor = when {
                        telemetry.isCharging -> EmeraldOk
                        (powerKw ?: 0.0) < -0.5 -> EmeraldOk
                        (powerKw ?: 0.0) > 65.0 -> AmberWarn
                        else -> ElectricCyan
                    }
                    SensorMetricCard(
                        label = if (telemetry.isCharging) "Charging" else if ((powerKw ?: 0.0) < -0.5) "Regen" else "Power",
                        value = powerKw?.let { "${"%+.1f".format(it)} kW" } ?: "--",
                        icon = if (telemetry.isCharging) Icons.Filled.EvStation else Icons.Filled.Bolt,
                        statusColor = powerColor,
                        modifier = Modifier.weight(1f)
                    )
                    SensorMetricCard(
                        label = "Pack Temp",
                        value = unitSystem.formatTemp(telemetry.hvBatteryMaxTempC),
                        icon = Icons.Filled.Thermostat,
                        statusColor = if (packTempAlert) CrimsonAlert else ElectricCyan,
                        isAlerting = packTempAlert,
                        modifier = Modifier.weight(1f)
                    )
                    SensorMetricCard(
                        label = "12V Aux",
                        value = telemetry.batteryVoltage?.let { "${"%.1f".format(it)}V" } ?: "--",
                        icon = Icons.Filled.BatteryChargingFull,
                        statusColor = if (batteryAlert) CrimsonAlert else EmeraldOk,
                        isAlerting = batteryAlert,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    val coolantAlert = AlertRuleType.COOLANT_OVERHEAT in activeRuleTypes
                    val loadAlert = AlertRuleType.HIGH_ENGINE_LOAD in activeRuleTypes
                    SensorMetricCard(
                        label = "Coolant",
                        value = unitSystem.formatTemp(telemetry.coolantTempC),
                        icon = Icons.Filled.Thermostat,
                        statusColor = if (coolantAlert) CrimsonAlert else ElectricCyan,
                        isAlerting = coolantAlert,
                        modifier = Modifier.weight(1f)
                    )
                    SensorMetricCard(
                        label = "12V Battery",
                        value = telemetry.batteryVoltage?.let { "${"%.1f".format(it)}V" } ?: "--",
                        icon = Icons.Filled.BatteryChargingFull,
                        statusColor = if (batteryAlert) CrimsonAlert else EmeraldOk,
                        isAlerting = batteryAlert,
                        modifier = Modifier.weight(1f)
                    )
                    SensorMetricCard(
                        label = if (isHybrid && telemetry.hvSocPct != null) "HV SoC" else "Load",
                        value = if (isHybrid && telemetry.hvSocPct != null) {
                            "${telemetry.hvSocPct.roundToInt()}%"
                        } else {
                            telemetry.engineLoadPct?.let { "${it.roundToInt()}%" } ?: "--"
                        },
                        icon = if (isHybrid) Icons.Filled.Bolt else Icons.Filled.Speed,
                        statusColor = if (loadAlert) AmberWarn else ElectricCyan,
                        isAlerting = loadAlert,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // EV / Hybrid Regenerative Braking Level & Range Coach (hidden on ICE)
        if (isEv || isHybrid) {
            item {
                EvRegenControlAndCoachCard(
                    selectedLevel = evRegenLevel,
                    coaching = driveMetrics.regenCoaching ?: RegenRangeCoaching(selectedLevel = evRegenLevel),
                    telemetry = telemetry,
                    unitSystem = unitSystem,
                    onSelectLevel = onSelectEvRegenLevel
                )
            }
        }

        // Predictive Insights (Early Anomaly Detection)
        if (driveMetrics.predictiveInsights.isNotEmpty()) {
            item {
                PredictiveInsightsCard(insights = driveMetrics.predictiveInsights)
            }
        }

        // Drive Intelligence & Performance (Eco Score, Efficiency, 0-100 / 0-60 Timer)
        item {
            DriveIntelligenceCard(
                vehicleType = vehicleType,
                driveMetrics = driveMetrics,
                unitSystem = unitSystem,
                onResetSprintTimer = onResetSprintTimer
            )
        }

        // MIL / Vehicle Diagnostics Bar
        item {
            Surface(
                onClick = onOpenDiagnostics,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = if (telemetry.milOn || telemetry.ecuDtcCount > 0) {
                    CrimsonAlert.copy(alpha = 0.14f)
                } else {
                    CockpitSurface
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (telemetry.milOn || telemetry.ecuDtcCount > 0) CrimsonAlert else CockpitBorder
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (telemetry.milOn || telemetry.ecuDtcCount > 0) {
                                Icons.Filled.Warning
                            } else {
                                Icons.Filled.CheckCircle
                            },
                            contentDescription = null,
                            tint = if (telemetry.milOn || telemetry.ecuDtcCount > 0) CrimsonAlert else EmeraldOk
                        )
                        Column {
                            Text(
                                text = if (telemetry.milOn || telemetry.ecuDtcCount > 0) {
                                    "Fault Warning ON (${telemetry.ecuDtcCount} DTC${if (telemetry.ecuDtcCount == 1) "" else "s"})"
                                } else {
                                    "${vehicleType.badge} Systems Healthy · 0 Faults"
                                },
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = buildString {
                                    append(telemetry.protocolName)
                                    if (!telemetry.vin.isNullOrBlank()) {
                                        append(" · VIN ${telemetry.vin}")
                                    }
                                },
                                color = TextSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    Text(
                        text = "Scan DTC →",
                        color = if (telemetry.milOn) CrimsonAlert else ElectricCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Simulator Live Fault & Powertrain Injector (only shown when connected to Simulator)
        if (connectionStatus == ConnectionStatus.CONNECTED && adapterType == AdapterType.SIMULATOR) {
            item {
                SimulatorControlsCard(
                    faults = simulatorFaults,
                    onSetVehicleType = onSetSimVehicleType,
                    onToggleOverheat = onToggleSimOverheat,
                    onToggleLowBattery = onToggleSimLowBattery,
                    onToggleHighRpm = onToggleSimHighRpm,
                    onToggleLowFuel = onToggleSimLowFuel,
                    onToggleEvPackOverheat = onToggleSimEvPackOverheat,
                    onToggleEvCellImbalance = onToggleSimEvCellImbalance,
                    onToggleEvLowSoc = onToggleSimEvLowSoc,
                    onToggleEvCharging = onToggleSimEvCharging,
                    onInjectDtc = onInjectSimDtc,
                    onClearFaults = onClearSimFaults
                )
            }
        }

        // Adaptive Live Trend Chart
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "LIVE TELEMETRY TREND (${vehicleType.badge})",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    availableMetrics.forEach { metric ->
                        FilterChip(
                            selected = activeChartMetric == metric,
                            onClick = { onSelectChartMetric(metric) },
                            label = { Text(metric.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                selectedLabelColor = ElectricCyan
                            )
                        )
                    }
                }

                val chartSeries = extractChartSeries(history, activeChartMetric, unitSystem)
                val chartUnit = chartMetricUnit(activeChartMetric, unitSystem)
                val chartColor = when (activeChartMetric) {
                    ChartMetric.RPM, ChartMetric.LOAD -> ElectricCyan
                    ChartMetric.SPEED, ChartMetric.BATTERY, ChartMetric.HV_SOC -> EmeraldOk
                    ChartMetric.COOLANT, ChartMetric.HV_TEMP -> AmberWarn
                    ChartMetric.MAF, ChartMetric.HV_POWER -> Color(0xFF80D8FF)
                }
                LiveTrendChart(
                    values = chartSeries,
                    unitLabel = chartUnit,
                    lineColor = chartColor
                )
            }
        }

        // Pinned Custom / Extended OEM PIDs & Torque CSV Sensors
        val pinnedCustomReadings = customPidReadings.filter { it.definition.pinnedToDashboard }
        if (pinnedCustomReadings.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "PINNED CUSTOM & OEM PIDs (${pinnedCustomReadings.size})",
                        color = ElectricCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    pinnedCustomReadings.chunked(2).forEach { rowReadings ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowReadings.forEach { reading ->
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    color = CockpitSurface,
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = reading.definition.shortName.uppercase(),
                                            color = TextSecondary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${reading.formattedValue} ${reading.definition.unit}".trim(),
                                            color = TextPrimary,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Text(
                                            text = "${reading.definition.modeAndPid} · ${reading.definition.vehicleTag}",
                                            color = ElectricCyan,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                            if (rowReadings.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Extended Sensors Grid (Adapted per Car Type)
        item {
            Text(
                text = if (isEv) "EV HIGH-VOLTAGE & MOTOR SENSORS" else if (isHybrid) "HYBRID ENGINE & HV BATTERY SENSORS" else "ALL ENGINE & FUEL SENSORS",
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isEv || isHybrid) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SensorMetricCard(
                            label = "HV Pack V / Amps",
                            value = formatHvPack(telemetry.hvVoltage, telemetry.hvCurrentAmps),
                            icon = Icons.Filled.Bolt,
                            statusColor = ElectricCyan,
                            modifier = Modifier.weight(1f)
                        )
                        SensorMetricCard(
                            label = "SoH / Cell Δ",
                            value = formatSohAndDelta(telemetry.hvSohPct, telemetry.hvCellDeltaMv),
                            icon = Icons.Filled.BatteryChargingFull,
                            statusColor = if (AlertRuleType.HV_CELL_IMBALANCE in activeRuleTypes) CrimsonAlert else EmeraldOk,
                            isAlerting = AlertRuleType.HV_CELL_IMBALANCE in activeRuleTypes,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SensorMetricCard(
                            label = "Motor / Inverter",
                            value = "${unitSystem.formatTemp(telemetry.motorTempC)} / ${unitSystem.formatTemp(telemetry.inverterTempC)}",
                            icon = Icons.Filled.Thermostat,
                            statusColor = if (AlertRuleType.MOTOR_INVERTER_OVERHEAT in activeRuleTypes) CrimsonAlert else AmberWarn,
                            isAlerting = AlertRuleType.MOTOR_INVERTER_OVERHEAT in activeRuleTypes,
                            modifier = Modifier.weight(1f)
                        )
                        SensorMetricCard(
                            label = if (telemetry.isCharging) "Charge Rate" else "Est. Range",
                            value = if (telemetry.isCharging && telemetry.chargingPowerKw != null) {
                                "+${"%.1f".format(telemetry.chargingPowerKw)} kW"
                            } else {
                                unitSystem.formatDistance(telemetry.estimatedRangeKm)
                            },
                            icon = Icons.Filled.EvStation,
                            statusColor = EmeraldOk,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (!isEv) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SensorMetricCard(
                            label = "Throttle Pos",
                            value = telemetry.throttlePct?.let { "${it.roundToInt()}%" } ?: "--",
                            icon = Icons.Filled.Tune,
                            modifier = Modifier.weight(1f)
                        )
                        SensorMetricCard(
                            label = "Engine Oil",
                            value = unitSystem.formatTemp(telemetry.oilTempC),
                            icon = Icons.Filled.Thermostat,
                            statusColor = if (AlertRuleType.HIGH_OIL_TEMP in activeRuleTypes) CrimsonAlert else AmberWarn,
                            isAlerting = AlertRuleType.HIGH_OIL_TEMP in activeRuleTypes,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SensorMetricCard(
                            label = "Intake Air",
                            value = unitSystem.formatTemp(telemetry.intakeAirTempC),
                            icon = Icons.Filled.Air,
                            modifier = Modifier.weight(1f)
                        )
                        SensorMetricCard(
                            label = "Fuel Level",
                            value = telemetry.fuelLevelPct?.let { "${it.roundToInt()}%" } ?: "--",
                            icon = Icons.Filled.LocalGasStation,
                            statusColor = if (AlertRuleType.LOW_FUEL in activeRuleTypes) AmberWarn else EmeraldOk,
                            isAlerting = AlertRuleType.LOW_FUEL in activeRuleTypes,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SensorMetricCard(
                            label = "Intake MAP",
                            value = unitSystem.formatPressure(telemetry.mapKpa),
                            icon = Icons.Filled.Sensors,
                            modifier = Modifier.weight(1f)
                        )
                        SensorMetricCard(
                            label = "Mass Air Flow",
                            value = unitSystem.formatMaf(telemetry.mafGramsPerSec),
                            icon = Icons.Filled.Air,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SensorMetricCard(
                            label = "STFT / LTFT",
                            value = formatFuelTrims(telemetry.shortTermFuelTrimPct, telemetry.longTermFuelTrimPct),
                            icon = Icons.Filled.Tune,
                            modifier = Modifier.weight(1f)
                        )
                        SensorMetricCard(
                            label = "Timing Advance",
                            value = telemetry.timingAdvanceDeg?.let { "${"%.1f".format(it)}°" } ?: "--",
                            icon = Icons.Filled.DirectionsCar,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun EvRegenControlAndCoachCard(
    selectedLevel: EvRegenLevel,
    coaching: RegenRangeCoaching,
    telemetry: VehicleTelemetry,
    unitSystem: UnitSystem,
    onSelectLevel: (EvRegenLevel) -> Unit
) {
    val activeAccent = when {
        coaching.isBmsRegenLimited -> AmberWarn
        coaching.isRegenActive -> EmeraldOk
        else -> ElectricCyan
    }
    val meterFraction = (coaching.liveRegenKw / selectedLevel.expectedPeakKw.coerceAtLeast(1.0))
        .toFloat()
        .coerceIn(0f, 1f)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (coaching.isRegenActive) EmeraldOk.copy(alpha = 0.08f) else CockpitSurface,
        border = BorderStroke(
            width = if (coaching.isRegenActive) 1.5.dp else 1.dp,
            color = if (coaching.isRegenActive) EmeraldOk.copy(alpha = 0.8f) else ElectricCyan.copy(alpha = 0.45f)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.Bolt, contentDescription = null, tint = activeAccent, modifier = Modifier.size(18.dp))
                    Text(
                        text = "EV REGEN & RANGE COACH",
                        color = activeAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = activeAccent.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = when {
                            telemetry.isCharging -> "CHARGING"
                            coaching.isRegenActive -> "REGEN +${"%.1f".format(coaching.liveRegenKw)} kW"
                            else -> selectedLevel.shortLabel
                        },
                        color = activeAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Live Regen Capture Bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (coaching.isRegenActive) {
                            "Capturing +${"%.1f".format(coaching.liveRegenKw)} kW"
                        } else {
                            "Standby · Peak +${"%.1f".format(coaching.peakRegenKw)} kW"
                        },
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "+${"%.2f".format(coaching.regenRecoveredKwh)} kWh (${coaching.regenRecoveryPct.roundToInt()}%)",
                        color = EmeraldOk,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                LinearProgressIndicator(
                    progress = { meterFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = if (coaching.isBmsRegenLimited) AmberWarn else EmeraldOk,
                    trackColor = CockpitSurfaceElevated
                )
            }

            // Regen Level Selector Pills
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "ACTIVE REGEN LEVEL (MATCH CAR PADDLE / DRIVE MODE)",
                    color = TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EvRegenLevel.entries.forEach { level ->
                        val selected = selectedLevel == level
                        val isSuggested = coaching.recommendedLevel == level && !selected
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectLevel(level) },
                            label = {
                                Text(
                                    text = if (isSuggested) "${level.shortLabel} ★" else level.shortLabel,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected || isSuggested) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldOk.copy(alpha = 0.22f),
                                selectedLabelColor = EmeraldOk
                            )
                        )
                    }
                }
                Text(
                    text = "${selectedLevel.title} · Expected recovery ${selectedLevel.recoveryShareLabel}",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
            }

            // Recommended Level Quick Action
            if (coaching.recommendedLevel != selectedLevel && !telemetry.isCharging) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ElectricCyan.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Suggested: ${coaching.recommendedLevel.title}",
                                color = ElectricCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = coaching.recommendedLevel.guidance,
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { onSelectLevel(coaching.recommendedLevel) }) {
                            Text("Set", color = ElectricCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }

            // BMS Regen Limit Notice or Headline Coaching
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (coaching.isBmsRegenLimited) AmberWarn.copy(alpha = 0.14f) else CockpitSurfaceElevated
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = coaching.headlineTip,
                        color = if (coaching.isBmsRegenLimited) AmberWarn else TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val rangeGainedLabel = if (unitSystem == UnitSystem.METRIC) {
                            "+${"%.1f".format(coaching.rangeRecoveredKm)} km gained"
                        } else {
                            "+${"%.1f".format(unitSystem.convertSpeed(coaching.rangeRecoveredKm))} mi gained"
                        }
                        Text(
                            text = rangeGainedLabel,
                            color = EmeraldOk,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "Used ${"%.2f".format(coaching.driveEnergyConsumedKwh)} kWh",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    coaching.rangeTips.forEach { tip ->
                        Text(
                            text = "• $tip",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PredictiveInsightsCard(insights: List<PredictiveInsight>) {
    val hasCrit = insights.any { it.severity == AlertSeverity.CRITICAL }
    val border = if (hasCrit) CrimsonAlert else AmberWarn
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = border.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, border.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = border, modifier = Modifier.size(18.dp))
                Text(
                    text = "PREDICTIVE DIAGNOSTICS (${insights.size})",
                    color = border,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
            }
            insights.forEach { insight ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CockpitSurface
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(insight.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = insight.metricBadge,
                                color = border,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Text(insight.detail, color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun DriveIntelligenceCard(
    vehicleType: ResolvedVehicleType,
    driveMetrics: DriveMetricsState,
    unitSystem: UnitSystem,
    onResetSprintTimer: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CockpitSurface,
        border = BorderStroke(1.dp, CockpitBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.Eco, contentDescription = null, tint = EmeraldOk, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (vehicleType == ResolvedVehicleType.EV) "EV EFFICIENCY & PERFORMANCE" else "ECO & PERFORMANCE TELEMETRY",
                        color = ElectricCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp
                    )
                }
                Text(
                    text = "Eco ${driveMetrics.ecoScore}/100",
                    color = if (driveMetrics.ecoScore >= 75) EmeraldOk else AmberWarn,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = CockpitSurfaceElevated
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = if (vehicleType == ResolvedVehicleType.EV) "Instant / Trip Wh" else "Instant / Trip Fuel",
                            color = TextSecondary,
                            fontSize = 10.sp
                        )
                        Text(
                            text = "${driveMetrics.instantEfficiencyLabel} · ${driveMetrics.tripAvgEfficiencyLabel}",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = CockpitSurfaceElevated
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.Timer, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(13.dp))
                                Text(unitSystem.sprintTargetLabel(), color = TextSecondary, fontSize = 10.sp)
                            }
                            val timerText = when (driveMetrics.sprintState) {
                                ZeroToTargetState.RUNNING, ZeroToTargetState.COMPLETED ->
                                    driveMetrics.currentSprintSec?.let { "${"%.2f".format(it)}s" } ?: "--"
                                ZeroToTargetState.ARMED -> "ARMED"
                                ZeroToTargetState.IDLE -> driveMetrics.bestSprintSec?.let { "Best ${"%.2f".format(it)}s" } ?: "0 to Arm"
                            }
                            Text(
                                text = timerText,
                                color = if (driveMetrics.sprintState == ZeroToTargetState.RUNNING) AmberWarn else TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        IconButton(onClick = onResetSprintTimer, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Reset sprint", tint = TextSecondary, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickConnectWelcomeCard(
    connectionStatus: ConnectionStatus,
    onLaunchIceSimulator: () -> Unit,
    onLaunchEvSimulator: () -> Unit,
    onOpenConnect: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = CockpitSurfaceElevated,
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = if (connectionStatus == ConnectionStatus.ERROR) {
                    "OBD-II Link Interrupted"
                } else {
                    "Ready to Monitor Your Vehicle"
                },
                color = TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Connect your Bluetooth Classic, BLE, or Wi-Fi ELM327 adapter — or test Petrol/Diesel or EV Simulator mode immediately.",
                color = TextSecondary,
                fontSize = 13.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onLaunchIceSimulator,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF002026)),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("ICE Demo", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Button(
                    onClick = onLaunchEvSimulator,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldOk, contentColor = Color(0xFF002612)),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("EV Demo", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onOpenConnect,
                    border = BorderStroke(1.dp, ElectricCyan),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp), tint = ElectricCyan)
                    Spacer(Modifier.width(4.dp))
                    Text("Pair", color = ElectricCyan, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun SimulatorControlsCard(
    faults: SimulatorFaultControls,
    onSetVehicleType: (ResolvedVehicleType) -> Unit,
    onToggleOverheat: () -> Unit,
    onToggleLowBattery: () -> Unit,
    onToggleHighRpm: () -> Unit,
    onToggleLowFuel: () -> Unit,
    onToggleEvPackOverheat: () -> Unit,
    onToggleEvCellImbalance: () -> Unit,
    onToggleEvLowSoc: () -> Unit,
    onToggleEvCharging: () -> Unit,
    onInjectDtc: () -> Unit,
    onClearFaults: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CockpitSurface,
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SIMULATOR (${faults.vehicleType.badge}) CONTROLS",
                    color = ElectricCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                Text(
                    text = "Reset Faults",
                    color = AmberWarn,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { onClearFaults() }
                        .padding(4.dp)
                )
            }

            // Switch simulated powertrain live!
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ResolvedVehicleType.entries.forEach { vType ->
                    FilterChip(
                        selected = faults.vehicleType == vType,
                        onClick = { onSetVehicleType(vType) },
                        label = { Text(vType.badge, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricCyan.copy(alpha = 0.22f),
                            selectedLabelColor = ElectricCyan
                        )
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (faults.vehicleType == ResolvedVehicleType.EV || faults.vehicleType == ResolvedVehicleType.HYBRID) {
                    SimChip("Pack Overheat", faults.evPackOverheat, onToggleEvPackOverheat)
                    SimChip("Cell Imbalance", faults.evCellImbalance, onToggleEvCellImbalance)
                    SimChip("Low SoC 7%", faults.evLowSoc, onToggleEvLowSoc)
                    SimChip("DC Fast Charge", faults.evChargingActive, onToggleEvCharging)
                }
                if (faults.vehicleType != ResolvedVehicleType.EV) {
                    SimChip("Coolant Overheat", faults.coolantOverheat, onToggleOverheat)
                    SimChip("Redline/Speed", faults.highRpmAndSpeed, onToggleHighRpm)
                    SimChip("Low Fuel", faults.lowFuel, onToggleLowFuel)
                }
                SimChip("Low 12V", faults.lowBattery, onToggleLowBattery)
                SimChip("DTC P0300", faults.injectedDtcs.isNotEmpty(), onInjectDtc)
            }
        }
    }
}

@Composable
private fun SimChip(label: String, active: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = active,
        onClick = onClick,
        label = { Text(label, fontSize = 12.sp) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = CrimsonAlert.copy(alpha = 0.25f),
            selectedLabelColor = CrimsonAlert
        )
    )
}

private fun extractChartSeries(
    history: List<TelemetrySample>,
    metric: ChartMetric,
    unitSystem: UnitSystem
): List<Float> {
    return history.mapNotNull { sample ->
        when (metric) {
            ChartMetric.RPM -> sample.rpm
            ChartMetric.SPEED -> sample.speedKmh?.let { unitSystem.convertSpeed(it.toDouble()).toFloat() }
            ChartMetric.HV_SOC -> sample.hvSocPct
            ChartMetric.HV_POWER -> sample.hvPowerKw
            ChartMetric.HV_TEMP -> sample.hvBatteryMaxTempC?.let { unitSystem.convertTemp(it.toDouble()).toFloat() }
            ChartMetric.COOLANT -> sample.coolantTempC?.let { unitSystem.convertTemp(it.toDouble()).toFloat() }
            ChartMetric.BATTERY -> sample.batteryVoltage
            ChartMetric.LOAD -> sample.engineLoadPct
            ChartMetric.MAF -> sample.mafGramsPerSec?.let { unitSystem.convertMaf(it.toDouble()).toFloat() }
        }
    }
}

private fun chartMetricUnit(metric: ChartMetric, unitSystem: UnitSystem): String {
    return when (metric) {
        ChartMetric.RPM -> "RPM"
        ChartMetric.SPEED -> unitSystem.speedUnit()
        ChartMetric.HV_SOC, ChartMetric.LOAD -> "%"
        ChartMetric.HV_POWER -> "kW"
        ChartMetric.COOLANT, ChartMetric.HV_TEMP -> unitSystem.tempUnit()
        ChartMetric.BATTERY -> "V"
        ChartMetric.MAF -> if (unitSystem == UnitSystem.METRIC) "g/s" else "lb/min"
    }
}

private fun formatFuelTrims(stft: Double?, ltft: Double?): String {
    if (stft == null && ltft == null) return "--"
    val s = stft?.let { "${"%+.1f".format(it)}%" } ?: "--"
    val l = ltft?.let { "${"%+.1f".format(it)}%" } ?: "--"
    return "$s / $l"
}

private fun formatHvPack(voltage: Double?, amps: Double?): String {
    if (voltage == null && amps == null) return "--"
    val v = voltage?.let { "${it.roundToInt()}V" } ?: "--"
    val a = amps?.let { "${"%+.0f".format(it)}A" } ?: "--"
    return "$v · $a"
}

private fun formatSohAndDelta(soh: Double?, deltaMv: Double?): String {
    if (soh == null && deltaMv == null) return "--"
    val s = soh?.let { "${"%.1f".format(it)}%" } ?: "--"
    val d = deltaMv?.let { "${it.roundToInt()}mV" } ?: "--"
    return "$s · $d"
}
