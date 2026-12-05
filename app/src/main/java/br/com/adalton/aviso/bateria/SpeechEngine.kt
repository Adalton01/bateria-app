package br.com.adalton.aviso.bateria

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

internal interface SpeechEngine {
    interface Listener {
        fun onDone(utteranceId: String?)
        fun onError(utteranceId: String?)
    }

    fun setLanguage(locale: Locale): Int
    fun setListener(listener: Listener)
    fun speak(text: String, queueMode: Int, utteranceId: String): Int
    fun stop()
    fun shutdown()
}

internal fun interface SpeechEngineFactory {
    fun create(onInit: (Int) -> Unit): SpeechEngine
}

internal interface SpeechTaskScheduler {
    fun schedule(delayMillis: Long, action: () -> Unit)
    fun cancel()
}

internal class MainThreadSpeechTaskScheduler : SpeechTaskScheduler {
    private val handler = Handler(Looper.getMainLooper())
    private var pendingTask: Runnable? = null

    override fun schedule(delayMillis: Long, action: () -> Unit) {
        cancel()
        val task = Runnable {
            pendingTask = null
            action()
        }
        pendingTask = task
        handler.postDelayed(task, delayMillis)
    }

    override fun cancel() {
        pendingTask?.let(handler::removeCallbacks)
        pendingTask = null
    }
}

internal class AndroidSpeechEngineFactory(context: Context) : SpeechEngineFactory {
    private val applicationContext = context.applicationContext

    override fun create(onInit: (Int) -> Unit): SpeechEngine =
        AndroidSpeechEngine(applicationContext, onInit)
}

private class AndroidSpeechEngine(
    context: Context,
    onInit: (Int) -> Unit
) : SpeechEngine {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var listener: SpeechEngine.Listener? = null
    private val textToSpeech = TextToSpeech(context, TextToSpeech.OnInitListener { status ->
        mainHandler.post { onInit(status) }
    })

    override fun setLanguage(locale: Locale): Int {
        @Suppress("OVERRIDE_DEPRECATION")
        return textToSpeech.setLanguage(locale)
    }

    override fun setListener(listener: SpeechEngine.Listener) {
        this.listener = listener
        textToSpeech.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                mainHandler.post { this@AndroidSpeechEngine.listener?.onDone(utteranceId) }
            }

            @Suppress("OVERRIDE_DEPRECATION")
            override fun onError(utteranceId: String?) {
                mainHandler.post { this@AndroidSpeechEngine.listener?.onError(utteranceId) }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                mainHandler.post { this@AndroidSpeechEngine.listener?.onError(utteranceId) }
            }
        })
    }

    override fun speak(text: String, queueMode: Int, utteranceId: String): Int =
        textToSpeech.speak(text, queueMode, Bundle(), utteranceId)

    override fun stop() {
        textToSpeech.stop()
    }

    override fun shutdown() {
        listener = null
        textToSpeech.shutdown()
    }
}
