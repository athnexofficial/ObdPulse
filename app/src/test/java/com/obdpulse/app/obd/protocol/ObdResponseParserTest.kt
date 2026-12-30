package com.obdpulse.app.obd.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdResponseParserTest {

    @Test
    fun `parses RPM, Speed, Coolant, and Voltage accurately`() {
        // 41 0C 0F A0 => (15*256 + 160)/4 = 1000 RPM
        assertEquals(1000.0, ObdResponseParser.parseNumericPid(ObdPid.ENGINE_RPM, "41 0C 0F A0\r>")!!, 0.01)

        // 41 0D 5A => 90 km/h
        assertEquals(90.0, ObdResponseParser.parseNumericPid(ObdPid.VEHICLE_SPEED, "41 0D 5A")!!, 0.01)

        // 41 05 82 => 130 - 40 = 90 C
        assertEquals(90.0, ObdResponseParser.parseNumericPid(ObdPid.COOLANT_TEMP, "SEARCHING...\r41 05 82")!!, 0.01)

        // 41 42 36 B0 => 14000 mV = 14.0 V
        assertEquals(14.0, ObdResponseParser.parseNumericPid(ObdPid.CONTROL_MODULE_VOLTAGE, "414236B0")!!, 0.01)

        // ATRV => 14.2V
        assertEquals(14.2, ObdResponseParser.parseElmVoltage("14.2V\r>")!!, 0.01)
    }

    @Test
    fun `returns null on NO DATA or UNABLE TO CONNECT`() {
        assertNull(ObdResponseParser.parseNumericPid(ObdPid.ENGINE_RPM, "NO DATA"))
        assertNull(ObdResponseParser.parseNumericPid(ObdPid.COOLANT_TEMP, "UNABLE TO CONNECT"))
        assertNull(ObdResponseParser.parseElmVoltage("?"))
    }

    @Test
    fun `parses MIL status and DTC count`() {
        val active = ObdResponseParser.parseMilStatus("41 01 82 07 65 00")!!
        assertTrue(active.first)
        assertEquals(2, active.second)

        val clear = ObdResponseParser.parseMilStatus("41 01 00 07 65 00")!!
        assertFalse(clear.first)
        assertEquals(0, clear.second)
    }

    @Test
    fun `parses supported PID bitmask`() {
        // BE = 1011 1110 -> PIDs 01, 03, 04, 05, 06, 07
        val pids = ObdResponseParser.parseSupportedPids(0x00, "41 00 BE 3F A8 13")
        assertTrue(0x01 in pids)
        assertFalse(0x02 in pids)
        assertTrue(0x04 in pids)
        assertTrue(0x05 in pids)
        assertTrue(0x0C in pids)
        assertTrue(0x0D in pids)
        assertTrue(0x20 in pids)
    }

    @Test
    fun `decodes ISO-TP multi-frame VIN`() {
        val raw = "014\r0: 49 02 01 31 48 47\r1: 43 4D 38 32 36 33 33\r2: 41 30 30 34 33 35 32"
        assertEquals("1HGCM82633A004352", ObdResponseParser.parseVin(raw))
    }
}
