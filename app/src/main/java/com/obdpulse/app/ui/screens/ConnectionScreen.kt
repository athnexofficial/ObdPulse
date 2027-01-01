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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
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
import com.obdpulse.app.model.AdapterType
import com.obdpulse.app.model.ConnectionStatus
import com.obdpulse.app.model.CustomEvCanConfig
import com.obdpulse.app.model.EvRegenLevel
import com.obdpulse.app.model.EvUdsProfile
import com.obdpulse.app.model.ObdDeviceItem
import com.obdpulse.app.model.ObdProtocolOption
import com.obdpulse.app.model.PollingSpeed
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.TerminalEntry
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehicleGarageProfile
import com.obdpulse.app.model.VehiclePowertrainMode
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
    powertrainMode: VehiclePowertrainMode,
    detectedVehicleType: ResolvedVehicleType,
    evUdsProfile: EvUdsProfile,
    customEvCanConfig: CustomEvCanConfig,
    evRegenLevel: EvRegenLevel,
    connectionStatus: ConnectionStatus,
    connectedDeviceLabel: String,
    lastError: String?,
    wifiConfig: WifiConfig,
    pollingSpeed: PollingSpeed,
    protocolOption: ObdProtocolOption,
    unitSystem: UnitSystem,
    garageProfiles: List<VehicleGarageProfile>,
    discoveredDevices: List<ObdDeviceItem>,
    isScanning: Boolean,
    scannerStatus: String?,
    hasBluetoothPermissions: Boolean,
    gpsLoggingEnabled: Boolean,
    hasLocationPermission: Boolean,
    customPids: List<com.obdpulse.app.model.CustomPidDefinition>,
    telemetryBridgeConfig: com.obdpulse.app.model.TelemetryBridgeConfig,
    bridgeStatus: com.obdpulse.app.obd.integration.BridgePushStatus,
    terminalLogs: List<TerminalEntry>,
    onRequestBluetoothPermissions: () -> Unit,
    onToggleGpsLogging: (Boolean) -> Unit,
    onSelectAdapterType: (AdapterType) -> Unit,
    onSelectPowertrainMode: (VehiclePowertrainMode) -> Unit,
    onSelectEvUdsProfile: (EvUdsProfile) -> Unit,
    onSaveCustomEvCanConfig: (String, String, String) -> Unit,
    onSelectEvRegenLevel: (EvRegenLevel) -> Unit,
    onConnectSimulator: (ResolvedVehicleType?) -> Unit,
    onConnectWifi: (String, Int) -> Unit,
    onConnectBluetoothDevice: (ObdDeviceItem, AdapterType) -> Unit,
    onConnectFromGarage: (VehicleGarageProfile) -> Unit,
    onUpdateGarageProfile: (VehicleGarageProfile) -> Unit,
    onDeleteGarageProfile: (String) -> Unit,
    onDisconnect: () -> Unit,
    onStartScan: (AdapterType) -> Unit,
    onStopScan: () -> Unit,
    onRefreshPaired: (AdapterType) -> Unit,
    onSelectPollingSpeed: (PollingSpeed) -> Unit,
    onSelectProtocol: (ObdProtocolOption) -> Unit,
    onToggleUnitSystem: () -> Unit,
    onToggleCustomPidEnabled: (String) -> Unit,
    onToggleCustomPidPinned: (String) -> Unit,
    onAddOrUpdateCustomPid: (com.obdpulse.app.model.CustomPidDefinition) -> Unit,
    onDeleteCustomPid: (String) -> Unit,
    onImportTorqueCsvClick: () -> Unit,
    onUpdateTelemetryBridgeConfig: (com.obdpulse.app.model.TelemetryBridgeConfig) -> Unit,
    onSendRawCommand: (String) -> Unit,
    onClearTerminalLogs: () -> Unit,
    onOpenUsedCarAudit: () -> Unit = {}
) {
    var wifiHostInput by remember(wifiConfig.host) { mutableStateOf(wifiConfig.host) }
    var wifiPortInput by remember(wifiConfig.port) { mutableStateOf(wifiConfig.port.toString()) }
    var evTxInput by remember(customEvCanConfig.txHeader) { mutableStateOf(customEvCanConfig.txHeader) }
    var evRxInput by remember(customEvCanConfig.rxFilter) { mutableStateOf(customEvCanConfig.rxFilter) }
    var evCmdInput by remember(customEvCanConfig.pollCommand) { mutableStateOf(customEvCanConfig.pollCommand) }
    var rawCmdInput by remember { mutableStateOf("") }
    var showTerminal by remember { mutableStateOf(false) }
    var editingGarageProfile by remember { mutableStateOf<VehicleGarageProfile?>(null) }

    editingGarageProfile?.let { profile ->
        var nameInput by remember(profile.id) { mutableStateOf(profile.displayName) }
        AlertDialog(
            onDismissRequest = { editingGarageProfile = null },
            containerColor = CockpitSurfaceElevated,
            title = { Text("Rename Garage Vehicle", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Vehicle Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = CockpitBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateGarageProfile(profile.copy(displayName = nameInput.trim().ifBlank { profile.displayName }))
                        editingGarageProfile = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF002026))
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingGarageProfile = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    val showEvOptions = powertrainMode == VehiclePowertrainMode.EV ||
        powertrainMode == VehiclePowertrainMode.HYBRID ||
        (powertrainMode == VehiclePowertrainMode.AUTO && detectedVehicleType != ResolvedVehicleType.ICE)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Active Connection Banner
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
                            text = "${connectionStatus.label.uppercase()} · ${detectedVehicleType.badge}",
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

        // Second-Hand Car Audit Mode Banner (All Indian BS3/BS4/BS6 & EVs)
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
                    modifier = Modifier.padding(12.dp),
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
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "Second-Hand Car Audit Mode (India BS3/BS4/BS6 & EVs)",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Check Main HV + 12V batteries, ECU odometer, code-clears & comparison vault",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AmberWarn.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.65f))
                    ) {
                        Text(
                            text = "Start Audit",
                            color = AmberWarn,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Multi-Vehicle Garage Section
        if (garageProfiles.isNotEmpty()) {
            item {
                Text(
                    text = "MY VEHICLE GARAGE (${garageProfiles.size})",
                    color = ElectricCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
            }
            items(garageProfiles, key = { it.id }) { profile ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = CockpitSurface,
                    border = BorderStroke(1.dp, CockpitBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.displayName,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = buildString {
                                        append("${profile.powertrainMode.shortLabel} · ${profile.adapterType.title}")
                                        if (!profile.vin.isNullOrBlank()) append("\nVIN ${profile.vin}")
                                        profile.bestZeroToTargetSec?.let {
                                            append(" · Best ${unitSystem.sprintTargetLabel()}: ${"%.2f".format(it)}s")
                                        }
                                    },
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { editingGarageProfile = profile }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Rename", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteGarageProfile(profile.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Remove", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (profile.adapterType.supportsBackgroundReconnect) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Switch(
                                        checked = profile.autoReconnect,
                                        onCheckedChange = { enabled ->
                                            onUpdateGarageProfile(profile.copy(autoReconnect = enabled))
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color(0xFF002026),
                                            checkedTrackColor = ElectricCyan
                                        )
                                    )
                                    Text("Auto-Reconnect", color = TextSecondary, fontSize = 11.sp)
                                }
                            } else {
                                Text(profile.deviceLabel, color = TextSecondary, fontSize = 11.sp)
                            }

                            Button(
                                onClick = { onConnectFromGarage(profile) },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF002026)),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text("Connect", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // Car Type / Powertrain Mode Selector
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = CockpitSurface,
                border = BorderStroke(1.dp, CockpitBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "CAR TYPE & POWERTRAIN PROFILE",
                        color = ElectricCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VehiclePowertrainMode.entries.forEach { mode ->
                            FilterChip(
                                selected = powertrainMode == mode,
                                onClick = { onSelectPowertrainMode(mode) },
                                label = { Text(mode.shortLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = ElectricCyan
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Text(
                        text = powertrainMode.description,
                        color = TextSecondary,
                        fontSize = 12.sp
                    )

                    // Dynamically show EV / Hybrid UDS BMS options when relevant
                    if (showEvOptions) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "EV / HYBRID BMS UDS PROFILE",
                            color = EmeraldOk,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            EvUdsProfile.entries.forEach { prof ->
                                val selected = evUdsProfile == prof
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectEvUdsProfile(prof) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) EmeraldOk.copy(alpha = 0.14f) else CockpitSurfaceElevated,
                                    border = BorderStroke(1.dp, if (selected) EmeraldOk else CockpitBorder)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = prof.title,
                                            color = if (selected) EmeraldOk else TextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = prof.description,
                                            color = TextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }

                        if (evUdsProfile == EvUdsProfile.TATA_MAHINDRA_CUSTOM) {
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = evTxInput,
                                    onValueChange = { evTxInput = it.uppercase() },
                                    label = { Text("ATSH TX") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = evRxInput,
                                    onValueChange = { evRxInput = it.uppercase() },
                                    label = { Text("ATCRA RX") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = evCmdInput,
                                    onValueChange = { evCmdInput = it.uppercase() },
                                    label = { Text("UDS PID") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.2f)
                                )
                            }
                            Button(
                                onClick = { onSaveCustomEvCanConfig(evTxInput, evRxInput, evCmdInput) },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldOk, contentColor = Color(0xFF002612)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Apply Custom EV CAN Settings", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "DEFAULT EV REGEN LEVEL",
                            color = EmeraldOk,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            EvRegenLevel.entries.forEach { level ->
                                FilterChip(
                                    selected = evRegenLevel == level,
                                    onClick = { onSelectEvRegenLevel(level) },
                                    label = { Text(level.shortLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldOk.copy(alpha = 0.22f),
                                        selectedLabelColor = EmeraldOk
                                    )
                                )
                            }
                        }
                        Text(
                            text = "${evRegenLevel.title} — ${evRegenLevel.guidance}",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        // Adapter Type Selector
        item {
            Text(
                text = "OBD-II CONNECTOR TYPE",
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
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val icon = when (type) {
                                    AdapterType.SIMULATOR -> Icons.Filled.DirectionsCar
                                    AdapterType.USB_OTG -> Icons.Filled.Usb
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
                            if (selected) {
                                Text(
                                    text = type.connectorCapabilitiesNote,
                                    color = ElectricCyan,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Mode-Specific Connection Controls
        when (selectedAdapterType) {
            AdapterType.USB_OTG -> {
                item {
                    UsbOtgAdapterCard(
                        usbDevices = discoveredDevices.filter { it.adapterType == AdapterType.USB_OTG },
                        scannerStatus = scannerStatus,
                        onScanUsb = { onStartScan(AdapterType.USB_OTG) },
                        onConnectUsbDevice = { dev -> onConnectBluetoothDevice(dev, AdapterType.USB_OTG) }
                    )
                }
            }

            AdapterType.SIMULATOR -> {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = CockpitSurface,
                        border = BorderStroke(1.dp, CockpitBorder)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Virtual ELM327 ECU Simulator",
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = "Launch Petrol/Diesel, Hybrid, or Electric Vehicle simulation to preview car-specific gauges, UDS BMS packets, HUD, and live alerts.",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onConnectSimulator(ResolvedVehicleType.ICE) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF002026)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("ICE", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                Button(
                                    onClick = { onConnectSimulator(ResolvedVehicleType.HYBRID) },
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberWarn, contentColor = Color(0xFF221600)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Hybrid", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                Button(
                                    onClick = { onConnectSimulator(ResolvedVehicleType.EV) },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldOk, contentColor = Color(0xFF002612)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("EV", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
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
                            Text(
                                text = "Wi-Fi ELM327 TCP Settings",
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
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
                                    text = if (selectedAdapterType == AdapterType.BLUETOOTH_LE) {
                                        "BLE OBD-II Devices"
                                    } else {
                                        "Bluetooth Classic Devices"
                                    },
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    IconButton(onClick = { onRefreshPaired(selectedAdapterType) }) {
                                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh paired", tint = TextSecondary)
                                    }
                                    Button(
                                        onClick = {
                                            if (isScanning) onStopScan() else onStartScan(selectedAdapterType)
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isScanning) AmberWarn else ElectricCyan,
                                            contentColor = Color(0xFF002026)
                                        )
                                    ) {
                                        if (isScanning) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(14.dp),
                                                strokeWidth = 2.dp,
                                                color = Color(0xFF002026)
                                            )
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

        // Preferences: Units, Polling Rate, Protocol
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = CockpitSurface,
                border = BorderStroke(1.dp, CockpitBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "TELEMETRY & PROTOCOL SETTINGS",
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
                        OutlinedButton(
                            onClick = onToggleUnitSystem,
                            border = BorderStroke(1.dp, ElectricCyan)
                        ) {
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

                    Text("OBD-II CAN / Legacy Protocol", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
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

        // Custom / OEM PID Engine & Torque CSV Importer
        item {
            CustomPidsManagerCard(
                customPids = customPids,
                onToggleEnabled = onToggleCustomPidEnabled,
                onTogglePinned = onToggleCustomPidPinned,
                onAddOrUpdateCustomPid = onAddOrUpdateCustomPid,
                onDeleteCustomPid = onDeleteCustomPid,
                onImportTorqueCsvClick = onImportTorqueCsvClick
            )
        }

        // Opt-In GPS Route Logging & ABRP / Webhook Streamer
        item {
            GpsAndTelemetryBridgeCard(
                gpsLoggingEnabled = gpsLoggingEnabled,
                hasLocationPermission = hasLocationPermission,
                config = telemetryBridgeConfig,
                bridgeStatus = bridgeStatus,
                onToggleGpsLogging = onToggleGpsLogging,
                onUpdateBridgeConfig = onUpdateTelemetryBridgeConfig
            )
        }

        // ELM327 Raw AT / UDS Command Terminal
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Terminal, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                            Text("ELM327 / UDS Raw AT Terminal", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                        Text(
                            text = if (showTerminal) "Hide" else "Open",
                            color = ElectricCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (showTerminal) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = rawCmdInput,
                                onValueChange = { rawCmdInput = it.uppercase() },
                                label = { Text("e.g. ATRV, 0100, ATSH 7E4, 220101") },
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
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
                                        Text(
                                            text = "> ${entry.command}",
                                            color = ElectricCyan,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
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
