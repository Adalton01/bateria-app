package br.com.adalton.aviso.bateria

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechPlaybackQueueTest {
    @Test
    fun `playback requests remain serialized in FIFO order`() {
        val queue = SpeechPlaybackQueue()
        val first = SpeechRequest("primeira", 2, "one")
        val second = SpeechRequest("segunda", 1, "two")
        queue.enqueue(first)
        queue.enqueue(second)

        assertEquals(first, queue.beginNext())
        assertNull(queue.beginNext())
        assertTrue(queue.hasActiveRequest)

        queue.completeActive()
        assertEquals(second, queue.beginNext())
        assertNull(queue.beginNext())

        queue.completeActive()
        assertTrue(queue.isEmpty)
    }

    @Test
    fun `queue rejects impossible repetition count`() {
        val queue = SpeechPlaybackQueue()
        val error = runCatching { queue.enqueue(SpeechRequest("texto", 6, "id")) }
            .exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun `queue clear releases active and pending messages`() {
        val queue = SpeechPlaybackQueue()
        queue.enqueue(SpeechRequest("primeira", 1, "one"))
        queue.enqueue(SpeechRequest("segunda", 1, "two"))
        queue.beginNext()
        queue.clear()
        assertTrue(queue.isEmpty)
        assertNull(queue.beginNext())
    }
}
