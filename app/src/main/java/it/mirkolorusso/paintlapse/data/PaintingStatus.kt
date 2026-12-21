package it.mirkolorusso.paintlapse.data

/**
 * Stato di un quadro. [code] è ciò che finisce nel database: stringa stabile (da CLAUDE.md),
 * indipendente dal nome Kotlin, così rinominare l'enum non rompe i dati già salvati.
 */
enum class PaintingStatus(val code: String) {
    IN_PROGRESS("IN_CORSO"),
    FINISHED("FINITO");

    companion object {
        /** Codice sconosciuto = dati corrotti o versione più nuova: meglio un'eccezione che un valore inventato. */
        fun fromCode(code: String): PaintingStatus =
            entries.firstOrNull { it.code == code } ?: throw IllegalArgumentException("Stato quadro sconosciuto: '$code'")
    }
}
