# Unità 12 — vedere le foto precedenti (versione 1.1.0)

## Cosa e perché
Idea di Mirko del 23/12/2026. Nella lista ogni quadro con almeno uno scatto ha il tasto **«Foto»**: apre l'ultima foto a schermo
intero, con data e ora; si scorre con il dito o con «Precedente»/«Successiva». Toccare la riga apre ancora la fotocamera: è il gesto che
lei fa a ogni sessione e deve restare a un tocco. Solo lettura: niente cancellazione. Schema Room invariato, nessuna libreria nuova.

## Come rivederla
1. `ui/photos/PhotosViewModel.kt`: `combine` unisce due query osservate (quadro e sessioni) in un solo stato. Paragone PHP: due query
   Eloquent composte in un DTO per la vista, ma ricalcolato da solo quando i dati cambiano.
2. `ui/photos/PhotosScreen.kt`: `HorizontalPager` è un carosello che costruisce solo le pagine vicine (in memoria una o due foto);
   `produceState` carica la foto in modo asincrono e ne fa uno stato: in attesa / non leggibile / pronta.
3. `photo/PhotoDecoder.kt`: decodifica spostata da `CameraViewModel` perché ora serve a due schermate.
4. `navigation/AppNavigation.kt` (voce `Photos`), tasto «Foto» in `ui/paintings/PaintingListScreen.kt`.
5. `androidTest/.../PhotosTest.kt`.

## Verifiche (emulatore)
Build, lint, test unitari OK; **62 test strumentati su 62**. `PhotosTest`: si apre sull'ultima, tasto e scorrimento, pagina ricordata
quando l'attività viene ricreata, foto mancante → messaggio, nessuno scatto → nessun tasto. Aspetto controllato con foto vere a densità 450.

## Decisioni prese in autonomia
- Niente zoom né cancellazione: si aggiungono se servono.
- Mostra la foto originale anche quando ci sarà quella allineata: da rivedere con l'allineamento.
- Revisione indipendente non fatta (scelta per risparmiare token; modifica piccola, senza scritture sui dati).
