package br.com.adalton.aviso.bateria

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BatteryReadingParserTest {
    @Test
    fun `parses percentage and physical plug extra`() {
        assertEquals(
            BatterySnapshot(50, true),
            BatteryReadingParser.parse(level = 1, scale = 2, pluggedExtra = 1)
        )
        assertEquals(
            BatterySnapshot(50, false),
            BatteryReadingParser.parse(level = 50, scale = 100, pluggedExtra = 0)
        )
    }

    @Test
    fun `full charge status does not imply a connected charger`() {
        val snapshot = BatteryReadingParser.parse(level = 100, scale = 100, pluggedExtra = 0)
        assertEquals(BatterySnapshot(100, false), snapshot)
    }

    @Test
    fun `parses physical battery details only when the system provides them`() {
        val snapshot = BatteryReadingParser.parse(
            level = 50,
            scale = 100,
            pluggedExtra = 1,
            temperatureTenthsCelsius = 327,
            voltageMillivolts = 4120,
            technology = " Li-ion ",
            status = 2
        )

        assertEquals(32.7f, snapshot?.temperatureCelsius)
        assertEquals(4.12f, snapshot?.voltageVolts)
        assertEquals("Li-ion", snapshot?.batteryTechnology)
        assertNull(BatteryReadingParser.parse(50, 100, 0)?.temperatureCelsius)
        assertNull(BatteryReadingParser.parse(50, 100, 0)?.voltageVolts)
        assertNull(BatteryReadingParser.parse(50, 100, 0)?.batteryTechnology)
    }

    @Test
    fun `invalid battery readings are rejected`() {
        assertNull(BatteryReadingParser.parse(level = -1, scale = 100, pluggedExtra = 0))
        assertNull(BatteryReadingParser.parse(level = 50, scale = 0, pluggedExtra = 0))
        assertNull(BatteryReadingParser.parse(level = 101, scale = 100, pluggedExtra = 1))
        assertNull(BatteryReadingParser.parse(level = Int.MAX_VALUE, scale = 1, pluggedExtra = 1))
    }
}
