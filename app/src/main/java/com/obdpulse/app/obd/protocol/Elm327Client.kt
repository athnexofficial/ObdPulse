package com.obdpulse.app.obd.protocol

import com.obdpulse.app.model.CustomEvCanConfig
import com.obdpulse.app.model.DiagnosticTroubleCode
import com.obdpulse.app.model.DtcCategory
import com.obdpulse.app.model.DtcScanResult
import com.obdpulse.app.model.EvUdsProfile
import com.obdpulse.app.model.ObdProtocolOption
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.VehiclePowertrainMode
import com.obdpulse.app.model.VehicleTelemetry
import com.obdpulse.app.obd.transport.ObdTransport
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ElmInitializationInfo(
    val elmVersion: String,
    val protocolName: String,
    val vin: String?,
    val supportedPids: Set<Int>,
    val resolvedVehicleType: ResolvedVehicleType
)

/**
 * Thread-safe ELM327 + UDS Mode 22 command client wrapping any ObdTransport.
 * Automatically adapts polling queries for ICE, Hybrid, and Electric Vehicles.
 */
class Elm327Client(private val transport: ObdTransport) {

    private val commandMutex = Mutex()
    private val evUdsClient = EvUdsClient(transport)

    private var supportedPids: Set<Int> = emptySet()
    private var cachedVin: String? = null
    private var cachedProtocol: String = "Auto"
    private var resolvedType: ResolvedVehicleType = ResolvedVehicleType.ICE
    private var evUdsProfile: EvUdsProfile = EvUdsProfile.AUTO_GENERIC_EV
    private var customEvCanConfig: CustomEvCanConfig = CustomEvCanConfig()
    private var pollCycleCount = 0

    suspend fun initialize(
        protocol: ObdProtocolOption,
        powertrainMode: VehiclePowertrainMode = VehiclePowertrainMode.AUTO,
        evProfile: EvUdsProfile = EvUdsProfile.AUTO_GENERIC_EV,
        customEvConfig: CustomEvCanConfig = CustomEvCanConfig()
    ): ElmInitializationInfo = commandMutex.withLock {
        this.evUdsProfile = evProfile
        this.customEvCanConfig = customEvConfig

        val resetResp = transport.sendCommand("ATZ", timeoutMs = 3500L)
        delay(120L)
        transport.sendCommand("ATE0")
        transport.sendCommand("ATL0")
        transport.sendCommand("ATS0")
        transport.sendCommand("ATH0")
        transport.sendCommand(protocol.atCommand)

        // Probe Mode 01 supported PIDs (block 0x01-0x20, 0x21-0x40, 0x41-0x60)
        val pids = mutableSetOf<Int>()
        val block0 = transport.sendCommand("0100", timeoutMs = 4500L)
        val p0 = ObdResponseParser.parseSupportedPids(0x00, block0)
        pids.addAll(p0)

        if (0x20 in p0) {
            val block20 = transport.sendCommand("0120", timeoutMs = 3000L)
            val p20 = ObdResponseParser.parseSupportedPids(0x20, block20)
            pids.addAll(p20)
            if (0x40 in p20) {
                val block40 = transport.sendCommand("0140", timeoutMs = 3000L)
                pids.addAll(ObdResponseParser.parseSupportedPids(0x40, block40))
            }
        }
        supportedPids = pids

        val protoRaw = runCatching { transport.sendCommand("ATDP") }.getOrNull().orEmpty()
        cachedProtocol = ObdResponseParser.cleanRawLines(protoRaw).firstOrNull()
            ?.takeIf { !ObdResponseParser.isErrorResponse(it) }
            ?: protocol.title

        val vinRaw = runCatching { transport.sendCommand("0902", timeoutMs = 3500L) }.getOrNull().orEmpty()
        cachedVin = ObdResponseParser.parseVin(vinRaw)

        resolvedType = when (powertrainMode) {
            VehiclePowertrainMode.ICE -> ResolvedVehicleType.ICE
            VehiclePowertrainMode.HYBRID -> ResolvedVehicleType.HYBRID
            VehiclePowertrainMode.EV -> ResolvedVehicleType.EV
            VehiclePowertrainMode.AUTO -> {
                val hasCombustionRpm = 0x0C in pids
                val hasHvPid = 0x5B in pids
                val bmsProbe = runCatching { evUdsClient.pollEvBms(evProfile, customEvConfig) }.getOrNull()
                val hasEvTelemetry = hasHvPid || bmsProbe != null
                when {
                    !hasCombustionRpm && (hasEvTelemetry || pids.isNotEmpty()) -> ResolvedVehicleType.EV
                    hasCombustionRpm && hasEvTelemetry -> ResolvedVehicleType.HYBRID
                    else -> ResolvedVehicleType.ICE
                }
            }
        }

        val versionLine = ObdResponseParser.cleanRawLines(resetResp).firstOrNull() ?: "ELM327"
        ElmInitializationInfo(
            elmVersion = versionLine,
            protocolName = cachedProtocol,
            vin = cachedVin,
            supportedPids = supportedPids,
            resolvedVehicleType = resolvedType
        )
    }

    suspend fun updatePowertrainConfiguration(
        powertrainMode: VehiclePowertrainMode,
        evProfile: EvUdsProfile,
        customEvConfig: CustomEvCanConfig
    ): ResolvedVehicleType = commandMutex.withLock {
        this.evUdsProfile = evProfile
        this.customEvCanConfig = customEvConfig
        resolvedType = when (powertrainMode) {
            VehiclePowertrainMode.ICE -> ResolvedVehicleType.ICE
            VehiclePowertrainMode.HYBRID -> ResolvedVehicleType.HYBRID
            VehiclePowertrainMode.EV -> ResolvedVehicleType.EV
            VehiclePowertrainMode.AUTO -> {
                val hasCombustionRpm = 0x0C in supportedPids
                val hasHv = 0x5B in supportedPids || runCatching {
                    evUdsClient.pollEvBms(evProfile, customEvConfig)
                }.getOrNull() != null
                when {
                    !hasCombustionRpm && hasHv -> ResolvedVehicleType.EV
                    hasCombustionRpm && hasHv -> ResolvedVehicleType.HYBRID
                    else -> ResolvedVehicleType.ICE
                }
            }
        }
        resolvedType
    }

    suspend fun pollTelemetry(previous: VehicleTelemetry): VehicleTelemetry = commandMutex.withLock {
        pollCycleCount++

        suspend fun query(pid: ObdPid): Double? {
            if (supportedPids.isNotEmpty() && pid.pidByte !in supportedPids) {
                return null
            }
            val raw = transport.sendCommand(pid.command, timeoutMs = 2000L)
            return ObdResponseParser.parseNumericPid(pid, raw)
        }

        val isIceCapable = resolvedType == ResolvedVehicleType.ICE || resolvedType == ResolvedVehicleType.HYBRID
        val isEvCapable = resolvedType == ResolvedVehicleType.EV || resolvedType == ResolvedVehicleType.HYBRID

        // Universal fast PIDs
        val speed = query(ObdPid.VEHICLE_SPEED)
        val milRaw = transport.sendCommand(ObdPid.MIL_STATUS.command, timeoutMs = 2000L)
        val milPair = ObdResponseParser.parseMilStatus(milRaw)

        // Combustion PIDs (skipped on pure EVs to maximize polling speed)
        val rpm = if (isIceCapable) query(ObdPid.ENGINE_RPM) else null
        val throttle = if (isIceCapable) query(ObdPid.THROTTLE_POS) else null
        val load = if (isIceCapable) query(ObdPid.ENGINE_LOAD) else null
        val coolant = if (isIceCapable) query(ObdPid.COOLANT_TEMP) else null

        val includeSecondary = pollCycleCount == 1 || pollCycleCount % 3 == 0
        val intakeTemp = if (isIceCapable && includeSecondary) query(ObdPid.INTAKE_AIR_TEMP) else if (isIceCapable) previous.intakeAirTempC else null
        val oilTemp = if (isIceCapable && includeSecondary) query(ObdPid.ENGINE_OIL_TEMP) else if (isIceCapable) previous.oilTempC else null
        val map = if (isIceCapable && includeSecondary) query(ObdPid.INTAKE_MAP) else if (isIceCapable) previous.mapKpa else null
        val maf = if (isIceCapable && includeSecondary) query(ObdPid.MAF_AIR_FLOW) else if (isIceCapable) previous.mafGramsPerSec else null
        val fuel = if (isIceCapable && includeSecondary) query(ObdPid.FUEL_LEVEL) else if (isIceCapable) previous.fuelLevelPct else null
        val stft = if (isIceCapable && includeSecondary) query(ObdPid.SHORT_TERM_FUEL_TRIM) else if (isIceCapable) previous.shortTermFuelTrimPct else null
        val ltft = if (isIceCapable && includeSecondary) query(ObdPid.LONG_TERM_FUEL_TRIM) else if (isIceCapable) previous.longTermFuelTrimPct else null
        val timing = if (isIceCapable && includeSecondary) query(ObdPid.TIMING_ADVANCE) else if (isIceCapable) previous.timingAdvanceDeg else null

        // 12V Voltage (universal)
        val voltage = if (includeSecondary || previous.batteryVoltage == null) {
            query(ObdPid.CONTROL_MODULE_VOLTAGE)
                ?: ObdResponseParser.parseElmVoltage(transport.sendCommand("ATRV", timeoutMs = 1500L))
        } else {
            previous.batteryVoltage
        }

        // EV / Hybrid High-Voltage BMS Telemetry
        val bms = if (isEvCapable) {
            runCatching { evUdsClient.pollEvBms(evUdsProfile, customEvCanConfig) }.getOrNull()
        } else {
            null
        }

        VehicleTelemetry(
            rpm = if (isIceCapable) (rpm ?: previous.rpm) else null,
            speedKmh = speed ?: previous.speedKmh,
            coolantTempC = if (isIceCapable) (coolant ?: previous.coolantTempC) else null,
            intakeAirTempC = intakeTemp,
            oilTempC = oilTemp,
            engineLoadPct = if (isIceCapable) (load ?: previous.engineLoadPct) else null,
            throttlePct = if (isIceCapable) (throttle ?: previous.throttlePct) else null,
            mapKpa = map,
            mafGramsPerSec = maf,
            fuelLevelPct = fuel,
            shortTermFuelTrimPct = stft,
            longTermFuelTrimPct = ltft,
            timingAdvanceDeg = timing,
            batteryVoltage = voltage,
            hvSocPct = if (isEvCapable) (bms?.hvSocPct ?: previous.hvSocPct) else null,
            hvSohPct = if (isEvCapable) (bms?.hvSohPct ?: previous.hvSohPct) else null,
            hvVoltage = if (isEvCapable) (bms?.hvVoltage ?: previous.hvVoltage) else null,
            hvCurrentAmps = if (isEvCapable) (bms?.hvCurrentAmps ?: previous.hvCurrentAmps) else null,
            hvPowerKw = if (isEvCapable) (bms?.hvPowerKw ?: previous.hvPowerKw) else null,
            hvBatteryMinTempC = if (isEvCapable) (bms?.hvBatteryMinTempC ?: previous.hvBatteryMinTempC) else null,
            hvBatteryMaxTempC = if (isEvCapable) (bms?.hvBatteryMaxTempC ?: previous.hvBatteryMaxTempC) else null,
            hvCellDeltaMv = if (isEvCapable) (bms?.hvCellDeltaMv ?: previous.hvCellDeltaMv) else null,
            motorTempC = if (isEvCapable) (bms?.motorTempC ?: previous.motorTempC) else null,
            inverterTempC = if (isEvCapable) (bms?.inverterTempC ?: previous.inverterTempC) else null,
            isCharging = if (isEvCapable) (bms?.isCharging ?: false) else false,
            chargingPowerKw = if (isEvCapable) bms?.chargingPowerKw else null,
            estimatedRangeKm = if (isEvCapable) (bms?.estimatedRangeKm ?: previous.estimatedRangeKm) else null,
            detectedVehicleType = resolvedType,
            milOn = milPair?.first ?: previous.milOn,
            ecuDtcCount = milPair?.second ?: previous.ecuDtcCount,
            vin = cachedVin,
            protocolName = cachedProtocol,
            supportedPidCount = supportedPids.size,
            lastUpdatedMillis = System.currentTimeMillis()
        )
    }

    suspend fun scanAllDtcs(): DtcScanResult = commandMutex.withLock {
        val milRaw = transport.sendCommand(ObdPid.MIL_STATUS.command, timeoutMs = 2500L)
        val milPair = ObdResponseParser.parseMilStatus(milRaw)

        val stored = scanCategory(DtcCategory.STORED)
        val pending = scanCategory(DtcCategory.PENDING)
        val permanent = scanCategory(DtcCategory.PERMANENT)

        DtcScanResult(
            milOn = milPair?.first ?: stored.isNotEmpty(),
            ecuReportedCount = milPair?.second ?: stored.size,
            storedCodes = stored,
            pendingCodes = pending,
            permanentCodes = permanent,
            lastScannedMillis = System.currentTimeMillis(),
            isScanning = false,
            statusMessage = if (stored.isEmpty() && pending.isEmpty() && permanent.isEmpty()) {
                "No diagnostic trouble codes detected."
            } else {
                "Found ${stored.size + pending.size + permanent.size} trouble code(s)."
            }
        )
    }

    private suspend fun scanCategory(category: DtcCategory): List<DiagnosticTroubleCode> {
        val raw = transport.sendCommand(category.modeCommand, timeoutMs = 3500L)
        return DtcParser.parseDtcCodes(raw, category)
            .map { code -> DtcDatabase.lookup(code, category) }
    }

    suspend fun clearDtcs(): Boolean = commandMutex.withLock {
        val raw = transport.sendCommand("04", timeoutMs = 4000L)
        val cleaned = raw.uppercase()
        !ObdResponseParser.isErrorResponse(cleaned) && (cleaned.contains("44") || cleaned.contains("OK"))
    }

    suspend fun sendRawCommand(command: String): String = commandMutex.withLock {
        transport.sendCommand(command, timeoutMs = 4000L)
    }
}
