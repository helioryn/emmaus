package com.btaylor.emmaus.audio

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.btaylor.emmaus.R
import java.util.Locale

class TtsManager(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val tts = TextToSpeech(appContext, this)
    private val main = Handler(Looper.getMainLooper())

    var ready by mutableStateOf(false)
        private set
    var speaking by mutableStateOf(false)
        private set
    var currentVerse by mutableStateOf<Int?>(null)
        private set

    private var queue: List<Pair<Int, String>> = emptyList()
    private var index = 0
    private var languageCode = "en"
    private var voiceId: String? = null

    /** Multiplier for read-aloud rates; 1.0 is the pace used before this setting. */
    var speechSpeed: Float = ReadingSpeed.DEFAULT
        private set

    fun setReadingSpeed(multiplier: Float) {
        speechSpeed = ReadingSpeed.clamp(multiplier)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale.US
            ready = true
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    main.post {
                        if (queue.isNotEmpty() && index + 1 < queue.size) {
                            index += 1
                            speakCurrent()
                        } else {
                            stopState()
                        }
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    main.post { stopState() }
                }
            })
        }
    }

    private fun stopState() {
        speaking = false
        currentVerse = null
        queue = emptyList()
    }

    fun localeFor(code: String): Locale = when (code) {
        "he" -> Locale("he", "IL")
        "grc", "el" -> Locale("el", "GR")
        "ar" -> Locale("ar", "SA")
        "la" -> Locale.ITALIAN
        else -> Locale.US
    }

    /**
     * Voices that work with the library offline. Network voices are excluded: they
     * would send the text being read to the engine's servers, which the app promises
     * never happens.
     */
    fun voicesFor(code: String): List<Voice> {
        if (!ready) return emptyList()
        val locale = localeFor(code)
        val want = locale.language.lowercase()
        return tts.voices.orEmpty()
            .filter { voice ->
                val lang = voice.locale.language.lowercase()
                lang == want &&
                    !voice.isNetworkConnectionRequired &&
                    TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in voice.features
            }
            .sortedWith(compareByDescending<Voice> { it.locale.toLanguageTag() == locale.toLanguageTag() }
                .thenBy { it.name })
    }

    fun voiceLabels(code: String): List<Pair<Voice, String>> {
        val voices = voicesFor(code)
        val counts = mutableMapOf<String, Int>()
        val labels = voices.map { voice ->
            val base = when (VoiceNaming.gender(voice.name)) {
                "Female" -> appContext.getString(R.string.tts_voice_female)
                "Male" -> appContext.getString(R.string.tts_voice_male)
                else -> voice.name.removeSuffix("-local").replace("#", " · ")
            }
            val seen = (counts[base] ?: 0) + 1
            counts[base] = seen
            if (seen == 1) base else appContext.getString(R.string.tts_voice_numbered, base, seen)
        }
        return voices.zip(labels)
    }

    private fun applyLanguage(code: String, chosenVoiceId: String?) {
        val locale = localeFor(code)
        voiceId = chosenVoiceId
        val result = tts.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.setLanguage(Locale.US)
            return
        }
        val chosen = chosenVoiceId?.let { id -> tts.voices.orEmpty().firstOrNull { it.name == id } }
        if (chosen != null && chosen.locale.language.lowercase() == locale.language.lowercase()) {
            tts.voice = chosen
        }
    }

    fun speakWord(text: String, code: String, slow: Boolean = false, chosenVoiceId: String? = null) {
        if (!ready || text.isBlank()) return
        tts.stop()
        stopState()
        applyLanguage(code, chosenVoiceId)
        val id = "word-${System.currentTimeMillis()}"
        speaking = true
        val params = android.os.Bundle()
        tts.setSpeechRate(ReadingSpeed.wordRate(speechSpeed, slow))
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, id)
        main.postDelayed({
            if (speaking && queue.isEmpty()) speaking = false
        }, 1400)
    }

    fun speakChapter(verses: List<Pair<Int, String>>, code: String, chosenVoiceId: String? = null) {
        if (!ready || verses.isEmpty()) return
        tts.stop()
        stopState()
        languageCode = code
        applyLanguage(code, chosenVoiceId)
        queue = verses
        index = 0
        speaking = true
        speakCurrent()
    }

    private fun speakCurrent() {
        if (index >= queue.size) {
            stopState()
            return
        }
        val (verse, text) = queue[index]
        tts.setSpeechRate(ReadingSpeed.chapterRate(speechSpeed))
        currentVerse = verse
        val params = android.os.Bundle()
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, "verse-$verse-${System.currentTimeMillis()}")
    }

    fun stop() {
        tts.stop()
        stopState()
    }

    fun shutdown() {
        tts.stop()
        tts.shutdown()
    }

    fun languageStatus(code: String): String {
        if (!ready) return appContext.getString(R.string.tts_starting)
        val locale = localeFor(code)
        return if (tts.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE) {
            appContext.getString(R.string.tts_available, locale.toLanguageTag())
        } else {
            appContext.getString(R.string.tts_not_installed, locale.toLanguageTag())
        }
    }
}
