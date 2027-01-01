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
        transport.sendCommand("ATAT1")
        transport.sendCommand(protocol.atCommand)

        // Probe Mode 01 supported PIDs (with multi-protocol fallback for Indian BS3/BS4/BS6/EV ECUs)
        val pids = mutableSetOf<Int>()
        var block0 = transport.sendCommand("0100", timeoutMs = 4500L)
        var p0 = ObdResponseParser.parseSupportedPids(0x00, block0)
        if (p0.isEmpty() && protocol == ObdProtocolOption.AUTO) {
            val fallbackProtocols = listOf("ATSP6", "ATSP7", "ATSP5", "ATSP3", "ATSP4", "ATSP8")
            for (altProto in fallbackProtocols) {
                transport.sendCommand(altProto, timeoutMs = 1500L)
                val probe = transport.sendCommand("0100", timeoutMs = 3500L)
                val altPids = ObdResponseParser.parseSupportedPids(0x00, probe)
                if (altPids.isNotEmpty() || (!ObdResponseParser.isErrorResponse(probe) && probe.uppercase().contains("41"))) {
                    block0 = probe
                    p0 = altPids
                    break
                }
            }
        }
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
        if (cachedVin.isNullOrBlank()) {
            val udsVinRaw = runCatching { transport.sendCommand("22F190", timeoutMs = 2500L) }.getOrNull().orEmpty()
            cachedVin = ExtendedObdParsers.parseUdsF190Vin(udsVinRaw)
        }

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

    suspend fun pollCustomPids(
        pids: List<com.obdpulse.app.model.CustomPidDefinition>
    ): List<com.obdpulse.app.model.CustomPidReading> = commandMutex.withLock {
        val active = pids.filter { it.enabled }.take(8)
        if (active.isEmpty()) return@withLock emptyList()

        val readings = mutableListOf<com.obdpulse.app.model.CustomPidReading>()
        var customHeaderApplied = false
        try {
            active.forEach { pid ->
                if (pid.canTxHeader.isNotBlank()) {
                    transport.sendCommand("ATSH ${pid.canTxHeader}", timeoutMs = 1000L)
                    if (pid.canRxFilter.isNotBlank()) {
                        transport.sendCommand("ATCRA ${pid.canRxFilter}", timeoutMs = 1000L)
                    } else {
                        transport.sendCommand("ATAR", timeoutMs = 1000L)
                    }
                    customHeaderApplied = true
                } else if (customHeaderApplied) {
                    transport.sendCommand("ATAR", timeoutMs = 1000L)
                    transport.sendCommand("ATSH 7DF", timeoutMs = 1000L)
                    customHeaderApplied = false
                }

                val raw = transport.sendCommand(pid.modeAndPid, timeoutMs = 1600L)
                val dataBytes = ExtendedObdParsers.extractCustomPidDataBytes(raw, pid.modeAndPid)
                val value = CustomPidFormulaEvaluator.evaluate(pid.equation, dataBytes)
                val formatted = when {
                    value == null -> "--"
                    kotlin.math.abs(value) >= 100.0 -> String.format(java.util.Locale.US, "%.0f", value)
                    kotlin.math.abs(value) >= 10.0 -> String.format(java.util.Locale.US, "%.1f", value)
                    else -> String.format(java.util.Locale.US, "%.2f", value)
                }
                readings.add(
                    com.obdpulse.app.model.CustomPidReading(
                        definition = pid,
                        numericValue = value,
                        formattedValue = formatted
                    )
                )
            }
        } finally {
            if (customHeaderApplied) {
                runCatching { transport.sendCommand("ATAR", timeoutMs = 1000L) }
                runCatching { transport.sendCommand("ATSH 7DF", timeoutMs = 1000L) }
            }
        }
        readings
    }

    suspend fun scanExtendedDiagnostics(
        dtcSummary: DtcScanResult,
        telemetry: com.obdpulse.app.model.VehicleTelemetry?,
        vehicleType: com.obdpulse.app.model.ResolvedVehicleType,
        unitSystem: com.obdpulse.app.model.UnitSystem,
        buyerDraft: com.obdpulse.app.model.UsedCarAuditDraft = com.obdpulse.app.model.UsedCarAuditDraft()
    ): com.obdpulse.app.model.ExtendedEcuDiagnostics = commandMutex.withLock {
        val raw0101 = transport.sendCommand("0101", timeoutMs = 2000L)
        val (isCompression, readinessMonitors) = ExtendedObdParsers.parseReadiness0101(raw0101)

        // Reset / Tamper & Odometer inspection counters (PIDs 01 21, 01 30, 01 31, 01 4D, 01 4E, 01 A6)
        val distWithMil = ExtendedObdParsers.parseUInt16Mode01(
            transport.sendCommand("0121", timeoutMs = 1500L),
            "21"
        )?.toDouble()
        val warmups = ExtendedObdParsers.parseUInt8Mode01(
            transport.sendCommand("0130", timeoutMs = 1500L),
            "30"
        )
        val distSinceClear = ExtendedObdParsers.parseUInt16Mode01(
            transport.sendCommand("0131", timeoutMs = 1500L),
            "31"
        )?.toDouble()
        val timeWithMil = ExtendedObdParsers.parseUInt16Mode01(
            transport.sendCommand("014D", timeoutMs = 1500L),
            "4D"
        )
        val timeSinceClear = ExtendedObdParsers.parseUInt16Mode01(
            transport.sendCommand("014E", timeoutMs = 1500L),
            "4E"
        )
        val ecuOdometerKm = ExtendedObdParsers.parseOdometer01A6Km(
            transport.sendCommand("01A6", timeoutMs = 1500L)
        )

        // Ensure 12V battery voltage is captured even on older BS3/BS4 ECUs lacking PID 01 42
        val fresh12V = telemetry?.batteryVoltage ?: run {
            val raw0142 = transport.sendCommand("0142", timeoutMs = 1500L)
            ObdResponseParser.parseNumericPid(ObdPid.CONTROL_MODULE_VOLTAGE, raw0142)
                ?: ObdResponseParser.parseElmVoltage(transport.sendCommand("ATRV", timeoutMs = 1500L))
        }

        // Mode $02 Freeze Frame
        val ffDtcBytes = ExtendedObdParsers.parseFreezeFrameBytes(
            transport.sendCommand("020200", timeoutMs = 1800L),
            "02",
            2
        )
        val ffDtc = if (ffDtcBytes.size >= 2) {
            ExtendedObdParsers.decodeTwoByteDtc(ffDtcBytes[0], ffDtcBytes[1])
        } else {
            null
        }
        val freezeFrame = if (ffDtc != null || dtcSummary.storedCodes.isNotEmpty()) {
            val ffRpm = ExtendedObdParsers.parseFreezeFrameBytes(
                transport.sendCommand("020C00", timeoutMs = 1500L),
                "0C",
                2
            ).takeIf { it.size >= 2 }?.let { ((it[0] * 256) + it[1]) / 4.0 }
            val ffSpeed = ExtendedObdParsers.parseFreezeFrameBytes(
                transport.sendCommand("020D00", timeoutMs = 1500L),
                "0D",
                1
            ).firstOrNull()?.toDouble()
            val ffCoolant = ExtendedObdParsers.parseFreezeFrameBytes(
                transport.sendCommand("020500", timeoutMs = 1500L),
                "05",
                1
            ).firstOrNull()?.let { it - 40.0 }
            val ffLoad = ExtendedObdParsers.parseFreezeFrameBytes(
                transport.sendCommand("020400", timeoutMs = 1500L),
                "04",
                1
            ).firstOrNull()?.let { it * 100.0 / 255.0 }
            val ffThrottle = ExtendedObdParsers.parseFreezeFrameBytes(
                transport.sendCommand("021100", timeoutMs = 1500L),
                "11",
                1
            ).firstOrNull()?.let { it * 100.0 / 255.0 }
            val ffMap = ExtendedObdParsers.parseFreezeFrameBytes(
                transport.sendCommand("020B00", timeoutMs = 1500L),
                "0B",
                1
            ).firstOrNull()?.toDouble()
            val ffMaf = ExtendedObdParsers.parseFreezeFrameBytes(
                transport.sendCommand("021000", timeoutMs = 1500L),
                "10",
                2
            ).takeIf { it.size >= 2 }?.let { ((it[0] * 256) + it[1]) / 100.0 }
            val ffStft = ExtendedObdParsers.parseFreezeFrameBytes(
                transport.sendCommand("020600", timeoutMs = 1500L),
                "06",
                1
            ).firstOrNull()?.let { (it - 128) * 100.0 / 128.0 }
            val ffLtft = ExtendedObdParsers.parseFreezeFrameBytes(
                transport.sendCommand("020700", timeoutMs = 1500L),
                "07",
                1
            ).firstOrNull()?.let { (it - 128) * 100.0 / 128.0 }

            com.obdpulse.app.model.FreezeFrameSnapshot(
                dtcCode = ffDtc ?: dtcSummary.storedCodes.firstOrNull()?.code,
                rpm = ffRpm,
                speedKmh = ffSpeed,
                coolantTempC = ffCoolant,
                engineLoadPct = ffLoad,
                throttlePct = ffThrottle,
                mapKpa = ffMap,
                mafGramsPerSec = ffMaf,
                stftPct = ffStft,
                ltftPct = ffLtft
            )
        } else {
            com.obdpulse.app.model.FreezeFrameSnapshot()
        }

        // Mode $06 On-Board Monitoring Tests (ICE & Hybrid)
        val mode06Results = if (vehicleType == com.obdpulse.app.model.ResolvedVehicleType.EV) {
            emptyList()
        } else {
            listOf("0601", "0621", "063A", "06A1", "06A2").flatMap { midCmd ->
                val raw06 = transport.sendCommand(midCmd, timeoutMs = 1500L)
                ExtendedObdParsers.parseMode06Response(raw06, midCmd.drop(2))
            }
        }

        // Multi-ECU CAN Module Scanner (with UDS 19 02 fallback)
        val ecuModules = scanMultiEcuModulesInternal()

        val clusterKm = buyerDraft.clusterOdometerInput.trim().toDoubleOrNull()?.let { entered ->
            if (unitSystem == com.obdpulse.app.model.UnitSystem.IMPERIAL) entered * 1.609344 else entered
        }
        val combinedTrim = if (telemetry?.shortTermFuelTrimPct != null || telemetry?.longTermFuelTrimPct != null) {
            (telemetry.shortTermFuelTrimPct ?: 0.0) + (telemetry.longTermFuelTrimPct ?: 0.0)
        } else {
            null
        }

        val audit = com.obdpulse.app.obd.analytics.PrePurchaseAuditor.evaluate(
            vehicleLabel = buyerDraft.vehicleLabel,
            askingPriceOrNotes = buyerDraft.askingPriceOrNotes,
            vin = telemetry?.vin ?: cachedVin,
            vehicleType = vehicleType,
            activeDtcs = dtcSummary.storedCodes.map { it.code },
            pendingDtcs = dtcSummary.pendingCodes.map { it.code },
            permanentDtcs = dtcSummary.permanentCodes.map { it.code },
            milOn = dtcSummary.milOn,
            readinessMonitors = readinessMonitors,
            warmupsSinceClear = warmups,
            distanceSinceClearKm = distSinceClear,
            timeSinceClearMinutes = timeSinceClear,
            distanceWithMilKm = distWithMil,
            timeWithMilMinutes = timeWithMil,
            ecuOdometerKm = ecuOdometerKm,
            clusterOdometerKm = clusterKm,
            ecuModules = ecuModules,
            evSohPct = telemetry?.hvSohPct,
            evCellDeltaVolts = telemetry?.hvCellDeltaMv?.div(1000.0),
            evPackVoltageV = telemetry?.hvVoltage,
            evMaxTempC = telemetry?.hvBatteryMaxTempC,
            evEstRangeKm = telemetry?.estimatedRangeKm,
            voltage12V = fresh12V,
            fuelTrimCombinedPct = combinedTrim,
            coolantTempC = telemetry?.coolantTempC,
            idleRpm = telemetry?.rpm,
            mode06FailCount = mode06Results.count { !it.passed },
            freezeFrameDtc = freezeFrame.dtcCode,
            buyerChecklist = buyerDraft.checklist,
            unitSystem = unitSystem
        )

        val respondedEcus = ecuModules.count { it.responded }
        return@withLock com.obdpulse.app.model.ExtendedEcuDiagnostics(
            freezeFrame = freezeFrame,
            isCompressionIgnition = isCompression,
            readinessMonitors = readinessMonitors,
            mode06Results = mode06Results,
            ecuModules = ecuModules,
            prePurchaseAudit = audit,
            isScanning = false,
            lastUpdatedMillis = System.currentTimeMillis(),
            statusMessage = "Deep audit complete: $respondedEcus ECU module(s) responded, Audit score ${audit.overallScore}/100."
        )
    }

    private suspend fun scanMultiEcuModulesInternal(): List<com.obdpulse.app.model.EcuModuleScanResult> {
        val results = mutableListOf<com.obdpulse.app.model.EcuModuleScanResult>()
        try {
            BuiltInCommunityPacks.multiEcuModules.forEach { mod ->
                transport.sendCommand("ATSH ${mod.txHeader}", timeoutMs = 1000L)
                if (mod.rxFilter.isNotBlank()) {
                    transport.sendCommand("ATCRA ${mod.rxFilter}", timeoutMs = 1000L)
                }
                val raw = transport.sendCommand(mod.dtcQueryCommand, timeoutMs = 1800L)
                val upper = raw.uppercase()
                var responded = !ObdResponseParser.isErrorResponse(upper) &&
                    (upper.contains("43") || upper.contains("59") || upper.contains("7F"))
                var dtcs = if (responded && !upper.contains("7F")) {
                    DtcParser.parseDtcCodes(raw, DtcCategory.STORED)
                } else {
                    emptyList()
                }
                // Fallback to ISO 14229 UDS 19 02 09 for modern Indian BS6 / EV controllers
                if (!responded || upper.contains("7F")) {
                    val udsRaw = transport.sendCommand("19 02 09", timeoutMs = 1800L)
                    val udsUpper = udsRaw.uppercase()
                    if (!ObdResponseParser.isErrorResponse(udsUpper) && (udsUpper.contains("59") || udsUpper.contains("7F"))) {
                        responded = true
                        dtcs = ExtendedObdParsers.parseUds1902Dtcs(udsRaw)
                    }
                }
                val note = when {
                    !responded -> "No CAN response on ${mod.txHeader}"
                    dtcs.isEmpty() -> "Healthy (0 DTCs)"
                    else -> "${dtcs.size} fault(s): ${dtcs.joinToString(", ")}"
                }
                results.add(
                    com.obdpulse.app.model.EcuModuleScanResult(
                        module = mod,
                        responded = responded,
                        faultCodes = dtcs,
                        rawStatusNote = note
                    )
                )
            }
        } finally {
            runCatching { transport.sendCommand("ATAR", timeoutMs = 1000L) }
            runCatching { transport.sendCommand("ATSH 7DF", timeoutMs = 1000L) }
        }
        return results
    }

    suspend fun writeCodingWithMandatoryBackup(
        entry: com.obdpulse.app.model.CarCodingEntry,
        optionLabel: String,
        newHexPayload: String
    ): Pair<Boolean, com.obdpulse.app.model.CarCodingBackupRecord?> = commandMutex.withLock {
        try {
            transport.sendCommand("ATSH ${entry.canTxHeader}", timeoutMs = 1000L)
            if (entry.canRxFilter.isNotBlank()) {
                transport.sendCommand("ATCRA ${entry.canRxFilter}", timeoutMs = 1000L)
            }
            val readRaw = transport.sendCommand(entry.readCommand, timeoutMs = 2000L)
            val originalHex = ExtendedObdParsers.extractUdsReadDidHex(readRaw, entry.readCommand)
                ?: return@withLock false to null

            val backup = com.obdpulse.app.model.CarCodingBackupRecord(
                entryId = entry.id,
                title = entry.title,
                platformTag = entry.platformTag,
                originalHexPayload = originalHex,
                appliedHexPayload = newHexPayload.uppercase(),
                appliedOptionLabel = optionLabel,
                timestampMillis = System.currentTimeMillis()
            )

            transport.sendCommand("10 03", timeoutMs = 1500L)
            val writeCmd = "${entry.writePrefix} $newHexPayload".trim()
            val writeRaw = transport.sendCommand(writeCmd, timeoutMs = 2500L)
            val clean = writeRaw.uppercase()
            val ok = !ObdResponseParser.isErrorResponse(clean) && !clean.contains("7F") &&
                (clean.contains("6E") || clean.contains("OK"))
            ok to backup
        } finally {
            runCatching { transport.sendCommand("ATAR", timeoutMs = 1000L) }
            runCatching { transport.sendCommand("ATSH 7DF", timeoutMs = 1000L) }
        }
    }

    suspend fun revertCodingBackup(
        entry: com.obdpulse.app.model.CarCodingEntry,
        backup: com.obdpulse.app.model.CarCodingBackupRecord
    ): Boolean = commandMutex.withLock {
        try {
            transport.sendCommand("ATSH ${entry.canTxHeader}", timeoutMs = 1000L)
            if (entry.canRxFilter.isNotBlank()) {
                transport.sendCommand("ATCRA ${entry.canRxFilter}", timeoutMs = 1000L)
            }
            transport.sendCommand("10 03", timeoutMs = 1500L)
            val revertCmd = "${entry.writePrefix} ${backup.originalHexPayload}".trim()
            val writeRaw = transport.sendCommand(revertCmd, timeoutMs = 2500L)
            val clean = writeRaw.uppercase()
            !ObdResponseParser.isErrorResponse(clean) && !clean.contains("7F") &&
                (clean.contains("6E") || clean.contains("OK"))
        } finally {
            runCatching { transport.sendCommand("ATAR", timeoutMs = 1000L) }
            runCatching { transport.sendCommand("ATSH 7DF", timeoutMs = 1000L) }
        }
    }

    suspend fun executeServiceRoutine(
        routine: com.obdpulse.app.model.GuidedServiceRoutine
    ): Pair<Boolean, String> = commandMutex.withLock {
        try {
            transport.sendCommand("ATSH ${routine.canTxHeader}", timeoutMs = 1000L)
            if (routine.canRxFilter.isNotBlank()) {
                transport.sendCommand("ATCRA ${routine.canRxFilter}", timeoutMs = 1000L)
            }
            val logs = mutableListOf<String>()
            var allOk = true
            routine.commandSequence.forEach { cmd ->
                val raw = transport.sendCommand(cmd, timeoutMs = 2500L)
                val clean = raw.uppercase()
                val err = ObdResponseParser.isErrorResponse(clean) || clean.contains("7F")
                if (err) allOk = false
                logs.add("$cmd -> ${raw.trim().replace("\r", " ")}")
            }
            allOk to logs.joinToString("\n")
        } finally {
            runCatching { transport.sendCommand("ATAR", timeoutMs = 1000L) }
            runCatching { transport.sendCommand("ATSH 7DF", timeoutMs = 1000L) }
        }
    }
}
