package br.com.adalton.aviso.bateria

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryStateMachineTest {
    private val settings = AppSettings()

    @Test
    fun `initial snapshot does not emit charger alert but reports a new low threshold`() {
        val result = BatteryStateMachine.process(
            BatteryState(),
            BatterySnapshot(20, true),
            settings
        )
        assertEquals(listOf(AlertType.LOW_BATTERY), result.second)
        assertTrue(result.first.initialized)
    }

    @Test
    fun `service restart baselines physical state without replaying charger changes`() {
        val restored = BatteryState(
            initialized = false,
            lastPlugged = false,
            lowArmed = false,
            fullArmed = false
        )
        val result = BatteryStateMachine.process(
            restored,
            BatterySnapshot(50, true),
            settings
        )
        assertTrue(result.second.isEmpty())
        assertTrue(result.first.lastPlugged)
    }

    @Test
    fun `restored low alert latch prevents replay after restart`() {
        val restored = BatteryState(
            initialized = false,
            lastPlugged = false,
            lowArmed = false,
            fullArmed = true
        )
        val result = BatteryStateMachine.process(
            restored,
            BatterySnapshot(15, false),
            settings
        )
        assertTrue(result.second.isEmpty())
        assertFalse(result.first.lowArmed)
    }

    @Test
    fun `restored full alert latch prevents replay at 100 after restart`() {
        val restored = BatteryState(
            initialized = false,
            lastPlugged = true,
            lowArmed = false,
            fullArmed = false
        )
        val result = BatteryStateMachine.process(
            restored,
            BatterySnapshot(100, true),
            settings
        )
        assertTrue(result.second.isEmpty())
        assertFalse(result.first.fullArmed)
    }

    @Test
    fun `detects connection immediately`() {
        val initial = BatteryState(initialized = true, lastPlugged = false)
        val result = BatteryStateMachine.process(initial, BatterySnapshot(50, true), settings)
        assertEquals(listOf(AlertType.CONNECTED), result.second)
    }

    @Test
    fun `detects disconnection immediately`() {
        val initial = BatteryState(initialized = true, lastPlugged = true)
        val result = BatteryStateMachine.process(initial, BatterySnapshot(50, false), settings)
        assertEquals(listOf(AlertType.DISCONNECTED), result.second)
    }

    @Test
    fun `does not emit repeated low alerts while remaining below threshold`() {
        var state = BatteryState(initialized = true, lastPlugged = false, lowArmed = true)
        val first = BatteryStateMachine.process(state, BatterySnapshot(20, false), settings)
        state = first.first
        assertEquals(listOf(AlertType.LOW_BATTERY), first.second)

        val second = BatteryStateMachine.process(state, BatterySnapshot(18, false), settings)
        assertTrue(second.second.isEmpty())
    }

    @Test
    fun `low alert is rearmed above threshold`() {
        var state = BatteryState(initialized = true, lastPlugged = false, lowArmed = true)
        state = BatteryStateMachine.process(state, BatterySnapshot(20, false), settings).first
        state = BatteryStateMachine.process(state, BatterySnapshot(21, false), settings).first
        val newDischarge = BatteryStateMachine.process(state, BatterySnapshot(20, false), settings)
        assertEquals(listOf(AlertType.LOW_BATTERY), newDischarge.second)
    }

    @Test
    fun `configured low threshold supports boundary exactly`() {
        val state = BatteryState(initialized = true, lastPlugged = false, lowArmed = true)
        val result = BatteryStateMachine.process(state, BatterySnapshot(25, false), settings.copy(lowBatteryThreshold = 25))
        assertEquals(listOf(AlertType.LOW_BATTERY), result.second)
    }

    @Test
    fun `above configured low threshold does not emit`() {
        val state = BatteryState(initialized = true, lastPlugged = false, lowArmed = true)
        val result = BatteryStateMachine.process(state, BatterySnapshot(26, false), settings.copy(lowBatteryThreshold = 25))
        assertTrue(result.second.isEmpty())
    }

    @Test
    fun `full battery emits once at 100 while charging`() {
        var state = BatteryState(initialized = true, lastPlugged = true, fullArmed = true)
        val first = BatteryStateMachine.process(state, BatterySnapshot(100, true), settings)
        assertEquals(listOf(AlertType.FULL_BATTERY), first.second)
        state = first.first
        val repeated = BatteryStateMachine.process(state, BatterySnapshot(100, true), settings)
        assertTrue(repeated.second.isEmpty())
    }

    @Test
    fun `full battery does not emit while disconnected`() {
        val state = BatteryState(initialized = true, lastPlugged = false, fullArmed = true)
        val result = BatteryStateMachine.process(state, BatterySnapshot(100, false), settings)
        assertTrue(result.second.isEmpty())
    }

    @Test
    fun `full alert is rearmed below 100 and emits in new cycle`() {
        var state = BatteryState(initialized = true, lastPlugged = true, fullArmed = true)
        state = BatteryStateMachine.process(state, BatterySnapshot(100, true), settings).first
        state = BatteryStateMachine.process(state, BatterySnapshot(99, true), settings).first
        val nextCycle = BatteryStateMachine.process(state, BatterySnapshot(100, true), settings)
        assertEquals(listOf(AlertType.FULL_BATTERY), nextCycle.second)
    }

    @Test
    fun `duplicate physical state does not emit`() {
        val state = BatteryState(initialized = true, lastPlugged = true)
        val result = BatteryStateMachine.process(state, BatterySnapshot(70, true), settings)
        assertTrue(result.second.isEmpty())
    }

    @Test
    fun `disabled low alert is not emitted`() {
        val state = BatteryState(initialized = true, lastPlugged = false, lowArmed = true)
        val result = BatteryStateMachine.process(state, BatterySnapshot(10, false), settings.copy(lowBatteryEnabled = false))
        assertFalse(result.second.contains(AlertType.LOW_BATTERY))
    }

    @Test
    fun `disabled full alert is not emitted`() {
        val state = BatteryState(initialized = true, lastPlugged = true, fullArmed = true)
        val result = BatteryStateMachine.process(state, BatterySnapshot(100, true), settings.copy(fullBatteryEnabled = false))
        assertFalse(result.second.contains(AlertType.FULL_BATTERY))
    }

    @Test
    fun `disabled charger alerts still update physical state without speech`() {
        val initial = BatteryState(initialized = true, lastPlugged = false)
        val connected = BatteryStateMachine.process(
            initial,
            BatterySnapshot(60, true),
            settings.copy(connectedEnabled = false)
        )
        assertTrue(connected.second.isEmpty())
        assertTrue(connected.first.lastPlugged)
        val repeatedBroadcast = BatteryStateMachine.process(
            connected.first,
            BatterySnapshot(60, true),
            settings
        )
        assertTrue(repeatedBroadcast.second.isEmpty())
    }

    @Test
    fun `percentages outside physical battery range are ignored`() {
        val state = BatteryState(initialized = true, lastPlugged = false)
        val below = BatteryStateMachine.process(state, BatterySnapshot(-1, true), settings)
        val above = BatteryStateMachine.process(state, BatterySnapshot(101, true), settings)
        assertEquals(state, below.first)
        assertTrue(below.second.isEmpty())
        assertEquals(state, above.first)
        assertTrue(above.second.isEmpty())
    }
}
