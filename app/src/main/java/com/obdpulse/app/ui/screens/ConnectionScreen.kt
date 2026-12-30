package com.obdpulse.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import com.obdpulse.app.model.AdapterType
import com.obdpulse.app.model.ConnectionStatus
import com.obdpulse.app.model.ObdDeviceItem
import com.obdpulse.app.model.ObdProtocolOption
import com.obdpulse.app.model.PollingSpeed
import com.obdpulse.app.model.TerminalEntry
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.WifiConfig
import com.obdpulse.app.ui.theme.AmberWarn
import com.obdpulse.app.ui.theme.CockpitBorder
import com.obdpulse.app.ui.theme.CockpitSurface
import com.obdpulse.app.ui.theme.CockpitSurfaceElevated
import com.obdpulse.app.ui.theme.CrimsonAlert
import com.obdpulse.app.ui.theme.ElectricCyan
import com.obdpulse.app.ui.theme.EmeraldOk
import com.obdpulse.app.ui.theme.TextPrimary
import com.obdpulse.app.ui.theme.TextSecondary

@Composable
fun ConnectionScreen(
    selectedAdapterType: AdapterType,
    connectionStatus: ConnectionStatus,
    connectedDeviceLabel: String,
    lastError: String?,
    wifiConfig: WifiConfig,
    pollingSpeed: PollingSpeed,
    protocolOption: ObdProtocolOption,
    unitSystem: UnitSystem,
    discoveredDevices: List<ObdDeviceItem>,
    isScanning: Boolean,
    scannerStatus: String?,
    hasBluetoothPermissions: Boolean,
    terminalLogs: List<TerminalEntry>,
    onRequestBluetoothPermissions: () -> Unit,
    onSelectAdapterType: (AdapterType) -> Unit,
    onConnectSimulator: () -> Unit,
    onConnectWifi: (String, Int) -> Unit,
    onConnectBluetoothDevice: (ObdDeviceItem, AdapterType) -> Unit,
    onDisconnect: () -> Unit,
    onStartScan: (AdapterType) -> Unit,
    onStopScan: () -> Unit,
    onRefreshPaired: (AdapterType) -> Unit,
    onSelectPollingSpeed: (PollingSpeed) -> Unit,
    onSelectProtocol: (ObdProtocolOption) -> Unit,
    onToggleUnitSystem: () -> Unit,
    onSendRawCommand: (String) -> Unit,
    onClearTerminalLogs: () -> Unit
) {
    var wifiHostInput by remember(wifiConfig.host) { mutableStateOf(wifiConfig.host) }
    var wifiPortInput by remember(wifiConfig.port) { mutableStateOf(wifiConfig.port.toString()) }
    var rawCmdInput by remember { mutableStateOf("") }
    var showTerminal by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            val statusColor = when (connectionStatus) {
                ConnectionStatus.CONNECTED -> EmeraldOk
                ConnectionStatus.CONNECTING, ConnectionStatus.INITIALIZING -> AmberWarn
                ConnectionStatus.ERROR -> CrimsonAlert
                ConnectionStatus.DISCONNECTED -> TextSecondary
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = CockpitSurface,
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = connectionStatus.label.uppercase(),
                            color = statusColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                        Text(
                            text = connectedDeviceLabel,
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (!lastError.isNullOrBlank()) {
                            Text(text = lastError, color = CrimsonAlert, fontSize = 12.sp)
                        }
                    }

                    if (connectionStatus == ConnectionStatus.CONNECTED ||
                        connectionStatus == ConnectionStatus.CONNECTING ||
                        connectionStatus == ConnectionStatus.INITIALIZING
                    ) {
                        OutlinedButton(
                            onClick = onDisconnect,
                            border = BorderStroke(1.dp, CrimsonAlert)
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Disconnect", color = CrimsonAlert, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "OBD-II ADAPTER TYPE",
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AdapterType.entries.forEach { type ->
                    val selected = selectedAdapterType == type
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectAdapterType(type) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) ElectricCyan.copy(alpha = 0.14f) else CockpitSurface,
                        border = BorderStroke(1.dp, if (selected) ElectricCyan else CockpitBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val icon = when (type) {
                                AdapterType.SIMULATOR -> Icons.Filled.DirectionsCar
                                AdapterType.BLUETOOTH_CLASSIC -> Icons.Filled.Bluetooth
                                AdapterType.BLUETOOTH_LE -> Icons.AutoMirrored.Filled.BluetoothSearching
                                AdapterType.WIFI -> Icons.Filled.Wifi
                            }
                            Icon(icon, contentDescription = null, tint = if (selected) ElectricCyan else TextSecondary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(type.title, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(type.subtitle, color = TextSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        when (selectedAdapterType) {
            AdapterType.SIMULATOR -> {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = CockpitSurface,
                        border = BorderStroke(1.dp, CockpitBorder)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Virtual ELM327 ECU Simulator", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(
                                text = "Generates realistic Mode 01 sensor curves and lets you inject Coolant Overheat, Low Battery, High RPM, Low Fuel, and P0300 Check Engine alerts from the Dashboard.",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                            Button(
                                onClick = onConnectSimulator,
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF002026)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Connect Virtual ECU", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            AdapterType.WIFI -> {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = CockpitSurface,
                        border = BorderStroke(1.dp, CockpitBorder)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Wi-Fi ELM327 TCP Settings", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(
                                text = "Connect your phone to the adapter's Wi-Fi network first (usually SSID: WiFi_OBDII or V-LINK), then tap Connect.",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = wifiHostInput,
                                    onValueChange = { wifiHostInput = it },
                                    label = { Text("IP Address") },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = ElectricCyan,
                                        unfocusedBorderColor = CockpitBorder,
                                        focusedTextColor = TextPrimary,
                                        unfocusedTextColor = TextPrimary
                                    ),
                                    modifier = Modifier.weight(2f)
                                )
                                OutlinedTextField(
                                    value = wifiPortInput,
                                    onValueChange = { wifiPortInput = it.filter { ch -> ch.isDigit() } },
                                    label = { Text("Port") },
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
                            }
                            Button(
                                onClick = {
                                    val port = wifiPortInput.toIntOrNull() ?: 35000
                                    onConnectWifi(wifiHostInput, port)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF002026)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Wifi, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Connect Wi-Fi OBD-II", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            AdapterType.BLUETOOTH_CLASSIC, AdapterType.BLUETOOTH_LE -> {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = CockpitSurface,
                        border = BorderStroke(1.dp, CockpitBorder)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!hasBluetoothPermissions) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = AmberWarn.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, AmberWarn)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Bluetooth permission is required to scan and connect.",
                                            color = TextPrimary,
                                            fontSize = 12.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        OutlinedButton(
                                            onClick = onRequestBluetoothPermissions,
                                            border = BorderStroke(1.dp, AmberWarn)
                                        ) {
                                            Text("Allow", color = AmberWarn, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (selectedAdapterType == AdapterType.BLUETOOTH_LE) "BLE OBD-II Devices" else "Bluetooth Classic Devices",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    IconButton(onClick = { onRefreshPaired(selectedAdapterType) }) {
                                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh paired", tint = TextSecondary)
                                    }
                                    Button(
                                        onClick = { if (isScanning) onStopScan() else onStartScan(selectedAdapterType) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isScanning) AmberWarn else ElectricCyan,
                                            contentColor = Color(0xFF002026)
                                        )
                                    ) {
                                        if (isScanning) {
                                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color(0xFF002026))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Stop", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        } else {
                                            Text("Scan", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }

                            if (!scannerStatus.isNullOrBlank()) {
                                Text(text = scannerStatus, color = TextSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }

                items(discoveredDevices, key = { it.address }) { device ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onConnectBluetoothDevice(device, selectedAdapterType) },
                        shape = RoundedCornerShape(14.dp),
                        color = CockpitSurfaceElevated,
                        border = BorderStroke(1.dp, CockpitBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(device.name, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(
                                    text = buildString {
                                        append(device.address)
                                        if (device.isPaired) append(" · Paired")
                                        device.rssi?.let { append(" · ${it} dBm") }
                                    },
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Text("Connect →", color = ElectricCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = CockpitSurface,
                border = BorderStroke(1.dp, CockpitBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "TELEMETRY & VEHICLE SETTINGS",
                        color = ElectricCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Measurement Units", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text(unitSystem.displayName, color = TextSecondary, fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = onToggleUnitSystem, border = BorderStroke(1.dp, ElectricCyan)) {
                            Text(unitSystem.shortBadge, color = ElectricCyan, fontSize = 12.sp)
                        }
                    }

                    Text("Polling Frequency", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PollingSpeed.entries.forEach { speed ->
                            FilterChip(
                                selected = pollingSpeed == speed,
                                onClick = { onSelectPollingSpeed(speed) },
                                label = { Text(speed.label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = ElectricCyan
                                )
                            )
                        }
                    }

                    Text("OBD-II Protocol", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ObdProtocolOption.entries.forEach { option ->
                            val selected = protocolOption == option
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectProtocol(option) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) ElectricCyan.copy(alpha = 0.14f) else CockpitSurfaceElevated,
                                border = BorderStroke(1.dp, if (selected) ElectricCyan else CockpitBorder)
                            ) {
                                Text(
                                    text = option.title,
                                    color = if (selected) ElectricCyan else TextPrimary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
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
                            .clickable { showTerminal = !showTerminal },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Terminal, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                            Text("ELM327 AT / Raw OBD Terminal", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                        Text(text = if (showTerminal) "Hide" else "Open", color = ElectricCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    if (showTerminal) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = rawCmdInput,
                                onValueChange = { rawCmdInput = it.uppercase() },
                                label = { Text("e.g. ATRV, 0100, 03, ATDP") },
                                singleLine = true,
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
                                    onSendRawCommand(rawCmdInput)
                                    rawCmdInput = ""
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF002026))
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                            }
                        }

                        if (terminalLogs.isNotEmpty()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = onClearTerminalLogs) {
                                    Text("Clear Console", color = TextSecondary, fontSize = 11.sp)
                                }
                            }
                            terminalLogs.take(15).forEach { entry ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp),
                                    color = CockpitSurfaceElevated
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text("> ${entry.command}", color = ElectricCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                        Text(
                                            text = entry.response,
                                            color = if (entry.isError) CrimsonAlert else TextPrimary,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}
