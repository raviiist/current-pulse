package com.dhruvaxtechnologies.currentpulse

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/** Read-aloud with the phone's text-to-speech (Indian English / Hindi voices when installed). */
class Speaker(private val context: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: Pair<String, String>? = null
    private val _speaking = MutableStateFlow<String?>(null)
    /** id of what is being read (item id), or null. */
    val speaking: StateFlow<String?> = _speaking
    var lastError: String? = null
        private set

    private fun ensure() {
        if (tts != null) return
        tts = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (!ready) lastError = "Text-to-speech is not available on this phone."
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) { _speaking.value = null }
                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) { _speaking.value = null }
            })
            pending?.let { (id, text) -> pending = null; speakNow(id, text, lang) }
        }
    }

    private var lang = "en"

    fun speak(id: String, text: String, language: String) {
        lang = language
        ensure()
        if (!ready) { pending = id to text; _speaking.value = id; return }
        speakNow(id, text, language)
    }

    private fun speakNow(id: String, text: String, language: String) {
        val t = tts ?: return
        val loc = if (language == "hi") Locale("hi", "IN") else Locale("en", "IN")
        val res = t.setLanguage(loc)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            if (language == "hi") lastError = "Hindi voice is not installed. Settings › System › Languages › Text-to-speech to add it."
            t.setLanguage(if (language == "hi") Locale.ENGLISH else Locale.US)
        }
        t.setSpeechRate(0.95f)
        _speaking.value = id
        t.speak(text.take(3900), TextToSpeech.QUEUE_FLUSH, null, id)
    }

    fun stop() {
        tts?.stop()
        pending = null
        _speaking.value = null
    }

    fun shutdown() {
        tts?.shutdown()
        tts = null
        ready = false
    }
}
