package it.mirkolorusso.paintlapse.news

import android.content.Context
import android.util.Log
import java.io.IOException
import java.time.DateTimeException

/** Le novità di ogni versione. Quali ha già visto lo sa `UpdateRecord.lastLaunchedVersion`. */
class News(context: Context) {
    private val appContext = context.applicationContext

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
}
