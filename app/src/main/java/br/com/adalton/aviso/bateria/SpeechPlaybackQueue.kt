package br.com.adalton.aviso.bateria

data class SpeechRequest(
    val message: String,
    val repetitions: Int,
    val id: String,
    val intervalSeconds: Int = 0
)

class SpeechPlaybackQueue {
    private val pending = ArrayDeque<SpeechRequest>()
    private var active: SpeechRequest? = null

    val hasActiveRequest: Boolean
        get() = active != null

    val isEmpty: Boolean
        get() = active == null && pending.isEmpty()

    fun enqueue(request: SpeechRequest) {
        require(request.repetitions in 1..MAX_REPETITIONS)
        require(request.intervalSeconds in 0..MAX_INTERVAL_SECONDS)
        pending.addLast(request)
    }

    fun beginNext(): SpeechRequest? {
        if (active != null) return null
        return pending.removeFirstOrNull()?.also { active = it }
    }

    fun completeActive() {
        check(active != null) { "No active speech request to complete." }
        active = null
    }

    fun clear() {
        active = null
        pending.clear()
    }

    companion object {
        const val MAX_REPETITIONS = 5
        const val MAX_INTERVAL_SECONDS = 30
    }
}
