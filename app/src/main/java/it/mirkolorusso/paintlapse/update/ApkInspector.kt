package it.mirkolorusso.paintlapse.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import java.io.File
import java.security.MessageDigest

/** Legge pacchetto, versione e firma dell'app installata e di un APK scaricato. */
class ApkInspector(private val context: Context) {
    private val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())

    fun installed(): ApkIdentity = identity(context.packageManager.getPackageInfo(context.packageName, flags))

    /** `null` se il file non è un APK leggibile. */
    fun inspect(apk: File): ApkIdentity? =
        context.packageManager.getPackageArchiveInfo(apk.absolutePath, flags)?.let(::identity)

    private fun identity(info: PackageInfo): ApkIdentity {
        val sha = MessageDigest.getInstance("SHA-256")
        val signers = info.signingInfo?.apkContentsSigners.orEmpty().map { sha.digest(it.toByteArray()).toHex() }.toSet()
        return ApkIdentity(info.packageName, info.longVersionCode, signers)
    }
}
