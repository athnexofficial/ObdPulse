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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obdpulse.app.model.AlertSeverity
import com.obdpulse.app.model.ChartMetric
import com.obdpulse.app.model.DtcCategory
import com.obdpulse.app.model.IncidentBlackboxRecord
import com.obdpulse.app.model.LifetimeVehicleStats
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.TelemetrySample
import com.obdpulse.app.model.TripSessionRecord
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehicleTelemetry
import com.obdpulse.app.obd.protocol.DtcDatabase
import com.obdpulse.app.ui.components.LiveTrendChart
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
fun HistoryScreen(
    savedTrips: List<TripSessionRecord>,
    blackboxRecords: List<IncidentBlackboxRecord>,
    lifetimeStats: LifetimeVehicleStats,
    activeTripId: String?,
    lastTelemetry: VehicleTelemetry,
    lastCachedTimestampMillis: Long,
    lastCachedDeviceLabel: String?,
    unitSystem: UnitSystem,
    onRenameTrip: (tripId: String, title: String, notes: String) -> Unit,
    onDeleteTrip: (tripId: String) -> Unit,
    onClearAllTrips: () -> Unit,
    onDeleteBlackboxRecord: (String) -> Unit,
    onClearAllBlackboxRecords: () -> Unit,
    onExportTripCsv: (TripSessionRecord) -> Unit,
    onExportTripGpx: (TripSessionRecord) -> Unit,
    onOpenConnect: () -> Unit
) {
    var selectedSegment by remember { mutableIntStateOf(0) }
    var selectedTripId by remember { mutableStateOf<String?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }

    val selectedTrip = remember(savedTrips, selectedTripId) {
        savedTrips.firstOrNull { it.id == selectedTripId }
    }

    if (selectedTrip != null) {
        TripDetailView(
            trip = selectedTrip,
            isActiveRecording = selectedTrip.id == activeTripId,
            unitSystem = unitSystem,
            onBack = { selectedTripId = null },
            onRenameTrip = { newTitle, newNotes ->
                onRenameTrip(selectedTrip.id, newTitle, newNotes)
            },
            onDeleteTrip = {
                onDeleteTrip(selectedTrip.id)
                selectedTripId = null
            },
            onExportCsv = { onExportTripCsv(selectedTrip) },
            onExportGpx = { onExportTripGpx(selectedTrip) }
        )
        return
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            containerColor = CockpitSurfaceElevated,
            title = {
                Text("Clear All Saved Trips?", color = TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "This permanently deletes all ${savedTrips.size} saved driving sessions and their telemetry logs from device storage.",
                    color = TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearAllDialog = false
                        onClearAllTrips()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert)
                ) {
                    Text("Delete All", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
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
                Text("Saved Trips (${savedTrips.size})", fontWeight = FontWeight.SemiBold)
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
                Text("Blackbox (${blackboxRecords.size})", fontWeight = FontWeight.SemiBold)
            }
        }

        if (selectedSegment == 1) {
            BlackboxVaultTab(
                records = blackboxRecords,
                unitSystem = unitSystem,
                onDeleteRecord = onDeleteBlackboxRecord,
                onClearAll = onClearAllBlackboxRecords
            )
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                LifetimeVehicleMemoryCard(
                    stats = lifetimeStats,
                    lastTelemetry = lastTelemetry,
                    lastCachedTimestampMillis = lastCachedTimestampMillis,
                    lastCachedDeviceLabel = lastCachedDeviceLabel,
                    unitSystem = unitSystem,
                    hasTripsToClear = savedTrips.isNotEmpty() && activeTripId == null,
                    onClearAll = { showClearAllDialog = true }
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SAVED DRIVING SESSIONS (${savedTrips.size})",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    if (activeTripId != null) {
                        Text(
                            text = "AUTO-SAVING LIVE",
                            color = EmeraldOk,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (savedTrips.isEmpty()) {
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
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "No Saved Trips Yet",
                                color = TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Whenever you connect to your OBD-II connector (ICE, Hybrid, or EV), live trips, peaks, alerts, and DTCs are saved automatically.",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                            Button(
                                onClick = onOpenConnect,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = Color(0xFF002026)
                                )
                            ) {
                                Text("Connect Vehicle", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                items(savedTrips, key = { it.id }) { trip ->
                    SavedTripCard(
                        trip = trip,
                        isActiveRecording = trip.id == activeTripId,
                        unitSystem = unitSystem,
                        onClick = { selectedTripId = trip.id }
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun BlackboxVaultTab(
    records: List<IncidentBlackboxRecord>,
    unitSystem: UnitSystem,
    onDeleteRecord: (String) -> Unit,
    onClearAll: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "INCIDENT BLACKBOX SNAPSHOTS (${records.size})",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                if (records.isNotEmpty()) {
                    TextButton(onClick = onClearAll) {
                        Text("Clear Vault", color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        }

        if (records.isEmpty()) {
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
                        Icon(Icons.Filled.Shield, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(34.dp))
                        Text("No Blackbox Incidents Recorded", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Whenever a Critical Alert, new Check Engine/EV fault, or sudden hard-braking event occurs, OBD Pulse freezes a rolling 20-second telemetry trace here.",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        } else {
            items(records, key = { it.id }) { rec ->
                val sevColor = if (rec.severity == AlertSeverity.CRITICAL) CrimsonAlert else AmberWarn
                val isEv = rec.vehicleType == ResolvedVehicleType.EV
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = CockpitSurface,
                    border = BorderStroke(1.dp, sevColor.copy(alpha = 0.65f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.triggerTitle, color = sevColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(
                                    text = "${formatDateTime(rec.timestampMillis)} · ${rec.vehicleLabel} (${rec.vehicleType.badge})",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            IconButton(onClick = { onDeleteRecord(rec.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete snapshot", tint = TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MiniStatTile(
                                label = "Speed",
                                value = rec.speedKmh?.let { "${unitSystem.formatSpeed(it)} ${unitSystem.speedUnit()}" } ?: "--",
                                modifier = Modifier.weight(1f)
                            )
                            if (isEv) {
                                MiniStatTile(
                                    label = "HV SoC",
                                    value = rec.hvSocPct?.let { "${it.roundToInt()}%" } ?: "--",
                                    modifier = Modifier.weight(1f)
                                )
                                MiniStatTile(
                                    label = "Power",
                                    value = rec.hvPowerKw?.let { "${"%+.1f".format(it)} kW" } ?: "--",
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                MiniStatTile(
                                    label = "RPM",
                                    value = rec.rpm?.roundToInt()?.toString() ?: "--",
                                    modifier = Modifier.weight(1f)
                                )
                                MiniStatTile(
                                    label = "Coolant",
                                    value = unitSystem.formatTemp(rec.coolantTempC),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            MiniStatTile(
                                label = "12V",
                                value = rec.battery12v?.let { "${"%.1f".format(it)}V" } ?: "--",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (rec.samples.size >= 2) {
                            val trace = rec.samples.mapNotNull { it.speedKmh?.let { sp -> unitSystem.convertSpeed(sp.toDouble()).toFloat() } }
                            if (trace.size >= 2) {
                                LiveTrendChart(
                                    values = trace,
                                    unitLabel = unitSystem.speedUnit(),
                                    lineColor = sevColor
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun LifetimeVehicleMemoryCard(
    stats: LifetimeVehicleStats,
    lastTelemetry: VehicleTelemetry,
    lastCachedTimestampMillis: Long,
    lastCachedDeviceLabel: String?,
    unitSystem: UnitSystem,
    hasTripsToClear: Boolean,
    onClearAll: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = CockpitSurface,
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = ElectricCyan)
                    Column {
                        Text(
                            text = "VEHICLE MEMORY",
                            color = ElectricCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                        Text(
                            text = lastCachedDeviceLabel ?: "No vehicle connected yet",
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (hasTripsToClear) {
                    TextButton(onClick = onClearAll) {
                        Text("Clear All", color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }

            if (lastCachedTimestampMillis > 0L || !lastTelemetry.vin.isNullOrBlank()) {
                val syncedText = if (lastCachedTimestampMillis > 0L) formatDateTime(lastCachedTimestampMillis) else "Pending"
                Text(
                    text = buildString {
                        append("Last Synced: $syncedText")
                        if (!lastTelemetry.vin.isNullOrBlank()) {
                            append("\nVIN: ${lastTelemetry.vin} · ${lastTelemetry.protocolName}")
                        }
                    },
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniStatTile(label = "Trips", value = "${stats.totalTrips}", modifier = Modifier.weight(1f))
                MiniStatTile(
                    label = "Top Speed",
                    value = stats.maxSpeedKmh?.let { "${unitSystem.formatSpeed(it)} ${unitSystem.speedUnit()}" } ?: "--",
                    modifier = Modifier.weight(1f)
                )
                MiniStatTile(
                    label = "Peak RPM",
                    value = stats.maxRpm?.roundToInt()?.toString() ?: "--",
                    modifier = Modifier.weight(1f)
                )
                MiniStatTile(
                    label = "Max Clt",
                    value = unitSystem.formatTemp(stats.maxCoolantTempC),
                    modifier = Modifier.weight(1f)
                )
            }

            if (stats.totalRegenRecoveredKwh > 0.0 || stats.distinctDtcsSeen.isNotEmpty() || stats.totalAlerts > 0) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (stats.totalRegenRecoveredKwh > 0.0) {
                        StatusChip(
                            text = "Regen +${"%.2f".format(stats.totalRegenRecoveredKwh)} kWh",
                            color = EmeraldOk
                        )
                    }
                    if (stats.totalAlerts > 0) {
                        StatusChip(text = "${stats.totalAlerts} Alert(s) Recorded", color = AmberWarn)
                    }
                    if (stats.distinctDtcsSeen.isNotEmpty()) {
                        StatusChip(text = "DTCs: ${stats.distinctDtcsSeen.joinToString(", ")}", color = CrimsonAlert)
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedTripCard(
    trip: TripSessionRecord,
    isActiveRecording: Boolean,
    unitSystem: UnitSystem,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        color = CockpitSurface,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isActiveRecording -> EmeraldOk
                trip.dtcCodes.isNotEmpty() -> CrimsonAlert.copy(alpha = 0.7f)
                trip.alertCount > 0 -> AmberWarn.copy(alpha = 0.6f)
                else -> CockpitBorder
            }
        )
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = trip.title,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${formatDateTime(trip.startTimeMillis)} · ${formatDuration(trip.durationMillis)} · ${trip.deviceLabel}",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isActiveRecording) {
                    StatusChip(text = "LIVE", color = EmeraldOk)
                } else {
                    Text("Open →", color = ElectricCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (trip.notes.isNotBlank()) {
                Text(
                    text = trip.notes,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniStatTile(
                    label = "Max Speed",
                    value = trip.maxSpeedKmh?.let { "${unitSystem.formatSpeed(it)} ${unitSystem.speedUnit()}" } ?: "--",
                    modifier = Modifier.weight(1f)
                )
                MiniStatTile(
                    label = "Peak RPM",
                    value = trip.maxRpm?.roundToInt()?.toString() ?: "--",
                    modifier = Modifier.weight(1f)
                )
                MiniStatTile(
                    label = "Max Coolant",
                    value = unitSystem.formatTemp(trip.maxCoolantTempC),
                    modifier = Modifier.weight(1f)
                )
                MiniStatTile(
                    label = "Min Batt",
                    value = trip.minBatteryVoltage?.let { "${"%.1f".format(it)}V" } ?: "--",
                    modifier = Modifier.weight(1f)
                )
            }

            if (trip.alertCount > 0 || trip.dtcCodes.isNotEmpty() || !trip.vin.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (trip.alertCount > 0) {
                        StatusChip(text = "${trip.alertCount} Alert(s)", color = AmberWarn)
                    }
                    if (trip.dtcCodes.isNotEmpty()) {
                        StatusChip(text = "DTC: ${trip.dtcCodes.joinToString(", ")}", color = CrimsonAlert)
                    }
                    if (!trip.vin.isNullOrBlank()) {
                        Text(
                            text = "VIN ${trip.vin}",
                            color = TextSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TripDetailView(
    trip: TripSessionRecord,
    isActiveRecording: Boolean,
    unitSystem: UnitSystem,
    onBack: () -> Unit,
    onRenameTrip: (String, String) -> Unit,
    onDeleteTrip: () -> Unit,
    onExportCsv: () -> Unit,
    onExportGpx: () -> Unit
) {
    val availableMetrics = remember(trip.samples) {
        ChartMetric.entries.filter { m ->
            extractTripChartSeries(trip.samples, m, unitSystem).isNotEmpty()
        }
    }
    var selectedChartMetric by remember(availableMetrics) {
        mutableStateOf(availableMetrics.firstOrNull() ?: ChartMetric.SPEED)
    }
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    if (showEditDialog) {
        var titleInput by remember { mutableStateOf(trip.title) }
        var notesInput by remember { mutableStateOf(trip.notes) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            containerColor = CockpitSurfaceElevated,
            title = { Text("Edit Trip Details", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Trip Name") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = CockpitBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                    OutlinedTextField(
                        value = notesInput,
                        onValueChange = { notesInput = it },
                        label = { Text("Notes (e.g. City traffic, check coolant)") },
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = CockpitBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEditDialog = false
                        onRenameTrip(titleInput, notesInput)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF002026))
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = CockpitSurfaceElevated,
            title = { Text("Delete Saved Trip?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text("Remove \"${trip.title}\" and all recorded sensor samples from history?", color = TextSecondary, fontSize = 13.sp)
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteTrip()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert)
                ) {
                    Text("Delete", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = CockpitSurface,
                border = BorderStroke(1.dp, CockpitBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ElectricCyan)
                            }
                            Column {
                                Text(trip.title, color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${formatDateTime(trip.startTimeMillis)} · ${formatDuration(trip.durationMillis)}",
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        IconButton(onClick = { showEditDialog = true }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit trip", tint = ElectricCyan)
                        }
                    }

                    Text(
                        text = buildString {
                            append("Adapter: ${trip.deviceLabel} (${trip.adapterType.title})\n")
                            append("Protocol: ${trip.protocolName} · ${trip.sampleCount} samples captured")
                            if (!trip.vin.isNullOrBlank()) append("\nVIN: ${trip.vin}")
                        },
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )

                    if (trip.notes.isNotBlank()) {
                        Surface(shape = RoundedCornerShape(10.dp), color = CockpitSurfaceElevated) {
                            Text("Notes: ${trip.notes}", color = TextPrimary, fontSize = 12.sp, modifier = Modifier.padding(10.dp))
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onExportCsv,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF002026)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CSV", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        if (trip.hasGpsRoute) {
                            OutlinedButton(
                                onClick = onExportGpx,
                                border = BorderStroke(1.dp, EmeraldOk),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, tint = EmeraldOk, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("GPX", color = EmeraldOk, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                        if (!isActiveRecording) {
                            OutlinedButton(
                                onClick = { showDeleteDialog = true },
                                border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.7f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Delete", color = CrimsonAlert, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        if (trip.hasGpsRoute) {
            item {
                com.obdpulse.app.ui.components.GpsRouteAndElevationCard(
                    trip = trip,
                    unitSystem = unitSystem
                )
            }
        }

        if (availableMetrics.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "SAVED TELEMETRY REPLAY (${trip.samples.size} POINTS)",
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
                                selected = selectedChartMetric == metric,
                                onClick = { selectedChartMetric = metric },
                                label = { Text(metric.label, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = ElectricCyan
                                )
                            )
                        }
                    }
                    LiveTrendChart(
                        values = extractTripChartSeries(trip.samples, selectedChartMetric, unitSystem),
                        unitLabel = tripChartUnit(selectedChartMetric, unitSystem),
                        lineColor = when (selectedChartMetric) {
                            ChartMetric.SPEED, ChartMetric.BATTERY, ChartMetric.HV_SOC -> EmeraldOk
                            ChartMetric.COOLANT, ChartMetric.HV_TEMP -> AmberWarn
                            else -> ElectricCyan
                        }
                    )
                }
            }
        }

        item {
            Text("TRIP SUMMARY & PEAKS", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SensorMetricCard(
                        label = "Max / Avg Speed",
                        value = "${trip.maxSpeedKmh?.let { unitSystem.formatSpeed(it) } ?: "--"} / ${trip.avgSpeedKmh?.let { unitSystem.formatSpeed(it) } ?: "--"} ${unitSystem.speedUnit()}",
                        icon = Icons.Filled.Speed,
                        statusColor = EmeraldOk,
                        modifier = Modifier.weight(1f)
                    )
                    SensorMetricCard(
                        label = "Peak / Avg RPM",
                        value = "${trip.maxRpm?.roundToInt() ?: "--"} / ${trip.avgRpm?.roundToInt() ?: "--"}",
                        icon = Icons.Filled.Tune,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SensorMetricCard(
                        label = "Max Coolant / Oil",
                        value = "${unitSystem.formatTemp(trip.maxCoolantTempC)} / ${unitSystem.formatTemp(trip.maxOilTempC)}",
                        icon = Icons.Filled.Thermostat,
                        statusColor = AmberWarn,
                        modifier = Modifier.weight(1f)
                    )
                    SensorMetricCard(
                        label = "Battery Min → Max",
                        value = formatBatteryRange(trip.minBatteryVoltage, trip.maxBatteryVoltage),
                        icon = Icons.Filled.BatteryChargingFull,
                        statusColor = EmeraldOk,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SensorMetricCard(
                        label = "Peak Engine Load",
                        value = trip.maxEngineLoadPct?.let { "${it.roundToInt()}%" } ?: "--",
                        icon = Icons.Filled.Tune,
                        modifier = Modifier.weight(1f)
                    )
                    SensorMetricCard(
                        label = "Fuel Start → End",
                        value = formatFuelRange(trip.startFuelPct, trip.endFuelPct),
                        icon = Icons.Filled.LocalGasStation,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (trip.regenRecoveredKwh != null || trip.evRegenLevel != null) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SensorMetricCard(
                            label = "EV Regen Recovered",
                            value = trip.regenRecoveredKwh?.let { "+${"%.2f".format(it)} kWh" } ?: "--",
                            icon = Icons.Filled.Bolt,
                            statusColor = EmeraldOk,
                            modifier = Modifier.weight(1f)
                        )
                        SensorMetricCard(
                            label = "Regen Mode / Peak",
                            value = buildString {
                                append(trip.evRegenLevel?.shortLabel ?: "--")
                                trip.peakRegenKw?.let { kw ->
                                    if (kw > 0.3) append(" (${"%.0f".format(kw)} kW)")
                                }
                            },
                            icon = Icons.Filled.Bolt,
                            statusColor = ElectricCyan,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (trip.dtcCodes.isNotEmpty()) {
            item {
                Text("TROUBLE CODES SEEN IN TRIP (${trip.dtcCodes.size})", color = CrimsonAlert, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
            }
            items(trip.dtcCodes) { code ->
                val dtc = remember(code) { DtcDatabase.lookup(code, DtcCategory.STORED) }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = CrimsonAlert.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                            Text("${dtc.code} — ${dtc.description}", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        Text(dtc.drivingAdvice, color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        }

        item {
            Text("ALERTS RECORDED (${trip.alerts.size})", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        }

        if (trip.alerts.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = CockpitSurface,
                    border = BorderStroke(1.dp, CockpitBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldOk, modifier = Modifier.size(20.dp))
                        Text("No alerts triggered during this trip.", color = TextSecondary, fontSize = 13.sp)
                    }
                }
            }
        } else {
            items(trip.alerts, key = { "trip_alert_${it.id}" }) { alert ->
                val sevColor = if (alert.severity == AlertSeverity.CRITICAL) CrimsonAlert else AmberWarn
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = CockpitSurface,
                    border = BorderStroke(1.dp, sevColor.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = sevColor, modifier = Modifier.size(16.dp))
                                Text(alert.title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            Text(formatTimeOnly(alert.timestampMillis), color = TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                        Text(alert.message, color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun MiniStatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(10.dp), color = CockpitSurfaceElevated) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
            Text(text = label, color = TextSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = value,
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatusChip(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f))
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

private fun extractTripChartSeries(
    samples: List<TelemetrySample>,
    metric: ChartMetric,
    unitSystem: UnitSystem
): List<Float> {
    return samples.mapNotNull { sample ->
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

private fun tripChartUnit(metric: ChartMetric, unitSystem: UnitSystem): String {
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

private fun formatDateTime(millis: Long): String {
    val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
    return fmt.format(Date(millis))
}

private fun formatTimeOnly(millis: Long): String {
    val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    return fmt.format(Date(millis))
}

private fun formatDuration(durationMillis: Long): String {
    val totalSec = (durationMillis / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return when {
        hrs > 0L -> "${hrs}h ${mins}m"
        mins > 0L -> "${mins}m ${secs}s"
        else -> "${secs}s"
    }
}

private fun formatBatteryRange(minV: Double?, maxV: Double?): String {
    if (minV == null && maxV == null) return "--"
    val lo = minV?.let { "${"%.1f".format(it)}V" } ?: "--"
    val hi = maxV?.let { "${"%.1f".format(it)}V" } ?: "--"
    return "$lo → $hi"
}

private fun formatFuelRange(startPct: Double?, endPct: Double?): String {
    if (startPct == null && endPct == null) return "--"
    val s = startPct?.let { "${it.roundToInt()}%" } ?: "--"
    val e = endPct?.let { "${it.roundToInt()}%" } ?: "--"
    return "$s → $e"
}
