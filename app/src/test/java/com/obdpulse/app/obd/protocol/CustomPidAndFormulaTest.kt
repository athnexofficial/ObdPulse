package com.obdpulse.app.obd.protocol

import com.obdpulse.app.model.CustomPidCategory
import com.obdpulse.app.model.CustomPidDefinition
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.obd.transport.SimulatedObdTransport
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomPidAndFormulaTest {

    @Test
    fun `evaluates arithmetic, SIGNED, Torque bit syntax, and guards divide-by-zero`() {
        // Catalyst Temp: ((A*256)+B)/10 - 40 -> 0x1B, 0x58 = 7000 -> 660.0 C
        val catTemp = CustomPidFormulaEvaluator.evaluate("((A*256)+B)/10-40", listOf(0x1B, 0x58))
        assertEquals(660.0, catTemp!!, 0.01)

        // Signed negative byte: (Signed(A)*256+B)/10 -> 0xFF (-1), 0xCE (-50?) Wait: -1*256 + 206 = -50 -> -5.0
        val signedVal = CustomPidFormulaEvaluator.evaluate("((SIGNED(A)*256)+B)/10", listOf(0xFF, 0xCE))
        assertEquals(-5.0, signedVal!!, 0.01)

        // Torque {A:bit} syntax
        assertEquals(1.0, CustomPidFormulaEvaluator.evaluate("{A:3}", listOf(0x08))!!, 0.001)
        assertEquals(0.0, CustomPidFormulaEvaluator.evaluate("{A:2}", listOf(0x08))!!, 0.001)

        // Divide by zero safety
        assertNull(CustomPidFormulaEvaluator.evaluate("A/B", listOf(10, 0)))
    }

    @Test
    fun `parses Torque Pro CSV with quoted formulas and optional CAN header`() {
        val csv = """
            Name,ShortName,ModeAndPID,Equation,Min Value,Max Value,Units,Header
            "Catalyst Temperature","Cat B1S1",013C,"((A*256)+B)/10-40",0,950,°C,
            "Auto-Lock BCM State","AutoLock",220901,"{A:0}",0,1,flag,726
        """.trimIndent()

        val parsed = TorqueCsvParser.parseCsv(csv, defaultTag = "Torque Test Pack")
        assertEquals(2, parsed.size)
        assertEquals("013C", parsed[0].modeAndPid)
        assertEquals("((A*256)+B)/10-40", parsed[0].equation)
        assertEquals("", parsed[0].canTxHeader)
        assertEquals(CustomPidCategory.TORQUE_IMPORTED, parsed[0].category)

        assertEquals("220901", parsed[1].modeAndPid)
        assertEquals("726", parsed[1].canTxHeader)
    }

    @Test
    fun `polls built-in custom PIDs and UDS CAN header PIDs against simulator`() = runTest {
        val transport = SimulatedObdTransport(initialVehicleType = ResolvedVehicleType.ICE)
        transport.connect()
        val client = Elm327Client(transport)

        val pids = BuiltInCommunityPacks.defaultCustomPids.map {
            if (it.id == "ext_uds_bcm_autolock") it.copy(enabled = true) else it
        }
        val readings = client.pollCustomPids(pids)
        assertTrue(readings.isNotEmpty())

        val baro = readings.firstOrNull { it.definition.id == "ext_baro_kpa" }
        assertNotNull(baro?.numericValue)
        assertEquals(101.0, baro!!.numericValue!!, 0.5)

        val bcmFlag = readings.firstOrNull { it.definition.id == "ext_uds_bcm_autolock" }
        assertEquals(1.0, bcmFlag?.numericValue!!, 0.01)

        // Verify CAN header reset to 7DF/7E0 after polling custom CAN header PID
        val backToStandard = client.sendRawCommand("010C")
        assertTrue(backToStandard.contains("41 0C"))
    }
}
