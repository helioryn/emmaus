package com.btaylor.emmaus.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryStampTest {
    @Test
    fun missingInstalledLibraryInstalls() {
        assertTrue(LibraryStamp.needsRefresh(false, null, "abc"))
    }

    @Test
    fun preStampInstallRefreshesOnce() {
        // The chapter-guides bug: an install from before guide tables
        // existed has no stamp and must pick up the bundled library.
        assertTrue(LibraryStamp.needsRefresh(true, null, "abc"))
    }

    @Test
    fun changedBundledLibraryRefreshes() {
        assertTrue(LibraryStamp.needsRefresh(true, "old", "new"))
    }

    @Test
    fun matchingStampKeepsInstalledLibrary() {
        assertFalse(LibraryStamp.needsRefresh(true, "abc", "abc"))
        assertFalse(LibraryStamp.needsRefresh(true, " abc\n", "abc"))
    }

    @Test
    fun unstampedDevBuildDoesNotRecopyEveryLaunch() {
        assertFalse(LibraryStamp.needsRefresh(true, null, null))
        assertFalse(LibraryStamp.needsRefresh(true, "abc", ""))
    }
}
