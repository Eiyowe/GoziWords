package com.goziwords.nativeapp

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID

class TtsManager(context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    @Volatile
    private var isSpeaking = false
    private var onDoneCallback: (() -> Unit)? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val candidates = listOf(Locale.US, Locale.UK, Locale.ENGLISH)
                var ok = false
                for (loc in candidates) {
                    val res = tts?.setLanguage(loc)
                    if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                        ok = true
                        break
                    }
                }
                ready = ok
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        isSpeaking = false
                        val cb = onDoneCallback
                        onDoneCallback = null
                        if (cb != null) mainHandler.post { cb() }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        isSpeaking = false
                        onDoneCallback = null
                    }
                })
            }
        }
    }

    fun speak(text: String, rate: Float = 0.95f, onDone: (() -> Unit)? = null) {
        if (!ready || text.isBlank()) return
        onDoneCallback = onDone
        isSpeaking = true
        tts?.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    fun stop() {
        onDoneCallback = null
        if (!isSpeaking) return
        isSpeaking = false
        tts?.stop()
    }

    fun shutdown() {
        onDoneCallback = null
        isSpeaking = false
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
