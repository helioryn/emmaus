package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun comparesVersionsNumerically() {
        assertTrue(UpdateChecker.isNewer("1.4.1", "1.4.0"))
        assertTrue(UpdateChecker.isNewer("1.10.0", "1.9.9"))
        assertTrue(UpdateChecker.isNewer("2.0", "1.99.99"))
        assertFalse(UpdateChecker.isNewer("1.4.1", "1.4.1"))
        assertFalse(UpdateChecker.isNewer("1.4.0", "1.4.1"))
    }

    @Test
    fun parsesTheAndroidReleaseAndPrefersTheFullApk() {
        val json = """
            {
              "tag_name": "v1.5.0-android",
              "body": "Changes",
              "assets": [
                {"name":"Emmaus-1.5.0-core.apk","size":10,"browser_download_url":"https://example/core.apk","digest":"sha256:bbb"},
                {"name":"Emmaus-1.5.0.apk","size":20,"browser_download_url":"https://example/full.apk","digest":"sha256:aaa"}
              ]
            }
        """.trimIndent()
        val update = UpdateChecker.parseRelease(json)!!
        assertEquals("1.5.0", update.version)
        assertEquals("https://example/full.apk", update.apkUrl)
        assertEquals(20, update.apkBytes)
        assertEquals("aaa", update.sha256)
        assertEquals("Changes", update.notes)
    }

    @Test
    fun parsesAVersionTagWithoutTheAndroidSuffix() {
        val json = """
            {
              "tag_name": "v1.0.0",
              "body": "First release",
              "assets": [
                {"name":"Emmaus-1.0.0.apk","size":76,"browser_download_url":"https://example/app.apk"}
              ]
            }
        """.trimIndent()
        val update = UpdateChecker.parseRelease(json)!!
        assertEquals("1.0.0", update.version)
        assertEquals("https://example/app.apk", update.apkUrl)
    }

    @Test
    fun ignoresThePacksRelease() {
        val json = """{"tag_name":"packs-v1","assets":[{"name":"WEB.db"}]}"""
        assertNull(UpdateChecker.parseRelease(json))
    }

    @Test
    fun ignoresOtherPlatformReleases() {
        val json = """{"tag_name":"v1.5.0-macos","assets":[{"name":"Emmaus.dmg"}]}"""
        assertNull(UpdateChecker.parseRelease(json))
    }

    @Test
    fun ignoresReleasesWithoutAnApk() {
        val json = """{"tag_name":"v1.5.0-android","assets":[{"name":"notes.txt"}]}"""
        assertNull(UpdateChecker.parseRelease(json))
    }
}
