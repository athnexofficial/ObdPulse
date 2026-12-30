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
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import com.obdpulse.app.model.ChartMetric
import com.obdpulse.app.model.ConnectionStatus
import com.obdpulse.app.model.LiveAlertEvent
import com.obdpulse.app.model.TelemetrySample
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehicleTelemetry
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
    simulatorFaults: SimulatorFaultControls,
    isShowingCachedData: Boolean,
    cachedTimestampMillis: Long,
    cachedDeviceLabel: String?,
    savedTripsCount: Int,
    onSelectChartMetric: (ChartMetric) -> Unit,
    onAcknowledgeAllAlerts: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenHistory: () -> Unit,
    onClearCachedMemory: () -> Unit,
    onOpenConnect: () -> Unit,
    onLaunchSimulator: () -> Unit,
    onToggleSimOverheat: () -> Unit,
    onToggleSimLowBattery: () -> Unit,
    onToggleSimHighRpm: () -> Unit,
    onToggleSimLowFuel: () -> Unit,
    onInjectSimDtc: () -> Unit,
    onClearSimFaults: () -> Unit
) {
    val activeRuleTypes = activeAlerts.map { it.ruleType }.toSet()
    val rpmRule = alertRules.firstOrNull { it.type == AlertRuleType.HIGH_RPM }
    val speedRule = alertRules.firstOrNull { it.type == AlertRuleType.OVERSPEED }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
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
                    onLaunchSimulator = onLaunchSimulator,
                    onOpenConnect = onOpenConnect
                )
            }

            if (isShowingCachedData) {
                item {
                    val timeLabel = java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.getDefault())
                        .format(java.util.Date(cachedTimestampMillis))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = CockpitSurface,
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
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
                                        text = "SAVED DATA IN MEMORY",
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
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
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

        item {
            val speedDisplay = telemetry.speedKmh?.let { unitSystem.convertSpeed(it).toFloat() }
            val speedWarn = speedRule?.takeIf { it.enabled }?.let { unitSystem.convertSpeed(it.warningThreshold).toFloat() }
            val speedCrit = speedRule?.takeIf { it.enabled }?.let { unitSystem.convertSpeed(it.criticalThreshold).toFloat() }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                RadialGauge(
                    title = "Vehicle Speed",
                    value = speedDisplay,
                    maxValue = unitSystem.maxDisplaySpeed(),
                    unitLabel = unitSystem.speedUnit(),
                    warningThreshold = speedWarn,
                    criticalThreshold = speedCrit,
                    accentColor = EmeraldOk,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val coolantAlert = AlertRuleType.COOLANT_OVERHEAT in activeRuleTypes
                val batteryAlert = AlertRuleType.LOW_BATTERY in activeRuleTypes || AlertRuleType.OVERVOLTAGE in activeRuleTypes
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
                    label = "Battery",
                    value = telemetry.batteryVoltage?.let { "${"%.1f".format(it)}V" } ?: "--",
                    icon = Icons.Filled.BatteryChargingFull,
                    statusColor = if (batteryAlert) CrimsonAlert else EmeraldOk,
                    isAlerting = batteryAlert,
                    modifier = Modifier.weight(1f)
                )
                SensorMetricCard(
                    label = "Load",
                    value = telemetry.engineLoadPct?.let { "${it.roundToInt()}%" } ?: "--",
                    icon = Icons.Filled.Speed,
                    statusColor = if (loadAlert) AmberWarn else ElectricCyan,
                    isAlerting = loadAlert,
                    modifier = Modifier.weight(1f)
                )
            }
        }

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
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                                    "Check Engine Light ON (${telemetry.ecuDtcCount} fault code${if (telemetry.ecuDtcCount == 1) "" else "s"})"
                                } else {
                                    "Engine Diagnostics Healthy · MIL OFF"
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

        if (connectionStatus == ConnectionStatus.CONNECTED && adapterType == AdapterType.SIMULATOR) {
            item {
                SimulatorControlsCard(
                    faults = simulatorFaults,
                    onToggleOverheat = onToggleSimOverheat,
                    onToggleLowBattery = onToggleSimLowBattery,
                    onToggleHighRpm = onToggleSimHighRpm,
                    onToggleLowFuel = onToggleSimLowFuel,
                    onInjectDtc = onInjectSimDtc,
                    onClearFaults = onClearSimFaults
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "LIVE TELEMETRY TREND (LAST 60s)",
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
                    ChartMetric.entries.forEach { metric ->
                        FilterChip(
                            selected = selectedChartMetric == metric,
                            onClick = { onSelectChartMetric(metric) },
                            label = { Text(metric.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                selectedLabelColor = ElectricCyan
                            )
                        )
                    }
                }

                val chartSeries = extractChartSeries(history, selectedChartMetric, unitSystem)
                val chartUnit = chartMetricUnit(selectedChartMetric, unitSystem)
                val chartColor = when (selectedChartMetric) {
                    ChartMetric.RPM -> ElectricCyan
                    ChartMetric.SPEED -> EmeraldOk
                    ChartMetric.COOLANT -> AmberWarn
                    ChartMetric.BATTERY -> EmeraldOk
                    ChartMetric.LOAD -> ElectricCyan
                    ChartMetric.MAF -> Color(0xFF80D8FF)
                }
                LiveTrendChart(
                    values = chartSeries,
                    unitLabel = chartUnit,
                    lineColor = chartColor
                )
            }
        }

        item {
            Text(
                text = "ALL ENGINE & FUEL SENSORS",
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun QuickConnectWelcomeCard(
    connectionStatus: ConnectionStatus,
    onLaunchSimulator: () -> Unit,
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
                text = "Pair your Bluetooth Classic, BLE, or Wi-Fi ELM327 OBD-II connector — or launch the interactive simulator to test gauges and live alerts right away.",
                color = TextSecondary,
                fontSize = 13.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onLaunchSimulator,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF002026)),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Demo Mode", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onOpenConnect,
                    border = BorderStroke(1.dp, ElectricCyan),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp), tint = ElectricCyan)
                    Spacer(Modifier.width(6.dp))
                    Text("Pair Adapter", color = ElectricCyan)
                }
            }
        }
    }
}

@Composable
private fun SimulatorControlsCard(
    faults: SimulatorFaultControls,
    onToggleOverheat: () -> Unit,
    onToggleLowBattery: () -> Unit,
    onToggleHighRpm: () -> Unit,
    onToggleLowFuel: () -> Unit,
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
                    text = "SIMULATOR FAULT INJECTOR",
                    color = ElectricCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                if (faults.coolantOverheat || faults.lowBattery || faults.highRpmAndSpeed || faults.lowFuel || faults.injectedDtcs.isNotEmpty()) {
                    Text(
                        text = "Reset All",
                        color = AmberWarn,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable { onClearFaults() }
                            .padding(4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SimChip("Overheat", faults.coolantOverheat, onToggleOverheat)
                SimChip("Low Battery", faults.lowBattery, onToggleLowBattery)
                SimChip("Redline/Speed", faults.highRpmAndSpeed, onToggleHighRpm)
                SimChip("Low Fuel", faults.lowFuel, onToggleLowFuel)
                SimChip("DTC P0300", faults.injectedDtcs.isNotEmpty(), onInjectDtc)
                FilterChip(
                    selected = false,
                    onClick = onClearFaults,
                    label = { Text("Normal Drive", fontSize = 12.sp) }
                )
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
        ChartMetric.COOLANT -> unitSystem.tempUnit()
        ChartMetric.BATTERY -> "V"
        ChartMetric.LOAD -> "%"
        ChartMetric.MAF -> if (unitSystem == UnitSystem.METRIC) "g/s" else "lb/min"
    }
}

private fun formatFuelTrims(stft: Double?, ltft: Double?): String {
    if (stft == null && ltft == null) return "--"
    val s = stft?.let { "${"%+.1f".format(it)}%" } ?: "--"
    val l = ltft?.let { "${"%+.1f".format(it)}%" } ?: "--"
    return "$s / $l"
}
