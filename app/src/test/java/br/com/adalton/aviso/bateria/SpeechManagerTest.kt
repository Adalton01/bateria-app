package br.com.adalton.aviso.bateria

import android.speech.tts.TextToSpeech
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SpeechManagerTest {
    @Test
    fun `temporary initialization failure retries and plays queued request`() {
        val factory = FakeSpeechEngineFactory()
        val scheduler = FakeSpeechTaskScheduler()
        var idleCount = 0
        val unavailable = mutableListOf<String>()
        val manager = SpeechManager(
            RuntimeEnvironment.getApplication(),
            onQueueIdle = { idleCount++ },
            onUnavailable = unavailable::add,
            engineFactory = factory,
            scheduler = scheduler
        )
        manager.speak(AlertType.LOW_BATTERY, 2)

        factory.engines[0].initialize(TextToSpeech.ERROR)

        assertEquals(500L, scheduler.delays.last())
        assertTrue(unavailable.isEmpty())
        assertTrue(manager.hasPendingWork)
        scheduler.runNext()
        factory.engines[1].initialize(TextToSpeech.SUCCESS)

        val calls = factory.engines[1].calls
        assertEquals(1, calls.size)
        assertEquals(AlertMessages.forType(AlertType.LOW_BATTERY), calls[0].text)
        assertEquals(TextToSpeech.QUEUE_FLUSH, calls[0].queueMode)
        assertEquals(Locale.forLanguageTag("pt-BR"), factory.engines[1].language)

        factory.engines[1].progressListener?.onDone(calls[0].utteranceId)
        assertEquals(2, factory.engines[1].calls.size)
        assertEquals(TextToSpeech.QUEUE_ADD, factory.engines[1].calls[1].queueMode)
        factory.engines[1].progressListener?.onDone(factory.engines[1].calls.last().utteranceId)
        assertEquals(1, idleCount)
        assertFalse(manager.hasPendingWork)
        manager.shutdown()
    }

    @Test
    fun `configured repeat interval delays the next spoken alert`() {
        val factory = FakeSpeechEngineFactory()
        val scheduler = FakeSpeechTaskScheduler()
        var idleCount = 0
        val manager = SpeechManager(
            RuntimeEnvironment.getApplication(),
            onQueueIdle = { idleCount++ },
            onUnavailable = {},
            engineFactory = factory,
            scheduler = scheduler
        )
        manager.speak(AlertType.CONNECTED, repetitions = 2, intervalSeconds = 3)
        factory.engines.single().initialize(TextToSpeech.SUCCESS)
        val firstUtterance = factory.engines.single().calls.single().utteranceId

        factory.engines.single().progressListener?.onDone(firstUtterance)

        assertEquals(listOf(3_000L), scheduler.delays.takeLast(1))
        assertEquals(1, factory.engines.single().calls.size)
        scheduler.runNext()
        val secondUtterance = factory.engines.single().calls.last().utteranceId
        factory.engines.single().progressListener?.onDone(secondUtterance)

        assertEquals(1, idleCount)
        manager.shutdown()
    }

    @Test
    fun `retry exhaustion reports failure and a later request can recover`() {
        val factory = FakeSpeechEngineFactory()
        val scheduler = FakeSpeechTaskScheduler()
        val unavailable = mutableListOf<String>()
        val manager = SpeechManager(
            RuntimeEnvironment.getApplication(),
            onQueueIdle = {},
            onUnavailable = unavailable::add,
            engineFactory = factory,
            scheduler = scheduler
        )
        manager.speak(AlertType.CONNECTED, 1)

        repeat(4) { attempt ->
            factory.engines.last().initialize(TextToSpeech.ERROR)
            if (attempt < 3) scheduler.runNext()
        }

        assertEquals(4, factory.engines.size)
        assertEquals(1, unavailable.size)
        assertFalse(manager.hasPendingWork)

        manager.speak(AlertType.DISCONNECTED, 1)
        assertEquals(5, factory.engines.size)
        factory.engines.last().initialize(TextToSpeech.SUCCESS)
        assertEquals(
            listOf(AlertMessages.forType(AlertType.DISCONNECTED)),
            factory.engines.last().calls.map { it.text }
        )
        manager.shutdown()
    }

    @Test
    fun `unsupported Portuguese data is reported without retrying`() {
        val factory = FakeSpeechEngineFactory(languageStatus = TextToSpeech.LANG_MISSING_DATA)
        val scheduler = FakeSpeechTaskScheduler()
        val unavailable = mutableListOf<String>()
        val manager = SpeechManager(
            RuntimeEnvironment.getApplication(),
            onQueueIdle = {},
            onUnavailable = unavailable::add,
            engineFactory = factory,
            scheduler = scheduler
        )
        manager.speak(AlertType.CONNECTED, 1)

        factory.engines.single().initialize(TextToSpeech.SUCCESS)

        assertEquals(1, unavailable.size)
        assertFalse(scheduler.hasPendingTask)
        assertFalse(manager.hasPendingWork)
        manager.shutdown()
    }

    @Test
    fun `failed utterance releases queue slot and pending alert continues`() {
        val factory = FakeSpeechEngineFactory()
        val scheduler = FakeSpeechTaskScheduler()
        val unavailable = mutableListOf<String>()
        val manager = SpeechManager(
            RuntimeEnvironment.getApplication(),
            onQueueIdle = {},
            onUnavailable = unavailable::add,
            engineFactory = factory,
            scheduler = scheduler
        )
        manager.speak(AlertType.CONNECTED, 1)
        manager.speak(AlertType.DISCONNECTED, 1)
        factory.engines[0].speakResults += TextToSpeech.ERROR
        factory.engines[0].initialize(TextToSpeech.SUCCESS)

        assertEquals(1, unavailable.size)
        assertEquals(2, factory.engines.size)
        factory.engines[1].initialize(TextToSpeech.SUCCESS)
        assertEquals(
            listOf(AlertMessages.forType(AlertType.DISCONNECTED)),
            factory.engines[1].calls.map { it.text }
        )
        manager.shutdown()
    }

    @Test
    fun `missing completion callback times out instead of blocking the queue`() {
        val factory = FakeSpeechEngineFactory()
        val scheduler = FakeSpeechTaskScheduler()
        val unavailable = mutableListOf<String>()
        var idleCount = 0
        val manager = SpeechManager(
            RuntimeEnvironment.getApplication(),
            onQueueIdle = { idleCount++ },
            onUnavailable = unavailable::add,
            engineFactory = factory,
            scheduler = scheduler
        )
        manager.speak(AlertType.CONNECTED, 1)
        factory.engines.single().initialize(TextToSpeech.SUCCESS)

        assertTrue(manager.hasPendingWork)
        scheduler.runNext()

        assertEquals(1, unavailable.size)
        assertEquals(1, idleCount)
        assertFalse(manager.hasPendingWork)
        manager.shutdown()
    }

    private data class SpeechCall(
        val text: String,
        val queueMode: Int,
        val utteranceId: String
    )

    private class FakeSpeechEngineFactory(
        private val languageStatus: Int = TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE
    ) : SpeechEngineFactory {
        val engines = mutableListOf<FakeSpeechEngine>()

        override fun create(onInit: (Int) -> Unit): SpeechEngine =
            FakeSpeechEngine(onInit, languageStatus).also(engines::add)
    }

    private class FakeSpeechEngine(
        private val onInit: (Int) -> Unit,
        private val languageStatus: Int
    ) : SpeechEngine {
        val calls = mutableListOf<SpeechCall>()
        val speakResults = mutableListOf<Int>()
        var language: Locale? = null
        var progressListener: SpeechEngine.Listener? = null

        fun initialize(status: Int) = onInit(status)

        override fun setLanguage(locale: Locale): Int {
            language = locale
            return languageStatus
        }

        override fun setListener(listener: SpeechEngine.Listener) {
            progressListener = listener
        }

        override fun speak(text: String, queueMode: Int, utteranceId: String): Int {
            calls += SpeechCall(text, queueMode, utteranceId)
            return if (speakResults.isEmpty()) {
                TextToSpeech.SUCCESS
            } else {
                speakResults.removeAt(0)
            }
        }

        override fun stop() = Unit
        override fun shutdown() = Unit
    }

    private class FakeSpeechTaskScheduler : SpeechTaskScheduler {
        private data class Pending(val delay: Long, val action: () -> Unit)

        private val pending = mutableListOf<Pending>()
        val delays = mutableListOf<Long>()
        val hasPendingTask: Boolean
            get() = pending.isNotEmpty()

        override fun schedule(delayMillis: Long, action: () -> Unit) {
            delays += delayMillis
            pending += Pending(delayMillis, action)
        }

        override fun cancel() {
            pending.clear()
        }

        fun runNext() {
            pending.removeAt(0).action()
        }
    }
}
