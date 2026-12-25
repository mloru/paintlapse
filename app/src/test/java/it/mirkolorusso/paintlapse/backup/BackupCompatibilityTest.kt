package it.mirkolorusso.paintlapse.backup

import java.io.File
import java.util.zip.ZipFile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * REQUISITO: una copia fatta con una versione qualsiasi dell'app si recupera con tutte quelle dopo.
 *
 * In `androidTest/assets/copie/` c'è uno zip come lo scriveva ogni versione che ne ha cambiato la forma. Quei file non si toccano e
 * non si tolgono mai (lo controlla anche `scripts/controlla-schema.sh`): sul suo telefono può esserci una copia scritta così.
 * Se [laFormaDiOggiEFotografata] fallisce perché hai aggiunto un campo: dagli un valore predefinito in [BackupIndex] e aggiungi un
 * file nuovo con il nome della versione in preparazione. Il ripristino completo di ogni file lo prova `BackupManagerTest`.
 */
class BackupCompatibilityTest {
    private val files = File("src/androidTest/assets/copie").listFiles { f -> f.extension == "zip" }.orEmpty()
        .sortedWith(compareBy({ part(it, 0) }, { part(it, 1) }, { part(it, 2) }))

    private fun index(file: File) = file.inputStream().use(::readArchiveIndex)

    private fun json(file: File) = ZipFile(file).use { it.getInputStream(it.getEntry("indice.json")).readBytes() }.decodeToString()

    private fun part(file: File, i: Int) = file.nameWithoutExtension.split('.')[i].toInt()

    /** Tutti i nomi dei campi, con il loro percorso: `paintings.photos.size`. */
    private fun fields(element: JsonElement, path: String = ""): Set<String> = when (element) {
        is JsonObject -> element.flatMapTo(mutableSetOf()) { (key, value) -> fields(value, "$path.$key") + "$path.$key" }
        is JsonArray -> element.flatMapTo(mutableSetOf()) { fields(it, path) }
        else -> emptySet()
    }

    @Test
    fun ogniVersioneSiLeggeAncora() {
        assertTrue("mancano le copie di riferimento", files.isNotEmpty())
        for (file in files) {
            val index = index(file)
            assertNotNull("${file.name} non si legge più", index)
            val photos = file.inputStream().use { input -> readArchivePhotos(input) { _, _ -> } }
            assertEquals(file.name, index!!.paintings.flatMap { it.photos }.map { it.name }.toSet(), photos)
        }
    }

    @Test
    fun laPrimaVersioneMantieneIlSuoSignificato() {
        val saved = index(files.first())!!.paintings.single()
        val painting = saved.toPainting()
        assertEquals("Girasoli d'estate", painting.title)
        assertEquals("FINITO", painting.status.code)
        assertEquals(1_796_319_000_000, painting.startedAt.toEpochMilli())
        assertEquals(1_798_215_292_749, painting.finishedAt!!.toEpochMilli())
        assertEquals("2026-11-23", painting.purchasedOn.toString())
        assertEquals("https://kit.example/girasoli", painting.link)
        assertEquals(0.12, painting.corners!!.topRightY, 0.0)
        val photo = saved.photos[1]
        assertEquals(listOf("20261210-211000-002.jpg", 1002L, 1_796_933_400_000, "una nota", true, false, true),
            photo.run { listOf(name, size, takenAt, note, aeLocked, awbLocked, keepCut) })
    }

    /** Se scriviamo un campo in più o in meno, l'ultima copia di riferimento non basta più. */
    @Test
    fun laFormaDiOggiEFotografata() {
        val latest = files.last()
        val written = index(latest)!!.encode().decodeToString()
        assertEquals("forma cambiata rispetto a ${latest.name}: leggi il commento di questa classe", fields(Json.parseToJsonElement(json(latest))), fields(Json.parseToJsonElement(written)))
    }

    /** Una copia di domani può avere campi in più: finché il formato è lo stesso si legge, altrimenti non la si tocca. */
    @Test
    fun campiInPiuEFormatoPiuNuovo() {
        val index = Json.parseToJsonElement(json(files.last())).jsonObject
        assertNotNull(decodeBackupIndex(JsonObject(index + ("nuovo" to JsonPrimitive(1))).toString().encodeToByteArray()))
        assertNull(decodeBackupIndex(JsonObject(index + ("format" to JsonPrimitive(BACKUP_FORMAT + 1))).toString().encodeToByteArray()))
    }
}
