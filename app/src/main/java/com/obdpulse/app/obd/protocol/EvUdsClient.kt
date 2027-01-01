package com.obdpulse.app.obd.protocol

import com.obdpulse.app.model.CustomEvCanConfig
import com.obdpulse.app.model.EvUdsProfile
import com.obdpulse.app.obd.transport.ObdTransport

data class EvBmsSnapshot(
    val hvSocPct: Double? = null,
    val hvSohPct: Double? = null,
    val hvVoltage: Double? = null,
    val hvCurrentAmps: Double? = null,
    val hvPowerKw: Double? = null,
    val hvBatteryMinTempC: Double? = null,
    val hvBatteryMaxTempC: Double? = null,
    val hvCellDeltaMv: Double? = null,
    val motorTempC: Double? = null,
    val inverterTempC: Double? = null,
    val isCharging: Boolean = false,
    val chargingPowerKw: Double? = null,
    val estimatedRangeKm: Double? = null
)

object EvUdsResponseParser {

    /**
     * Flattens ISO-TP multi-frame ELM327 hex response (e.g. `028\r0: 62 01 01 ...\r1: ...`)
     * into raw byte integers starting right at the UDS positive response SID (e.g. 0x62 or 0x61).
     */
    fun extractIsoTpPayloadBytes(rawResponse: String, expectedSidHex: String = "62"): List<Int> {
        if (ObdResponseParser.isErrorResponse(rawResponse)) return emptyList()
        val upper = rawResponse.uppercase()
        if (upper.contains("7F22") || upper.contains("7F 22")) return emptyList()

        val hexBuilder = StringBuilder()
        for (line in ObdResponseParser.cleanRawLines(rawResponse)) {
            val cleaned = line.trim().replace(Regex("^\\d+:"), "").trim()
            // Skip 3-char ISO-TP total length header line such as "024" or "03D"
            if (hexBuilder.isEmpty() && cleaned.matches(Regex("^[0-9A-Fa-f]{3}$"))) {
                continue
            }
            val hexOnly = cleaned.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }
            hexBuilder.append(hexOnly)
        }

        val fullHex = hexBuilder.toString()
        val sidIdx = fullHex.indexOf(expectedSidHex.uppercase())
        if (sidIdx < 0) return emptyList()

        val payloadHex = fullHex.substring(sidIdx)
        return payloadHex.chunked(2)
            .filter { it.length == 2 }
            .mapNotNull { it.toIntOrNull(16) }
    }

    /**
     * Decodes OBD Pulse Generic/Simulator UDS frame `62 F4 10` (20 payload bytes after DID):
     * [0..2]=62 F4 10
     * [3]=SoC*2 (0.5%)
     * [4]=SoH*2 (0.5%)
     * [5..6]=HV Pack Voltage * 10 (V)
     * [7..8]=Signed Current * 10 (A, + discharge / - regen or charging)
     * [9]=Min Temp + 40 (C)
     * [10]=Max Temp + 40 (C)
     * [11..12]=Cell Delta (mV)
     * [13]=Motor Temp + 40 (C)
     * [14]=Inverter Temp + 40 (C)
     * [15]=Flags (bit 0 = charging)
     * [16..17]=Est. Range (km)
     */
    fun parseGenericEvFrame(rawResponse: String): EvBmsSnapshot? {
        val bytes = extractIsoTpPayloadBytes(rawResponse, "62")
        if (bytes.size < 18) return null
        if (bytes[0] != 0x62 || bytes[1] != 0xF4 || bytes[2] != 0x10) return null

        val soc = bytes[3] / 2.0
        val soh = bytes[4] / 2.0
        val packV = ((bytes[5] shl 8) or bytes[6]) / 10.0
        val rawCurrent = ((bytes[7] shl 8) or bytes[8]).toShort().toInt()
        val currentA = rawCurrent / 10.0
        val powerKw = (packV * currentA) / 1000.0
        val minTemp = bytes[9] - 40.0
        val maxTemp = bytes[10] - 40.0
        val deltaMv = ((bytes[11] shl 8) or bytes[12]).toDouble()
        val motorTemp = bytes[13] - 40.0
        val inverterTemp = bytes[14] - 40.0
        val isCharging = (bytes[15] and 0x01) != 0
        val estRangeKm = ((bytes[16] shl 8) or bytes[17]).toDouble()

        return EvBmsSnapshot(
            hvSocPct = soc.coerceIn(0.0, 100.0),
            hvSohPct = soh.coerceIn(0.0, 100.0),
            hvVoltage = packV,
            hvCurrentAmps = currentA,
            hvPowerKw = powerKw,
            hvBatteryMinTempC = minTemp,
            hvBatteryMaxTempC = maxTemp,
            hvCellDeltaMv = deltaMv,
            motorTempC = motorTemp,
            inverterTempC = inverterTemp,
            isCharging = isCharging,
            chargingPowerKw = if (isCharging) kotlin.math.abs(powerKw) else null,
            estimatedRangeKm = estRangeKm
        )
    }

    /**
     * Decodes Hyundai / Kia BMS `22 01 01` multi-frame UDS response (`62 01 01 ...`).
     */
    fun parseHyundaiKiaBms0101(rawResponse: String): EvBmsSnapshot? {
        val bytes = extractIsoTpPayloadBytes(rawResponse, "62")
        if (bytes.size < 26) return null
        if (bytes[0] != 0x62 || bytes[1] != 0x01 || bytes[2] != 0x01) return null

        // Standard Hyundai/Kia BMS PID 220101 byte offsets after 62 01 01:
        val bmsSoc = bytes.getOrNull(4)?.let { it / 2.0 }?.coerceIn(0.0, 100.0)
        val rawCurr = if (bytes.size > 11) ((bytes[10] shl 8) or bytes[11]).toShort().toInt() else null
        val currentA = rawCurr?.let { it / 10.0 }
        val packV = if (bytes.size > 13) (((bytes[12] shl 8) or bytes[13]) / 10.0) else null
        val powerKw = if (packV != null && currentA != null) (packV * currentA) / 1000.0 else null
        val maxTemp = bytes.getOrNull(14)?.toByte()?.toDouble()
        val minTemp = bytes.getOrNull(15)?.toByte()?.toDouble()
        val maxCellV = bytes.getOrNull(22)?.let { it * 20.0 } // mV
        val minCellV = bytes.getOrNull(24)?.let { it * 20.0 } // mV
        val deltaMv = if (maxCellV != null && minCellV != null) kotlin.math.abs(maxCellV - minCellV) else null

        return EvBmsSnapshot(
            hvSocPct = bmsSoc,
            hvVoltage = packV,
            hvCurrentAmps = currentA,
            hvPowerKw = powerKw,
            hvBatteryMinTempC = minTemp,
            hvBatteryMaxTempC = maxTemp,
            hvCellDeltaMv = deltaMv
        )
    }

    /**
     * Decodes Hyundai / Kia BMS `22 01 05` optional State of Health byte pair (`62 01 05 ...`, bytes 27..28 = SoH * 0.1%).
     */
    fun parseHyundaiKiaBms0105Soh(rawResponse: String): Double? {
        val bytes = extractIsoTpPayloadBytes(rawResponse, "62")
        if (bytes.size < 29) return null
        if (bytes[0] != 0x62 || bytes[1] != 0x01 || bytes[2] != 0x05) return null
        val sohRaw = ((bytes[27] and 0xFF) shl 8) or (bytes[28] and 0xFF)
        val soh = sohRaw / 10.0
        return soh.takeIf { it in 10.0..105.0 }
    }

    /**
     * Decodes standard SAE J1979 PID 01 5B (Hybrid/EV battery pack remaining life).
     */
    fun parseStandardPid015B(rawResponse: String): Double? {
        if (ObdResponseParser.isErrorResponse(rawResponse)) return null
        for (line in ObdResponseParser.cleanRawLines(rawResponse)) {
            val hex = line.uppercase().replace(Regex("^\\d+:"), "").filter { it in '0'..'9' || it in 'A'..'F' }
            val idx = hex.indexOf("415B")
            if (idx >= 0 && hex.length >= idx + 6) {
                val byteVal = hex.substring(idx + 4, idx + 6).toIntOrNull(16) ?: return null
                return (byteVal * 100.0) / 255.0
            }
        }
        return null
    }
}

class EvUdsClient(private val transport: ObdTransport) {

    suspend fun pollEvBms(
        profile: EvUdsProfile,
        customConfig: CustomEvCanConfig
    ): EvBmsSnapshot? {
        // 1. Try standard SAE PID 015B first (works on many hybrids/EVs without changing CAN headers)
        val pid5bRaw = runCatching { transport.sendCommand("015B", timeoutMs = 1500L) }.getOrNull().orEmpty()
        val stdSoc = EvUdsResponseParser.parseStandardPid015B(pid5bRaw)

        // 2. Try generic/simulator UDS BMS frame 22F410 (or profile-specific CAN header + command)
        val txHeader = if (profile == EvUdsProfile.TATA_MAHINDRA_CUSTOM) {
            customConfig.txHeader.ifBlank { profile.canTxHeader }
        } else {
            profile.canTxHeader
        }
        val rxFilter = if (profile == EvUdsProfile.TATA_MAHINDRA_CUSTOM) {
            customConfig.rxFilter.ifBlank { profile.canRxFilter }
        } else {
            profile.canRxFilter
        }
        val pollCmd = if (profile == EvUdsProfile.TATA_MAHINDRA_CUSTOM) {
            customConfig.pollCommand.ifBlank { profile.bmsPollCommand }
        } else {
            profile.bmsPollCommand
        }

        val udsSnap: EvBmsSnapshot? = try {
            if (profile == EvUdsProfile.AUTO_GENERIC_EV) {
                val genericRaw = transport.sendCommand("22F410", timeoutMs = 1800L)
                EvUdsResponseParser.parseGenericEvFrame(genericRaw) ?: run {
                    // Fallback probe Hyundai/Kia 7E4 -> 7EC
                    transport.sendCommand("ATSH $txHeader", timeoutMs = 1000L)
                    transport.sendCommand("ATCRA $rxFilter", timeoutMs = 1000L)
                    val hkRaw = transport.sendCommand("220101", timeoutMs = 2000L)
                    val hkSnap = EvUdsResponseParser.parseHyundaiKiaBms0101(hkRaw)
                    if (hkSnap != null) {
                        val sohRaw = runCatching { transport.sendCommand("220105", timeoutMs = 1600L) }.getOrNull().orEmpty()
                        val parsedSoh = EvUdsResponseParser.parseHyundaiKiaBms0105Soh(sohRaw)
                        hkSnap.copy(hvSohPct = parsedSoh ?: hkSnap.hvSohPct)
                    } else {
                        null
                    }
                }
            } else {
                transport.sendCommand("ATSH $txHeader", timeoutMs = 1000L)
                transport.sendCommand("ATCRA $rxFilter", timeoutMs = 1000L)
                val raw = transport.sendCommand(pollCmd, timeoutMs = 2200L)
                EvUdsResponseParser.parseGenericEvFrame(raw) ?: run {
                    val hkSnap = EvUdsResponseParser.parseHyundaiKiaBms0101(raw)
                    if (hkSnap != null && profile == EvUdsProfile.HYUNDAI_KIA_EV) {
                        val sohRaw = runCatching { transport.sendCommand("220105", timeoutMs = 1600L) }.getOrNull().orEmpty()
                        val parsedSoh = EvUdsResponseParser.parseHyundaiKiaBms0105Soh(sohRaw)
                        hkSnap.copy(hvSohPct = parsedSoh ?: hkSnap.hvSohPct)
                    } else {
                        hkSnap
                    }
                }
            }
        } finally {
            // Always restore standard OBD-II broadcast header & clear RX filter
            runCatching {
                transport.sendCommand("ATCRA", timeoutMs = 800L)
                transport.sendCommand("ATSH 7DF", timeoutMs = 800L)
            }
        }

        return when {
            udsSnap != null -> udsSnap.copy(hvSocPct = udsSnap.hvSocPct ?: stdSoc)
            stdSoc != null -> EvBmsSnapshot(hvSocPct = stdSoc)
            else -> null
        }
    }
}
