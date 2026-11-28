package codeescape.android.adapter

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import codeescape.core.port.NarrationCallback
import codeescape.core.port.NarrationPort
import java.util.Locale

/**
 * Best-effort Android TTS adapter with lifecycle-aware stop and optional utterance progress hooks.
 *
 * Narration is split into sentence-sized chunks (queued back-to-back) instead of one huge
 * utterance. This makes the first words start sooner and lets [stop] cut the voice within a
 * short chunk rather than waiting for the engine to abort a multi-page utterance.
 * Utterance IDs are tagged with a generation counter so callbacks from a flushed/stopped
 * utterance can never leak into the next narration.
 */
class AndroidNarrationAdapter(context: Context) : NarrationPort {
    private companion object {
        const val STORY_UTTERANCE_PREFIX = "codeescape_story:"
        const val CHUNK_MAX_CHARS = 140
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    @Volatile private var ready = false
    @Volatile private var speaking = false
    @Volatile private var enabled = true
    @Volatile private var generation = 0
    @Volatile private var pendingComplete: (() -> Unit)? = null
    @Volatile private var chunkRanges: List<IntArray> = emptyList()
    @Volatile private var lastChunkIndex = -1
    @Volatile private var pendingSpeak: (() -> Unit)? = null
    @Volatile private var pendingSpeakCallback: NarrationCallback? = null
    var onStart: (() -> Unit)? = null
    var onDone: (() -> Unit)? = null
    /** Best-effort word/range progress (API 26+ provides range callbacks on some engines). */
    var onRange: ((start: Int, end: Int) -> Unit)? = null

    init {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                ready = status == TextToSpeech.SUCCESS
                if (ready) {
                    try { tts?.language = Locale.US } catch (_: Exception) {}
                    attachProgressListener()
                    mainHandler.post {
                        val queued = pendingSpeak
                        pendingSpeak = null
                        pendingSpeakCallback = null
                        try { queued?.invoke() } catch (_: Exception) {}
                    }
                } else {
                    mainHandler.post {
                        pendingSpeak = null
                        val cb = pendingSpeakCallback
                        pendingSpeakCallback = null
                        try { cb?.onComplete() } catch (_: Exception) {}
                    }
                }
            }
        } catch (_: Exception) {
            ready = false
        }
    }

    private fun attachProgressListener() {
        try {
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    val u = parseUtterance(utteranceId) ?: return
                    if (u.first != generation) return
                    speaking = true
                    if (u.second == 0) {
                        mainHandler.post { try { onStart?.invoke() } catch (_: Exception) {} }
                    }
                }

                override fun onDone(utteranceId: String?) {
                    val u = parseUtterance(utteranceId) ?: return
                    if (u.first != generation) return
                    if (u.second >= lastChunkIndex) {
                        speaking = false
                        fireDoneOnMain()
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    handleError(utteranceId)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    handleError(utteranceId)
                }

                override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                    val u = parseUtterance(utteranceId) ?: return
                    if (u.first != generation) return
                    val base = chunkRanges.getOrNull(u.second)?.get(0) ?: return
                    val s = base + start.coerceAtLeast(0)
                    val e = base + end.coerceAtLeast(start)
                    mainHandler.post { try { onRange?.invoke(s, e) } catch (_: Exception) {} }
                }
            })
        } catch (_: Exception) {}
    }

    private fun handleError(utteranceId: String?) {
        val u = parseUtterance(utteranceId) ?: return
        if (u.first != generation) return
        try { tts?.stop() } catch (_: Exception) {}
        speaking = false
        fireDoneOnMain()
    }

    private fun parseUtterance(utteranceId: String?): Pair<Int, Int>? {
        val id = utteranceId ?: return null
        if (!id.startsWith(STORY_UTTERANCE_PREFIX)) return null
        val rest = id.substring(STORY_UTTERANCE_PREFIX.length)
        val sep = rest.indexOf(':')
        if (sep <= 0) return null
        val gen = rest.substring(0, sep).toIntOrNull() ?: return null
        val index = rest.substring(sep + 1).toIntOrNull() ?: return null
        return gen to index
    }

    private fun utteranceId(gen: Int, index: Int) = "$STORY_UTTERANCE_PREFIX$gen:$index"

    private fun fireDoneOnMain() {
        mainHandler.post { fireDone() }
    }

    private fun fireDone() {
        val cb = pendingComplete
        pendingComplete = null
        try { onDone?.invoke() } catch (_: Exception) {}
        try { cb?.invoke() } catch (_: Exception) {}
    }

    override fun isSupported(): Boolean = ready

    override fun setEnabled(enabled: Boolean) {
        this.enabled = enabled
        if (!enabled) stopInternal(clearPending = true)
    }

    override fun isEnabled(): Boolean = enabled

    override fun speakStory(text: String?) {
        speakStory(text, null as NarrationCallback?)
    }

    override fun speakStory(text: String?, callback: NarrationCallback?) {
        val t = text?.trim().orEmpty()
        if (t.isEmpty()) {
            try { callback?.onComplete() } catch (_: Exception) {}
            return
        }
        if (!enabled) {
            try { callback?.onComplete() } catch (_: Exception) {}
            return
        }
        if (!ready) {
            // Engine still initialising: queue once so slow devices do not lose narration.
            if (tts == null) {
                try { callback?.onComplete() } catch (_: Exception) {}
                return
            }
            val previous = pendingSpeakCallback
            pendingSpeakCallback = callback
            pendingSpeak = { internalSpeak(t, callback) }
            if (previous != null && previous !== callback) {
                try { previous.onComplete() } catch (_: Exception) {}
            }
            return
        }
        internalSpeak(t, callback)
    }

    private fun internalSpeak(text: String, callback: NarrationCallback?) {
        try {
            val engine = tts ?: run {
                try { callback?.onComplete() } catch (_: Exception) {}
                return
            }
            val gen = ++generation
            pendingComplete = { try { callback?.onComplete() } catch (_: Exception) {} }
            speaking = true
            val chunks = buildChunks(text)
            chunkRanges = chunks
            lastChunkIndex = chunks.size - 1
            // Cut any previous utterance right now, then queue the new chunks.
            try { engine.stop() } catch (_: Exception) {}
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1f)
            }
            for (index in chunks.indices) {
                val range = chunks[index]
                val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                engine.speak(
                    text.substring(range[0], range[1]),
                    mode,
                    params,
                    utteranceId(gen, index)
                )
            }
        } catch (_: Exception) {
            speaking = false
            val cb = pendingComplete
            pendingComplete = null
            try { cb?.invoke() } catch (_: Exception) {}
        }
    }

    override fun stop() {
        stopInternal(clearPending = true)
    }

    private fun stopInternal(clearPending: Boolean) {
        // Invalidate callbacks from the utterance(s) we are about to flush.
        generation++
        speaking = false
        chunkRanges = emptyList()
        lastChunkIndex = -1
        if (clearPending) pendingComplete = null
        try { tts?.stop() } catch (_: Exception) {}
    }

    fun isSpeaking(): Boolean = speaking

    /** Call on pause/background; keeps engine for quick resume of future narration. */
    fun pauseForLifecycle() { stop() }

    fun shutdown() {
        generation++
        pendingSpeak = null
        pendingSpeakCallback = null
        pendingComplete = null
        try { tts?.stop() } catch (_: Exception) {}
        try { tts?.shutdown() } catch (_: Exception) {}
        tts = null
        ready = false
        speaking = false
    }

    /** Sentence-sized chunks (absolute ranges) so stop() only has a short buffer to abort. */
    private fun buildChunks(text: String): List<IntArray> {
        val chunks = ArrayList<IntArray>()
        var segmentStart = 0
        var i = 0
        while (i < text.length) {
            if (isSentenceEnd(text[i])) {
                var end = i + 1
                while (end < text.length && isClosingQuote(text[end])) end++
                addRange(text, segmentStart, end, chunks)
                segmentStart = end
                i = end
            } else {
                i++
            }
        }
        addRange(text, segmentStart, text.length, chunks)
        if (chunks.isEmpty()) chunks.add(intArrayOf(0, text.length))
        return chunks
    }

    private fun addRange(text: String, from: Int, to: Int, out: MutableList<IntArray>) {
        var a = from.coerceIn(0, text.length)
        var b = to.coerceIn(a, text.length)
        while (a < b && text[a].isWhitespace()) a++
        while (b > a && text[b - 1].isWhitespace()) b--
        if (a >= b) return
        var start = a
        while (b - start > CHUNK_MAX_CHARS) {
            var cut = (start + CHUNK_MAX_CHARS).coerceAtMost(b - 1)
            while (cut > start && text[cut] != ' ' && text[cut] != ',' && text[cut] != ';' && text[cut] != '\u2014') cut--
            if (cut <= start) cut = (start + CHUNK_MAX_CHARS).coerceAtMost(b)
            var end = cut
            while (end > start && text[end - 1].isWhitespace()) end--
            if (end > start) out.add(intArrayOf(start, end))
            start = cut
            while (start < b && text[start].isWhitespace()) start++
        }
        if (start < b) out.add(intArrayOf(start, b))
    }

    private fun isSentenceEnd(c: Char): Boolean = c == '.' || c == '!' || c == '?' || c == '\n'

    private fun isClosingQuote(c: Char): Boolean = c == '"' || c == '\'' || c == '\u201D' || c == '\u2019'
}
