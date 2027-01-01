# 30 — Correzioni foto per foto

## Cosa e perché
Chiesto da Mirko (01/01/2027): decidere se e quanto applicare ogni correzione su ogni singola foto, vedere quali correzioni ha la foto che si sta guardando, e poterle cambiare per il video successivo.
Da «Regola», «Scegli foto per foto» apre una foto alla volta, **come uscirà nel video**, con tre cursori: Ombre, Colori, Riflessi.

- Finché non si tocca un cursore la foto è «Come le altre» e segue i livelli generali. Appena se ne tocca uno ha «Livelli solo per questa foto».
- «Rimetti come le altre» vale per quella foto, «Rimetti tutte le foto uguali» (nella pagina prima) per tutte.
- «qui non serve» accanto a un cursore: in quella foto la correzione non ha trovato niente, e spostarlo non cambia l'immagine.
- Fatto un video, i livelli restano e si possono cambiare: il video pronto non vale più e se ne fa un altro.

## Foto vecchie e nuove
Nessuna foto viene mai modificata: le correzioni si calcolano solo per il video. Quindi valgono anche per i quadri fotografati con la 1.7.0 o prima.

## Ordine di lettura
1. `data/PhotoCorrections.kt` e `data/Session.kt`: i tre livelli di una foto, o niente.
2. `data/AppDatabase.kt`: versione 5. Test: `MigrationTest.databaseV4ConDatiConservaTutto`.
3. `backup/BackupIndex.kt`: il campo `corrections` nella copia di sicurezza, e la copia di riferimento `1.8.0.zip`.
4. `video/Corrections.kt`, `of()`: i livelli della foto, se ne ha, altrimenti quelli generali.
5. `video/VideoMaker.kt`: `prepare()` calcola i passaggi, `preview()` una foto sola, `make()` il video. Usano le stesse funzioni, così l'anteprima non può mostrare altro.
6. `ui/video/VideoViewModel.kt`, `showPhoto()`, e `ui/video/PhotoCorrectionsEditor.kt`.
7. Test della schermata: `VideoTest.leCorrezioniSiScelgonoFotoPerFoto`.

## Concetti, con paragoni PHP
- **`@Embedded`:** un value object sparso su più colonne, come un embeddable di Doctrine. Se le tre colonne sono vuote l'oggetto è `null`.
- **`AutoMigration`:** Room confronta gli schemi salvati in `app/schemas/` e scrive da sé l'`ALTER TABLE`, come una migrazione generata da Doctrine.
- **`Mutex`:** `Cache::lock()` dentro un solo processo. Anteprima e video scrivono gli stessi file in cache: uno alla volta.
- **`Deferred` e `await()`:** una promessa di Guzzle. La preparazione parte una volta sola e chi la vuole la aspetta: cambiare foto o livello intanto non la fa ripartire (`VideoTest.laPreparazioneNonRicomincia`).
- **Memoizzazione in `FinalLight.gain`:** come `once()` di Laravel, con una chiave. Ogni movimento di un cursore rifaceva la stessa misura; ora si rifà solo se cambiano le foto. Ogni chiamante riceve una copia, perché la attenua e la rilascia.
- **`Job.cancel()`:** ogni spostamento del cursore ferma il calcolo precedente, come annullare una richiesta Ajax ancora in corso.

## Decisioni
- **Nel database e non nelle preferenze:** entrano nella copia di sicurezza e si cancellano con la foto.
- **La luce finale resta unica:** diversa da una foto all'altra, farebbe lampeggiare il video.
- **Abbassare i riflessi su una foto sola** fa di nuovo cambiare le zone già dipinte in quel punto del video.
- **I calcoli usano sempre tutte le foto intere:** i livelli di una foto non cambiano le altre.
- **Nel nome del video** c'è quante foto hanno livelli propri (`-singole2`).
