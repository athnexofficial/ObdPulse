package com.obdpulse.app.obd

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.obdpulse.app.alerts.AlertNotifier
import com.obdpulse.app.alerts.LiveAlertEvaluator
import com.obdpulse.app.alerts.PredictiveHealthAnalyzer
import com.obdpulse.app.alerts.VoiceAlertSpeaker
import com.obdpulse.app.data.SettingsRepository
import com.obdpulse.app.data.VehicleHistoryRepository
import com.obdpulse.app.model.AdapterType
import com.obdpulse.app.model.AlertPreferences
import com.obdpulse.app.model.AlertRule
import com.obdpulse.app.model.AlertSeverity
import com.obdpulse.app.model.ConnectionStatus
import com.obdpulse.app.model.CustomEvCanConfig
import com.obdpulse.app.model.DriveMetricsState
import com.obdpulse.app.model.DtcScanResult
import com.obdpulse.app.model.EvRegenLevel
import com.obdpulse.app.model.EvUdsProfile
import com.obdpulse.app.model.IncidentBlackboxRecord
import com.obdpulse.app.model.LifetimeVehicleStats
import com.obdpulse.app.model.LiveAlertEvent
import com.obdpulse.app.model.ObdDeviceItem
import com.obdpulse.app.model.ObdProtocolOption
import com.obdpulse.app.model.PollingSpeed
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.SavedVehicleMemory
import com.obdpulse.app.model.TelemetrySample
import com.obdpulse.app.model.TerminalEntry
import com.obdpulse.app.model.TripSessionRecord
import com.obdpulse.app.model.TripSessionRecorder
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehicleGarageProfile
import com.obdpulse.app.model.VehiclePowertrainMode
import com.obdpulse.app.model.VehicleTelemetry
import com.obdpulse.app.model.WifiConfig
import com.obdpulse.app.obd.analytics.DriveMetricsTracker
import com.obdpulse.app.obd.protocol.Elm327Client
import com.obdpulse.app.obd.transport.BleObdTransport
import com.obdpulse.app.obd.transport.BluetoothClassicObdTransport
import com.obdpulse.app.obd.transport.BluetoothDeviceScanner
import com.obdpulse.app.obd.transport.ObdTransport
import com.obdpulse.app.obd.transport.SimulatedObdTransport
import com.obdpulse.app.obd.transport.SimulatorFaultControls
import com.obdpulse.app.obd.transport.WifiObdTransport
import com.obdpulse.app.service.ObdMonitoringService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class ObdSessionManager(
    private val appContext: Context,
    private val settingsRepository: SettingsRepository,
    private val historyRepository: VehicleHistoryRepository,
    private val alertNotifier: AlertNotifier,
    private val voiceAlertSpeaker: VoiceAlertSpeaker,
    val bluetoothScanner: BluetoothDeviceScanner
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val alertEvaluator = LiveAlertEvaluator()
    private val predictiveAnalyzer = PredictiveHealthAnalyzer()
    private val driveMetricsTracker = DriveMetricsTracker()
    val advancedFeatures = AdvancedFeaturesController(appContext, settingsRepository, historyRepository)

    private val _selectedAdapterType = MutableStateFlow(settingsRepository.loadAdapterType())
    val selectedAdapterType: StateFlow<AdapterType> = _selectedAdapterType.asStateFlow()

    private val _powertrainMode = MutableStateFlow(settingsRepository.loadPowertrainMode())
    val powertrainMode: StateFlow<VehiclePowertrainMode> = _powertrainMode.asStateFlow()

    private val _evUdsProfile = MutableStateFlow(settingsRepository.loadEvUdsProfile())
    val evUdsProfile: StateFlow<EvUdsProfile> = _evUdsProfile.asStateFlow()

    private val _customEvCanConfig = MutableStateFlow(settingsRepository.loadCustomEvCanConfig())
    val customEvCanConfig: StateFlow<CustomEvCanConfig> = _customEvCanConfig.asStateFlow()

    private val _evRegenLevel = MutableStateFlow(settingsRepository.loadEvRegenLevel())
    val evRegenLevel: StateFlow<EvRegenLevel> = _evRegenLevel.asStateFlow()

    private val _unitSystem = MutableStateFlow(settingsRepository.loadUnitSystem())
    val unitSystem: StateFlow<UnitSystem> = _unitSystem.asStateFlow()

    private val _wifiConfig = MutableStateFlow(settingsRepository.loadWifiConfig())
    val wifiConfig: StateFlow<WifiConfig> = _wifiConfig.asStateFlow()

    private val _pollingSpeed = MutableStateFlow(settingsRepository.loadPollingSpeed())
    val pollingSpeed: StateFlow<PollingSpeed> = _pollingSpeed.asStateFlow()

    private val _protocolOption = MutableStateFlow(settingsRepository.loadProtocol())
    val protocolOption: StateFlow<ObdProtocolOption> = _protocolOption.asStateFlow()

    private val _alertPreferences = MutableStateFlow(settingsRepository.loadAlertPreferences())
    val alertPreferences: StateFlow<AlertPreferences> = _alertPreferences.asStateFlow()

    private val _alertRules = MutableStateFlow(settingsRepository.loadAlertRules())
    val alertRules: StateFlow<List<AlertRule>> = _alertRules.asStateFlow()

    private val _connectionStatus = MutableStateFlow(ConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _connectedDeviceLabel = MutableStateFlow("Not Connected")
    val connectedDeviceLabel: StateFlow<String> = _connectedDeviceLabel.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _telemetry = MutableStateFlow(VehicleTelemetry())
    val telemetry: StateFlow<VehicleTelemetry> = _telemetry.asStateFlow()

    private val _telemetryHistory = MutableStateFlow<List<TelemetrySample>>(emptyList())
    val telemetryHistory: StateFlow<List<TelemetrySample>> = _telemetryHistory.asStateFlow()

    private val _dtcScanResult = MutableStateFlow(DtcScanResult())
    val dtcScanResult: StateFlow<DtcScanResult> = _dtcScanResult.asStateFlow()

    private val _activeAlerts = MutableStateFlow<List<LiveAlertEvent>>(emptyList())
    val activeAlerts: StateFlow<List<LiveAlertEvent>> = _activeAlerts.asStateFlow()

    private val _alertHistory = MutableStateFlow<List<LiveAlertEvent>>(emptyList())
    val alertHistory: StateFlow<List<LiveAlertEvent>> = _alertHistory.asStateFlow()

    private val _terminalLogs = MutableStateFlow<List<TerminalEntry>>(emptyList())
    val terminalLogs: StateFlow<List<TerminalEntry>> = _terminalLogs.asStateFlow()

    private val _simulatorFaults = MutableStateFlow(SimulatorFaultControls())
    val simulatorFaults: StateFlow<SimulatorFaultControls> = _simulatorFaults.asStateFlow()

    private val _savedTrips = MutableStateFlow<List<TripSessionRecord>>(emptyList())
    val savedTrips: StateFlow<List<TripSessionRecord>> = _savedTrips.asStateFlow()

    private val _lifetimeStats = MutableStateFlow(LifetimeVehicleStats())
    val lifetimeStats: StateFlow<LifetimeVehicleStats> = _lifetimeStats.asStateFlow()

    private val _isShowingCachedData = MutableStateFlow(false)
    val isShowingCachedData: StateFlow<Boolean> = _isShowingCachedData.asStateFlow()

    private val _cachedTimestampMillis = MutableStateFlow(0L)
    val cachedTimestampMillis: StateFlow<Long> = _cachedTimestampMillis.asStateFlow()

    private val _cachedDeviceLabel = MutableStateFlow<String?>(null)
    val cachedDeviceLabel: StateFlow<String?> = _cachedDeviceLabel.asStateFlow()

    private val _activeTripId = MutableStateFlow<String?>(null)
    val activeTripId: StateFlow<String?> = _activeTripId.asStateFlow()

    private val _driveMetrics = MutableStateFlow(DriveMetricsState())
    val driveMetrics: StateFlow<DriveMetricsState> = _driveMetrics.asStateFlow()

    private val _garageProfiles = MutableStateFlow<List<VehicleGarageProfile>>(emptyList())
    val garageProfiles: StateFlow<List<VehicleGarageProfile>> = _garageProfiles.asStateFlow()

    private val _activeGarageProfile = MutableStateFlow<VehicleGarageProfile?>(null)
    val activeGarageProfile: StateFlow<VehicleGarageProfile?> = _activeGarageProfile.asStateFlow()

    private val _blackboxRecords = MutableStateFlow<List<IncidentBlackboxRecord>>(emptyList())
    val blackboxRecords: StateFlow<List<IncidentBlackboxRecord>> = _blackboxRecords.asStateFlow()

    private val _autoReconnectStatus = MutableStateFlow<String?>(null)
    val autoReconnectStatus: StateFlow<String?> = _autoReconnectStatus.asStateFlow()

    private var activeTransport: ObdTransport? = null
    private var activeDeviceAddress: String? = null
    private var simulatedTransport: SimulatedObdTransport? = null
    private var elmClient: Elm327Client? = null
    private var connectionJob: Job? = null
    private var autoReconnectJob: Job? = null
    private var simulatorObserverJob: Job? = null
    private var activeTripRecorder: TripSessionRecorder? = null
    private var lastAutoSaveMillis: Long = 0L
    private var lastHardBrakingBlackboxMillis: Long = 0L
    private val blackboxRingBuffer = ArrayDeque<TelemetrySample>()

    @Volatile
    private var manualDisconnectRequested = false
    private var lastAutoDtcCount = -1
    private var lastAutoMilState = false

    init {
        restoreSavedVehicleMemory()
        attemptStartupAutoReconnect()
    }

    private fun restoreSavedVehicleMemory() {
        val memory = historyRepository.loadVehicleMemory()
        val trips = historyRepository.loadTrips()
        val garage = historyRepository.loadGarageProfiles()
        val blackbox = historyRepository.loadBlackboxRecords()

        _savedTrips.value = trips
        _lifetimeStats.value = computeLifetimeStats(trips)
        _garageProfiles.value = garage
        _activeGarageProfile.value = garage.firstOrNull()
        _blackboxRecords.value = blackbox

        if (memory.hasSavedData) {
            _telemetry.value = memory.lastTelemetry
            _telemetryHistory.value = memory.lastTelemetryHistory
            _dtcScanResult.value = memory.lastDtcScanResult
            _alertHistory.value = memory.savedAlertHistory
            alertEvaluator.seedSavedHistory(memory.savedAlertHistory)
            _isShowingCachedData.value = true
            _cachedTimestampMillis.value = memory.lastUpdatedMillis
            _cachedDeviceLabel.value = memory.lastDeviceLabel
            _driveMetrics.value = DriveMetricsState(
                bestSprintSec = garage.firstOrNull()?.bestZeroToTargetSec
            )
        }
    }

    private fun attemptStartupAutoReconnect() {
        val candidate = _garageProfiles.value.firstOrNull {
            it.autoReconnect &&
                it.adapterType.supportsBackgroundReconnect &&
                !it.deviceAddress.isNullOrBlank()
        } ?: return

        if (!bluetoothScanner.hasConnectPermission()) return

        autoReconnectJob = scope.launch {
            _autoReconnectStatus.value = "Auto-reconnecting to ${candidate.displayName}..."
            delay(1200L)
            if (_connectionStatus.value == ConnectionStatus.DISCONNECTED && !manualDisconnectRequested) {
                connectBluetoothDevice(
                    device = ObdDeviceItem(
                        name = candidate.deviceLabel,
                        address = candidate.deviceAddress!!,
                        adapterType = candidate.adapterType,
                        isPaired = true
                    ),
                    preferredType = candidate.adapterType
                )
            }
            _autoReconnectStatus.value = null
        }
    }

    fun selectAdapterType(type: AdapterType) {
        _selectedAdapterType.value = type
        settingsRepository.saveAdapterType(type)
        if (type == AdapterType.BLUETOOTH_CLASSIC || type == AdapterType.BLUETOOTH_LE) {
            bluetoothScanner.loadPairedDevices(type)
        }
    }

    fun setPowertrainMode(mode: VehiclePowertrainMode) {
        _powertrainMode.value = mode
        settingsRepository.savePowertrainMode(mode)

        // Sync live simulator if active
        val sim = simulatedTransport
        if (sim != null && mode != VehiclePowertrainMode.AUTO) {
            val target = when (mode) {
                VehiclePowertrainMode.EV -> ResolvedVehicleType.EV
                VehiclePowertrainMode.HYBRID -> ResolvedVehicleType.HYBRID
                else -> ResolvedVehicleType.ICE
            }
            sim.setVehicleType(target)
        }

        // Update active ELM327 client dynamically without disconnecting
        val client = elmClient
        if (client != null && _connectionStatus.value == ConnectionStatus.CONNECTED) {
            scope.launch {
                val resolved = client.updatePowertrainConfiguration(
                    powertrainMode = mode,
                    evProfile = _evUdsProfile.value,
                    customEvConfig = _customEvCanConfig.value
                )
                _telemetry.update { it.copy(detectedVehicleType = resolved) }
                _activeGarageProfile.value?.let { prof ->
                    saveGarageProfileUpdate(prof.copy(powertrainMode = mode))
                }
            }
        }
    }

    fun setEvUdsProfile(profile: EvUdsProfile) {
        _evUdsProfile.value = profile
        settingsRepository.saveEvUdsProfile(profile)
        val client = elmClient
        if (client != null && _connectionStatus.value == ConnectionStatus.CONNECTED) {
            scope.launch {
                client.updatePowertrainConfiguration(_powertrainMode.value, profile, _customEvCanConfig.value)
            }
        }
        _activeGarageProfile.value?.let { prof ->
            saveGarageProfileUpdate(prof.copy(evUdsProfile = profile))
        }
    }

    fun setCustomEvCanConfig(txHeader: String, rxFilter: String, pollCommand: String) {
        val cfg = CustomEvCanConfig(
            txHeader = txHeader.trim().uppercase().ifBlank { "7E4" },
            rxFilter = rxFilter.trim().uppercase().ifBlank { "7EC" },
            pollCommand = pollCommand.trim().uppercase().ifBlank { "220101" }
        )
        _customEvCanConfig.value = cfg
        settingsRepository.saveCustomEvCanConfig(cfg)
        val client = elmClient
        if (client != null && _connectionStatus.value == ConnectionStatus.CONNECTED) {
            scope.launch {
                client.updatePowertrainConfiguration(_powertrainMode.value, _evUdsProfile.value, cfg)
            }
        }
        _activeGarageProfile.value?.let { prof ->
            saveGarageProfileUpdate(prof.copy(customEvCanConfig = cfg))
        }
    }

    fun setEvRegenLevel(level: EvRegenLevel) {
        _evRegenLevel.value = level
        settingsRepository.saveEvRegenLevel(level)
        simulatedTransport?.setEvRegenLevel(level)
        _activeGarageProfile.value?.let { prof ->
            saveGarageProfileUpdate(prof.copy(regenLevel = level))
        }
        val currMetrics = _driveMetrics.value
        val currCoaching = currMetrics.regenCoaching
        if (currCoaching != null) {
            _driveMetrics.value = currMetrics.copy(
                evRegenLevel = level,
                regenCoaching = currCoaching.copy(
                    selectedLevel = level,
                    headlineTip = if (currCoaching.recommendedLevel != level) {
                        "Tracking in ${level.shortLabel} · Suggested now: ${currCoaching.recommendedLevel.shortLabel}"
                    } else {
                        "Active ${level.shortLabel} matches road conditions — smooth modulation extends EV range."
                    }
                )
            )
        } else {
            _driveMetrics.value = currMetrics.copy(evRegenLevel = level)
        }
    }

    fun setSimulatorVehicleType(type: ResolvedVehicleType) {
        val sim = simulatedTransport
        val mode = when (type) {
            ResolvedVehicleType.EV -> VehiclePowertrainMode.EV
            ResolvedVehicleType.HYBRID -> VehiclePowertrainMode.HYBRID
            ResolvedVehicleType.ICE -> VehiclePowertrainMode.ICE
        }
        _powertrainMode.value = mode
        settingsRepository.savePowertrainMode(mode)
        if (sim != null) {
            sim.setVehicleType(type)
            scope.launch {
                elmClient?.updatePowertrainConfiguration(mode, _evUdsProfile.value, _customEvCanConfig.value)
                _telemetry.update { it.copy(detectedVehicleType = type) }
            }
        }
    }

    fun toggleUnitSystem() {
        val next = if (_unitSystem.value == UnitSystem.METRIC) UnitSystem.IMPERIAL else UnitSystem.METRIC
        _unitSystem.value = next
        settingsRepository.saveUnitSystem(next)
    }

    fun updateWifiConfig(host: String, port: Int) {
        val config = WifiConfig(host = host.trim(), port = port)
        _wifiConfig.value = config
        settingsRepository.saveWifiConfig(config)
    }

    fun setPollingSpeed(speed: PollingSpeed) {
        _pollingSpeed.value = speed
        settingsRepository.savePollingSpeed(speed)
    }

    fun setProtocolOption(option: ObdProtocolOption) {
        _protocolOption.value = option
        settingsRepository.saveProtocol(option)
    }

    fun updateAlertPreferences(transform: (AlertPreferences) -> AlertPreferences) {
        val updated = transform(_alertPreferences.value)
        _alertPreferences.value = updated
        settingsRepository.saveAlertPreferences(updated)
        if (_connectionStatus.value == ConnectionStatus.CONNECTED) {
            if (updated.backgroundMonitoringEnabled) {
                startForegroundMonitoringService()
            } else {
                stopForegroundMonitoringService()
            }
        }
    }

    fun updateAlertRule(updatedRule: AlertRule) {
        settingsRepository.saveAlertRule(updatedRule)
        _alertRules.update { list ->
            list.map { if (it.type == updatedRule.type) updatedRule else it }
        }
    }

    fun connectSimulator(vehicleTypeOverride: ResolvedVehicleType? = null) {
        val resolvedInit = vehicleTypeOverride ?: when (_powertrainMode.value) {
            VehiclePowertrainMode.EV -> ResolvedVehicleType.EV
            VehiclePowertrainMode.HYBRID -> ResolvedVehicleType.HYBRID
            else -> ResolvedVehicleType.ICE
        }
        val sim = SimulatedObdTransport(
            initialVehicleType = resolvedInit,
            initialRegenLevel = _evRegenLevel.value
        )
        simulatedTransport = sim
        activeDeviceAddress = "SIM_${resolvedInit.name}"
        simulatorObserverJob?.cancel()
        simulatorObserverJob = scope.launch {
            sim.faults.collect { _simulatorFaults.value = it }
        }
        selectAdapterType(AdapterType.SIMULATOR)
        connectWithTransport(sim)
    }

    fun connectWifi(host: String, port: Int) {
        updateWifiConfig(host, port)
        activeDeviceAddress = "$host:$port"
        selectAdapterType(AdapterType.WIFI)
        connectWithTransport(WifiObdTransport(host, port))
    }

    fun connectBluetoothDevice(device: ObdDeviceItem, preferredType: AdapterType = device.adapterType) {
        connectDevice(device, preferredType)
    }

    fun connectUsbDevice(device: ObdDeviceItem) {
        connectDevice(device, AdapterType.USB_OTG)
    }

    fun connectDevice(device: ObdDeviceItem, preferredType: AdapterType = device.adapterType) {
        bluetoothScanner.stopScan()
        activeDeviceAddress = device.address
        selectAdapterType(preferredType)
        val transport: ObdTransport = when (preferredType) {
            AdapterType.USB_OTG -> com.obdpulse.app.obd.transport.UsbSerialObdTransport(
                context = appContext,
                deviceName = device.address,
                deviceLabel = device.name
            )
            AdapterType.BLUETOOTH_LE -> BleObdTransport(appContext, device.address, device.name)
            else -> BluetoothClassicObdTransport(appContext, device.address, device.name)
        }
        connectWithTransport(transport)
    }

    fun connectFromGarage(profile: VehicleGarageProfile) {
        _powertrainMode.value = profile.powertrainMode
        settingsRepository.savePowertrainMode(profile.powertrainMode)
        _evUdsProfile.value = profile.evUdsProfile
        settingsRepository.saveEvUdsProfile(profile.evUdsProfile)
        _customEvCanConfig.value = profile.customEvCanConfig
        settingsRepository.saveCustomEvCanConfig(profile.customEvCanConfig)
        _evRegenLevel.value = profile.regenLevel
        settingsRepository.saveEvRegenLevel(profile.regenLevel)
        _activeGarageProfile.value = profile

        when (profile.adapterType) {
            AdapterType.SIMULATOR -> {
                val simType = when (profile.powertrainMode) {
                    VehiclePowertrainMode.EV -> ResolvedVehicleType.EV
                    VehiclePowertrainMode.HYBRID -> ResolvedVehicleType.HYBRID
                    else -> ResolvedVehicleType.ICE
                }
                connectSimulator(simType)
            }
            AdapterType.WIFI -> {
                val parts = profile.deviceAddress?.split(":")
                val host = parts?.getOrNull(0) ?: _wifiConfig.value.host
                val port = parts?.getOrNull(1)?.toIntOrNull() ?: _wifiConfig.value.port
                connectWifi(host, port)
            }
            AdapterType.BLUETOOTH_CLASSIC, AdapterType.BLUETOOTH_LE, AdapterType.USB_OTG -> {
                val addr = profile.deviceAddress ?: return
                connectDevice(
                    device = ObdDeviceItem(
                        name = profile.deviceLabel,
                        address = addr,
                        adapterType = profile.adapterType,
                        isPaired = true
                    ),
                    preferredType = profile.adapterType
                )
            }
        }
    }

    private fun connectWithTransport(transport: ObdTransport) {
        autoReconnectJob?.cancel()
        _autoReconnectStatus.value = null
        finalizeAndPersistActiveTrip()
        connectionJob?.cancel()
        manualDisconnectRequested = false
        _lastError.value = null
        _connectedDeviceLabel.value = transport.deviceLabel
        _connectionStatus.value = ConnectionStatus.CONNECTING
        alertEvaluator.resetSession()
        predictiveAnalyzer.reset()
        blackboxRingBuffer.clear()
        _activeAlerts.value = emptyList()
        lastAutoDtcCount = -1
        lastAutoMilState = false

        connectionJob = scope.launch {
            runCatching { activeTransport?.disconnect() }
            activeTransport = transport
            if (transport !is SimulatedObdTransport) {
                simulatorObserverJob?.cancel()
                simulatedTransport = null
                _simulatorFaults.value = SimulatorFaultControls()
            }

            try {
                transport.connect()
                _connectionStatus.value = ConnectionStatus.INITIALIZING

                val client = Elm327Client(transport)
                elmClient = client
                val initInfo = client.initialize(
                    protocol = _protocolOption.value,
                    powertrainMode = _powertrainMode.value,
                    evProfile = _evUdsProfile.value,
                    customEvConfig = _customEvCanConfig.value
                )

                val matchedGarage = matchOrCreateGarageProfile(
                    vin = initInfo.vin,
                    adapterType = transport.adapterType,
                    deviceAddress = activeDeviceAddress,
                    deviceLabel = transport.deviceLabel,
                    resolvedType = initInfo.resolvedVehicleType
                )
                _activeGarageProfile.value = matchedGarage
                driveMetricsTracker.reset(savedBestSprintSec = matchedGarage.bestZeroToTargetSec)

                _isShowingCachedData.value = false
                _telemetryHistory.value = emptyList()
                _dtcScanResult.value = DtcScanResult()
                _telemetry.value = VehicleTelemetry(
                    vin = initInfo.vin,
                    protocolName = initInfo.protocolName,
                    supportedPidCount = initInfo.supportedPids.size,
                    detectedVehicleType = initInfo.resolvedVehicleType
                )

                val recorder = TripSessionRecorder(
                    adapterType = transport.adapterType,
                    deviceLabel = transport.deviceLabel
                ).apply {
                    updateMetadata(initInfo.vin, initInfo.protocolName)
                }
                activeTripRecorder = recorder
                _activeTripId.value = recorder.id
                lastAutoSaveMillis = System.currentTimeMillis()

                appendTerminalLog(
                    "ATZ / INIT",
                    "OK · ${initInfo.elmVersion} · ${initInfo.resolvedVehicleType.badge} · ${initInfo.protocolName} · ${initInfo.supportedPids.size} PIDs"
                )

                _connectionStatus.value = ConnectionStatus.CONNECTED
                advancedFeatures.onSessionConnected()
                if (_alertPreferences.value.backgroundMonitoringEnabled) {
                    startForegroundMonitoringService()
                }

                runDtcScanInternal(client)

                // Continuous polling loop
                while (isActive && !manualDisconnectRequested && transport.isConnected()) {
                    val current = _telemetry.value
                    val updated = client.pollTelemetry(current)
                    _telemetry.value = updated

                    val gps = advancedFeatures.currentGpsSnapshot()
                    val sample = TelemetrySample(
                        timestampMillis = updated.lastUpdatedMillis,
                        rpm = updated.rpm?.toFloat(),
                        speedKmh = updated.speedKmh?.toFloat(),
                        coolantTempC = updated.coolantTempC?.toFloat(),
                        batteryVoltage = updated.batteryVoltage?.toFloat(),
                        engineLoadPct = updated.engineLoadPct?.toFloat(),
                        mafGramsPerSec = updated.mafGramsPerSec?.toFloat(),
                        hvSocPct = updated.hvSocPct?.toFloat(),
                        hvPowerKw = updated.hvPowerKw?.toFloat(),
                        hvBatteryMaxTempC = updated.hvBatteryMaxTempC?.toFloat(),
                        latitude = gps?.latitude,
                        longitude = gps?.longitude,
                        altitudeMeters = gps?.altitudeMeters
                    )
                    _telemetryHistory.update { existing ->
                        (existing + sample).takeLast(120)
                    }
                    blackboxRingBuffer.addLast(sample)
                    while (blackboxRingBuffer.size > 40) {
                        blackboxRingBuffer.removeFirst()
                    }
                    recorder.recordSample(updated, sample)

                    // Automatic mid-drive DTC scan when MIL activates or count increases
                    val shouldScanDtcs = (updated.milOn && !lastAutoMilState) ||
                        (updated.ecuDtcCount > lastAutoDtcCount && updated.ecuDtcCount > 0) ||
                        (updated.milOn && _dtcScanResult.value.totalCount == 0)

                    if (shouldScanDtcs) {
                        runDtcScanInternal(client)
                    }
                    lastAutoMilState = updated.milOn
                    lastAutoDtcCount = updated.ecuDtcCount

                    val discoveredCodes = _dtcScanResult.value.let { scan ->
                        (scan.storedCodes + scan.pendingCodes + scan.permanentCodes).map { it.code }.distinct()
                    }
                    if (discoveredCodes.isNotEmpty()) {
                        recorder.recordDtcs(discoveredCodes)
                    }

                    val evalResult = alertEvaluator.evaluate(
                        telemetry = updated,
                        rules = _alertRules.value,
                        unitSystem = _unitSystem.value,
                        discoveredDtcCodes = discoveredCodes,
                        nowMillis = updated.lastUpdatedMillis
                    )
                    _activeAlerts.value = evalResult.activeAlerts
                    _alertHistory.value = evalResult.history

                    // Predictive Health & Drive Metrics (Eco / Fuel / 0-100 Sprint / Hard Braking)
                    val healthAnalysis = if (_alertPreferences.value.predictiveAlertsEnabled) {
                        predictiveAnalyzer.analyze(updated, evalResult.activeAlerts, _unitSystem.value)
                    } else {
                        PredictiveHealthAnalyzer.HealthAnalysisResult(100, emptyList())
                    }
                    val driveOut = driveMetricsTracker.update(
                        telemetry = updated,
                        unitSystem = _unitSystem.value,
                        predictiveInsights = healthAnalysis.insights,
                        healthScore = healthAnalysis.healthScore,
                        evRegenLevel = _evRegenLevel.value
                    )
                    _driveMetrics.value = driveOut.state

                    driveOut.state.regenCoaching?.let { rc ->
                        recorder.recordRegenMetrics(
                            level = rc.selectedLevel,
                            regenKwh = rc.regenRecoveredKwh,
                            consumedKwh = rc.driveEnergyConsumedKwh,
                            peakRegen = rc.peakRegenKw
                        )
                    }

                    // Save best sprint time into active Garage profile if improved
                    val bestSprint = driveOut.state.bestSprintSec
                    val currentProf = _activeGarageProfile.value
                    if (bestSprint != null && currentProf != null &&
                        (currentProf.bestZeroToTargetSec == null || bestSprint < currentProf.bestZeroToTargetSec)
                    ) {
                        saveGarageProfileUpdate(currentProf.copy(bestZeroToTargetSec = bestSprint))
                    }

                    // Record active and resolved alerts in trip
                    val tripAlerts = evalResult.history.filter { it.timestampMillis >= recorder.startTimeMillis }
                    recorder.recordAlerts(tripAlerts)

                    // Trigger notifications, voice co-pilot, and Incident Blackbox captures
                    val criticalTriggered = evalResult.newlyTriggered.firstOrNull { it.severity == AlertSeverity.CRITICAL }
                    if (criticalTriggered != null) {
                        captureBlackboxSnapshot(
                            triggerTitle = criticalTriggered.title,
                            severity = AlertSeverity.CRITICAL,
                            telemetry = updated
                        )
                    } else if (driveOut.hardBrakingDetected &&
                        (System.currentTimeMillis() - lastHardBrakingBlackboxMillis) >= 15_000L
                    ) {
                        lastHardBrakingBlackboxMillis = System.currentTimeMillis()
                        captureBlackboxSnapshot(
                            triggerTitle = "Sudden Hard Braking Event",
                            severity = AlertSeverity.WARNING,
                            telemetry = updated
                        )
                    }

                    if (evalResult.newlyTriggered.isNotEmpty()) {
                        val prefs = _alertPreferences.value
                        alertNotifier.notifyAlerts(evalResult.newlyTriggered, prefs)
                        if (prefs.voiceAlertsEnabled) {
                            voiceAlertSpeaker.speakAlerts(evalResult.newlyTriggered)
                        }
                        persistActiveSnapshotAndMemory(force = true)
                    } else {
                        persistActiveSnapshotAndMemory(force = false)
                    }

                    advancedFeatures.pollCustomPidsAndBridge(
                        client = client,
                        telemetry = updated,
                        dtcSummary = _dtcScanResult.value
                    )

                    delay(_pollingSpeed.value.intervalMs)
                }

                if (!manualDisconnectRequested && !transport.isConnected()) {
                    handleUnexpectedDisconnect(transport.deviceLabel)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                if (!manualDisconnectRequested) {
                    val wasConnected = _connectionStatus.value == ConnectionStatus.CONNECTED
                    _lastError.value = e.message ?: "Unable to communicate with OBD-II adapter"
                    _connectionStatus.value = ConnectionStatus.ERROR
                    appendTerminalLog("ERROR", e.message ?: "Connection failed", isError = true)
                    if (wasConnected) {
                        handleUnexpectedDisconnect(transport.deviceLabel)
                    }
                }
            } finally {
                if (manualDisconnectRequested) {
                    runCatching { transport.disconnect() }
                    finalizeAndPersistActiveTrip()
                    stopForegroundMonitoringService()
                }
            }
        }
    }

    private fun matchOrCreateGarageProfile(
        vin: String?,
        adapterType: AdapterType,
        deviceAddress: String?,
        deviceLabel: String,
        resolvedType: ResolvedVehicleType
    ): VehicleGarageProfile {
        val existing = _garageProfiles.value.firstOrNull { profile ->
            (!vin.isNullOrBlank() && profile.vin == vin) ||
                (!deviceAddress.isNullOrBlank() && profile.deviceAddress == deviceAddress && profile.adapterType == adapterType)
        }
        val now = System.currentTimeMillis()
        val updated = if (existing != null) {
            existing.copy(
                vin = vin ?: existing.vin,
                deviceLabel = deviceLabel,
                deviceAddress = deviceAddress ?: existing.deviceAddress,
                lastConnectedMillis = now
            )
        } else {
            val defaultName = when {
                adapterType == AdapterType.SIMULATOR -> "Demo ${resolvedType.badge}"
                !vin.isNullOrBlank() -> "Car (${vin.takeLast(6)})"
                else -> deviceLabel
            }
            VehicleGarageProfile(
                id = UUID.randomUUID().toString(),
                displayName = defaultName,
                vin = vin,
                adapterType = adapterType,
                deviceAddress = deviceAddress,
                deviceLabel = deviceLabel,
                powertrainMode = _powertrainMode.value,
                evUdsProfile = _evUdsProfile.value,
                customEvCanConfig = _customEvCanConfig.value,
                regenLevel = _evRegenLevel.value,
                autoReconnect = false,
                lastConnectedMillis = now
            )
        }
        saveGarageProfileUpdate(updated)
        return updated
    }

    fun updateGarageProfile(profile: VehicleGarageProfile) {
        saveGarageProfileUpdate(profile)
    }

    private fun saveGarageProfileUpdate(profile: VehicleGarageProfile) {
        val updatedList = historyRepository.upsertGarageProfile(profile)
        _garageProfiles.value = updatedList
        if (_activeGarageProfile.value?.id == profile.id || _activeGarageProfile.value == null) {
            _activeGarageProfile.value = profile
        }
    }

    fun deleteGarageProfile(profileId: String) {
        val updated = historyRepository.deleteGarageProfile(profileId)
        _garageProfiles.value = updated
        if (_activeGarageProfile.value?.id == profileId) {
            _activeGarageProfile.value = updated.firstOrNull()
        }
    }

    private fun captureBlackboxSnapshot(
        triggerTitle: String,
        severity: AlertSeverity,
        telemetry: VehicleTelemetry
    ) {
        val record = IncidentBlackboxRecord(
            id = UUID.randomUUID().toString(),
            timestampMillis = System.currentTimeMillis(),
            triggerTitle = triggerTitle,
            severity = severity,
            vehicleLabel = _activeGarageProfile.value?.displayName ?: _connectedDeviceLabel.value,
            vehicleType = telemetry.detectedVehicleType,
            speedKmh = telemetry.speedKmh,
            rpm = telemetry.rpm,
            coolantTempC = telemetry.coolantTempC,
            hvSocPct = telemetry.hvSocPct,
            hvPowerKw = telemetry.hvPowerKw,
            battery12v = telemetry.batteryVoltage,
            samples = blackboxRingBuffer.toList()
        )
        _blackboxRecords.value = historyRepository.addBlackboxRecord(record)
    }

    fun deleteBlackboxRecord(recordId: String) {
        _blackboxRecords.value = historyRepository.deleteBlackboxRecord(recordId)
    }

    fun clearAllBlackboxRecords() {
        _blackboxRecords.value = historyRepository.clearBlackboxRecords()
    }

    fun resetSprintTimer() {
        driveMetricsTracker.resetSprintOnly()
        _driveMetrics.update { it.copy(currentSprintSec = null) }
    }

    private fun handleUnexpectedDisconnect(deviceLabel: String) {
        _connectionStatus.value = ConnectionStatus.ERROR
        if (_lastError.value == null) {
            _lastError.value = "Connection to $deviceLabel dropped"
        }
        val eval = alertEvaluator.triggerConnectionLost(_alertRules.value, deviceLabel)
        _activeAlerts.value = eval.activeAlerts
        _alertHistory.value = eval.history
        activeTripRecorder?.let { rec ->
            val tripAlerts = eval.history.filter { it.timestampMillis >= rec.startTimeMillis }
            rec.recordAlerts(tripAlerts)
        }
        if (eval.newlyTriggered.isNotEmpty()) {
            val prefs = _alertPreferences.value
            alertNotifier.notifyAlerts(eval.newlyTriggered, prefs)
            if (prefs.voiceAlertsEnabled) {
                voiceAlertSpeaker.speakAlerts(eval.newlyTriggered)
            }
        }
        finalizeAndPersistActiveTrip()
        stopForegroundMonitoringService()
    }

    fun disconnect() {
        manualDisconnectRequested = true
        autoReconnectJob?.cancel()
        _autoReconnectStatus.value = null
        connectionJob?.cancel()
        connectionJob = null
        scope.launch {
            runCatching { activeTransport?.disconnect() }
            activeTransport = null
            elmClient = null
            finalizeAndPersistActiveTrip()
            _connectionStatus.value = ConnectionStatus.DISCONNECTED
            _connectedDeviceLabel.value = "Not Connected"
            _lastError.value = null
            stopForegroundMonitoringService()
        }
    }

    private fun persistActiveSnapshotAndMemory(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastAutoSaveMillis) < AUTO_SAVE_INTERVAL_MS) return
        lastAutoSaveMillis = now

        val recorder = activeTripRecorder
        if (recorder != null && recorder.hasMeaningfulData()) {
            val updatedTrips = historyRepository.upsertTrip(recorder.snapshot())
            _savedTrips.value = updatedTrips
            _lifetimeStats.value = computeLifetimeStats(updatedTrips)
        }
        saveCurrentVehicleMemory(now)
    }

    private fun finalizeAndPersistActiveTrip() {
        advancedFeatures.onSessionDisconnected()
        val recorder = activeTripRecorder ?: return
        activeTripRecorder = null
        _activeTripId.value = null

        val now = System.currentTimeMillis()
        val resolvedHistory = alertEvaluator.resolveAllActive(now)
        _activeAlerts.value = emptyList()
        _alertHistory.value = resolvedHistory

        val tripAlerts = resolvedHistory.filter { it.timestampMillis >= recorder.startTimeMillis }
        recorder.recordAlerts(tripAlerts)

        if (recorder.hasMeaningfulData()) {
            val finalRecord = recorder.snapshot()
            val updatedTrips = historyRepository.upsertTrip(finalRecord)
            _savedTrips.value = updatedTrips
            _lifetimeStats.value = computeLifetimeStats(updatedTrips)
            saveCurrentVehicleMemory(now, overrideLabel = recorder.deviceLabel, overrideType = recorder.adapterType)
        }
    }

    private fun saveCurrentVehicleMemory(
        timestampMillis: Long,
        overrideLabel: String? = null,
        overrideType: AdapterType? = null
    ) {
        val telemetrySnap = _telemetry.value
        if (telemetrySnap.lastUpdatedMillis <= 0L && telemetrySnap.vin.isNullOrBlank()) return

        val label = overrideLabel ?: activeTransport?.deviceLabel ?: _cachedDeviceLabel.value ?: "OBD-II Adapter"
        val adapterType = overrideType ?: activeTransport?.adapterType ?: _selectedAdapterType.value

        val memory = SavedVehicleMemory(
            lastUpdatedMillis = timestampMillis,
            lastDeviceLabel = label,
            lastAdapterType = adapterType,
            lastTelemetry = telemetrySnap,
            lastTelemetryHistory = _telemetryHistory.value,
            lastDtcScanResult = _dtcScanResult.value,
            savedAlertHistory = _alertHistory.value
        )
        historyRepository.saveVehicleMemory(memory)

        if (_connectionStatus.value != ConnectionStatus.CONNECTED) {
            _isShowingCachedData.value = true
        }
        _cachedTimestampMillis.value = timestampMillis
        _cachedDeviceLabel.value = label
    }

    fun scanDtcs() {
        val client = elmClient ?: return
        scope.launch {
            runDtcScanInternal(client)
        }
    }

    private suspend fun runDtcScanInternal(client: Elm327Client) {
        _dtcScanResult.update { it.copy(isScanning = true, statusMessage = "Scanning ECU trouble codes...") }
        runCatching {
            val result = client.scanAllDtcs()
            _dtcScanResult.value = result
            val codes = (result.storedCodes + result.pendingCodes + result.permanentCodes).map { it.code }.distinct()
            if (codes.isNotEmpty()) {
                activeTripRecorder?.recordDtcs(codes)
            }
            persistActiveSnapshotAndMemory(force = true)
        }.onFailure { err ->
            _dtcScanResult.update {
                it.copy(
                    isScanning = false,
                    statusMessage = "DTC scan failed: ${err.message}"
                )
            }
        }
    }

    fun clearDtcs() {
        val client = elmClient ?: return
        scope.launch {
            _dtcScanResult.update { it.copy(isScanning = true, statusMessage = "Clearing trouble codes...") }
            runCatching {
                val ok = client.clearDtcs()
                if (ok) {
                    delay(300L)
                    val refreshed = client.scanAllDtcs()
                    _dtcScanResult.value = refreshed.copy(
                        statusMessage = "Trouble codes cleared and MIL reset."
                    )
                    persistActiveSnapshotAndMemory(force = true)
                } else {
                    _dtcScanResult.update {
                        it.copy(isScanning = false, statusMessage = "ECU rejected clear request (ensure Ignition ON, Engine OFF).")
                    }
                }
            }.onFailure { err ->
                _dtcScanResult.update {
                    it.copy(isScanning = false, statusMessage = "Clear failed: ${err.message}")
                }
            }
        }
    }

    fun renameTrip(tripId: String, title: String, notes: String) {
        activeTripRecorder?.takeIf { it.id == tripId }?.updateTitleAndNotes(title, notes)
        val updated = historyRepository.updateTripDetails(tripId, title, notes)
        _savedTrips.value = updated
    }

    fun deleteTrip(tripId: String) {
        if (activeTripRecorder?.id == tripId) return
        val updated = historyRepository.deleteTrip(tripId)
        _savedTrips.value = updated
        _lifetimeStats.value = computeLifetimeStats(updated)
    }

    fun clearAllSavedTrips() {
        val updated = historyRepository.clearAllTrips()
        _savedTrips.value = updated
        _lifetimeStats.value = computeLifetimeStats(updated)
    }

    fun clearCachedVehicleMemory() {
        historyRepository.clearVehicleMemory()
        if (_connectionStatus.value != ConnectionStatus.CONNECTED) {
            _telemetry.value = VehicleTelemetry()
            _telemetryHistory.value = emptyList()
            _dtcScanResult.value = DtcScanResult()
            _isShowingCachedData.value = false
            _cachedTimestampMillis.value = 0L
            _cachedDeviceLabel.value = null
        }
    }

    fun exportTripCsvFile(trip: TripSessionRecord): File {
        return historyRepository.createCsvExportFile(trip, _unitSystem.value)
    }

    fun exportTripGpxFile(trip: TripSessionRecord): File {
        return historyRepository.createGpxExportFile(trip)
    }

    fun exportPrePurchaseAuditFile(report: com.obdpulse.app.model.PrePurchaseAuditReport): File {
        return historyRepository.createAuditReportFile(report, _unitSystem.value)
    }

    fun runExtendedDiagnosticsScan() {
        val client = elmClient
        scope.launch {
            if (client != null) {
                runDtcScanInternal(client)
            }
            advancedFeatures.runExtendedScan(
                client = client,
                dtcSummary = _dtcScanResult.value,
                telemetry = _telemetry.value,
                vehicleType = _telemetry.value.detectedVehicleType
            )
        }
    }

    fun runGuidedServiceRoutine(routine: com.obdpulse.app.model.GuidedServiceRoutine) {
        val client = elmClient
        scope.launch {
            advancedFeatures.runGuidedServiceRoutine(client, routine)
        }
    }

    fun applyCodingOption(
        entry: com.obdpulse.app.model.CarCodingEntry,
        optionLabel: String,
        hexPayload: String
    ) {
        val client = elmClient
        scope.launch {
            advancedFeatures.applyCodingWithBackup(client, entry, optionLabel, hexPayload)
        }
    }

    fun revertCoding(entry: com.obdpulse.app.model.CarCodingEntry) {
        val client = elmClient
        scope.launch {
            advancedFeatures.revertCoding(client, entry)
        }
    }

    fun sendRawCommand(command: String) {
        val clean = command.trim()
        if (clean.isEmpty()) return
        val client = elmClient
        if (client == null) {
            appendTerminalLog(clean, "Not connected to an OBD-II adapter", isError = true)
            return
        }
        scope.launch {
            runCatching {
                val resp = client.sendRawCommand(clean)
                appendTerminalLog(clean, resp.ifBlank { "(empty)" })
            }.onFailure { err ->
                appendTerminalLog(clean, err.message ?: "Command failed", isError = true)
            }
        }
    }

    fun clearTerminalLogs() {
        _terminalLogs.value = emptyList()
    }

    fun acknowledgeAlert(alertId: String) {
        alertEvaluator.acknowledge(alertId)
        _activeAlerts.update { list -> list.map { if (it.id == alertId) it.copy(acknowledged = true) else it } }
        _alertHistory.update { list -> list.map { if (it.id == alertId) it.copy(acknowledged = true) else it } }
    }

    fun acknowledgeAllAlerts() {
        alertEvaluator.acknowledgeAll()
        _activeAlerts.update { list -> list.map { it.copy(acknowledged = true) } }
        _alertHistory.update { list -> list.map { it.copy(acknowledged = true) } }
    }

    fun clearResolvedAlertHistory() {
        alertEvaluator.clearHistory()
        _alertHistory.update { list -> list.filter { it.isActive } }
        saveCurrentVehicleMemory(System.currentTimeMillis())
    }

    // Simulator Fault Injection actions
    fun toggleSimOverheat() = simulatedTransport?.toggleCoolantOverheat()
    fun toggleSimLowBattery() = simulatedTransport?.toggleLowBattery()
    fun toggleSimHighRpm() = simulatedTransport?.toggleHighRpmAndSpeed()
    fun toggleSimLowFuel() = simulatedTransport?.toggleLowFuel()
    fun toggleSimEvPackOverheat() = simulatedTransport?.toggleEvPackOverheat()
    fun toggleSimEvCellImbalance() = simulatedTransport?.toggleEvCellImbalance()
    fun toggleSimEvLowSoc() = simulatedTransport?.toggleEvLowSoc()
    fun toggleSimEvCharging() = simulatedTransport?.toggleEvChargingActive()
    fun injectSimDtc(code: String = "P0300") = simulatedTransport?.injectCheckEngineCode(code)
    fun clearSimFaults() = simulatedTransport?.clearInjectedFaults()

    private fun appendTerminalLog(command: String, response: String, isError: Boolean = false) {
        val entry = TerminalEntry(
            id = System.nanoTime(),
            command = command,
            response = response.trim(),
            timestampMillis = System.currentTimeMillis(),
            isError = isError
        )
        _terminalLogs.update { (listOf(entry) + it).take(60) }
    }

    private fun startForegroundMonitoringService() {
        val intent = Intent(appContext, ObdMonitoringService::class.java).apply {
            action = ObdMonitoringService.ACTION_START
        }
        runCatching {
            ContextCompat.startForegroundService(appContext, intent)
        }
    }

    private fun stopForegroundMonitoringService() {
        val intent = Intent(appContext, ObdMonitoringService::class.java).apply {
            action = ObdMonitoringService.ACTION_STOP
        }
        runCatching {
            appContext.startService(intent)
        }
    }

    private fun computeLifetimeStats(trips: List<TripSessionRecord>): LifetimeVehicleStats {
        if (trips.isEmpty()) return LifetimeVehicleStats()
        return LifetimeVehicleStats(
            totalTrips = trips.size,
            totalDurationMillis = trips.sumOf { it.durationMillis },
            maxSpeedKmh = trips.mapNotNull { it.maxSpeedKmh }.maxOrNull(),
            maxRpm = trips.mapNotNull { it.maxRpm }.maxOrNull(),
            maxCoolantTempC = trips.mapNotNull { it.maxCoolantTempC }.maxOrNull(),
            minBatteryVoltage = trips.mapNotNull { it.minBatteryVoltage }.minOrNull(),
            totalRegenRecoveredKwh = trips.mapNotNull { it.regenRecoveredKwh }.sum(),
            totalAlerts = trips.sumOf { it.alertCount },
            distinctDtcsSeen = trips.flatMap { it.dtcCodes }.distinct()
        )
    }

    companion object {
        private const val AUTO_SAVE_INTERVAL_MS = 10_000L
    }
}
