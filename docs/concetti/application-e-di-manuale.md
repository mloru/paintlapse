# `Application` e dependency injection a mano

`Application` è la classe che il sistema crea **una volta per processo**, prima di qualunque attività, servizio o
receiver. La si dichiara nel manifest (`android:name=".PaintLapseApp"`). Qui crea l'`AppContainer`.

`AppContainer` è un oggetto che costruisce e tiene le dipendenze condivise (`updateManager`, domani il database Room).
Paragone: il service container di Laravel, ma senza magia: un `lazy` per ogni servizio e il costruttore che riceve ciò
che gli serve (`UpdateManager(manifestUrl, workDir, downloader, inspector, installer)`), quindi si testa passando finti.

Chi non ha un costruttore controllato dall'app (un `BroadcastReceiver`, un worker) arriva al container da
`context.applicationContext as PaintLapseApp`. Scartati: `object` globali (stato nascosto, difficili da testare) e
una libreria di DI (Hilt/Koin) per un'app con poche dipendenze.
