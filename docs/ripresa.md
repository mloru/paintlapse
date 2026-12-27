# Ripresa (28/12/2026, notte)

## Stato
- `develop` (solo locale, 9 commit avanti a origin): dopo la 1.6.0 contiene l'ombra nelle ultime foto (unità 24) e i colori simili nel video (unità 25), provate sul Pixel.
- **Ramo corrente `feature/snap`, NON unito**: `develop` ci è già dentro. Snap a calamita (unità 18): soglie 3% e 5%, bersaglio tratteggiato, colpetto con permesso `VIBRATE`
  (ok di Mirko), interruttore «Contorno», niente al primo scatto, «Nascondi foto»/«Mostra foto». Suite 171 su 171, poi cambiate solo scritte (rifatti i 5 test della schermata).
- APK di prova: `verifiche/pixel/paintlapse-snap.apk` (`1.7.0-snap5`, versionCode 9).
- Niente è pubblicato né inviato. Non si pubblica senza un ok esplicito di Mirko.

## Esito della prova di Mirko su snap5
«Mi torna tutto.» Il Pixel non scalda; sull'A25 non si sa. Un'osservazione: **inquadrando lo schermo del portatile ricompare il contorno bianco**. È un rettangolo luminoso, quindi
viene scambiato per una tela. Dà solo il contorno: l'aggancio scatta soltanto se coincide con la foto precedente.
Registro, se salvato: `verifiche/snap/prova3.log` (distanze, tempi, blocco esposizione) e `prova3-vibrazioni.log`.

## Prossimi passi
1. Leggere il registro: quanto ci mette ad agganciarsi con la foto dritta; decidere se il 3% basta.
2. Portatile: proposta, lasciare così. Alternativa: mostrare il bianco solo se è abbastanza vicino al bersaglio.
3. Aggiornare `docs/unita/18-snap/README.md` (terza prova) e BACKLOG.
4. Con l'ok di Mirko, unire: `scripts/chiudi-unita.sh feature/snap`, solo in locale. Togliere prima questo file.
5. Sull'A25: controllare calore, fluidità del contorno e colpetto (aggiungerlo a `docs/prove-prossima-versione.md`, parte 3).

## Domande aperte per Mirko
- Seconda copia della chiave di firma fuori da Drive: fatta?
- Si possono chiudere le vecchie prove sul Pixel (unità 03-05 e 07-10) nel BACKLOG?

## Strumenti
- Emulatori di Claude: `verifiche/avd` (`Prova1` porta 5570, `Prova2` 5572; avvio con `ANDROID_AVD_HOME=$PWD/verifiche/avd`), ora spenti. Suite in due metà:
  `bash verifiche/avd/meta.sh emulator-5570 0` e `… emulator-5572 1` insieme. Al primo avvio 3 test di `UpdateReadyTest` erano rossi, poi verdi: causa non accertata.
- L'emulatore `PaintLapse_Release` (5556) è di Mirko: non toccarlo.
