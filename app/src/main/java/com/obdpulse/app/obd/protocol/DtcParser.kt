package com.obdpulse.app.obd.protocol

import com.obdpulse.app.model.DtcCategory

object DtcParser {

    private val PREFIX_LETTERS = charArrayOf('P', 'C', 'B', 'U')

    /**
     * Parses raw ELM327 Mode 03 (43), Mode 07 (47), or Mode 0A (4A) hex responses
     * into distinct 5-character OBD-II Diagnostic Trouble Codes (e.g. P0300, U0100).
     */
    fun parseDtcCodes(rawResponse: String, category: DtcCategory): List<String> {
        if (ObdResponseParser.isErrorResponse(rawResponse)) return emptyList()

        val expectedHeader = when (category) {
            DtcCategory.STORED -> "43"
            DtcCategory.PENDING -> "47"
            DtcCategory.PERMANENT -> "4A"
        }

        val lines = ObdResponseParser.cleanRawLines(rawResponse)
        val mergedHex = StringBuilder()
        var foundHeader = false

        for (line in lines) {
            val cleaned = line.trim().replace(Regex("^\\d+:"), "").trim()
            // Skip ISO-TP total length header line like "00A" or "008"
            if (!foundHeader && cleaned.matches(Regex("^[0-9A-Fa-f]{3}$"))) {
                continue
            }
            val hexOnly = cleaned.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }
            if (hexOnly.isEmpty()) continue
            if (!foundHeader) {
                val idx = hexOnly.indexOf(expectedHeader)
                if (idx >= 0) {
                    foundHeader = true
                    mergedHex.append(hexOnly.substring(idx))
                }
            } else {
                // Multi-ECU responses may start another line with the same header (e.g. 43...)
                if (hexOnly.startsWith(expectedHeader)) {
                    val codesFromPrev = decodeFrameBytes(mergedHex.toString(), expectedHeader)
                    mergedHex.clear()
                    mergedHex.append(hexOnly)
                    // Return combined below via accumulator
                    val rest = parseRemainingLines(lines, expectedHeader)
                    return (codesFromPrev + rest).distinct()
                }
                mergedHex.append(hexOnly)
            }
        }

        return if (mergedHex.isNotEmpty()) {
            decodeFrameBytes(mergedHex.toString(), expectedHeader).distinct()
        } else {
            emptyList()
        }
    }

    private fun parseRemainingLines(lines: List<String>, expectedHeader: String): List<String> {
        val result = mutableListOf<String>()
        var current = StringBuilder()
        for (line in lines) {
            val cleaned = line.trim().replace(Regex("^\\d+:"), "").trim()
            if (cleaned.matches(Regex("^[0-9A-Fa-f]{3}$"))) continue
            val hex = cleaned.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }
            if (hex.startsWith(expectedHeader)) {
                if (current.isNotEmpty()) {
                    result += decodeFrameBytes(current.toString(), expectedHeader)
                }
                current = StringBuilder(hex)
            } else if (current.isNotEmpty()) {
                current.append(hex)
            }
        }
        if (current.isNotEmpty()) {
            result += decodeFrameBytes(current.toString(), expectedHeader)
        }
        return result
    }

    private fun decodeFrameBytes(frameHex: String, expectedHeader: String): List<String> {
        val startIdx = frameHex.indexOf(expectedHeader)
        if (startIdx < 0) return emptyList()
        val payloadHex = frameHex.substring(startIdx + expectedHeader.length)
        val bytes = payloadHex.chunked(2)
            .filter { it.length == 2 }
            .mapNotNull { it.toIntOrNull(16) }

        if (bytes.isEmpty()) return emptyList()

        // CAN ISO 15765-4 includes a 1-byte DTC count after 43/47/4A, leaving an odd byte count (1 + 2*N)
        // Legacy ISO 9141-2 / KWP2000 omits the count byte, leaving an even byte count (2*N, padded with 00)
        val dtcBytes = when {
            bytes.size == 1 && bytes[0] == 0 -> return emptyList()
            bytes.size % 2 == 1 -> bytes.drop(1)
            else -> bytes
        }

        val codes = mutableListOf<String>()
        var i = 0
        while (i + 1 < dtcBytes.size) {
            val b1 = dtcBytes[i]
            val b2 = dtcBytes[i + 1]
            i += 2
            if (b1 == 0 && b2 == 0) continue
            codes += decodeTwoByteDtc(b1, b2)
        }
        return codes
    }

    fun decodeTwoByteDtc(b1: Int, b2: Int): String {
        val prefix = PREFIX_LETTERS[(b1 ushr 6) and 0x03]
        val d2 = (b1 ushr 4) and 0x03
        val d3 = (b1 and 0x0F).toString(16).uppercase()
        val d4 = ((b2 ushr 4) and 0x0F).toString(16).uppercase()
        val d5 = (b2 and 0x0F).toString(16).uppercase()
        return "$prefix$d2$d3$d4$d5"
    }
}
