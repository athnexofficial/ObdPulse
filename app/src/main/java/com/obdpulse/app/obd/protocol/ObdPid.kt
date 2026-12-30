package com.obdpulse.app.obd.protocol

enum class ObdPid(
    val command: String,
    val pidByte: Int,
    val expectedBytes: Int,
    val title: String
) {
    MIL_STATUS("0101", 0x01, 4, "MIL & Readiness Status"),
    ENGINE_LOAD("0104", 0x04, 1, "Calculated Engine Load"),
    COOLANT_TEMP("0105", 0x05, 1, "Engine Coolant Temp"),
    SHORT_TERM_FUEL_TRIM("0106", 0x06, 1, "Short Term Fuel Trim B1"),
    LONG_TERM_FUEL_TRIM("0107", 0x07, 1, "Long Term Fuel Trim B1"),
    INTAKE_MAP("010B", 0x0B, 1, "Intake Manifold Pressure"),
    ENGINE_RPM("010C", 0x0C, 2, "Engine RPM"),
    VEHICLE_SPEED("010D", 0x0D, 1, "Vehicle Speed"),
    TIMING_ADVANCE("010E", 0x0E, 1, "Timing Advance"),
    INTAKE_AIR_TEMP("010F", 0x0F, 1, "Intake Air Temp"),
    MAF_AIR_FLOW("0110", 0x10, 2, "Mass Air Flow"),
    THROTTLE_POS("0111", 0x11, 1, "Throttle Position"),
    FUEL_LEVEL("012F", 0x2F, 1, "Fuel Tank Level"),
    CONTROL_MODULE_VOLTAGE("0142", 0x42, 2, "Control Module Voltage"),
    ENGINE_OIL_TEMP("015C", 0x5C, 1, "Engine Oil Temp");

    val responseHeader: String
        get() = "41" + command.substring(2)
}

object ObdResponseParser {

    private val ERROR_MARKERS = listOf(
        "NO DATA",
        "UNABLE TO CONNECT",
        "CAN ERROR",
        "BUS ERROR",
        "DATA ERROR",
        "FB ERROR",
        "STOPPED",
        "ERR",
        "?"
    )

    fun cleanRawLines(rawResponse: String): List<String> {
        return rawResponse
            .replace(">", "")
            .replace("\r", "\n")
            .lines()
            .map { it.trim() }
            .filter { line ->
                line.isNotEmpty() &&
                    !line.startsWith("SEARCHING", ignoreCase = true) &&
                    !line.startsWith("BUS INIT", ignoreCase = true)
            }
    }

    fun isErrorResponse(rawResponse: String): Boolean {
        val upper = rawResponse.uppercase()
        return ERROR_MARKERS.any { marker ->
            if (marker == "?") upper.trim() == "?" || upper.contains(" ?") else upper.contains(marker)
        }
    }

    /**
     * Extracts hex data bytes for a given Mode 01 PID response (e.g. header "410C").
     */
    fun extractMode01Bytes(rawResponse: String, pid: ObdPid): List<Int>? {
        if (isErrorResponse(rawResponse)) return null
        val header = pid.responseHeader.uppercase()
        for (line in cleanRawLines(rawResponse)) {
            val hexOnly = line.uppercase()
                .replace(Regex("^\\d+:"), "")
                .replace(" ", "")
                .filter { it in '0'..'9' || it in 'A'..'F' }

            val idx = hexOnly.indexOf(header)
            if (idx >= 0) {
                val payloadHex = hexOnly.substring(idx + header.length)
                if (payloadHex.length >= pid.expectedBytes * 2) {
                    return (0 until pid.expectedBytes).map { i ->
                        payloadHex.substring(i * 2, i * 2 + 2).toInt(16)
                    }
                }
            }
        }
        return null
    }

    fun parseNumericPid(pid: ObdPid, rawResponse: String): Double? {
        val bytes = extractMode01Bytes(rawResponse, pid) ?: return null
        val a = bytes[0]
        val b = bytes.getOrNull(1) ?: 0
        return when (pid) {
            ObdPid.ENGINE_LOAD -> a * 100.0 / 255.0
            ObdPid.COOLANT_TEMP -> a - 40.0
            ObdPid.SHORT_TERM_FUEL_TRIM -> (a - 128.0) * 100.0 / 128.0
            ObdPid.LONG_TERM_FUEL_TRIM -> (a - 128.0) * 100.0 / 128.0
            ObdPid.INTAKE_MAP -> a.toDouble()
            ObdPid.ENGINE_RPM -> ((a * 256.0) + b) / 4.0
            ObdPid.VEHICLE_SPEED -> a.toDouble()
            ObdPid.TIMING_ADVANCE -> (a / 2.0) - 64.0
            ObdPid.INTAKE_AIR_TEMP -> a - 40.0
            ObdPid.MAF_AIR_FLOW -> ((a * 256.0) + b) / 100.0
            ObdPid.THROTTLE_POS -> a * 100.0 / 255.0
            ObdPid.FUEL_LEVEL -> a * 100.0 / 255.0
            ObdPid.CONTROL_MODULE_VOLTAGE -> ((a * 256.0) + b) / 1000.0
            ObdPid.ENGINE_OIL_TEMP -> a - 40.0
            ObdPid.MIL_STATUS -> null
        }
    }

    fun parseMilStatus(rawResponse: String): Pair<Boolean, Int>? {
        val bytes = extractMode01Bytes(rawResponse, ObdPid.MIL_STATUS) ?: return null
        val a = bytes[0]
        val milOn = (a and 0x80) != 0
        val dtcCount = a and 0x7F
        return milOn to dtcCount
    }

    fun parseSupportedPids(basePid: Int, rawResponse: String): Set<Int> {
        if (isErrorResponse(rawResponse)) return emptySet()
        val header = "41" + basePid.toString(16).uppercase().padStart(2, '0')
        val supported = mutableSetOf<Int>()
        for (line in cleanRawLines(rawResponse)) {
            val hexOnly = line.uppercase()
                .replace(Regex("^\\d+:"), "")
                .replace(" ", "")
                .filter { it in '0'..'9' || it in 'A'..'F' }

            val idx = hexOnly.indexOf(header)
            if (idx >= 0) {
                val payload = hexOnly.substring(idx + header.length)
                if (payload.length >= 8) {
                    val bytes = (0 until 4).map { i ->
                        payload.substring(i * 2, i * 2 + 2).toInt(16)
                    }
                    var bitIndex = 0
                    for (byteVal in bytes) {
                        for (shift in 7 downTo 0) {
                            bitIndex++
                            if (((byteVal ushr shift) and 1) == 1) {
                                supported.add(basePid + bitIndex)
                            }
                        }
                    }
                    break
                }
            }
        }
        return supported
    }

    fun parseElmVoltage(rawResponse: String): Double? {
        if (isErrorResponse(rawResponse)) return null
        val match = Regex("(\\d+(?:\\.\\d+)?)").find(rawResponse) ?: return null
        return match.groupValues[1].toDoubleOrNull()
    }

    fun parseVin(rawResponse: String): String? {
        if (isErrorResponse(rawResponse)) return null
        val hexConcat = buildString {
            for (line in cleanRawLines(rawResponse)) {
                val withoutIsoTpPrefix = line.trim().replace(Regex("^\\d+:"), "").trim()
                // Skip ISO-TP length line such as "014"
                if (withoutIsoTpPrefix.matches(Regex("^[0-9A-Fa-f]{3}$"))) continue
                val hex = withoutIsoTpPrefix.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }
                append(hex)
            }
        }
        val markerIdx = hexConcat.indexOf("4902")
        if (markerIdx < 0) return null
        // After 4902, skip 1 byte (count = 01)
        val start = markerIdx + 6
        if (start >= hexConcat.length) return null
        val vinChars = StringBuilder()
        var i = start
        while (i + 1 < hexConcat.length) {
            val byteVal = hexConcat.substring(i, i + 2).toIntOrNull(16) ?: 0
            if (byteVal in 0x30..0x39 || byteVal in 0x41..0x5A) {
                vinChars.append(byteVal.toChar())
            }
            i += 2
        }
        val vin = vinChars.toString().trim()
        return vin.takeIf { it.length >= 11 }
    }
}
