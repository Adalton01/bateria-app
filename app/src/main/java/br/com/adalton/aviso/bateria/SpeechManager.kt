package br.com.adalton.aviso.bateria

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

object AlertMessages {
    fun forType(type: AlertType): String = when (type) {
        AlertType.CONNECTED -> "Bateria conectada."
        AlertType.DISCONNECTED -> "Tomada desconectada."
        AlertType.LOW_BATTERY -> "Atenção! Bateria fraca. Conecte o carregador."
        AlertType.FULL_BATTERY -> "Atenção! Bateria totalmente carregada."
    }
}

internal class SpeechManager(
    context: Context,
    private val onQueueIdle: () -> Unit,
    private val onUnavailable: (String) -> Unit,
    private val engineFactory: SpeechEngineFactory = AndroidSpeechEngineFactory(context.applicationContext),
    private val scheduler: SpeechTaskScheduler = MainThreadSpeechTaskScheduler()
) {
    private var engine: SpeechEngine? = null
    private var ready = false
    private var activeUtteranceId: String? = null
    private val queue = SpeechPlaybackQueue()
    private var isShutdown = false
    private var hasQueuedWork = false
    private var activeRequestId: String? = null
    private var activeRequest: SpeechRequest? = null
    private var activeRepetition = 0
    private var initializationAttempts = 0
    private var engineGeneration = 0
    private var retryScheduled = false

    val hasPendingWork: Boolean
        get() = !queue.isEmpty || retryScheduled

    init {
        createEngine()
    }

    fun speak(type: AlertType, repetitions: Int, intervalSeconds: Int = 0) {
        if (isShutdown ||
            repetitions !in 1..SpeechPlaybackQueue.MAX_REPETITIONS ||
            intervalSeconds !in 0..SpeechPlaybackQueue.MAX_INTERVAL_SECONDS
        ) {
            Log.e(TAG, "Repetições ou intervalo do alerta fora dos limites permitidos.")
            return
        }
        queue.enqueue(
            SpeechRequest(
                AlertMessages.forType(type),
                repetitions,
                "aviso-${System.nanoTime()}",
                intervalSeconds
            )
        )
        hasQueuedWork = true
        if (engine == null && !retryScheduled) createEngine()
        drainQueue()
    }

    private fun createEngine() {
        if (isShutdown || engine != null || retryScheduled) return
        initializationAttempts++
        val generation = ++engineGeneration
        engine = engineFactory.create { status -> onEngineInitialized(generation, status) }
        scheduler.schedule(INITIALIZATION_TIMEOUT_MILLIS) {
            if (!isShutdown && generation == engineGeneration && !ready) {
                retryInitialization("O mecanismo TextToSpeech não respondeu à inicialização.")
            }
        }
    }

    private fun onEngineInitialized(generation: Int, status: Int) {
        if (isShutdown || generation != engineGeneration) return
        val currentEngine = engine ?: return
        scheduler.cancel()
        if (status != TextToSpeech.SUCCESS) {
            retryInitialization("Inicialização do TextToSpeech falhou (status $status).")
            return
        }

        val languageStatus = currentEngine.setLanguage(Locale.forLanguageTag("pt-BR"))
        if (languageStatus < TextToSpeech.LANG_AVAILABLE) {
            finishUnavailable("O mecanismo TextToSpeech não oferece dados para português brasileiro.")
            return
        }

        ready = true
        initializationAttempts = 0
        currentEngine.setListener(object : SpeechEngine.Listener {
            override fun onDone(utteranceId: String?) {
                if (utteranceId == activeUtteranceId) {
                    scheduler.cancel()
                    val request = activeRequest ?: return
                    if (activeRepetition + 1 < request.repetitions) {
                        activeRepetition++
                        if (request.intervalSeconds == 0) {
                            playActiveRepetition()
                        } else {
                            scheduler.schedule(request.intervalSeconds * 1_000L) {
                                if (activeRequestId == request.id) playActiveRepetition()
                            }
                        }
                    } else {
                        activeRequestId = null
                        activeRequest = null
                        activeUtteranceId = null
                        queue.completeActive()
                        drainQueue()
                    }
                }
            }

            override fun onError(utteranceId: String?) {
                val requestId = activeRequestId
                if (requestId != null && utteranceId?.startsWith("$requestId-") == true) {
                    failActiveRequest("O TextToSpeech não conseguiu reproduzir a mensagem.")
                }
            }
        })
        drainQueue()
    }

    private fun retryInitialization(message: String) {
        Log.w(TAG, message)
        disposeCurrentEngine()
        scheduler.cancel()
        if (initializationAttempts < MAX_INITIALIZATION_ATTEMPTS) {
            val delayMillis = RETRY_DELAYS_MILLIS[initializationAttempts - 1]
            retryScheduled = true
            scheduler.schedule(delayMillis) {
                retryScheduled = false
                createEngine()
            }
        } else {
            finishUnavailable(message)
        }
    }

    private fun failActiveRequest(message: String) {
        disposeCurrentEngine()
        scheduler.cancel()
        retryScheduled = false
        queue.completeActive()
        activeRequestId = null
        activeRequest = null
        activeUtteranceId = null
        activeRepetition = 0
        initializationAttempts = 0
        Log.e(TAG, message)
        onUnavailable(message)
        if (queue.isEmpty) {
            finishQueueIfIdle()
        } else {
            createEngine()
        }
    }

    private fun finishUnavailable(message: String) {
        disposeCurrentEngine()
        scheduler.cancel()
        retryScheduled = false
        initializationAttempts = 0
        queue.clear()
        activeRequestId = null
        activeRequest = null
        activeUtteranceId = null
        activeRepetition = 0
        hasQueuedWork = false
        Log.e(TAG, message)
        onUnavailable(message)
    }

    private fun disposeCurrentEngine() {
        engineGeneration++
        ready = false
        engine?.let {
            it.stop()
            it.shutdown()
        }
        engine = null
    }

    private fun drainQueue() {
        if (!ready || queue.hasActiveRequest) return
        val request = queue.beginNext()
        if (request == null) {
            finishQueueIfIdle()
            return
        }
        activeRequest = request
        activeRequestId = request.id
        activeRepetition = 0
        playActiveRepetition(TextToSpeech.QUEUE_FLUSH)
    }

    private fun playActiveRepetition(queueMode: Int = TextToSpeech.QUEUE_ADD) {
        val request = activeRequest ?: return
        val utteranceId = "${request.id}-$activeRepetition"
        activeUtteranceId = utteranceId
        if (engine?.speak(request.message, queueMode, utteranceId) != TextToSpeech.SUCCESS) {
            failActiveRequest("O mecanismo TextToSpeech recusou uma mensagem.")
            return
        }
        scheduler.schedule(PLAYBACK_TIMEOUT_PER_REPETITION_MILLIS) {
            if (!isShutdown && queue.hasActiveRequest && activeUtteranceId == utteranceId) {
                failActiveRequest("O TextToSpeech não concluiu a mensagem no tempo esperado.")
            }
        }
    }

    private fun finishQueueIfIdle() {
        if (hasQueuedWork && queue.isEmpty) {
            hasQueuedWork = false
            onQueueIdle()
        }
    }

    fun shutdown() {
        if (isShutdown) return
        isShutdown = true
        scheduler.cancel()
        retryScheduled = false
        disposeCurrentEngine()
        queue.clear()
        activeRequestId = null
        activeRequest = null
        activeUtteranceId = null
    }

    companion object {
        private const val TAG = "AvisoBateriaTTS"
        private const val MAX_INITIALIZATION_ATTEMPTS = 4
        private const val INITIALIZATION_TIMEOUT_MILLIS = 10_000L
        private const val PLAYBACK_TIMEOUT_PER_REPETITION_MILLIS = 15_000L
        private val RETRY_DELAYS_MILLIS = longArrayOf(500, 1_000, 2_000)
    }
}
