package com.btaylor.emmaus.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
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
        val flags = signatureFlags()
        val archive = pm.getPackageArchiveInfo(apk.path, flags) ?: return false
        if (archive.packageName != context.packageName) return false

        val installed = runCatching { pm.getPackageInfo(context.packageName, flags) }.getOrNull()
            ?: return false
        if (archive.versionCode <= installed.versionCode) return false

        return signingCertificatesMatch(signerDigests(archive), signerDigests(installed))
    }

    /**
     * Exposed for tests: both sides must present at least one signer and the
     * sets must be identical. Two empty sets must never compare equal.
     */
    fun signingCertificatesMatch(newSigners: Set<String>, installedSigners: Set<String>): Boolean =
        newSigners.isNotEmpty() && installedSigners.isNotEmpty() && newSigners == installedSigners

    @Suppress("DEPRECATION")
    private fun signatureFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }

    @Suppress("DEPRECATION")
    private fun signerDigests(info: PackageInfo): Set<String> {
        val signatures: Array<Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signing = info.signingInfo ?: return emptySet()
            if (signing.hasMultipleSigners()) {
                signing.apkContentsSigners
            } else {
                signing.signingCertificateHistory
            }
        } else {
            info.signatures
        }
        return signatures?.map { it.toCharsString() }?.toSet() ?: emptySet()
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
