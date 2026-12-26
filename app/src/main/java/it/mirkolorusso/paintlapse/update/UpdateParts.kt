package it.mirkolorusso.paintlapse.update

import java.io.File

/**
 * Le tre cose che [UpdateManager] chiede al mondo esterno: rete, lettura degli APK, installazione. Sono interfacce perché nei test si
 * mettono al loro posto delle finte, senza rete né telefono. Paragone PHP: le `interface` legate nel service container.
 */
interface UpdateSource {
    suspend fun fetchText(url: String): String

    /** Scarica in [dest] e restituisce l'SHA-256 (esadecimale). */
    suspend fun downloadApk(url: String, dest: File, onProgress: (Int) -> Unit): String
}

interface ApkReader {
    fun installed(): ApkIdentity

    /** `null` se il file non è un APK leggibile. */
    fun inspect(apk: File): ApkIdentity?
}

interface ApkInstaller {
    /** Permesso «installa app sconosciute» concesso a questa app? */
    fun canRequestInstalls(): Boolean

    suspend fun commit(apk: File, timing: () -> InstallTiming, onSessionCreated: (Int) -> Unit): CommitResult
}
