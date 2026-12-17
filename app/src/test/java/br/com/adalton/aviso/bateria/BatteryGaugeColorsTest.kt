package br.com.adalton.aviso.bateria

import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryGaugeColorsTest {
    @Test
    fun `green range includes 60 and 100`() {
        assertEquals(BatteryGaugeColors.GREEN, BatteryGaugeColors.colorForPercentage(60))
        assertEquals(BatteryGaugeColors.GREEN, BatteryGaugeColors.colorForPercentage(100))
    }

    @Test
    fun `orange range includes 30 and 59`() {
        assertEquals(BatteryGaugeColors.ORANGE, BatteryGaugeColors.colorForPercentage(30))
        assertEquals(BatteryGaugeColors.ORANGE, BatteryGaugeColors.colorForPercentage(59))
    }

    @Test
    fun `red range includes 1 and 29`() {
        assertEquals(BatteryGaugeColors.RED, BatteryGaugeColors.colorForPercentage(1))
        assertEquals(BatteryGaugeColors.RED, BatteryGaugeColors.colorForPercentage(29))
    }

    @Test
    fun `zero uses a distinct critical red`() {
        assertEquals(BatteryGaugeColors.CRITICAL_RED, BatteryGaugeColors.colorForPercentage(0))
    }

    @Test
    fun `charging and full percentages keep the percentage color range`() {
        assertEquals(BatteryGaugeColors.GREEN, BatteryGaugeColors.colorForPercentage(100))
        assertEquals(BatteryGaugeColors.ORANGE, BatteryGaugeColors.colorForPercentage(45))
        assertEquals(BatteryGaugeColors.RED, BatteryGaugeColors.colorForPercentage(20))
    }
}
