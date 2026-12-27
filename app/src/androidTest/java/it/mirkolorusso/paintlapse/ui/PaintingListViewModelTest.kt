package it.mirkolorusso.paintlapse.ui

import it.mirkolorusso.paintlapse.data.DbTestBase
import it.mirkolorusso.paintlapse.data.PaintingRepository
import it.mirkolorusso.paintlapse.ui.paintings.PaintingListViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaintingListViewModelTest : DbTestBase() {
    @Test
    fun creazioneFallita_nonFaCrashareESegnalaIlMessaggio() = runBlocking {
        val vm = withContext(Dispatchers.Main) { PaintingListViewModel(PaintingRepository(db), deletePainting = {}) }
        // Tabella tolta sotto i piedi: l'insert lancia SQLiteException (Room riaprirebbe un DB in memoria chiuso, quindi non basta close()).
        db.openHelper.writableDatabase.apply {
            execSQL("PRAGMA foreign_keys=OFF")
            execSQL("DROP TABLE session")
            execSQL("DROP TABLE painting")
        }

        withContext(Dispatchers.Main) { vm.create("Girasoli", "Quadro del 21 dicembre") }

        withTimeout(15_000) { vm.createFailed.first { it } }
        assertNull(vm.openCamera.value)

        withContext(Dispatchers.Main) { vm.onCreateFailedShown() }
        assertEquals(false, vm.createFailed.value)
    }
}
