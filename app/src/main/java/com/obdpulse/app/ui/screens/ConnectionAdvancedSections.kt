package com.obdpulse.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obdpulse.app.model.CustomPidCategory
import com.obdpulse.app.model.CustomPidDefinition
import com.obdpulse.app.model.ObdDeviceItem
import com.obdpulse.app.model.TelemetryBridgeConfig
import com.obdpulse.app.obd.integration.BridgePushStatus
import com.obdpulse.app.ui.theme.AmberWarn
import com.obdpulse.app.ui.theme.CockpitBackground
import com.obdpulse.app.ui.theme.CockpitBorder
import com.obdpulse.app.ui.theme.CockpitSurface
import com.obdpulse.app.ui.theme.CockpitSurfaceElevated
import com.obdpulse.app.ui.theme.CrimsonAlert
import com.obdpulse.app.ui.theme.ElectricCyan
import com.obdpulse.app.ui.theme.EmeraldOk
import com.obdpulse.app.ui.theme.TextPrimary
import com.obdpulse.app.ui.theme.TextSecondary

@Composable
fun UsbOtgAdapterCard(
    usbDevices: List<ObdDeviceItem>,
    scannerStatus: String?,
    onScanUsb: () -> Unit,
    onConnectUsbDevice: (ObdDeviceItem) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CockpitSurface,
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Usb, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
                    Text("USB-C OTG Serial ELM327 / STN", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
                Button(
                    onClick = onScanUsb,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF002026))
                ) {
                    Text("Detect USB", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
            Text(
                text = "Zero-latency wired OBD-II supporting FTDI, CP210x, CH340, PL2303, OBDLink EX & vLinker FS adapters via USB-C OTG.",
                color = TextSecondary,
                fontSize = 12.sp
            )
            if (!scannerStatus.isNullOrBlank()) {
                Text(scannerStatus, color = AmberWarn, fontSize = 11.sp)
            }
            usbDevices.forEach { device ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onConnectUsbDevice(device) },
                    shape = RoundedCornerShape(12.dp),
                    color = CockpitSurfaceElevated,
                    border = BorderStroke(1.dp, CockpitBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(device.name, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(device.address, color = TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                        Text("Connect USB ->", color = ElectricCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun CustomPidsManagerCard(
    customPids: List<CustomPidDefinition>,
    onToggleEnabled: (String) -> Unit,
    onTogglePinned: (String) -> Unit,
    onAddOrUpdateCustomPid: (CustomPidDefinition) -> Unit,
    onDeleteCustomPid: (String) -> Unit,
    onImportTorqueCsvClick: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }

    if (showAddDialog) {
        var nameIn by remember { mutableStateOf("") }
        var pidIn by remember { mutableStateOf("0133") }
        var eqIn by remember { mutableStateOf("A") }
        var unitIn by remember { mutableStateOf("kPa") }
        var headerIn by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = CockpitSurfaceElevated,
            title = { Text("Add Custom / Extended PID", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameIn,
                        onValueChange = { nameIn = it },
                        label = { Text("Sensor Name") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = CockpitBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                    OutlinedTextField(
                        value = pidIn,
                        onValueChange = { pidIn = it.uppercase().replace(" ", "") },
                        label = { Text("Mode + PID (e.g. 0133, 220901)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = CockpitBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                    OutlinedTextField(
                        value = eqIn,
                        onValueChange = { eqIn = it },
                        label = { Text("Formula (A..H, SIGNED(A), (A*256+B)/10)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = CockpitBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = unitIn,
                            onValueChange = { unitIn = it },
                            label = { Text("Unit") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = CockpitBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            )
                        )
                        OutlinedTextField(
                            value = headerIn,
                            onValueChange = { headerIn = it.uppercase() },
                            label = { Text("CAN Header (Opt)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = CockpitBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            )
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (nameIn.isNotBlank() && pidIn.length >= 4 && eqIn.isNotBlank()) {
                            onAddOrUpdateCustomPid(
                                CustomPidDefinition(
                                    id = "usr_${System.currentTimeMillis()}",
                                    name = nameIn.trim(),
                                    shortName = nameIn.trim().take(14),
                                    modeAndPid = pidIn.trim(),
                                    equation = eqIn.trim(),
                                    unit = unitIn.trim(),
                                    canTxHeader = headerIn.trim(),
                                    vehicleTag = "User Custom PID",
                                    category = CustomPidCategory.CUSTOM,
                                    enabled = true,
                                    pinnedToDashboard = true
                                )
                            )
                            showAddDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF002026))
                ) {
                    Text("Save PID", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CockpitSurface,
        border = BorderStroke(1.dp, CockpitBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Tune, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    Column {
                        Text("CUSTOM & EXTENDED OEM PIDs (${customPids.count { it.enabled }}/${customPids.size})", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("Torque CSV import + custom CAN UDS formulas", color = TextSecondary, fontSize = 11.sp)
                    }
                }
                Text(if (expanded) "Hide" else "Manage", color = ElectricCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            if (expanded) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onImportTorqueCsvClick,
                        border = BorderStroke(1.dp, ElectricCyan),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import Torque CSV", color = ElectricCyan, fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { showAddDialog = true },
                        border = BorderStroke(1.dp, EmeraldOk)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = EmeraldOk, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add PID", color = EmeraldOk, fontSize = 11.sp)
                    }
                }

                customPids.forEach { pid ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = CockpitBackground
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pid.name, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(
                                    text = "${pid.modeAndPid} | ${pid.equation} (${pid.unit.ifBlank { "-" }})" +
                                        if (pid.canTxHeader.isNotBlank()) " · CAN ${pid.canTxHeader}" else "",
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = if (pid.pinnedToDashboard) "★ Pinned to Dashboard" else "☆ Pin to Dashboard",
                                        color = if (pid.pinnedToDashboard) AmberWarn else TextSecondary,
                                        fontSize = 11.sp,
                                        modifier = Modifier.clickable { onTogglePinned(pid.id) }
                                    )
                                }
                            }
                            Switch(
                                checked = pid.enabled,
                                onCheckedChange = { onToggleEnabled(pid.id) },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF002026), checkedTrackColor = ElectricCyan)
                            )
                            IconButton(onClick = { onDeleteCustomPid(pid.id) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete PID", tint = CrimsonAlert, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GpsAndTelemetryBridgeCard(
    gpsLoggingEnabled: Boolean,
    hasLocationPermission: Boolean,
    config: TelemetryBridgeConfig,
    bridgeStatus: BridgePushStatus,
    onToggleGpsLogging: (Boolean) -> Unit,
    onUpdateBridgeConfig: (TelemetryBridgeConfig) -> Unit
) {
    var abrpTokenIn by remember(config.abrpToken) { mutableStateOf(config.abrpToken) }
    var abrpModelIn by remember(config.abrpCarModel) { mutableStateOf(config.abrpCarModel) }
    var webhookUrlIn by remember(config.webhookUrl) { mutableStateOf(config.webhookUrl) }
    var intervalIn by remember(config.intervalSeconds) { mutableStateOf(config.intervalSeconds.toString()) }
    var expandBridge by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CockpitSurface,
        border = BorderStroke(1.dp, CockpitBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.LocationOn, contentDescription = null, tint = if (gpsLoggingEnabled) EmeraldOk else TextSecondary, modifier = Modifier.size(18.dp))
                    Column {
                        Text("Opt-In Trip GPS Route & .GPX Export", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = when {
                                gpsLoggingEnabled && hasLocationPermission -> "Recording GPS coordinates & elevation locally in saved trips."
                                gpsLoggingEnabled -> "Grant location permission when prompted to record routes."
                                else -> "OFF by default (zero location tracking)."
                            },
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
                Switch(
                    checked = gpsLoggingEnabled,
                    onCheckedChange = onToggleGpsLogging,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF002026), checkedTrackColor = EmeraldOk)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expandBridge = !expandBridge },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CloudUpload, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    Column {
                        Text("ABRP EV Stream & Home Assistant Bridge", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(bridgeStatus.summary, color = if (bridgeStatus.lastSuccess == false) AmberWarn else TextSecondary, fontSize = 11.sp)
                    }
                }
                Text(if (expandBridge) "Hide" else "Configure", color = ElectricCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            if (expandBridge) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Stream Live EV SoC/Power to ABRP", color = TextPrimary, fontSize = 12.sp)
                    Switch(
                        checked = config.abrpEnabled,
                        onCheckedChange = {
                            onUpdateBridgeConfig(config.copy(abrpEnabled = it, abrpToken = abrpTokenIn, abrpCarModel = abrpModelIn))
                        }
                    )
                }
                OutlinedTextField(
                    value = abrpTokenIn,
                    onValueChange = { abrpTokenIn = it },
                    label = { Text("ABRP User Generic Token") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = CockpitBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = abrpModelIn,
                    onValueChange = { abrpModelIn = it },
                    label = { Text("ABRP Car Model Slug (Optional)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = CockpitBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Push JSON to Home Assistant / Webhook", color = TextPrimary, fontSize = 12.sp)
                    Switch(
                        checked = config.webhookEnabled,
                        onCheckedChange = {
                            onUpdateBridgeConfig(config.copy(webhookEnabled = it, webhookUrl = webhookUrlIn))
                        }
                    )
                }
                OutlinedTextField(
                    value = webhookUrlIn,
                    onValueChange = { webhookUrlIn = it },
                    label = { Text("Webhook HTTP POST URL") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = CockpitBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = intervalIn,
                        onValueChange = { intervalIn = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Push Interval (sec)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = CockpitBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            onUpdateBridgeConfig(
                                config.copy(
                                    abrpToken = abrpTokenIn.trim(),
                                    abrpCarModel = abrpModelIn.trim(),
                                    webhookUrl = webhookUrlIn.trim(),
                                    intervalSeconds = (intervalIn.toIntOrNull() ?: 5).coerceIn(2, 60)
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF002026))
                    ) {
                        Text("Save Bridge", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
