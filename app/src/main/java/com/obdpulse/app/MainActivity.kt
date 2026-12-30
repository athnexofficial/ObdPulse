package com.obdpulse.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.obdpulse.app.model.ConnectionStatus
import com.obdpulse.app.ui.AppDestination
import com.obdpulse.app.ui.MainViewModel
import com.obdpulse.app.ui.components.HealthDot
import com.obdpulse.app.ui.screens.AlertsScreen
import com.obdpulse.app.ui.screens.ConnectionScreen
import com.obdpulse.app.ui.screens.DashboardScreen
import com.obdpulse.app.ui.screens.DiagnosticsScreen
import com.obdpulse.app.ui.theme.AmberWarn
import com.obdpulse.app.ui.theme.CockpitBackground
import com.obdpulse.app.ui.theme.CockpitBorder
import com.obdpulse.app.ui.theme.CockpitSurface
import com.obdpulse.app.ui.theme.CrimsonAlert
import com.obdpulse.app.ui.theme.ElectricCyan
import com.obdpulse.app.ui.theme.EmeraldOk
import com.obdpulse.app.ui.theme.ObdPulseTheme
import com.obdpulse.app.ui.theme.TextPrimary
import com.obdpulse.app.ui.theme.TextSecondary

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_NAV_TARGET = "extra_nav_target"
    }

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        setContent {
            ObdPulseTheme {
                ObdPulseAppScreen(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getStringExtra(EXTRA_NAV_TARGET) == "alerts") {
            viewModel.navigateTo(AppDestination.ALERTS)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ObdPulseAppScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    var permissionRefreshTick by remember { mutableIntStateOf(0) }

    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val connectionStatus by viewModel.session.connectionStatus.collectAsStateWithLifecycle()
    val connectedDeviceLabel by viewModel.session.connectedDeviceLabel.collectAsStateWithLifecycle()
    val selectedAdapterType by viewModel.session.selectedAdapterType.collectAsStateWithLifecycle()
    val lastError by viewModel.session.lastError.collectAsStateWithLifecycle()
    val telemetry by viewModel.session.telemetry.collectAsStateWithLifecycle()
    val history by viewModel.session.telemetryHistory.collectAsStateWithLifecycle()
    val unitSystem by viewModel.session.unitSystem.collectAsStateWithLifecycle()
    val selectedChartMetric by viewModel.selectedChartMetric.collectAsStateWithLifecycle()
    val dtcScanResult by viewModel.session.dtcScanResult.collectAsStateWithLifecycle()
    val activeAlerts by viewModel.session.activeAlerts.collectAsStateWithLifecycle()
    val alertHistory by viewModel.session.alertHistory.collectAsStateWithLifecycle()
    val alertRules by viewModel.session.alertRules.collectAsStateWithLifecycle()
    val alertPreferences by viewModel.session.alertPreferences.collectAsStateWithLifecycle()
    val wifiConfig by viewModel.session.wifiConfig.collectAsStateWithLifecycle()
    val pollingSpeed by viewModel.session.pollingSpeed.collectAsStateWithLifecycle()
    val protocolOption by viewModel.session.protocolOption.collectAsStateWithLifecycle()
    val terminalLogs by viewModel.session.terminalLogs.collectAsStateWithLifecycle()
    val simulatorFaults by viewModel.session.simulatorFaults.collectAsStateWithLifecycle()

    val discoveredDevices by viewModel.scanner.devices.collectAsStateWithLifecycle()
    val isScanning by viewModel.scanner.isScanning.collectAsStateWithLifecycle()
    val scannerStatus by viewModel.scanner.scannerStatus.collectAsStateWithLifecycle()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionRefreshTick++
        viewModel.refreshPairedDevices(selectedAdapterType)
    }

    val hasBluetoothPermissions = remember(permissionRefreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    val hasNotificationPermission = remember(permissionRefreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun requestBluetoothPermissions() {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        permissionLauncher.launch(perms)
    }

    fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }
    }

    Scaffold(
        containerColor = CockpitBackground,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CockpitSurface,
                    titleContentColor = TextPrimary
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "OBD Pulse",
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp
                        )
                        Surface(
                            modifier = Modifier.clickable { viewModel.navigateTo(AppDestination.CONNECT) },
                            shape = RoundedCornerShape(999.dp),
                            color = CockpitBackground,
                            border = BorderStroke(1.dp, CockpitBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                HealthDot(
                                    isHealthy = connectionStatus != ConnectionStatus.ERROR,
                                    isWarning = connectionStatus == ConnectionStatus.CONNECTING ||
                                        connectionStatus == ConnectionStatus.INITIALIZING ||
                                        connectionStatus == ConnectionStatus.DISCONNECTED
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = when (connectionStatus) {
                                        ConnectionStatus.CONNECTED -> "LIVE"
                                        ConnectionStatus.CONNECTING -> "CONN..."
                                        ConnectionStatus.INITIALIZING -> "INIT..."
                                        ConnectionStatus.ERROR -> "ERROR"
                                        ConnectionStatus.DISCONNECTED -> "OFFLINE"
                                    },
                                    color = when (connectionStatus) {
                                        ConnectionStatus.CONNECTED -> EmeraldOk
                                        ConnectionStatus.CONNECTING, ConnectionStatus.INITIALIZING -> AmberWarn
                                        ConnectionStatus.ERROR -> CrimsonAlert
                                        ConnectionStatus.DISCONNECTED -> TextSecondary
                                    },
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                },
                actions = {
                    Surface(
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .clickable { viewModel.toggleUnitSystem() },
                        shape = RoundedCornerShape(10.dp),
                        color = CockpitBackground,
                        border = BorderStroke(1.dp, CockpitBorder)
                    ) {
                        Text(
                            text = unitSystem.shortBadge,
                            color = ElectricCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = CockpitSurface,
                contentColor = TextPrimary
            ) {
                AppDestination.entries.forEach { dest ->
                    val selected = currentTab == dest
                    val icon = when (dest) {
                        AppDestination.DASHBOARD -> Icons.Filled.Speed
                        AppDestination.DIAGNOSTICS -> Icons.Filled.Build
                        AppDestination.ALERTS -> Icons.Filled.Notifications
                        AppDestination.CONNECT -> Icons.Filled.Bluetooth
                    }
                    NavigationBarItem(
                        selected = selected,
                        onClick = { viewModel.navigateTo(dest) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = ElectricCyan,
                            selectedTextColor = ElectricCyan,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary,
                            indicatorColor = ElectricCyan.copy(alpha = 0.16f)
                        ),
                        icon = {
                            val badgeCount = when (dest) {
                                AppDestination.ALERTS -> activeAlerts.size
                                AppDestination.DIAGNOSTICS -> dtcScanResult.totalCount
                                else -> 0
                            }
                            if (badgeCount > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge(containerColor = CrimsonAlert, contentColor = Color.White) {
                                            Text(badgeCount.toString(), fontSize = 10.sp)
                                        }
                                    }
                                ) {
                                    Icon(icon, contentDescription = dest.label, modifier = Modifier.size(22.dp))
                                }
                            } else {
                                Icon(icon, contentDescription = dest.label, modifier = Modifier.size(22.dp))
                            }
                        },
                        label = {
                            Text(dest.label, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                AppDestination.DASHBOARD -> DashboardScreen(
                    connectionStatus = connectionStatus,
                    adapterType = selectedAdapterType,
                    telemetry = telemetry,
                    history = history,
                    unitSystem = unitSystem,
                    selectedChartMetric = selectedChartMetric,
                    activeAlerts = activeAlerts,
                    alertRules = alertRules,
                    simulatorFaults = simulatorFaults,
                    onSelectChartMetric = viewModel::selectChartMetric,
                    onAcknowledgeAllAlerts = viewModel::acknowledgeAllAlerts,
                    onOpenAlerts = { viewModel.navigateTo(AppDestination.ALERTS) },
                    onOpenDiagnostics = { viewModel.navigateTo(AppDestination.DIAGNOSTICS) },
                    onOpenConnect = { viewModel.navigateTo(AppDestination.CONNECT) },
                    onLaunchSimulator = {
                        if (!hasNotificationPermission) requestNotificationPermission()
                        viewModel.connectSimulator()
                    },
                    onToggleSimOverheat = viewModel::toggleSimOverheat,
                    onToggleSimLowBattery = viewModel::toggleSimLowBattery,
                    onToggleSimHighRpm = viewModel::toggleSimHighRpm,
                    onToggleSimLowFuel = viewModel::toggleSimLowFuel,
                    onInjectSimDtc = { viewModel.injectSimDtc("P0300") },
                    onClearSimFaults = viewModel::clearSimFaults
                )

                AppDestination.DIAGNOSTICS -> DiagnosticsScreen(
                    connectionStatus = connectionStatus,
                    telemetry = telemetry,
                    scanResult = dtcScanResult,
                    onScanDtcs = viewModel::scanDtcs,
                    onClearDtcs = viewModel::clearDtcs,
                    onOpenConnect = { viewModel.navigateTo(AppDestination.CONNECT) }
                )

                AppDestination.ALERTS -> AlertsScreen(
                    activeAlerts = activeAlerts,
                    alertHistory = alertHistory,
                    alertRules = alertRules,
                    alertPreferences = alertPreferences,
                    unitSystem = unitSystem,
                    hasNotificationPermission = hasNotificationPermission,
                    onRequestNotificationPermission = ::requestNotificationPermission,
                    onAcknowledgeAlert = viewModel::acknowledgeAlert,
                    onAcknowledgeAll = viewModel::acknowledgeAllAlerts,
                    onClearResolvedHistory = viewModel::clearResolvedAlertHistory,
                    onUpdatePreferences = viewModel::updateAlertPreferences,
                    onUpdateRule = viewModel::updateAlertRule
                )

                AppDestination.CONNECT -> ConnectionScreen(
                    selectedAdapterType = selectedAdapterType,
                    connectionStatus = connectionStatus,
                    connectedDeviceLabel = connectedDeviceLabel,
                    lastError = lastError,
                    wifiConfig = wifiConfig,
                    pollingSpeed = pollingSpeed,
                    protocolOption = protocolOption,
                    unitSystem = unitSystem,
                    discoveredDevices = discoveredDevices,
                    isScanning = isScanning,
                    scannerStatus = scannerStatus,
                    hasBluetoothPermissions = hasBluetoothPermissions,
                    terminalLogs = terminalLogs,
                    onRequestBluetoothPermissions = ::requestBluetoothPermissions,
                    onSelectAdapterType = viewModel::selectAdapterType,
                    onConnectSimulator = {
                        if (!hasNotificationPermission) requestNotificationPermission()
                        viewModel.connectSimulator()
                    },
                    onConnectWifi = { host, port ->
                        if (!hasNotificationPermission) requestNotificationPermission()
                        viewModel.connectWifi(host, port)
                    },
                    onConnectBluetoothDevice = { device, type ->
                        if (!hasNotificationPermission) requestNotificationPermission()
                        viewModel.connectBluetoothDevice(device, type)
                    },
                    onDisconnect = viewModel::disconnect,
                    onStartScan = { type ->
                        if (!hasBluetoothPermissions) {
                            requestBluetoothPermissions()
                        } else {
                            viewModel.startBluetoothScan(type)
                        }
                    },
                    onStopScan = viewModel::stopBluetoothScan,
                    onRefreshPaired = viewModel::refreshPairedDevices,
                    onSelectPollingSpeed = viewModel::setPollingSpeed,
                    onSelectProtocol = viewModel::setProtocolOption,
                    onToggleUnitSystem = viewModel::toggleUnitSystem,
                    onSendRawCommand = viewModel::sendRawCommand,
                    onClearTerminalLogs = viewModel::clearTerminalLogs
                )
            }
        }
    }
}
