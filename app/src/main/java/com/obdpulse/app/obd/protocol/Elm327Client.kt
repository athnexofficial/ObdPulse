package com.obdpulse.app.obd.protocol

import com.obdpulse.app.model.DiagnosticTroubleCode
import com.obdpulse.app.model.DtcCategory
import com.obdpulse.app.model.DtcScanResult
import com.obdpulse.app.model.ObdProtocolOption
import com.obdpulse.app.model.VehicleTelemetry
import com.obdpulse.app.obd.transport.ObdTransport
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ElmInitializationInfo(
    val elmVersion: String,
    val protocolName: String,
    val vin: String?,
    val supportedPids: Set<Int>
)

class Elm327Client(private val transport: ObdTransport) {

    private val commandMutex = Mutex()
    private var supportedPids: Set<Int> = emptySet()
    private var cachedVin: String? = null
    private var cachedProtocol: String = "Auto"
    private var pollCycleCount = 0

    suspend fun initialize(protocol: ObdProtocolOption): ElmInitializationInfo = commandMutex.withLock {
        val resetResp = transport.sendCommand("ATZ", timeoutMs = 3500L)
        delay(120L)
        transport.sendCommand("ATE0")
        transport.sendCommand("ATL0")
        transport.sendCommand("ATS0")
        transport.sendCommand("ATH0")
        transport.sendCommand(protocol.atCommand)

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

        val versionLine = ObdResponseParser.cleanRawLines(resetResp).firstOrNull() ?: "ELM327"
        ElmInitializationInfo(
            elmVersion = versionLine,
            protocolName = cachedProtocol,
            vin = cachedVin,
            supportedPids = supportedPids
        )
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

        val rpm = query(ObdPid.ENGINE_RPM)
        val speed = query(ObdPid.VEHICLE_SPEED)
        val throttle = query(ObdPid.THROTTLE_POS)
        val load = query(ObdPid.ENGINE_LOAD)
        val coolant = query(ObdPid.COOLANT_TEMP)

        val milRaw = transport.sendCommand(ObdPid.MIL_STATUS.command, timeoutMs = 2000L)
        val milPair = ObdResponseParser.parseMilStatus(milRaw)

        val includeSecondary = pollCycleCount == 1 || pollCycleCount % 3 == 0
        val intakeTemp = if (includeSecondary) query(ObdPid.INTAKE_AIR_TEMP) else previous.intakeAirTempC
        val oilTemp = if (includeSecondary) query(ObdPid.ENGINE_OIL_TEMP) else previous.oilTempC
        val map = if (includeSecondary) query(ObdPid.INTAKE_MAP) else previous.mapKpa
        val maf = if (includeSecondary) query(ObdPid.MAF_AIR_FLOW) else previous.mafGramsPerSec
        val fuel = if (includeSecondary) query(ObdPid.FUEL_LEVEL) else previous.fuelLevelPct
        val stft = if (includeSecondary) query(ObdPid.SHORT_TERM_FUEL_TRIM) else previous.shortTermFuelTrimPct
        val ltft = if (includeSecondary) query(ObdPid.LONG_TERM_FUEL_TRIM) else previous.longTermFuelTrimPct
        val timing = if (includeSecondary) query(ObdPid.TIMING_ADVANCE) else previous.timingAdvanceDeg

        val voltage = if (includeSecondary || previous.batteryVoltage == null) {
            query(ObdPid.CONTROL_MODULE_VOLTAGE)
                ?: ObdResponseParser.parseElmVoltage(transport.sendCommand("ATRV", timeoutMs = 1500L))
        } else {
            previous.batteryVoltage
        }

        VehicleTelemetry(
            rpm = rpm ?: previous.rpm,
            speedKmh = speed ?: previous.speedKmh,
            coolantTempC = coolant ?: previous.coolantTempC,
            intakeAirTempC = intakeTemp,
            oilTempC = oilTemp,
            engineLoadPct = load ?: previous.engineLoadPct,
            throttlePct = throttle ?: previous.throttlePct,
            mapKpa = map,
            mafGramsPerSec = maf,
            fuelLevelPct = fuel,
            shortTermFuelTrimPct = stft,
            longTermFuelTrimPct = ltft,
            timingAdvanceDeg = timing,
            batteryVoltage = voltage,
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
