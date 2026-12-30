package com.obdpulse.app.obd

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.obdpulse.app.alerts.AlertNotifier
import com.obdpulse.app.alerts.LiveAlertEvaluator
import com.obdpulse.app.data.SettingsRepository
import com.obdpulse.app.data.VehicleHistoryRepository
import com.obdpulse.app.model.AdapterType
import com.obdpulse.app.model.AlertPreferences
import com.obdpulse.app.model.AlertRule
import com.obdpulse.app.model.ConnectionStatus
import com.obdpulse.app.model.DtcScanResult
import com.obdpulse.app.model.LifetimeVehicleStats
import com.obdpulse.app.model.LiveAlertEvent
import com.obdpulse.app.model.ObdDeviceItem
import com.obdpulse.app.model.ObdProtocolOption
import com.obdpulse.app.model.PollingSpeed
import com.obdpulse.app.model.SavedVehicleMemory
import com.obdpulse.app.model.TelemetrySample
import com.obdpulse.app.model.TerminalEntry
import com.obdpulse.app.model.TripSessionRecord
import com.obdpulse.app.model.TripSessionRecorder
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehicleTelemetry
import com.obdpulse.app.model.WifiConfig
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

class ObdSessionManager(
    private val appContext: Context,
    private val settingsRepository: SettingsRepository,
    private val historyRepository: VehicleHistoryRepository,
    private val alertNotifier: AlertNotifier,
    val bluetoothScanner: BluetoothDeviceScanner
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val alertEvaluator = LiveAlertEvaluator()

    private val _selectedAdapterType = MutableStateFlow(settingsRepository.loadAdapterType())
    val selectedAdapterType: StateFlow<AdapterType> = _selectedAdapterType.asStateFlow()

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

    private var activeTransport: ObdTransport? = null
    private var simulatedTransport: SimulatedObdTransport? = null
    private var elmClient: Elm327Client? = null
    private var connectionJob: Job? = null
    private var simulatorObserverJob: Job? = null
    private var activeTripRecorder: TripSessionRecorder? = null
    private var lastAutoSaveMillis: Long = 0L

    @Volatile
    private var manualDisconnectRequested = false
    private var lastAutoDtcCount = -1
    private var lastAutoMilState = false

    init {
        restoreSavedVehicleMemory()
    }

    private fun restoreSavedVehicleMemory() {
        val memory = historyRepository.loadVehicleMemory()
        val trips = historyRepository.loadTrips()
        _savedTrips.value = trips
        _lifetimeStats.value = computeLifetimeStats(trips)

        if (memory.hasSavedData) {
            _telemetry.value = memory.lastTelemetry
            _telemetryHistory.value = memory.lastTelemetryHistory
            _dtcScanResult.value = memory.lastDtcScanResult
            _alertHistory.value = memory.savedAlertHistory
            alertEvaluator.seedSavedHistory(memory.savedAlertHistory)
            _isShowingCachedData.value = true
            _cachedTimestampMillis.value = memory.lastUpdatedMillis
            _cachedDeviceLabel.value = memory.lastDeviceLabel
        }
    }

    fun selectAdapterType(type: AdapterType) {
        _selectedAdapterType.value = type
        settingsRepository.saveAdapterType(type)
        if (type == AdapterType.BLUETOOTH_CLASSIC || type == AdapterType.BLUETOOTH_LE) {
            bluetoothScanner.loadPairedDevices(type)
        }
    }

    fun toggleUnitSystem() {
        val next = if (_unitSystem.value == UnitSystem.METRIC) UnitSystem.IMPERIAL else UnitSystem.METRIC
        _unitSystem.value = next
        settingsRepository.saveUnitSystem(next)
    }

    fun setUnitSystem(unitSystem: UnitSystem) {
        _unitSystem.value = unitSystem
        settingsRepository.saveUnitSystem(unitSystem)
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

    fun connectSimulator() {
        val sim = SimulatedObdTransport()
        simulatedTransport = sim
        simulatorObserverJob?.cancel()
        simulatorObserverJob = scope.launch {
            sim.faults.collect { _simulatorFaults.value = it }
        }
        selectAdapterType(AdapterType.SIMULATOR)
        connectWithTransport(sim)
    }

    fun connectWifi(host: String, port: Int) {
        updateWifiConfig(host, port)
        selectAdapterType(AdapterType.WIFI)
        connectWithTransport(WifiObdTransport(host, port))
    }

    fun connectBluetoothDevice(device: ObdDeviceItem, preferredType: AdapterType = device.adapterType) {
        bluetoothScanner.stopScan()
        selectAdapterType(preferredType)
        val transport: ObdTransport = when (preferredType) {
            AdapterType.BLUETOOTH_LE -> BleObdTransport(appContext, device.address, device.name)
            else -> BluetoothClassicObdTransport(appContext, device.address, device.name)
        }
        connectWithTransport(transport)
    }

    private fun connectWithTransport(transport: ObdTransport) {
        finalizeAndPersistActiveTrip()
        connectionJob?.cancel()
        manualDisconnectRequested = false
        _lastError.value = null
        _connectedDeviceLabel.value = transport.deviceLabel
        _connectionStatus.value = ConnectionStatus.CONNECTING
        alertEvaluator.resetSession()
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
                val initInfo = client.initialize(_protocolOption.value)

                _isShowingCachedData.value = false
                _telemetryHistory.value = emptyList()
                _dtcScanResult.value = DtcScanResult()
                _telemetry.value = VehicleTelemetry(
                    vin = initInfo.vin,
                    protocolName = initInfo.protocolName,
                    supportedPidCount = initInfo.supportedPids.size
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

                appendTerminalLog("ATZ / INIT", "OK · ${initInfo.elmVersion} · ${initInfo.protocolName} · ${initInfo.supportedPids.size} PIDs")

                _connectionStatus.value = ConnectionStatus.CONNECTED
                if (_alertPreferences.value.backgroundMonitoringEnabled) {
                    startForegroundMonitoringService()
                }

                runDtcScanInternal(client)

                while (isActive && !manualDisconnectRequested && transport.isConnected()) {
                    val current = _telemetry.value
                    val updated = client.pollTelemetry(current)
                    _telemetry.value = updated

                    val sample = TelemetrySample(
                        timestampMillis = updated.lastUpdatedMillis,
                        rpm = updated.rpm?.toFloat(),
                        speedKmh = updated.speedKmh?.toFloat(),
                        coolantTempC = updated.coolantTempC?.toFloat(),
                        batteryVoltage = updated.batteryVoltage?.toFloat(),
                        engineLoadPct = updated.engineLoadPct?.toFloat(),
                        mafGramsPerSec = updated.mafGramsPerSec?.toFloat()
                    )
                    _telemetryHistory.update { existing ->
                        (existing + sample).takeLast(120)
                    }
                    recorder.recordSample(updated, sample)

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

                    val tripAlerts = evalResult.history.filter { it.timestampMillis >= recorder.startTimeMillis }
                    recorder.recordAlerts(tripAlerts)

                    if (evalResult.newlyTriggered.isNotEmpty()) {
                        alertNotifier.notifyAlerts(evalResult.newlyTriggered, _alertPreferences.value)
                        persistActiveSnapshotAndMemory(force = true)
                    } else {
                        persistActiveSnapshotAndMemory(force = false)
                    }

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
            alertNotifier.notifyAlerts(eval.newlyTriggered, _alertPreferences.value)
        }
        finalizeAndPersistActiveTrip()
        stopForegroundMonitoringService()
    }

    fun disconnect() {
        manualDisconnectRequested = true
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

    fun toggleSimOverheat() = simulatedTransport?.toggleCoolantOverheat()
    fun toggleSimLowBattery() = simulatedTransport?.toggleLowBattery()
    fun toggleSimHighRpm() = simulatedTransport?.toggleHighRpmAndSpeed()
    fun toggleSimLowFuel() = simulatedTransport?.toggleLowFuel()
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
            totalAlerts = trips.sumOf { it.alertCount },
            distinctDtcsSeen = trips.flatMap { it.dtcCodes }.distinct()
        )
    }

    companion object {
        private const val AUTO_SAVE_INTERVAL_MS = 10_000L
    }
}
