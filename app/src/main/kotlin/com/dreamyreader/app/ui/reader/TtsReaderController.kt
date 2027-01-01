package com.dreamyreader.app.ui.reader

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

data class TtsVoiceOption(
    val name: String,
    val label: String,
    val locale: String,
)

/**
 * Lightweight, lifecycle-aware wrapper around Android's built-in [TextToSpeech]
 * for paragraph-by-paragraph novel narration with auto-advance and voice/speed controls.
 */
class TtsReaderController(
    context: Context,
    private val onChapterFinished: () -> Unit = {},
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var paragraphs: List<String> = emptyList()
    private var generation: Int = 0

    var isReady by mutableStateOf(false)
        private set
    var isActive by mutableStateOf(false)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var currentParagraphIndex by mutableIntStateOf(0)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var availableVoices by mutableStateOf<List<TtsVoiceOption>>(emptyList())
        private set

    private var speechRate: Float = 1.0f
    private var pitch: Float = 1.0f
    private var preferredVoiceName: String? = null
    private var pendingStartIndex: Int? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            mainHandler.post {
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts ?: return@post
                    engine.language = Locale.ENGLISH
                    engine.setSpeechRate(speechRate)
                    engine.setPitch(pitch)
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}

                        override fun onDone(utteranceId: String?) {
                            mainHandler.post {
                                handleUtteranceDone(utteranceId)
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            mainHandler.post {
                                handleUtteranceError(utteranceId)
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            mainHandler.post {
                                handleUtteranceError(utteranceId)
                            }
                        }
                    })
                    loadVoices(engine)
                    applyVoice(preferredVoiceName)
                    isReady = true
                    errorMessage = null
                    pendingStartIndex?.let { startIdx ->
                        pendingStartIndex = null
                        playFrom(startIdx)
                    }
                } else {
                    isReady = false
                    errorMessage = "Text-to-Speech engine unavailable on this device"
                }
            }
        }
    }

    private fun loadVoices(engine: TextToSpeech) {
        val rawVoices: Set<Voice> = try {
            engine.voices ?: emptySet()
        } catch (_: Exception) {
            emptySet()
        }
        val filtered = rawVoices
            .filter { it.locale?.language.equals("en", ignoreCase = true) && !it.isNetworkConnectionRequired }
            .sortedWith(compareBy({ it.locale.toString() }, { it.name }))
            .take(16)
            .map { voice ->
                val shortCountry = voice.locale.displayCountry.ifBlank { voice.locale.language.uppercase() }
                val shortName = voice.name
                    .substringAfterLast('-')
                    .substringAfterLast('#')
                    .replace('_', ' ')
                    .uppercase()
                TtsVoiceOption(
                    name = voice.name,
                    label = "$shortCountry · $shortName",
                    locale = voice.locale.toLanguageTag(),
                )
            }
        availableVoices = filtered
    }

    fun setChapterParagraphs(list: List<String>, autoStartIfActive: Boolean = false) {
        val wasPlaying = isActive && isPlaying
        paragraphs = list
        if (currentParagraphIndex >= list.size) {
            currentParagraphIndex = 0
        }
        if (autoStartIfActive && wasPlaying && list.isNotEmpty()) {
            playFrom(0)
        }
    }

    fun updateSettings(rate: Float, pitch: Float, voiceName: String?) {
        this.speechRate = rate.coerceIn(0.5f, 2.5f)
        this.pitch = pitch.coerceIn(0.6f, 1.6f)
        val voiceChanged = this.preferredVoiceName != voiceName
        this.preferredVoiceName = voiceName
        val engine = tts ?: return
        if (isReady) {
            engine.setSpeechRate(this.speechRate)
            engine.setPitch(this.pitch)
            if (voiceChanged) {
                applyVoice(voiceName)
            }
            if (isPlaying) {
                speakCurrent()
            }
        }
    }

    private fun applyVoice(voiceName: String?) {
        val engine = tts ?: return
        if (voiceName.isNullOrBlank()) {
            engine.language = Locale.ENGLISH
            return
        }
        try {
            val match = engine.voices?.firstOrNull { it.name == voiceName }
            if (match != null) {
                engine.voice = match
            }
        } catch (_: Exception) {
            // Keep default voice if selected one fails
        }
    }

    fun playFrom(index: Int) {
        if (paragraphs.isEmpty()) return
        val clamped = index.coerceIn(0, paragraphs.lastIndex)
        currentParagraphIndex = clamped
        isActive = true
        if (!isReady) {
            pendingStartIndex = clamped
            isPlaying = true
            return
        }
        isPlaying = true
        speakCurrent()
    }

    fun togglePlayPause() {
        if (!isActive) {
            playFrom(currentParagraphIndex)
            return
        }
        if (isPlaying) {
            pause()
        } else {
            playFrom(currentParagraphIndex)
        }
    }

    fun pause() {
        generation++
        isPlaying = false
        tts?.stop()
    }

    fun stop() {
        generation++
        isPlaying = false
        isActive = false
        pendingStartIndex = null
        tts?.stop()
    }

    fun skipNext() {
        if (paragraphs.isEmpty()) return
        val next = (currentParagraphIndex + 1).coerceAtMost(paragraphs.lastIndex)
        if (isPlaying) playFrom(next) else currentParagraphIndex = next
    }

    fun skipPrev() {
        if (paragraphs.isEmpty()) return
        val prev = (currentParagraphIndex - 1).coerceAtLeast(0)
        if (isPlaying) playFrom(prev) else currentParagraphIndex = prev
    }

    private fun speakCurrent() {
        val engine = tts ?: return
        if (currentParagraphIndex !in paragraphs.indices) return
        val text = paragraphs[currentParagraphIndex]
            .take(TextToSpeech.getMaxSpeechInputLength() - 16)
            .trim()
        val myGen = ++generation
        if (text.isEmpty()) {
            advanceOrFinish(myGen)
            return
        }
        val utteranceId = "g${myGen}_p$currentParagraphIndex"
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    private fun handleUtteranceDone(utteranceId: String?) {
        val myGen = utteranceId?.substringAfter("g")?.substringBefore("_")?.toIntOrNull() ?: return
        if (myGen != generation || !isPlaying) return
        advanceOrFinish(myGen)
    }

    private fun handleUtteranceError(utteranceId: String?) {
        val myGen = utteranceId?.substringAfter("g")?.substringBefore("_")?.toIntOrNull() ?: return
        if (myGen != generation) return
        isPlaying = false
    }

    private fun advanceOrFinish(myGen: Int) {
        if (myGen != generation || !isPlaying) return
        if (currentParagraphIndex + 1 < paragraphs.size) {
            currentParagraphIndex += 1
            speakCurrent()
        } else {
            onChapterFinished()
        }
    }

    fun shutdown() {
        generation++
        isPlaying = false
        isActive = false
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
