package com.btaylor.emmaus.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/** Verifies and hands a downloaded APK to the system package installer. */
object UpdateInstaller {

    fun currentVersion(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"
    }.getOrDefault("0")

    fun isPlayInstall(context: Context): Boolean = runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getInstallerPackageName(context.packageName) == "com.android.vending"
    }.getOrDefault(false)

    /**
     * The download must be the same app, a newer version, and signed by the same
     * certificate as the installed copy. This stops a tampered asset from being
     * offered as an update.
     */
    @Suppress("DEPRECATION")
    fun isTrustedUpdate(context: Context, apk: File): Boolean {
        val pm = context.packageManager
        val archive = pm.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNATURES) ?: return false
        if (archive.packageName != context.packageName) return false

        val installed = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        if (archive.versionCode <= installed.versionCode) return false

        val newSigs = archive.signatures?.map { it.toCharsString() }?.toSet() ?: return false
        val oldSigs = installed.signatures?.map { it.toCharsString() }?.toSet() ?: return false
        return newSigs == oldSigs
    }

    /** Opens the system installer. The user still confirms the installation. */
    fun install(context: Context, apk: File) {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
