package it.mirkolorusso.paintlapse.camera

import android.Manifest
import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.camera.camera2.interop.camera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.takePicture
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import it.mirkolorusso.paintlapse.photo.ExposureLock
import it.mirkolorusso.paintlapse.photo.NoExposureLock
import it.mirkolorusso.paintlapse.photo.ShotExposure
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * I due rami sull'emulatore: la camera **posteriore** (`virtualscene`) non dichiara il blocco AE/AWB → normalizzazione;
 * la **frontale** lo dichiara → ramo con blocco. Non c'è `Preview` (servirebbe una superficie): il flusso ripetuto è un
 * `ImageAnalysis` che scarta i fotogrammi, ma i callback e lo scatto sono quelli veri.
 */
@RunWith(AndroidJUnit4::class)
class ExposureLockerTest {
    @get:Rule
    val permesso: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val store = CameraDiagnosticsStore(context)
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var provider: ProcessCameraProvider
    private lateinit var owner: TestOwner
    private lateinit var locker: ExposureLocker
    private lateinit var capture: ImageCapture
    private lateinit var analysis: ImageAnalysis
    private lateinit var camera: Camera

    private class TestOwner : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
    }

    @Before
    fun preparaProvider() = runBlocking {
        provider = ProcessCameraProvider.awaitInstance(context)
        withContext(Dispatchers.Main) { provider.unbindAll() }
    }

    @After
    fun libera() {
        runBlocking {
            withContext(Dispatchers.Main) {
                if (::capture.isInitialized) provider.unbind(capture, analysis)
                if (::owner.isInitialized) owner.registry.currentState = Lifecycle.State.DESTROYED
            }
        }
        executor.shutdown()
    }

    /** Collega e attende il primo fotogramma dopo [ExposureLocker.attach]. */
    private fun bind(selector: CameraSelector) = runBlocking {
        locker = ExposureLocker(store)
        capture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .camera2Interop { stillCaptureCallback = locker.stillCallback }
            .build()
        analysis = ImageAnalysis.Builder().build().apply { setAnalyzer(executor) { it.close() } }
        withContext(Dispatchers.Main) { owner = TestOwner().also { it.registry.currentState = Lifecycle.State.RESUMED } }
        rebind(selector)
    }

    /** (Ri)collega gli stessi use case e lo stesso locker, come fa il ViewModel a ogni apertura della schermata. */
    private fun rebind(selector: CameraSelector) = runBlocking {
        withContext(Dispatchers.Main) { camera = provider.bindToLifecycle(owner, selector, capture, analysis) }
        locker.attach(camera)
        // Il callback ripetuto si registra solo se la camera dichiara un blocco (altrimenti non serve): aspetta un fotogramma vero.
        if (store.record.value.aeLockAvailable == true) withTimeout(10_000) { locker.previewReadings.first { it != null } }
    }

    /** Il blocco confermato e il tempo fino al risultato (senza lo sblocco, che in `ShotSaver` corre in parallelo al salvataggio). */
    private fun shoot(exposure: ShotExposure): Pair<ExposureLock, Long> = runBlocking {
        val file = File(context.cacheDir, "locker-${UUID.randomUUID()}.jpg")
        try {
            val start = SystemClock.elapsedRealtime()
            exposure.lock()
            try {
                capture.takePicture(ImageCapture.OutputFileOptions.Builder(file).build())
                assertTrue("JPEG scritto", file.length() > 0)
                val result = exposure.result()
                result to (SystemClock.elapsedRealtime() - start)
            } finally {
                exposure.unlock()
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun posteriore_non_dichiara_il_blocco_e_resta_nel_ramo_normalizzazione() {
        bind(CameraSelector.DEFAULT_BACK_CAMERA)
        val d = store.record.value
        Log.i("ExposureLockerTest", "posteriore: livello=${d.hardwareLevel} ae=${d.aeLockAvailable} awb=${d.awbLockAvailable}")
        assumeTrue("la posteriore dell'emulatore non dichiara il blocco", d.aeLockAvailable == false && d.awbLockAvailable == false)
        val (lock, ms) = shoot(locker)
        Log.i("ExposureLockerTest", "posteriore: scatto in $ms ms, blocco=$lock")
        assertEquals(ExposureLock(false, false), lock)
        // Nessuna richiesta di blocco è mai partita.
        assertFalse(locker.previewReadings.value?.aeRequested == true)
        assertTrue(store.record.value.lastShotAt > 0)
    }

    @Test
    fun frontale_blocca_e_registra_solo_il_confermato_poi_sblocca() {
        bind(CameraSelector.DEFAULT_FRONT_CAMERA)
        val d = store.record.value
        Log.i("ExposureLockerTest", "frontale: livello=${d.hardwareLevel} ae=${d.aeLockAvailable} awb=${d.awbLockAvailable}")
        assumeTrue("la frontale dell'emulatore dichiara il blocco", d.aeLockAvailable == true && d.awbLockAvailable == true)

        val (lock, ms) = shoot(locker)
        Log.i("ExposureLockerTest", "frontale: scatto con blocco in $ms ms, confermato=$lock")
        assertEquals("l'HAL dell'emulatore riporta LOCKED: il blocco è confermato", ExposureLock(true, true), lock)
        assertEquals("il registro coincide con l'ultima diagnostica", lock.ae, store.record.value.lastAeLocked)
        assertEquals(lock.awb, store.record.value.lastAwbLocked)

        // Dopo lo scatto il blocco è tolto: i fotogrammi tornano a richiedere AE_LOCK=false.
        val unlocked = runBlocking {
            withTimeoutOrNull(3_000) { locker.previewReadings.first { it != null && it.aeRequested != true && it.awbRequested != true } }
        }
        assertNotNull("dopo lo scatto i fotogrammi non richiedono più il blocco", unlocked)
    }

    @Test
    fun il_blocco_non_allunga_lo_scatto_oltre_il_limite() {
        bind(CameraSelector.DEFAULT_FRONT_CAMERA)
        assumeTrue(store.record.value.aeLockAvailable == true)
        // Il primo scatto scalda la pipeline; poi tre con e tre senza il blocco (alternati).
        shoot(NoExposureLock)
        val without = mutableListOf<Long>()
        val with = mutableListOf<Long>()
        repeat(3) {
            without += shoot(NoExposureLock).second
            with += shoot(locker).second
        }
        Log.i("ExposureLockerTest", "tempi senza blocco $without ms, con blocco $with ms")
        val added = with.average() - without.average()
        Log.i("ExposureLockerTest", "tempo aggiunto dal blocco in media: ${added.toLong()} ms")
        assertTrue("tempo aggiunto ${added.toLong()} ms", added < 2_500)
    }

    @Test
    fun cancellare_il_blocco_a_meta_e_sbloccare_non_lascia_nulla_di_bloccato() {
        bind(CameraSelector.DEFAULT_FRONT_CAMERA)
        assumeTrue(store.record.value.aeLockAvailable == true)
        runBlocking {
            // Timeout cortissimo: lock() viene cancellato durante la messa a fuoco o l'attesa.
            withTimeoutOrNull(30) { locker.lock() }
            locker.unlock()
            val unlocked = withTimeoutOrNull(3_000) { locker.previewReadings.first { it != null && it.aeRequested != true && it.awbRequested != true } }
            assertNotNull(unlocked)
        }
        // E uno scatto successivo funziona.
        shoot(locker)
    }

    @Test
    fun unbind_durante_il_fuoco_fa_terminare_lock_e_non_blocca_la_sessione_nuova() {
        bind(CameraSelector.DEFAULT_FRONT_CAMERA)
        assumeTrue(store.record.value.aeLockAvailable == true)
        runBlocking {
            val job = async(Dispatchers.Default) {
                val start = SystemClock.elapsedRealtime()
                locker.lock()
                SystemClock.elapsedRealtime() - start
            }
            delay(60)
            // Come CameraViewModel all'uscita: detach, poi unbind (BACK, HOME che ferma il lifecycle).
            locker.detach()
            withContext(Dispatchers.Main) { provider.unbind(capture, analysis) }
            val limit = FOCUS_TIMEOUT_MS + LOCK_CONFIRM_TIMEOUT_MS + 1_000
            val ms = withTimeoutOrNull(limit) { job.await() }
            Log.i("ExposureLockerTest", "unbind durante il fuoco: lock() terminato in $ms ms")
            assertNotNull("lock() deve terminare entro ${limit} ms (prima restava sospeso finché non tornava una camera)", ms)
            job.cancel()
        }
        // Il ritorno della camera: l'azzeramento di `attach` toglie ogni blocco, e nessuno lo rimette (nessuna coroutine zombie).
        rebind(CameraSelector.DEFAULT_FRONT_CAMERA)
        runBlocking {
            val unlocked = withTimeoutOrNull(3_000) { locker.previewReadings.first { it != null && it.aeRequested != true && it.awbRequested != true } }
            assertNotNull("dopo il rientro i fotogrammi non richiedono il blocco", unlocked)
            delay(1_500)
            val last = locker.previewReadings.value
            assertFalse("nessun blocco applicato alla sessione nuova", last?.aeRequested == true || last?.awbRequested == true)
        }
        // E lo scatto successivo funziona e blocca davvero.
        assertEquals(ExposureLock(true, true), shoot(locker).first)
    }

    @Test
    fun senza_fotocamera_collegata_ogni_passo_ritorna_senza_errori() = runBlocking {
        val fresh = ExposureLocker(store)
        fresh.lock()
        assertEquals(ExposureLock(), fresh.result())
        fresh.unlock()
    }
}
