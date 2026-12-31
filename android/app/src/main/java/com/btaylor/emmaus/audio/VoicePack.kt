package com.btaylor.emmaus.audio

/**
 * Human-quality voice packs (item 12): architecture landed, native engine
 * pending. See docs/VOICE-PACKS.md for the full design and licence chain.
 *
 * A voice pack is an optional, user-downloaded bundle (like translation
 * packs): Kokoro-82M (Apache-2.0) run on-device via sherpa-onnx
 * (Apache-2.0). Nothing downloads without a tap; after download reading is
 * fully offline. The system TTS engine remains the fallback everywhere.
 * Scripture is read verbatim; no AI rewriting (covenant).
 */
data class VoicePackManifest(
    val id: String,
    val version: Int,
    val file: String,
    val bytes: Long,
    val sha256: String,
    val languages: List<String>,
    val voices: List<VoicePackVoice>
)

data class VoicePackVoice(
    val id: String,
    val displayName: String,
    val language: String,
    /** Attribution required by the voice's licence chain, shown in Settings. */
    val attribution: String
)

/**
 * Playback contract the native engine must implement. Verse-by-verse queue
 * mirrors [TtsManager.speakChapter] so highlighting stays in sync: the
 * engine reports each verse as it starts via [onVerseStarted].
 */
interface VoiceEngine {
    val isReady: Boolean
    fun speakChapter(
        verses: List<Pair<Int, String>>,
        voiceId: String,
        speed: Float,
        onVerseStarted: (Int) -> Unit,
        onFinished: () -> Unit
    )
    fun stop()
    fun shutdown()
}

object VoicePacks {
    /**
     * Curated starting subset: clear, calm English voices for long reading.
     * Japanese Koniwa voices and ff_siwis carry CC BY attribution duties;
     * they are deliberately not in the first subset (see docs/VOICE-PACKS.md).
     */
    val curatedVoices = listOf(
        VoicePackVoice("af_heart", "Heart (US, female)", "en", "Kokoro-82M, Apache-2.0"),
        VoicePackVoice("af_bella", "Bella (US, female)", "en", "Kokoro-82M, Apache-2.0"),
        VoicePackVoice("am_michael", "Michael (US, male)", "en", "Kokoro-82M, Apache-2.0"),
        VoicePackVoice("am_fenrir", "Fenrir (US, male)", "en", "Kokoro-82M, Apache-2.0"),
        VoicePackVoice("bf_emma", "Emma (UK, female)", "en", "Kokoro-82M, Apache-2.0"),
        VoicePackVoice("bm_george", "George (UK, male)", "en", "Kokoro-82M, Apache-2.0"),
        VoicePackVoice("ef_dora", "Dora (Spanish, female)", "es", "Kokoro-82M, Apache-2.0"),
        VoicePackVoice("hf_alpha", "Alpha (Hindi, female)", "hi", "Kokoro-82M, Apache-2.0")
    )

    /** True once a pack manifest is published and the native engine ships. */
    const val ENGINE_AVAILABLE = false
}
