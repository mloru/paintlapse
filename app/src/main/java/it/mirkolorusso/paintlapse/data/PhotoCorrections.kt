package it.mirkolorusso.paintlapse.data

/** Livelli delle correzioni scelti per una foto sola, da 0 (niente) a 4 (tutto). La luce finale non c'è: se cambiasse tra una foto e l'altra il video lampeggerebbe. */
data class PhotoCorrections(val shadows: Int, val colors: Int, val glare: Int)
