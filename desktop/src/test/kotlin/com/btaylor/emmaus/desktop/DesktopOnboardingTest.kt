package com.btaylor.emmaus.desktop

import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopOnboardingTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempFile(): File {
        val dir = Files.createTempDirectory("emmaus-desktop-onboarding-test").toFile().also { tempDirs += it }
        return File(dir, "user.json")
    }

    @Test
    fun completionPersistsUnderAndroidMacCompatibleOnboardedKey() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        assertFalse(DesktopOnboarding.isDone(store))

        DesktopOnboarding.markDone(store)
        assertEquals("1", store.setting("onboarded"))
        val settings = JSONObject(file.readText()).getJSONObject("settings")
        assertEquals("1", settings.getString("onboarded"))

        val reopened = DesktopUserStore(file)
        assertTrue(DesktopOnboarding.isDone(reopened))
    }

    @Test
    fun readsSharedUserJsonOnboardedFlag() {
        val doneFile = tempFile()
        doneFile.writeText("""{"settings":{"onboarded":"1"}}""")
        assertTrue(DesktopOnboarding.isDone(DesktopUserStore(doneFile)))

        val notDoneFile = tempFile()
        notDoneFile.writeText("""{"settings":{"onboarded":"0"}}""")
        assertFalse(DesktopOnboarding.isDone(DesktopUserStore(notDoneFile)))

        val missingFile = tempFile()
        assertFalse(DesktopOnboarding.isDone(DesktopUserStore(missingFile)))
    }

    @Test
    fun onboardingStepsAreShortAndDescribeOnlyLinuxPreviewFeatures() {
        val steps = DesktopOnboarding.steps(isWindows = false)
        assertTrue(steps.size in 3..8, "expected a short tour, got ${steps.size} steps")
        assertTrue(steps.map { it.title }.distinct().size == steps.size)
        for (step in steps) {
            assertTrue(step.title.isNotBlank())
            assertTrue(step.body.isNotBlank())
            assertTrue(step.body.length <= 320, "step body too long: ${step.title}")
        }
        val all = steps.joinToString("\n") { step ->
            step.title + " " + step.body + " " + step.points.joinToString(" ")
        }
        for (feature in listOf(
            "offline", "study", "search", "note", "highlight", "bookmark",
            "pack", "plan", "sermon", "read aloud", "Settings", "About"
        )) {
            assertTrue(all.contains(feature, ignoreCase = true), "tour does not mention $feature")
        }
    }

    @Test
    fun windowsOnboardingDoesNotPromiseLinuxSpeechEngines() {
        val steps = DesktopOnboarding.steps(isWindows = true)
        assertTrue(steps.size in 3..8)
        val all = steps.joinToString("\n") { step ->
            step.title + " " + step.body + " " + step.points.joinToString(" ")
        }
        assertTrue(all.contains("read aloud", ignoreCase = true))
        assertTrue(all.contains("not available in the Windows preview yet"))
        assertFalse(all.contains("Speech Dispatcher"))
        assertFalse(all.contains("espeak"))
    }
}
