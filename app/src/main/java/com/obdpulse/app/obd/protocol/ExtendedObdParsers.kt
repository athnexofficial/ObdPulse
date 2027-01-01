package com.obdpulse.app.obd.protocol

import com.obdpulse.app.model.Mode06TestResult
import com.obdpulse.app.model.ReadinessMonitorStatus
import java.util.Locale

/**
 * SAE J1979 & UDS extended parsers for v1.4.0 features:
 * - Mode 01 PID 01 I/M Emissions Readiness monitors
 * - Mode 02 Freeze Frame snapshot bytes & DTC decoding
 * - Mode 06 On-Board Monitoring self-tests
 * - Generic Custom / Extended PID response byte extraction
 */
object ExtendedObdParsers {

    fun extractMode01DataBytes(raw: String, pidHex: String): List<Int> {
        if (ObdResponseParser.isErrorResponse(raw)) return emptyList()
        val pidByte = pidHex.uppercase(Locale.US).takeLast(2).toIntOrNull(16) ?: return emptyList()
        val bytes = extractAllHexBytes(raw)
        for (i in 0 until bytes.size - 1) {
            if (bytes[i] == 0x41 && bytes[i + 1] == pidByte) {
                return bytes.drop(i + 2)
            }
        }
        return emptyList()
    }

    fun parseUInt8Mode01(raw: String, pidHex: String): Int? {
        return extractMode01DataBytes(raw, pidHex).firstOrNull()
    }

    fun parseUInt16Mode01(raw: String, pidHex: String): Int? {
        val bytes = extractMode01DataBytes(raw, pidHex)
        if (bytes.size < 2) return null
        return ((bytes[0] and 0xFF) shl 8) or (bytes[1] and 0xFF)
    }

    /**
     * Parses SAE J1979 PID 01 A6 4-byte ECU odometer (0.1 km per bit).
     */
    fun parseOdometer01A6Km(raw: String): Double? {
        val bytes = extractMode01DataBytes(raw, "A6")
        if (bytes.size < 4) return null
        val rawLong = ((bytes[0].toLong() and 0xFFL) shl 24) or
            ((bytes[1].toLong() and 0xFFL) shl 16) or
            ((bytes[2].toLong() and 0xFFL) shl 8) or
            (bytes[3].toLong() and 0xFFL)
        return rawLong / 10.0
    }

    /**
     * Parses PID 01 01 bytes [A, B, C, D] into Compression Ignition flag + ReadinessMonitorStatus list.
     */
    fun parseReadiness0101(raw: String): Pair<Boolean, List<ReadinessMonitorStatus>> {
        val bytes = extractMode01DataBytes(raw, "01")
        if (bytes.size < 4) return false to emptyList()

        val b = bytes[1]
        val c = bytes[2]
        val d = bytes[3]
        val isCompression = (b and 0x08) != 0

        val monitors = mutableListOf<ReadinessMonitorStatus>()

        // Continuous tests (Byte B bits 0..2 supported, bits 4..6 incomplete)
        fun addContinuous(bit: Int, title: String) {
            val supported = (b and (1 shl bit)) != 0
            val incomplete = (b and (1 shl (bit + 4))) != 0
            if (supported) {
                monitors.add(
                    ReadinessMonitorStatus(
                        name = title,
                        isSupported = true,
                        isComplete = !incomplete
                    )
                )
            }
        }
        addContinuous(0, "Misfire Monitoring")
        addContinuous(1, "Fuel System")
        addContinuous(2, "Comprehensive Components")

        // Non-continuous monitors (Byte C supported, Byte D 1 = incomplete / 0 = complete)
        val bitNames = if (isCompression) {
            mapOf(
                0 to "NMHC Catalyst",
                1 to "NOx / SCR Aftertreatment",
                3 to "Boost Pressure System",
                5 to "Exhaust Gas Sensor",
                6 to "PM Filter Monitoring",
                7 to "EGR and/or VVT System"
            )
        } else {
            mapOf(
                0 to "Catalyst Efficiency",
                1 to "Heated Catalyst",
                2 to "Evaporative (EVAP) System",
                3 to "Secondary Air System",
                5 to "Oxygen (O2) Sensor",
                6 to "O2 Sensor Heater",
                7 to "EGR / VVT System"
            )
        }

        bitNames.forEach { (bit, label) ->
            val supported = (c and (1 shl bit)) != 0
            if (supported) {
                val incomplete = (d and (1 shl bit)) != 0
                monitors.add(
                    ReadinessMonitorStatus(
                        name = label,
                        isSupported = true,
                        isComplete = !incomplete
                    )
                )
            }
        }

        return isCompression to monitors
    }

    /**
     * Extracts Mode $02 Freeze Frame data bytes for a given PID (handles both frame-echoed CAN
     * responses like `42 02 00 01 71` and direct responses like `42 02 01 71`).
     */
    fun parseFreezeFrameBytes(raw: String, pidHex: String, expectedDataBytes: Int): List<Int> {
        if (ObdResponseParser.isErrorResponse(raw)) return emptyList()
        val pidByte = pidHex.uppercase(Locale.US).takeLast(2).toIntOrNull(16) ?: return emptyList()
        val allBytes = extractAllHexBytes(raw)
        if (allBytes.size < 3) return emptyList()

        for (i in 0 until allBytes.size - 2) {
            if (allBytes[i] == 0x42 && allBytes[i + 1] == pidByte) {
                val tail = allBytes.drop(i + 2)
                return if (tail.size > expectedDataBytes && tail[0] == 0x00) {
                    tail.drop(1).take(expectedDataBytes)
                } else {
                    tail.take(expectedDataBytes)
                }
            }
        }
        return emptyList()
    }

    fun decodeTwoByteDtc(b0: Int, b1: Int): String? {
        if (b0 == 0 && b1 == 0) return null
        val prefix = when ((b0 ushr 6) and 0x03) {
            0 -> 'P'
            1 -> 'C'
            2 -> 'B'
            else -> 'U'
        }
        val d1 = (b0 ushr 4) and 0x03
        val d2 = b0 and 0x0F
        val d3 = (b1 ushr 4) and 0x0F
        val d4 = b1 and 0x0F
        return "$prefix$d1${d2.toString(16).uppercase(Locale.US)}${d3.toString(16).uppercase(Locale.US)}${d4.toString(16).uppercase(Locale.US)}"
    }

    /**
     * Parses SAE J1979 CAN Mode $06 (46 MID TID UAS VAL_H VAL_L MIN_H MIN_L MAX_H MAX_L) frames.
     */
    fun parseMode06Response(raw: String, queriedMidHex: String): List<Mode06TestResult> {
        if (ObdResponseParser.isErrorResponse(raw)) return emptyList()
        val bytes: List<Int> = EvUdsResponseParser.extractIsoTpPayloadBytes(raw, expectedSidHex = "46")
            .takeIf { it.isNotEmpty() }
            ?: extractAllHexBytes(raw)
        if (bytes.size < 10) return emptyList()

        val results = mutableListOf<Mode06TestResult>()
        var idx = 0
        while (idx <= bytes.size - 10) {
            if (bytes[idx] == 0x46) {
                val mid = bytes[idx + 1]
                val tid = bytes[idx + 2]
                val uas = bytes[idx + 3]
                val rawVal = ((bytes[idx + 4] and 0xFF) shl 8) or (bytes[idx + 5] and 0xFF)
                val rawMin = ((bytes[idx + 6] and 0xFF) shl 8) or (bytes[idx + 7] and 0xFF)
                val rawMax = ((bytes[idx + 8] and 0xFF) shl 8) or (bytes[idx + 9] and 0xFF)

                val (scale, unit) = uasScaleAndUnit(uas)
                val measured = rawVal * scale
                val minLimit = rawMin * scale
                val maxLimit = rawMax * scale
                val passed = rawVal in rawMin..rawMax

                val midHex = mid.toString(16).padStart(2, '0').uppercase(Locale.US)
                val tidHex = tid.toString(16).padStart(2, '0').uppercase(Locale.US)
                results.add(
                    Mode06TestResult(
                        testIdHex = "$$midHex",
                        componentIdHex = "$$tidHex",
                        title = mode06MonitorTitle(midHex.ifBlank { queriedMidHex }),
                        measuredValue = measured,
                        minLimit = minLimit,
                        maxLimit = maxLimit,
                        unit = unit,
                        passed = passed
                    )
                )
                idx += 10
            } else {
                idx++
            }
        }
        return results
    }

    /**
     * Generic payload extractor for any Custom/Extended PID command (e.g. `0133`, `013C`, `220901`, `2101`).
     */
    fun extractCustomPidDataBytes(raw: String, modeAndPidHex: String): List<Int> {
        if (ObdResponseParser.isErrorResponse(raw)) return emptyList()
        val cleanCmd = modeAndPidHex.trim().uppercase(Locale.US).replace(" ", "")
        if (cleanCmd.length < 4 || cleanCmd.length % 2 != 0) return emptyList()

        val cmdBytes = cleanCmd.chunked(2).mapNotNull { it.toIntOrNull(16) }
        if (cmdBytes.isEmpty()) return emptyList()

        val posSidByte = (cmdBytes[0] + 0x40) and 0xFF
        val expectedPrefix = buildList {
            add(posSidByte)
            addAll(cmdBytes.drop(1))
        }
        val expectedPrefixHex = expectedPrefix.joinToString("") {
            it.toString(16).padStart(2, '0').uppercase(Locale.US)
        }

        val payload: List<Int> = EvUdsResponseParser.extractIsoTpPayloadBytes(raw, expectedSidHex = expectedPrefixHex)
            .takeIf { it.isNotEmpty() }
            ?: extractAllHexBytes(raw)

        if (payload.size <= expectedPrefix.size) return emptyList()

        for (i in 0..payload.size - expectedPrefix.size) {
            if (payload.subList(i, i + expectedPrefix.size) == expectedPrefix) {
                return payload.drop(i + expectedPrefix.size)
            }
        }
        return emptyList()
    }

    /**
     * Extracts readable UDS DID payload bytes as uppercase hex pairs (e.g. `"01"` or `"03 05"`).
     */
    fun extractUdsReadDidHex(raw: String, readCommand: String): String? {
        val dataBytes = extractCustomPidDataBytes(raw, readCommand)
        if (dataBytes.isEmpty()) return null
        return dataBytes.joinToString("") { b ->
            (b and 0xFF).toString(16).padStart(2, '0').uppercase(Locale.US)
        }
    }

    fun extractAllHexBytes(raw: String): List<Int> {
        val lines = ObdResponseParser.cleanRawLines(raw)
        val result = mutableListOf<Int>()
        lines.forEach { line ->
            // Strip ISO-TP frame index prefix like "0:" or header byte-count line like "014"
            val trimmed = line.trim()
            if (trimmed.length == 3 && !trimmed.contains(' ') && trimmed.all { it in "0123456789ABCDEFabcdef" }) {
                return@forEach
            }
            val cleaned = trimmed.replace(Regex("^[0-9A-Fa-f]:"), "").trim()
            cleaned.split(Regex("\\s+")).forEach { tok ->
                if (tok.length == 2) {
                    tok.toIntOrNull(16)?.let { result.add(it) }
                } else if (tok.length > 2 && tok.length % 2 == 0 && tok.all { it in "0123456789ABCDEFabcdef" }) {
                    tok.chunked(2).forEach { pair ->
                        pair.toIntOrNull(16)?.let { result.add(it) }
                    }
                }
            }
        }
        return result
    }

    private fun uasScaleAndUnit(uas: Int): Pair<Double, String> {
        return when (uas) {
            0x01 -> 1.0 to "cnt"
            0x0A -> 1.0 to "ms"
            0x0B -> 1.0 to "cnt"
            0x0D -> 0.01 to "mV"
            else -> 1.0 to "raw"
        }
    }

    /**
     * Parses ISO 14229 UDS ReadDTCInformation (`19 02` -> `59 02 <statusAvailMask> [B0 B1 FTB Status]...`).
     * Supports 4-byte UDS DTC records common across modern BS6 & EV modules (ABS, SRS, BCM, BMS).
     */
    fun parseUds1902Dtcs(raw: String): List<String> {
        if (ObdResponseParser.isErrorResponse(raw)) return emptyList()
        val payload = EvUdsResponseParser.extractIsoTpPayloadBytes(raw, expectedSidHex = "59")
            .takeIf { it.isNotEmpty() }
            ?: extractAllHexBytes(raw)
        val idx = payload.indexOfFirst { it == 0x59 }
        if (idx < 0 || payload.size < idx + 3) return emptyList()
        // payload[idx] = 0x59, [idx+1] = 0x02 subfunction, [idx+2] = availability mask
        if (payload[idx + 1] != 0x02) return emptyList()

        val dtcBytes = payload.drop(idx + 3)
        val codes = mutableListOf<String>()
        var i = 0
        while (i + 3 < dtcBytes.size) {
            val b0 = dtcBytes[i]
            val b1 = dtcBytes[i + 1]
            // b2 = fault type byte, [i+3] = status byte
            decodeTwoByteDtc(b0, b1)?.let { codes.add(it) }
            i += 4
        }
        return codes.distinct()
    }

    /**
     * Parses UDS ReadDataByIdentifier `22 F1 90` (`62 F1 90 <17 ASCII VIN bytes>`) when Mode 09 02 isn't supported.
     */
    fun parseUdsF190Vin(raw: String): String? {
        val bytes = extractCustomPidDataBytes(raw, "22F190")
        if (bytes.size < 17) return null
        val vin = bytes.take(17)
            .map { it.toChar() }
            .filter { it in '0'..'9' || it in 'A'..'Z' }
            .joinToString("")
        return vin.takeIf { it.length == 17 }
    }

    /**
     * Decodes standard ISO 3779 10th-character VIN model year (2010–2030 range for used car buyers).
     */
    fun decodeIso3779VinYear(vin: String?): Int? {
        val clean = vin?.trim()?.uppercase(Locale.US) ?: return null
        if (clean.length < 10) return null
        val map = mapOf(
            'A' to 2010, 'B' to 2011, 'C' to 2012, 'D' to 2013, 'E' to 2014,
            'F' to 2015, 'G' to 2016, 'H' to 2017, 'J' to 2018, 'K' to 2019,
            'L' to 2020, 'M' to 2021, 'N' to 2022, 'P' to 2023, 'R' to 2024,
            'S' to 2025, 'T' to 2026, 'V' to 2027, 'W' to 2028, 'X' to 2029,
            'Y' to 2030
        )
        return map[clean[9]]
    }

    private fun mode06MonitorTitle(midHex: String): String {
        return when (midHex.uppercase(Locale.US)) {
            "01", "02", "03", "04" -> "O2 Sensor Monitor (MID $$midHex)"
            "21", "22" -> "Catalyst System Efficiency (MID $$midHex)"
            "3A", "3B", "3C", "3D" -> "EVAP Leak / Purge Monitor (MID $$midHex)"
            "A1", "A2", "A3", "A4", "A5", "A6" -> "Cylinder Misfire Monitor (MID $$midHex)"
            else -> "On-Board Test Monitor (MID $$midHex)"
        }
    }
}
