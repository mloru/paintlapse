package it.mirkolorusso.paintlapse.update

import java.net.URI
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/** Contenuto di `update.json`. Paragone PHP: un DTO immutabile con validazione. */
@Serializable
data class UpdateManifest(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val notes: String = "",
    /** Facoltativo. `JsonElement` e non `String`: se un giorno contenesse altro, l'aggiornamento deve funzionare lo stesso. */
    val changelog: JsonElement? = null,
) {
    /** Le ultime versioni, nel formato di `CHANGELOG.md`; vuoto se manca o non è un testo. */
    val changelogText: String get() = (changelog as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
}

class ManifestInvalidException(message: String) : Exception(message)

// ignoreUnknownKeys: un campo aggiunto in futuro al manifest non deve rompere le build già installate.
private val json = Json { ignoreUnknownKeys = true }
private val SHA256_REGEX = Regex("[0-9a-fA-F]{64}")

/**
 * Legge e valida il manifest. Restituisce `apkUrl` assoluto (risolto rispetto a [manifestUrl]) e
 * `sha256` in minuscolo. Lancia [ManifestInvalidException] se qualcosa non torna.
 */
fun parseManifest(text: String, manifestUrl: String): UpdateManifest {
    val raw = try {
        json.decodeFromString<UpdateManifest>(text)
    } catch (e: SerializationException) {
        throw ManifestInvalidException("JSON non valido: ${e.message}")
    } catch (e: IllegalArgumentException) {
        throw ManifestInvalidException("JSON non valido: ${e.message}")
    }
    if (raw.versionCode <= 0) throw ManifestInvalidException("versionCode deve essere > 0")
    if (!SHA256_REGEX.matches(raw.sha256)) throw ManifestInvalidException("sha256 non è di 64 cifre esadecimali")
    val apk = try {
        URI(manifestUrl).resolve(raw.apkUrl)
    } catch (e: IllegalArgumentException) {
        throw ManifestInvalidException("apkUrl non valido: ${e.message}")
    }
    val scheme = apk.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") throw ManifestInvalidException("apkUrl deve essere http o https")
    // Un manifest servito in https non può puntare a un APK in chiaro.
    if (URI(manifestUrl).scheme.equals("https", ignoreCase = true) && scheme != "https") {
        throw ManifestInvalidException("apkUrl in http con manifest in https")
    }
    return raw.copy(apkUrl = apk.toString(), sha256 = raw.sha256.lowercase())
}
