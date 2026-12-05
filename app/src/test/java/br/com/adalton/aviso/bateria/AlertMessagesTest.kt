package br.com.adalton.aviso.bateria

import org.junit.Assert.assertEquals
import org.junit.Test

class AlertMessagesTest {
    @Test
    fun `connected message is exact`() {
        assertEquals("Bateria conectada.", AlertMessages.forType(AlertType.CONNECTED))
    }

    @Test
    fun `disconnected message is exact`() {
        assertEquals("Tomada desconectada.", AlertMessages.forType(AlertType.DISCONNECTED))
    }

    @Test
    fun `low battery message is exact`() {
        assertEquals(
            "Atenção! Bateria fraca. Conecte o carregador.",
            AlertMessages.forType(AlertType.LOW_BATTERY)
        )
    }

    @Test
    fun `full battery message is exact`() {
        assertEquals(
            "Atenção! Bateria totalmente carregada.",
            AlertMessages.forType(AlertType.FULL_BATTERY)
        )
    }
}
