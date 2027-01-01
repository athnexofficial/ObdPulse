package com.obdpulse.app.obd.transport

import com.obdpulse.app.model.AdapterType
import com.obdpulse.app.model.EvRegenLevel
import com.obdpulse.app.model.ResolvedVehicleType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

data class SimulatorFaultControls(
    val vehicleType: ResolvedVehicleType = ResolvedVehicleType.ICE,
    val evRegenLevel: EvRegenLevel = EvRegenLevel.LEVEL_2,
    val coolantOverheat: Boolean = false,
    val lowBattery: Boolean = false,
    val highRpmAndSpeed: Boolean = false,
    val lowFuel: Boolean = false,
    val evPackOverheat: Boolean = false,
    val evCellImbalance: Boolean = false,
    val evLowSoc: Boolean = false,
    val evChargingActive: Boolean = false,
    val injectedDtcs: Set<String> = emptySet()
)

/**
 * Full virtual ELM327 v1.5 + SAE J1979 + UDS Mode 22 ECU simulator supporting ICE, Hybrid, and EV
 * vehicle profiles plus interactive fault injection.
 */
class SimulatedObdTransport(
    initialVehicleType: ResolvedVehicleType = ResolvedVehicleType.ICE,
    initialRegenLevel: EvRegenLevel = EvRegenLevel.LEVEL_2
) : ObdTransport {

    override val adapterType: AdapterType = AdapterType.SIMULATOR
    override val deviceLabel: String = "Virtual OBD-II ECU (${initialVehicleType.badge})"

    private val _faults = MutableStateFlow(
        SimulatorFaultControls(
            vehicleType = initialVehicleType,
            evRegenLevel = initialRegenLevel
        )
    )
    val faults: StateFlow<SimulatorFaultControls> = _faults.asStateFlow()

    @Volatile
    private var connected = false
    private var startTimeMs = 0L
    private var headersEnabled = false
    private var echoEnabled = true

    fun setVehicleType(type: ResolvedVehicleType) {
        _faults.update {
            SimulatorFaultControls(vehicleType = type, evRegenLevel = it.evRegenLevel)
        }
    }

    fun setEvRegenLevel(level: EvRegenLevel) {
        _faults.update { it.copy(evRegenLevel = level) }
    }

    fun toggleCoolantOverheat() = _faults.update { it.copy(coolantOverheat = !it.coolantOverheat) }
    fun toggleLowBattery() = _faults.update { it.copy(lowBattery = !it.lowBattery) }
    fun toggleHighRpmAndSpeed() = _faults.update { it.copy(highRpmAndSpeed = !it.highRpmAndSpeed) }
    fun toggleLowFuel() = _faults.update { it.copy(lowFuel = !it.lowFuel) }
    fun toggleEvPackOverheat() = _faults.update { it.copy(evPackOverheat = !it.evPackOverheat) }
    fun toggleEvCellImbalance() = _faults.update { it.copy(evCellImbalance = !it.evCellImbalance) }
    fun toggleEvLowSoc() = _faults.update { it.copy(evLowSoc = !it.evLowSoc) }
    fun toggleEvChargingActive() = _faults.update { it.copy(evChargingActive = !it.evChargingActive) }

    fun injectCheckEngineCode(code: String = "P0300") {
        _faults.update { it.copy(injectedDtcs = it.injectedDtcs + code.uppercase()) }
    }

    fun clearInjectedFaults() {
        _faults.update {
            SimulatorFaultControls(vehicleType = it.vehicleType, evRegenLevel = it.evRegenLevel)
        }
    }

    override suspend fun connect() {
        delay(320L)
        startTimeMs = System.currentTimeMillis()
        connected = true
    }

    override suspend fun disconnect() {
        connected = false
    }

    override fun isConnected(): Boolean = connected

    override suspend fun sendCommand(command: String, timeoutMs: Long): String {
        if (!connected) error("Simulator transport is not connected")
        delay(18L)

        val cmd = command.trim().uppercase().replace(" ", "")
        val f = _faults.value
        val vType = f.vehicleType
        val elapsedSec = (System.currentTimeMillis() - startTimeMs) / 1000.0
        val wave = (sin(elapsedSec * 0.45) + 1.0) / 2.0 // 0.0 .. 1.0
        val signedWave = sin(elapsedSec * 0.55) // -1.0 .. +1.0 (used for EV power draw vs regen)
        val fastWave = (sin(elapsedSec * 1.15 + PI / 3.0) + 1.0) / 2.0

        val extendedPre = SimulatedExtendedEcu.forTransport(this).handleCommand(cmd, vType)
        val body = when {
            cmd == "ATZ" -> {
                echoEnabled = true
                headersEnabled = false
                "ELM327 v1.5 (Simulator)"
            }
            cmd == "ATE0" -> {
                echoEnabled = false
                "OK"
            }
            cmd == "ATE1" -> {
                echoEnabled = true
                "OK"
            }
            cmd in setOf("ATL0", "ATS0", "ATAT1", "ATSP0", "ATSP6", "ATSP7", "ATSP8", "ATSP5", "ATSP4", "ATSP3") -> "OK"
            cmd.startsWith("ATSH") || cmd.startsWith("ATCRA") || cmd == "ATAR" -> {
                extendedPre ?: "OK"
            }
            cmd == "ATH0" -> {
                headersEnabled = false
                "OK"
            }
            cmd == "ATH1" -> {
                headersEnabled = true
                "OK"
            }
            cmd == "ATDP" -> "ISO 15765-4 (CAN 11/500)"
            cmd == "ATRV" -> {
                val voltage = if (f.lowBattery) 11.1 else 14.1 + (fastWave * 0.2)
                "${"%.1f".format(voltage)}V"
            }
            cmd == "0100" -> when (vType) {
                ResolvedVehicleType.EV -> "41 00 80 08 00 01" // 0101, 010D, 0120
                else -> "41 00 BE 3F A8 13"
            }
            cmd == "0120" -> when (vType) {
                ResolvedVehicleType.EV -> "41 20 00 00 00 01" // 0140
                else -> "41 20 80 02 00 01"
            }
            cmd == "0140" -> when (vType) {
                ResolvedVehicleType.EV -> "41 40 40 00 00 20" // 0142, 015B
                ResolvedVehicleType.HYBRID -> "41 40 40 10 00 20" // 0142, 015C, 015B
                ResolvedVehicleType.ICE -> "41 40 40 10 00 00" // 0142, 015C
            }
            cmd == "0101" -> {
                val dtcCount = f.injectedDtcs.size.coerceAtMost(127)
                val milBit = if (dtcCount > 0) 0x80 else 0x00
                val a = (milBit or dtcCount).hex2()
                "41 01 $a 07 65 00"
            }
            cmd == "010D" -> {
                val speed = when {
                    vType == ResolvedVehicleType.EV && f.evChargingActive -> 0
                    f.highRpmAndSpeed -> 144 + (fastWave * 8).roundToInt()
                    else -> (wave * 88).roundToInt()
                }
                "41 0D ${speed.coerceIn(0, 255).hex2()}"
            }
            cmd == "0142" -> {
                val mv = if (f.lowBattery) 11100 else (14150 + fastWave * 180).roundToInt()
                "41 42 ${(mv ushr 8).hex2()} ${(mv and 0xFF).hex2()}"
            }
            cmd == "015B" -> {
                if (vType == ResolvedVehicleType.ICE) {
                    "NO DATA"
                } else {
                    val soc = if (f.evLowSoc) 7.0 else (78.0 - wave * 2.0)
                    val a = (soc * 255.0 / 100.0).roundToInt().coerceIn(0, 255)
                    "41 5B ${a.hex2()}"
                }
            }
            // Combustion / Hybrid PIDs
            cmd == "0104" -> if (vType == ResolvedVehicleType.EV) "NO DATA" else {
                val loadPct = if (f.highRpmAndSpeed) 88.0 + fastWave * 9.0 else 22.0 + wave * 46.0
                val a = (loadPct * 255.0 / 100.0).roundToInt().coerceIn(0, 255)
                "41 04 ${a.hex2()}"
            }
            cmd == "0105" -> if (vType == ResolvedVehicleType.EV) "NO DATA" else {
                val tempC = if (f.coolantOverheat) 111.0 + fastWave * 3.0 else 87.0 + wave * 5.0
                val a = (tempC + 40.0).roundToInt().coerceIn(0, 255)
                "41 05 ${a.hex2()}"
            }
            cmd == "0106" -> if (vType == ResolvedVehicleType.EV) "NO DATA" else {
                val stft = -2.5 + fastWave * 5.5
                val a = ((stft * 128.0 / 100.0) + 128.0).roundToInt().coerceIn(0, 255)
                "41 06 ${a.hex2()}"
            }
            cmd == "0107" -> if (vType == ResolvedVehicleType.EV) "NO DATA" else {
                val ltft = 1.8 + wave * 1.2
                val a = ((ltft * 128.0 / 100.0) + 128.0).roundToInt().coerceIn(0, 255)
                "41 07 ${a.hex2()}"
            }
            cmd == "010B" -> if (vType == ResolvedVehicleType.EV) "NO DATA" else {
                val map = if (f.highRpmAndSpeed) 98 else (32 + wave * 48).roundToInt()
                "41 0B ${map.coerceIn(0, 255).hex2()}"
            }
            cmd == "010C" -> if (vType == ResolvedVehicleType.EV) "NO DATA" else {
                val baseRpm = if (vType == ResolvedVehicleType.HYBRID && wave < 0.25 && !f.highRpmAndSpeed) {
                    0.0 // EV glide phase in hybrid
                } else if (f.highRpmAndSpeed) {
                    6650.0 + fastWave * 320.0
                } else {
                    850.0 + wave * 2450.0
                }
                val raw = (baseRpm * 4.0).roundToInt().coerceIn(0, 65535)
                "41 0C ${(raw ushr 8).hex2()} ${(raw and 0xFF).hex2()}"
            }
            cmd == "010E" -> if (vType == ResolvedVehicleType.EV) "NO DATA" else {
                val timing = 12.0 + wave * 14.0
                val a = ((timing + 64.0) * 2.0).roundToInt().coerceIn(0, 255)
                "41 0E ${a.hex2()}"
            }
            cmd == "010F" -> if (vType == ResolvedVehicleType.EV) "NO DATA" else {
                val iat = if (f.coolantOverheat) 52.0 else 28.0 + wave * 7.0
                val a = (iat + 40.0).roundToInt().coerceIn(0, 255)
                "41 0F ${a.hex2()}"
            }
            cmd == "0110" -> if (vType == ResolvedVehicleType.EV) "NO DATA" else {
                val maf = if (f.highRpmAndSpeed) 96.0 + fastWave * 14.0 else 3.8 + wave * 34.0
                val raw = (maf * 100.0).roundToInt().coerceIn(0, 65535)
                "41 10 ${(raw ushr 8).hex2()} ${(raw and 0xFF).hex2()}"
            }
            cmd == "0111" -> if (vType == ResolvedVehicleType.EV) "NO DATA" else {
                val throttle = if (f.highRpmAndSpeed) 84.0 else 14.0 + wave * 32.0
                val a = (throttle * 255.0 / 100.0).roundToInt().coerceIn(0, 255)
                "41 11 ${a.hex2()}"
            }
            cmd == "012F" -> if (vType == ResolvedVehicleType.EV) "NO DATA" else {
                val fuel = if (f.lowFuel) 7.0 else 64.0
                val a = (fuel * 255.0 / 100.0).roundToInt().coerceIn(0, 255)
                "41 2F ${a.hex2()}"
            }
            cmd == "015C" -> if (vType == ResolvedVehicleType.EV) "NO DATA" else {
                val oil = if (f.coolantOverheat) 134.0 + fastWave * 3.0 else 94.0 + wave * 6.0
                val a = (oil + 40.0).roundToInt().coerceIn(0, 255)
                "41 5C ${a.hex2()}"
            }
            // EV / Hybrid UDS BMS Frame (62 F4 10)
            cmd == "22F410" || (cmd == "220101" && vType != ResolvedVehicleType.ICE) -> {
                if (vType == ResolvedVehicleType.ICE) {
                    "7F 22 31"
                } else {
                    encodeGenericEvUdsFrame(f, wave, signedWave, fastWave)
                }
            }
            cmd == "0101" && f.injectedDtcs.isEmpty() && extendedPre != null -> extendedPre
            cmd == "03" -> extendedPre ?: encodeDtcResponse("43", f.injectedDtcs.toList())
            cmd == "07" -> encodeDtcResponse("47", if (f.injectedDtcs.isNotEmpty()) listOf("P0171") else emptyList())
            cmd == "0A" -> encodeDtcResponse("4A", emptyList())
            cmd == "04" -> {
                _faults.update { it.copy(injectedDtcs = emptySet()) }
                "44"
            }
            cmd == "0902" -> when (vType) {
                ResolvedVehicleType.EV -> encodeVinIsoTp("5YJ3E1EA1NF098765")
                ResolvedVehicleType.HYBRID -> encodeVinIsoTp("JTDKARFU3H3012345")
                ResolvedVehicleType.ICE -> "014\r0: 49 02 01 31 48 47\r1: 43 4D 38 32 36 33 33\r2: 41 30 30 34 33 35 32"
            }
            else -> extendedPre ?: "?"
        }

        return if (echoEnabled && cmd != "ATZ") "$cmd\r$body\r>" else "$body\r>"
    }

    private fun encodeGenericEvUdsFrame(
        f: SimulatorFaultControls,
        wave: Double,
        signedWave: Double,
        fastWave: Double
    ): String {
        val soc = if (f.evLowSoc) 7.0 else (78.0 - wave * 1.5)
        val soh = 96.5
        val packV = if (f.evLowSoc) 348.0 else 392.0 - (signedWave * 6.0)
        val regenPeakAmps = when (f.evRegenLevel) {
            EvRegenLevel.LEVEL_0 -> 10.0
            EvRegenLevel.LEVEL_1 -> 42.0
            EvRegenLevel.LEVEL_2 -> 82.0
            EvRegenLevel.LEVEL_3 -> 124.0
            EvRegenLevel.ONE_PEDAL -> 150.0
        }
        val currentA = when {
            f.evChargingActive -> -112.0 // ~44 kW DC fast charge
            f.highRpmAndSpeed -> 215.0 // ~84 kW hard acceleration
            signedWave >= 0.0 -> signedWave * 95.0 // +37 kW drive acceleration
            else -> signedWave * regenPeakAmps // Regen current scaled by active EV regen level
        }
        val minTemp = if (f.evPackOverheat) 49.0 else 28.0 + wave * 3.0
        val maxTemp = if (f.evPackOverheat) 54.0 + fastWave * 2.0 else 31.0 + wave * 4.0
        val deltaMv = if (f.evCellImbalance) 105 else (12 + (fastWave * 10).roundToInt())
        val motorTemp = if (f.evPackOverheat) 108.0 else 44.0 + wave * 14.0
        val invTemp = if (f.evPackOverheat) 96.0 else 38.0 + wave * 10.0
        val flags = if (f.evChargingActive) 0x01 else 0x00
        val estRangeKm = ((soc / 100.0) * 410.0).roundToInt()

        val socByte = (soc * 2.0).roundToInt().coerceIn(0, 200)
        val sohByte = (soh * 2.0).roundToInt().coerceIn(0, 200)
        val packVRaw = (packV * 10.0).roundToInt().coerceIn(0, 65535)
        val currentRaw = (currentA * 10.0).roundToInt().toShort().toInt() and 0xFFFF
        val minTByte = (minTemp + 40.0).roundToInt().coerceIn(0, 255)
        val maxTByte = (maxTemp + 40.0).roundToInt().coerceIn(0, 255)
        val motorByte = (motorTemp + 40.0).roundToInt().coerceIn(0, 255)
        val invByte = (invTemp + 40.0).roundToInt().coerceIn(0, 255)

        val bytes = listOf(
            0x62, 0xF4, 0x10,
            socByte, sohByte,
            (packVRaw ushr 8) and 0xFF, packVRaw and 0xFF,
            (currentRaw ushr 8) and 0xFF, currentRaw and 0xFF,
            minTByte, maxTByte,
            (deltaMv ushr 8) and 0xFF, deltaMv and 0xFF,
            motorByte, invByte,
            flags,
            (estRangeKm ushr 8) and 0xFF, estRangeKm and 0xFF
        ).map { it.hex2() }

        return formatIsoTp(bytes)
    }

    private fun encodeVinIsoTp(vin: String): String {
        val bytes = listOf("49", "02", "01") + vin.map { it.code.hex2() }
        return formatIsoTp(bytes)
    }

    private fun formatIsoTp(bytes: List<String>): String {
        val totalLen = bytes.size.toString(16).uppercase().padStart(3, '0')
        val frames = mutableListOf(totalLen)
        var idx = 0
        var frameNum = 0
        while (idx < bytes.size) {
            val take = if (frameNum == 0) 6 else 7
            val chunk = bytes.subList(idx, (idx + take).coerceAtMost(bytes.size))
            frames += "$frameNum: ${chunk.joinToString(" ")}"
            idx += take
            frameNum++
        }
        return frames.joinToString("\r")
    }

    private fun encodeDtcResponse(header: String, codes: List<String>): String {
        if (codes.isEmpty()) return "$header 00"
        val encodedPairs = codes.mapNotNull { encodeDtc(it) }
        val countHex = encodedPairs.size.hex2()
        val payloadBytes = listOf(header, countHex) + encodedPairs.flatMap { listOf(it.first.hex2(), it.second.hex2()) }
        return if (payloadBytes.size <= 7) {
            payloadBytes.joinToString(" ")
        } else {
            formatIsoTp(payloadBytes)
        }
    }

    private fun encodeDtc(code: String): Pair<Int, Int>? {
        val c = code.trim().uppercase()
        if (c.length != 5) return null
        val prefixBits = when (c[0]) {
            'P' -> 0
            'C' -> 1
            'B' -> 2
            'U' -> 3
            else -> return null
        }
        val d2 = c[1].digitToIntOrNull() ?: return null
        val d3 = c[2].digitToIntOrNull(16) ?: return null
        val d4 = c[3].digitToIntOrNull(16) ?: return null
        val d5 = c[4].digitToIntOrNull(16) ?: return null
        val b1 = (prefixBits shl 6) or ((d2 and 0x03) shl 4) or (d3 and 0x0F)
        val b2 = ((d4 and 0x0F) shl 4) or (d5 and 0x0F)
        return b1 to b2
    }

    private fun Int.hex2(): String = toString(16).uppercase().padStart(2, '0')
}
