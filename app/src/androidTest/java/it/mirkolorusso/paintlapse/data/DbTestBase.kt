package it.mirkolorusso.paintlapse.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Before

/** Database in memoria, ricreato per ogni test. */
abstract class DbTestBase {
    protected lateinit var db: AppDatabase

    @Before
    fun creaDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    }

    @After
    fun chiudiDb() = db.close()
}
