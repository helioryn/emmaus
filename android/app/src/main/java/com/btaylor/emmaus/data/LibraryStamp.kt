package com.btaylor.emmaus.data

/**
 * Decides whether the installed copy of the bundled Bible library must be
 * refreshed from the APK asset.
 *
 * The library is copied to app storage on first launch. Schema version
 * alone cannot detect content updates (chapter guides, commentaries, new
 * translations can arrive without a schema bump), so the APK also ships a
 * `bible.version` stamp — the SHA-256 of the bundled library — and the
 * installed copy records the stamp it was copied from. Any mismatch, or a
 * missing stamp from an install that predates stamping, means refresh.
 * Personal data lives in user.json and is never touched by a refresh.
 */
object LibraryStamp {
    fun needsRefresh(
        installedExists: Boolean,
        installedStamp: String?,
        bundledStamp: String?
    ): Boolean {
        if (!installedExists) return true
        // Dev builds without a stamp keep the old behaviour rather than
        // re-copying the library on every launch.
        if (bundledStamp.isNullOrBlank()) return false
        return installedStamp?.trim() != bundledStamp.trim()
    }
}
