package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.audio.ReadingSpeed
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopSpeechTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempFile(): File {
        val dir = Files.createTempDirectory("emmaus-desktop-speech-test").toFile().also { tempDirs += it }
        return File(dir, "user.json")
    }

    private class FakeHandle(
        var exitCode: Int,
        var outputText: String = ""
    ) : SpeechProcessHandle {
        val exitLatch = CountDownLatch(1)
        var stopped = false
            private set

        override fun awaitExit(): Int? {
            exitLatch.await()
            return exitCode
        }

        override fun stop() {
            stopped = true
            exitLatch.countDown()
        }

        override fun output(): String = outputText

        fun finish(code: Int, output: String = outputText) {
            exitCode = code
            outputText = output
            exitLatch.countDown()
        }
    }

    private class FakeRuntime : SpeechRuntime {
        val available = mutableMapOf<String, String?>()
        val commands = mutableListOf<List<String>>()
        val handles = mutableListOf<FakeHandle>()
        var throwOnStart: IOException? = null
        var exitCode = 0
        var output = ""

        override fun findExecutable(command: String): String? = available[command]

        override fun start(command: List<String>): SpeechProcessHandle {
            commands += command
            throwOnStart?.let { throw it }
            return FakeHandle(exitCode, output).also { handles += it }
        }
    }

    private class Harness(val runtime: FakeRuntime = FakeRuntime()) {
        private val pending = ArrayDeque<() -> Unit>()
        val controller = DesktopSpeechController(runtime) { task -> pending += task }

        fun runNextPending() {
            val task = pending.removeFirstOrNull()
                ?: error("no pending speech completion task")
            task()
        }
    }

    private fun runtimeWith(vararg installed: String): FakeRuntime {
        val runtime = FakeRuntime()
        installed.forEach { command -> runtime.available[command] = "/usr/bin/$command" }
        return runtime
    }

    @Test
    fun readingSpeedDefaultsRangesAndPresetsMatchAndroidAndMacOs() {
        assertEquals(0.6f, ReadingSpeed.MIN)
        assertEquals(1.3f, ReadingSpeed.MAX)
        assertEquals(0.05f, ReadingSpeed.STEP)
        assertEquals(0.75f, ReadingSpeed.DEFAULT)
        assertEquals("0.75×", ReadingSpeed.label(ReadingSpeed.DEFAULT))
        assertEquals("0.75", ReadingSpeed.storageValue(ReadingSpeed.DEFAULT))
        val presets = ReadingSpeed.presets.map { it.multiplier to it.name }
        assertEquals(
            listOf(
                0.6f to "Slower",
                0.75f to "Default",
                1.0f to "Original speed",
                1.25f to "Faster"
            ),
            presets
        )
        assertEquals(1.25f, ReadingSpeed.clamp(1.234f))
        assertEquals(1.3f, ReadingSpeed.clamp(9f))
        assertEquals(0.6f, ReadingSpeed.clamp(0.1f))
        assertEquals(0.75f, ReadingSpeed.clamp(Float.NaN))
        assertEquals(0.75f, ReadingSpeed.fromSetting("not a number"))
    }

    @Test
    fun readingSpeedPersistsUnderAndroidKeyAndLoadsSharedUserJson() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        assertEquals(0.75f, DesktopSettings.loadReadingSpeed(store))

        assertEquals(1.25f, DesktopSettings.saveReadingSpeed(store, 1.234f))
        assertEquals("1.25", store.setting(DesktopSettings.KEY_READING_SPEED))
        val settings = JSONObject(file.readText()).getJSONObject("settings")
        assertEquals("1.25", settings.getString("readingSpeed"))

        val reopened = DesktopUserStore(file)
        assertEquals(1.25f, DesktopSettings.loadReadingSpeed(reopened))
        assertEquals(1.3f, DesktopSettings.saveReadingSpeed(reopened, 9f))
        assertEquals("1.30", DesktopUserStore(file).setting(DesktopSettings.KEY_READING_SPEED))

        val androidFile = tempFile()
        androidFile.writeText("""{"settings":{"readingSpeed":"0.90"}}""")
        assertEquals(0.9f, DesktopSettings.loadReadingSpeed(DesktopUserStore(androidFile)))
        val invalid = tempFile()
        invalid.writeText("""{"settings":{"readingSpeed":"oops"}}""")
        assertEquals(0.75f, DesktopSettings.loadReadingSpeed(DesktopUserStore(invalid)))
        val low = tempFile()
        low.writeText("""{"settings":{"readingSpeed":"0.1"}}""")
        assertEquals(0.6f, DesktopSettings.loadReadingSpeed(DesktopUserStore(low)))
    }

    @Test
    fun speedMapsToEspeakWordsPerMinuteAndSpeechDispatcherRate() {
        // 175 wpm * chapterRate(0.75 = 0.95 * 0.75) = 124.7 -> 125 wpm.
        assertEquals(125, DesktopSpeech.espeakWpm(0.75f))
        assertEquals(166, DesktopSpeech.espeakWpm(1.0f))
        assertEquals(100, DesktopSpeech.espeakWpm(0.6f))
        assertEquals(216, DesktopSpeech.espeakWpm(1.3f))

        assertEquals(-29, DesktopSpeech.spdSayRate(0.75f))
        assertEquals(-5, DesktopSpeech.spdSayRate(1.0f))
        assertEquals(-43, DesktopSpeech.spdSayRate(0.6f))
        assertEquals(23, DesktopSpeech.spdSayRate(1.3f))

        var previous = Int.MIN_VALUE
        for (step in 0..14) {
            val multiplier = 0.6f + step * 0.05f
            val wpm = DesktopSpeech.espeakWpm(multiplier)
            assertTrue(wpm > previous, "espeak wpm should rise with speed")
            previous = wpm
        }
    }

    @Test
    fun languageMappingMirrorsAndroidAndMacOs() {
        assertEquals("en", DesktopSpeech.spdLanguage(null))
        assertEquals("en", DesktopSpeech.spdLanguage(""))
        assertEquals("en", DesktopSpeech.spdLanguage("en"))
        assertEquals("he", DesktopSpeech.spdLanguage("he"))
        assertEquals("el", DesktopSpeech.spdLanguage("grc"))
        assertEquals("el", DesktopSpeech.spdLanguage("el"))
        assertEquals("ar", DesktopSpeech.spdLanguage("ar"))
        assertEquals("it", DesktopSpeech.spdLanguage("la"))
        assertEquals("en-us", DesktopSpeech.espeakVoice("en"))
        assertEquals("en-us", DesktopSpeech.espeakVoice(null))
        assertEquals("he", DesktopSpeech.espeakVoice("he"))
        assertEquals("el", DesktopSpeech.espeakVoice("grc"))
        assertEquals("it", DesktopSpeech.espeakVoice("la"))
    }

    @Test
    fun constructsSpeechDispatcherAndEspeakCommands() {
        assertEquals(
            listOf("/usr/bin/spd-say", "-w", "-r", "-29", "-l", "en", "--", "In the beginning"),
            DesktopSpeech.speakCommand(
                DesktopSpeechEngine.SPEECH_DISPATCHER,
                "/usr/bin/spd-say",
                "In the beginning",
                0.75f,
                "en"
            )
        )
        assertEquals(
            listOf("/usr/bin/spd-say", "-w", "-r", "-5", "-l", "he", "--", "בְּרֵאשִׁית"),
            DesktopSpeech.speakCommand(
                DesktopSpeechEngine.SPEECH_DISPATCHER,
                "/usr/bin/spd-say",
                "בְּרֵאשִׁית",
                1.0f,
                "he"
            )
        )
        assertEquals(
            listOf("/usr/bin/espeak-ng", "-s", "125", "-v", "en-us", "--", "In the beginning"),
            DesktopSpeech.speakCommand(
                DesktopSpeechEngine.ESPEAK_NG,
                "/usr/bin/espeak-ng",
                "In the beginning",
                0.75f,
                "en"
            )
        )
        assertEquals(
            listOf("/usr/bin/espeak", "-s", "216", "-v", "it", "--", "In principio"),
            DesktopSpeech.speakCommand(
                DesktopSpeechEngine.ESPEAK,
                "/usr/bin/espeak",
                "In principio",
                1.3f,
                "la"
            )
        )
        assertEquals(listOf("/usr/bin/spd-say", "-C"), DesktopSpeech.stopCommand(
            DesktopSpeechEngine.SPEECH_DISPATCHER,
            "/usr/bin/spd-say"
        ))
        assertNull(DesktopSpeech.stopCommand(DesktopSpeechEngine.ESPEAK_NG, "/usr/bin/espeak-ng"))
        assertNull(DesktopSpeech.stopCommand(DesktopSpeechEngine.ESPEAK, "/usr/bin/espeak"))
    }

    @Test
    fun plainTextStripsMarkupAndNotesBeforeSpeaking() {
        assertEquals(
            "For God so loved the world, that he gave his only begotten Son.",
            DesktopSpeech.plainText("For God so loved the world, that he gave his only begotten Son.")
        )
        assertEquals("love one another", DesktopSpeech.plainText("<i>love</i> <span>one</span> another"))
        assertEquals("beginning", DesktopSpeech.plainText("beginning <note>translator note</note>"))
        assertEquals("beginning", DesktopSpeech.plainText("beginning <!-- hidden -->"))
        assertEquals("love and peace", DesktopSpeech.plainText("**love** and _peace_"))
        assertEquals("Title verse", DesktopSpeech.plainText("# Title\nverse"))
        assertEquals("verse", DesktopSpeech.plainText("verse [1] {note}"))
        assertEquals("A & B \"quoted\" <C>", DesktopSpeech.plainText("A &amp; B &quot;quoted&quot; &lt;C&gt;"))
        assertEquals("line one line two", DesktopSpeech.plainText("  line one\n\n  line two\t"))
        assertEquals("", DesktopSpeech.plainText(" <note>only a note</note> "))
        assertEquals(
            "first verse second verse",
            DesktopSpeech.plainText(listOf("first <i>verse</i>", " ", "<note>x</note>", "second verse"))
        )
    }

    @Test
    fun detectionPrefersSpeechDispatcherThenEspeakAndFallsBackToNoEngine() {
        val spdController = DesktopSpeechController(runtimeWith("spd-say", "espeak-ng", "espeak"))
        assertEquals(DesktopSpeechEngine.SPEECH_DISPATCHER, spdController.detectEngine()?.engine)
        assertEquals("/usr/bin/spd-say", spdController.detectEngine()?.executable)

        val espeakNgController = DesktopSpeechController(runtimeWith("espeak-ng", "espeak"))
        assertEquals(DesktopSpeechEngine.ESPEAK_NG, espeakNgController.detectEngine()?.engine)

        val espeakController = DesktopSpeechController(runtimeWith("espeak"))
        assertEquals(DesktopSpeechEngine.ESPEAK, espeakController.detectEngine()?.engine)

        val noneController = DesktopSpeechController(runtimeWith())
        assertNull(noneController.detectEngine())
        assertEquals(DesktopSpeechState.Idle, noneController.state)
        assertTrue(noneController.engineSummary().contains("No speech engine"))
    }

    @Test
    fun controllerDoesNotAutoPlayAndSpeaksStrippedText() {
        val harness = Harness(runtimeWith("spd-say"))
        val controller = harness.controller
        assertEquals(DesktopSpeechState.Idle, controller.state)
        assertTrue(harness.runtime.commands.isEmpty(), "constructing the controller must not play audio")

        controller.speak("<i>In the beginning</i> [1]", "en", 0.75f, "Genesis 1:1")
        assertEquals(DesktopSpeechState.Speaking("Genesis 1:1"), controller.state)
        assertEquals(1, harness.runtime.commands.size)
        assertEquals(
            listOf("/usr/bin/spd-say", "-w", "-r", "-29", "-l", "en", "--", "In the beginning"),
            harness.runtime.commands.single()
        )
        val handle = harness.runtime.handles.single()
        handle.finish(0)
        harness.runNextPending()
        assertEquals(DesktopSpeechState.Idle, controller.state)
    }

    @Test
    fun noEngineShowsInstallHintNotSpeechAndRetryRecovers() {
        val runtime = runtimeWith()
        val harness = Harness(runtime)
        val controller = harness.controller
        controller.speak("In the beginning", "en", 0.75f, "Genesis 1:1")
        val state = controller.state
        assertTrue(state is DesktopSpeechState.NoEngine)
        assertTrue(state.message.contains("sudo apt install speech-dispatcher"))
        assertTrue(state.message.contains("sudo apt install espeak-ng"))
        assertTrue(runtime.commands.isEmpty())

        runtime.available["espeak-ng"] = "/usr/bin/espeak-ng"
        controller.retry()
        assertEquals(DesktopSpeechState.Idle, controller.state)
        controller.speak("In the beginning", "en", 0.75f, "Genesis 1:1")
        assertTrue(controller.state is DesktopSpeechState.Speaking)
        assertEquals("/usr/bin/espeak-ng", runtime.commands.single().first())
        assertEquals("Genesis 1:1", (controller.state as DesktopSpeechState.Speaking).label)
    }

    @Test
    fun blankTextDoesNotLaunchEngine() {
        val runtime = runtimeWith("spd-say")
        val controller = DesktopSpeechController(runtime)
        controller.speak("  <note>only note</note> ", "en", 0.75f, "Genesis 1:1")
        assertEquals(DesktopSpeechState.Idle, controller.state)
        assertTrue(runtime.commands.isEmpty())
    }

    @Test
    fun newUtteranceStopsPreviousAndCancelsSpeechDispatcher() {
        val harness = Harness(runtimeWith("spd-say"))
        val controller = harness.controller
        controller.speak("First verse", "en", 0.75f, "Verse 1")
        val first = harness.runtime.handles.single()
        controller.speak("Second verse", "en", 1.0f, "Verse 2")
        assertTrue(first.stopped)
        assertEquals(DesktopSpeechState.Speaking("Verse 2"), controller.state)
        assertEquals(
            listOf(
                listOf("/usr/bin/spd-say", "-w", "-r", "-29", "-l", "en", "--", "First verse"),
                listOf("/usr/bin/spd-say", "-C"),
                listOf("/usr/bin/spd-say", "-w", "-r", "-5", "-l", "en", "--", "Second verse")
            ),
            harness.runtime.commands
        )
        val second = harness.runtime.handles.last()
        // A late exit from the cancelled utterance must not overwrite the new state.
        first.finish(1, "cancelled")
        harness.runNextPending()
        assertEquals(DesktopSpeechState.Speaking("Verse 2"), controller.state)
        second.finish(0)
        harness.runNextPending()
        assertEquals(DesktopSpeechState.Idle, controller.state)
    }

    @Test
    fun stopCancelsSpeechAndIgnoresLateCompletion() {
        val harness = Harness(runtimeWith("spd-say"))
        val controller = harness.controller
        controller.speak("A long chapter", "en", 0.75f, "John 3")
        val handle = harness.runtime.handles.single()
        controller.stop()
        assertEquals(DesktopSpeechState.Idle, controller.state)
        assertTrue(handle.stopped)
        assertEquals(
            listOf("/usr/bin/spd-say", "-C"),
            harness.runtime.commands.drop(1).single()
        )
        handle.finish(3, "killed")
        harness.runNextPending()
        assertEquals(DesktopSpeechState.Idle, controller.state)
    }

    @Test
    fun espeakStopKillsProcessWithoutCancelCommand() {
        val harness = Harness(runtimeWith("espeak-ng"))
        val controller = harness.controller
        controller.speak("A verse", "he", 1.0f, "Genesis 1:1")
        assertEquals(
            listOf("/usr/bin/espeak-ng", "-s", "166", "-v", "he", "--", "A verse"),
            harness.runtime.commands.single()
        )
        val handle = harness.runtime.handles.single()
        controller.stop()
        assertTrue(handle.stopped)
        assertEquals(1, harness.runtime.commands.size)
        assertEquals(DesktopSpeechState.Idle, controller.state)
    }

    @Test
    fun launchFailureBecomesErrorStateAndDoesNotCrash() {
        val runtime = runtimeWith("spd-say")
        runtime.throwOnStart = IOException("cannot execute spd-say")
        val harness = Harness(runtime)
        val controller = harness.controller
        controller.speak("In the beginning", "en", 0.75f, "Genesis 1:1")
        val state = controller.state
        assertTrue(state is DesktopSpeechState.Error)
        assertTrue(state.message.contains("Could not start Speech Dispatcher"))
        assertTrue(state.message.contains("cannot execute spd-say"))
        assertNotNull(controller.engineSummary())
    }

    @Test
    fun engineExitFailureBecomesErrorMessageWithOutput() {
        val harness = Harness(runtimeWith("espeak-ng"))
        val controller = harness.controller
        controller.speak("In the beginning", "en", 0.75f, "Genesis 1:1")
        val handle = harness.runtime.handles.single()
        handle.finish(2, "ALSA: cannot open audio device")
        harness.runNextPending()
        val state = controller.state
        assertTrue(state is DesktopSpeechState.Error)
        assertTrue(state.message.contains("espeak-ng failed (exit 2)"))
        assertTrue(state.message.contains("cannot open audio device"))

        // Retry after an error clears it once an engine is present.
        controller.retry()
        assertEquals(DesktopSpeechState.Idle, controller.state)
        assertFalse(controller.state is DesktopSpeechState.Error)
    }
}
