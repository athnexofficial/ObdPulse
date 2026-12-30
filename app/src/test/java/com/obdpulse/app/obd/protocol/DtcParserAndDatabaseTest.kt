package com.obdpulse.app.obd.protocol

import com.obdpulse.app.model.DtcCategory
import com.obdpulse.app.model.DtcSeverity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DtcParserAndDatabaseTest {

    @Test
    fun `parses CAN single-frame stored DTCs`() {
        val codes = DtcParser.parseDtcCodes("43 02 03 00 04 20", DtcCategory.STORED)
        assertEquals(listOf("P0300", "P0420"), codes)
    }

    @Test
    fun `parses CAN multi-frame ISO-TP stored DTCs`() {
        val raw = "00A\r0: 43 04 01 71 03 00\r1: 04 20 04 30 00 00"
        val codes = DtcParser.parseDtcCodes(raw, DtcCategory.STORED)
        assertEquals(listOf("P0171", "P0300", "P0420", "P0430"), codes)
    }

    @Test
    fun `parses legacy ISO9141 padded DTCs`() {
        val raw = "43 01 71 03 00 00 00"
        val codes = DtcParser.parseDtcCodes(raw, DtcCategory.STORED)
        assertEquals(listOf("P0171", "P0300"), codes)
    }

    @Test
    fun `parses pending and permanent empty responses`() {
        assertEquals(listOf("P0171"), DtcParser.parseDtcCodes("47 01 01 71", DtcCategory.PENDING))
        assertTrue(DtcParser.parseDtcCodes("4A 00", DtcCategory.PERMANENT).isEmpty())
    }

    @Test
    fun `decodes chassis body and network prefixes`() {
        // C0035 -> 01 00 0000 0011 0101 -> 0x40 0x35
        assertEquals("C0035", DtcParser.decodeTwoByteDtc(0x40, 0x35))
        // B0100 -> 10 00 0001 0000 0000 -> 0x81 0x00
        assertEquals("B0100", DtcParser.decodeTwoByteDtc(0x81, 0x00))
        // U0100 -> 11 00 0001 0000 0000 -> 0xC1 0x00
        assertEquals("U0100", DtcParser.decodeTwoByteDtc(0xC1, 0x00))
    }

    @Test
    fun `looks up known and fallback DTC details`() {
        val known = DtcDatabase.lookup("P0300", DtcCategory.STORED)
        assertEquals(DtcSeverity.CRITICAL, known.severity)
        assertTrue(known.description.contains("Misfire", ignoreCase = true))

        val unknown = DtcDatabase.lookup("P1499", DtcCategory.PENDING)
        assertTrue(unknown.description.contains("P1499"))
        assertTrue(unknown.description.contains("Emission", ignoreCase = true))
    }
}
