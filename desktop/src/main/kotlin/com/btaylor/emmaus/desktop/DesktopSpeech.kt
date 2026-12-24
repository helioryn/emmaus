package com.btaylor.emmaus.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.btaylor.emmaus.audio.ReadingSpeed
import java.io.File
import kotlin.math.roundToInt

/**
 * Local speech engines used for read-aloud on Linux. Only installed, offline
 * command-line engines are used: no cloud/network voices.
 */
enum class DesktopSpeechEngine(val command: String, val label: String) {
    /** Speech Dispatcher CLI; preferred because it manages its own audio output. */
    SPEECH_DISPATCHER("spd-say", "Speech Dispatcher"),
    ESPEAK_NG("espeak-ng", "espeak-ng"),
    ESPEAK("espeak", "espeak");

    companion object {
        /** Detection preference order: Speech Dispatcher, then espeak-ng, then espeak. */
        val preference: List<DesktopSpeechEngine> = listOf(SPEECH_DISPATCHER, ESPEAK_NG, ESPEAK)
    }
}

/** An installed engine and the executable path resolved from `PATH`. */
data class SpeechEngineChoice(
    val engine: DesktopSpeechEngine,
    val executable: String
)

/** Structured availability result for UI and tests (no brittle string matching). */
data class SpeechEngineStatus(
    val engine: SpeechEngineChoice?,
    val unavailableSummary: String = DesktopSpeech.NO_ENGINE_SUMMARY
) {
    val available: Boolean get() = engine != null
    val summary: String
        get() = engine?.let { "${it.engine.label} (${it.engine.command})" }
            ?: unavailableSummary
}

/** A running engine process; abstract so tests can use a fake process. */
interface SpeechProcessHandle {
    /** Blocks until the process exits and returns its exit code (null if interrupted/unknown). */
    fun awaitExit(): Int?

    /** Terminates the process best-effort. Must be safe to call from another thread. */
    fun stop()

    /** Captured output, best-effort, used in error messages. */
    fun output(): String = ""
}

/** Finding an installed executable and starting a process, injectable for tests. */
interface SpeechRuntime {
    /** Absolute path of [command] on `PATH`, or null if it is not installed. */
    fun findExecutable(command: String): String?

    /** Starts [command]; may throw if the executable disappeared or cannot run. */
    fun start(command: List<String>): SpeechProcessHandle
}

/** Real Linux process runner: resolves `PATH` and starts the engine subprocess. */
object SystemSpeechRuntime : SpeechRuntime {
    override fun findExecutable(command: String): String? {
        val path = System.getenv("PATH").orEmpty()
        if (path.isBlank()) return null
        return path.split(File.pathSeparatorChar)
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { File(it, command) }
            .firstOrNull { it.isFile && it.canExecute() }
            ?.absolutePath
    }

    override fun start(command: List<String>): SpeechProcessHandle {
        val process = ProcessBuilder(command)
            .redirectErrorStream(true)
            .start()
        return object : SpeechProcessHandle {
            private val captured = StringBuilder()

            override fun awaitExit(): Int? {
                try {
                    process.inputStream.bufferedReader().use { reader ->
                        val buffer = CharArray(1024)
                        while (true) {
                            val read = reader.read(buffer)
                            if (read < 0) break
                            synchronized(captured) {
                                val room = 2048 - captured.length
                                if (room > 0) captured.append(buffer, 0, minOf(read, room))
                            }
                        }
                    }
                    return process.waitFor()
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return null
                } catch (_: Exception) {
                    return runCatching { process.exitValue() }.getOrNull()
                }
            }

            override fun stop() {
                try {
                    process.destroy()
                    if (process.isAlive) process.destroyForcibly()
                } catch (_: Exception) {
                    // Best effort: the process may have already exited.
                }
            }

            override fun output(): String = synchronized(captured) { captured.toString().trim() }
        }
    }
}

/** UI states for read-aloud. */
sealed interface DesktopSpeechState {
    data object Idle : DesktopSpeechState
    data class Speaking(val label: String) : DesktopSpeechState
    data class NoEngine(val message: String) : DesktopSpeechState
    data class Error(val message: String) : DesktopSpeechState
}

/**
 * Pure read-aloud helpers: plain-text extraction, speed mapping and command
 * construction for Speech Dispatcher and espeak-ng/espeak.
 *
 * Speed mapping uses [ReadingSpeed.chapterRate] (the same base rate Android's
 * `TtsManager` applies to chapter read-aloud):
 * - espeak-ng/espeak: `round(175 wpm × chapterRate)`, so the default 0.75× is
 *   about 125 wpm and 1.0× ("Original speed") is about 166 wpm.
 * - spd-say: its `-r` option is a relative rate from -100 to +100 where 0 is
 *   the engine default, so map `round((chapterRate - 1) × 100)`.
 */
object DesktopSpeech {
    const val ESPEAK_BASE_WPM = 175

    val NO_ENGINE_SUMMARY: String
        get() = DesktopStrings.text(DesktopStringKeys.desktop_speech_no_engine_summary)

    val NO_ENGINE_MESSAGE: String
        get() = DesktopStrings.text(DesktopStringKeys.desktop_speech_no_engine_message)

    val WINDOWS_UNAVAILABLE_SUMMARY: String
        get() = DesktopStrings.text(DesktopStringKeys.desktop_speech_windows_summary)

    val WINDOWS_UNAVAILABLE_MESSAGE: String
        get() = DesktopStrings.text(DesktopStringKeys.desktop_speech_windows_message)

    val WINDOWS_SETTINGS_SUBTITLE: String
        get() = DesktopStrings.text(DesktopStringKeys.desktop_speech_windows_settings_subtitle)

    /**
     * Platform-aware Settings card subtitle for read aloud. Windows has no
     * speech engine yet, so it must not claim offline local speech above the
     * "not available" status; Linux keeps the localised table string unchanged.
     */
    fun settingsSubtitle(isWindows: Boolean, linuxSubtitle: String): String =
        if (isWindows) WINDOWS_SETTINGS_SUBTITLE else linuxSubtitle

    /** Platform-aware engine summary shown in Settings and inline notices. */
    fun noEngineSummary(isWindows: Boolean): String =
        if (isWindows) WINDOWS_UNAVAILABLE_SUMMARY else NO_ENGINE_SUMMARY

    /** Platform-aware no-engine message. Windows gets no Linux apt instructions. */
    fun noEngineMessage(isWindows: Boolean): String =
        if (isWindows) WINDOWS_UNAVAILABLE_MESSAGE else NO_ENGINE_MESSAGE

    /** Platform-aware Settings explanation for how read-aloud works. */
    fun engineDescription(isWindows: Boolean): String =
        if (isWindows) {
            DesktopStrings.text(DesktopStringKeys.desktop_speech_engine_description_windows)
        } else {
            DesktopStrings.text(DesktopStringKeys.desktop_speech_engine_description_linux)
        }

    private val REMOVED_ELEMENTS = Regex(
        "(?is)<(note|footnote|fn|sup|s)\\b[^>]*>.*?</\\1\\s*>"
    )
    private val COMMENT = Regex("(?s)<!--.*?-->")
    private val TAG = Regex("<[^>]*>")
    private val HEADING = Regex("(?m)^\\s{0,3}#{1,6}\\s+")
    private val EMPHASIS = Regex("[*_`~]+")
    // Only pure chapter:verse markers such as LUT's "[32:1]" are non-prose;
    // bracketed words like DBY "[land]" or KJV "[but]" are Scripture and stay.
    private val REFERENCE_MARKER = Regex("\\[\\s*\\d+\\s*:\\s*\\d+\\s*]")
    private val BRACE_CODE = Regex("\\{[^}]*}")
    private val BRACKET_CHAR = Regex("[\\[\\]]") // remove delimiters only; keep words and punctuation adjacent
    private val WHITESPACE = Regex("\\s+")

    /**
     * Strips presentation markup and returns speech-ready single-spaced plain
     * text. Bracketed words are kept: the corpus uses `[...]` and `[[...]]` as
     * supplied-word or passage wrappers (DBY `[land]`, KJV `[but]`, GRK Mark
     * 16:8–20 and Luke 23:34), including unpaired markers across verse joins,
     * so only the bracket delimiters are removed. `{...}` morphology codes and
     * pure `[chapter:verse]` reference markers are non-text and are dropped.
     */
    fun plainText(raw: String): String {
        var text = raw
        text = COMMENT.replace(text, " ")
        text = REMOVED_ELEMENTS.replace(text, " ")
        text = TAG.replace(text, " ")
        text = decodeEntities(text)
        text = HEADING.replace(text, " ")
        text = EMPHASIS.replace(text, "")
        text = REFERENCE_MARKER.replace(text, " ")
        text = BRACE_CODE.replace(text, " ")
        text = BRACKET_CHAR.replace(text, "")
        return WHITESPACE.replace(text, " ").trim()
    }

    /**
     * Joins raw verse texts first, then cleans once, so paired markers that
     * span verse boundaries (for example GRK Mark 16:8–20 `[[...]]`) are
     * handled consistently and no wrapper debris survives.
     */
    fun plainText(parts: Collection<String>): String =
        plainText(parts.joinToString(" "))

    private fun decodeEntities(text: String): String = text
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")

    /** espeak-ng speed in words per minute for the reading-speed multiplier. */
    fun espeakWpm(multiplier: Float): Int =
        (ESPEAK_BASE_WPM * ReadingSpeed.chapterRate(multiplier))
            .roundToInt()
            .coerceIn(80, 320)

    /** spd-say rate (-100..100) for the reading-speed multiplier. */
    fun spdSayRate(multiplier: Float): Int =
        ((ReadingSpeed.chapterRate(multiplier) - 1f) * 100f)
            .roundToInt()
            .coerceIn(-100, 100)

    /** Language code for Speech Dispatcher; mirrors Android/macOS language mapping. */
    fun spdLanguage(langCode: String?): String = normalizeLanguage(langCode)

    /**
     * Voice name for espeak-ng/espeak. English uses the US voice like
     * Android/macOS, and Chinese uses Mandarin (`cmn`), which is espeak-ng's
     * voice name (`zh` is not a valid espeak-ng voice).
     */
    fun espeakVoice(langCode: String?): String = when (val code = normalizeLanguage(langCode)) {
        "en" -> "en-us"
        "zh" -> "cmn"
        else -> code
    }

    private fun normalizeLanguage(langCode: String?): String =
        when (val raw = langCode?.trim()?.lowercase().orEmpty()) {
            "", "en" -> "en"
            "he" -> "he"
            "grc", "el" -> "el"
            "ar" -> "ar"
            "la" -> "it"
            else -> raw.substringBefore('-').substringBefore('_').ifBlank { "en" }
        }

    /** Full command line for one utterance. Text is passed as a final argument. */
    fun speakCommand(
        engine: DesktopSpeechEngine,
        executable: String,
        text: String,
        multiplier: Float,
        langCode: String?
    ): List<String> = when (engine) {
        DesktopSpeechEngine.SPEECH_DISPATCHER -> listOf(
            executable,
            "-w",
            "-r", spdSayRate(multiplier).toString(),
            "-l", spdLanguage(langCode),
            "--",
            text
        )
        DesktopSpeechEngine.ESPEAK_NG, DesktopSpeechEngine.ESPEAK -> listOf(
            executable,
            "-s", espeakWpm(multiplier).toString(),
            "-v", espeakVoice(langCode),
            "--",
            text
        )
    }

    /**
     * Command that stops the current utterance, when the engine has one.
     * Speech Dispatcher uses `-C` (cancel all daemon messages, including the
     * current one) rather than `-S` so no queued message survives a Stop or a
     * new utterance; the controller waits for this process to exit before
     * starting the next utterance so cancel and speak cannot race.
     */
    fun stopCommand(engine: DesktopSpeechEngine, executable: String): List<String>? =
        when (engine) {
            DesktopSpeechEngine.SPEECH_DISPATCHER -> listOf(executable, "-C")
            DesktopSpeechEngine.ESPEAK_NG, DesktopSpeechEngine.ESPEAK -> null
        }

    fun launchErrorMessage(engine: DesktopSpeechEngine, error: Exception?): String {
        val reason = error?.message?.takeIf { it.isNotBlank() }
            ?: error?.javaClass?.simpleName
            ?: DesktopStrings.text(DesktopStringKeys.app_unknown_error)
        return DesktopStrings.text(
            DesktopStringKeys.desktop_speech_launch_failed,
            engine.label,
            engine.command,
            reason
        )
    }

    fun exitErrorMessage(engineLabel: String?, code: Int?, output: String): String {
        val label = engineLabel?.takeIf { it.isNotBlank() }
            ?: DesktopStrings.text(DesktopStringKeys.desktop_settings_speech_engine)
        val status = if (code == null) {
            DesktopStrings.text(DesktopStringKeys.desktop_speech_interrupted)
        } else {
            DesktopStrings.text(DesktopStringKeys.desktop_speech_exit_failed, code)
        }
        val detail = output.replace(WHITESPACE, " ").trim().take(200)
        return if (detail.isEmpty()) {
            DesktopStrings.text(DesktopStringKeys.desktop_speech_exit_hint, label, status)
        } else {
            DesktopStrings.text(DesktopStringKeys.desktop_speech_exit_detail, label, status, detail)
        }
    }
}

/**
 * Owns the read-aloud state machine. It never starts audio on construction and
 * only speaks when [speak] is called from a user action. The runtime and async
 * scheduler are injected so tests can use a fake engine and deterministic
 * completion.
 */
class DesktopSpeechController(
    private val runtime: SpeechRuntime = SystemSpeechRuntime,
    private val async: (() -> Unit) -> Unit = { task ->
        Thread(task, "emmaus-speech").apply { isDaemon = true }.start()
    },
    private val isWindows: Boolean = DesktopPlatform.isWindows()
) {
    var state: DesktopSpeechState by mutableStateOf(DesktopSpeechState.Idle)
        private set

    private val lock = Any()
    private var generation = 0
    private var currentHandle: SpeechProcessHandle? = null
    private var currentEngine: SpeechEngineChoice? = null

    /**
     * Detects the first installed engine in preference order. Read-aloud is
     * Linux-only for now, so Windows cleanly reports no engine instead of
     * probing for Linux commands.
     */
    fun detectEngine(): SpeechEngineChoice? {
        if (isWindows) return null
        for (engine in DesktopSpeechEngine.preference) {
            val executable = runCatching { runtime.findExecutable(engine.command) }.getOrNull()
            if (!executable.isNullOrBlank()) return SpeechEngineChoice(engine, executable)
        }
        return null
    }

    /** Structured engine availability for Settings; detection is cheap `PATH` probing. */
    fun engineStatus(): SpeechEngineStatus =
        SpeechEngineStatus(detectEngine(), DesktopSpeech.noEngineSummary(isWindows))

    /** Plain human status for Settings/back-compat helpers. */
    fun engineSummary(): String = engineStatus().summary

    /** Speaks [text] after stripping markup. Cancels any previous utterance first. */
    fun speak(
        text: String,
        languageCode: String?,
        multiplier: Float,
        label: String
    ) {
        val spoken = DesktopSpeech.plainText(text)
        if (spoken.isBlank()) return
        cancelCurrent(announceStop = true)
        val detected = detectEngine()
        if (detected == null) {
            synchronized(lock) {
                state = DesktopSpeechState.NoEngine(DesktopSpeech.noEngineMessage(isWindows))
            }
            return
        }
        val command = DesktopSpeech.speakCommand(
            detected.engine,
            detected.executable,
            spoken,
            multiplier,
            languageCode
        )
        val handle = try {
            runtime.start(command)
        } catch (error: Exception) {
            synchronized(lock) {
                state = DesktopSpeechState.Error(DesktopSpeech.launchErrorMessage(detected.engine, error))
            }
            return
        }
        val gen: Int
        synchronized(lock) {
            generation += 1
            gen = generation
            currentHandle = handle
            currentEngine = detected
            state = DesktopSpeechState.Speaking(
                label.ifBlank { DesktopStrings.text(DesktopStringKeys.desktop_speech_passage_fallback) }
            )
        }
        async { waitForExit(gen, handle, detected) }
    }

    /** User asked to stop (or Retry after an error): cancels current utterance. */
    fun stop() {
        cancelCurrent(announceStop = true)
        synchronized(lock) {
            if (state is DesktopSpeechState.Speaking) state = DesktopSpeechState.Idle
        }
    }

    /** Re-checks installed engines after the user installs one. */
    fun retry() {
        val found = detectEngine()
        synchronized(lock) {
            state = if (found == null) {
                DesktopSpeechState.NoEngine(DesktopSpeech.noEngineMessage(isWindows))
            } else {
                DesktopSpeechState.Idle
            }
        }
    }

    fun shutdown() {
        cancelCurrent(announceStop = true)
        synchronized(lock) { state = DesktopSpeechState.Idle }
    }

    private fun waitForExit(gen: Int, handle: SpeechProcessHandle, engine: SpeechEngineChoice) {
        val code = runCatching { handle.awaitExit() }.getOrNull()
        val output = runCatching { handle.output() }.getOrDefault("")
        synchronized(lock) {
            if (gen != generation || currentHandle !== handle) return
            currentHandle = null
            currentEngine = null
            state = if (code == 0) {
                DesktopSpeechState.Idle
            } else {
                DesktopSpeechState.Error(
                    DesktopSpeech.exitErrorMessage(engine.engine.label, code, output)
                )
            }
        }
    }

    private fun cancelCurrent(announceStop: Boolean) {
        val handle: SpeechProcessHandle?
        val engine: SpeechEngineChoice?
        synchronized(lock) {
            generation += 1
            handle = currentHandle
            engine = currentEngine
            currentHandle = null
            currentEngine = null
        }
        if (handle != null) {
            if (announceStop) {
                engine?.let { found ->
                    DesktopSpeech.stopCommand(found.engine, found.executable)?.let { command ->
                        val cancelHandle = try {
                            runtime.start(command)
                        } catch (_: Exception) {
                            // Best effort: the engine may already be gone.
                            null
                        }
                        try {
                            cancelHandle?.awaitExit()
                        } catch (_: Exception) {
                            // Best effort: proceed even if the cancel could not be awaited.
                        }
                    }
                }
            }
            try {
                handle.stop()
            } catch (_: Exception) {
                // Best effort: the process may have already exited.
            }
        }
    }
}
