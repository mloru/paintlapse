package it.mirkolorusso.paintlapse.news

import android.content.Context
import android.util.Log
import java.io.IOException
import java.time.DateTimeException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Le novità di ogni versione: tutte, e quelle da mostrare dopo un aggiornamento. */
class News(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("novita", Context.MODE_PRIVATE)

    /** Dal changelog messo dentro l'app alla compilazione. Un errore qui non deve impedire di usare l'app. */
    val all: List<Release> by lazy {
        try {
            parseChangelog(appContext.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() })
        } catch (e: IOException) {
            Log.w("News", "changelog assente", e)
            emptyList()
        } catch (e: DateTimeException) {
            Log.w("News", "changelog illeggibile", e)
            emptyList()
        }
    }

    private val _unseen = MutableStateFlow<List<Release>>(emptyList())

    /** Da annunciare adesso; vuota se non c'è niente di nuovo. */
    val unseen: StateFlow<List<Release>> = _unseen

    /** Ultima versione di cui ha visto le novità. */
    var lastSeen: Long?
        get() = prefs.getLong(KEY_SEEN, -1).takeIf { it >= 0 }
        set(value) = prefs.edit().apply { if (value == null) remove(KEY_SEEN) else putLong(KEY_SEEN, value) }.apply()

    private val packageInfo get() = appContext.packageManager.getPackageInfo(appContext.packageName, 0)

    @Synchronized
    fun refresh(installed: Long = packageInfo.longVersionCode) {
        val fresh = packageInfo.let { it.firstInstallTime == it.lastUpdateTime }
        _unseen.value = unseenReleases(all, lastSeen, installed, fresh)
        // Niente da mostrare: si segna subito, così al prossimo aggiornamento si sa da dove si parte.
        if (_unseen.value.isEmpty()) lastSeen = installed
    }

    /** Lette: non si ripropongono. Finché non chiude l'avviso restano da leggere. */
    fun markSeen() {
        _unseen.value.maxOfOrNull { it.code }?.let { lastSeen = it }
        _unseen.value = emptyList()
    }

    private companion object {
        const val KEY_SEEN = "ultima_vista"
    }
}
