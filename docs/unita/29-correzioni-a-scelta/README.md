# 29 — Correzioni del video a scelta

## Cosa e perché
Idea di Mirko (01/01/2027): decidere se e quanto applicare ogni correzione, fare più video e tenere il più fedele o il preferito. Nella schermata «Video», sotto «Uniforma la luce», «Regola» apre quattro
cursori: **Ombre, Colori, Riflessi, Luce finale**. Cinque scatti: No, Poco, Metà, Molto, Tutto. Il primo vale «non applicata», quindi non servono interruttori. Di base è tutto su «Tutto», cioè il video di prima.

## Ordine di lettura
1. `video/Corrections.kt`: i livelli (`Corrections`), la miscela (`Stages.mix`), la luce finale attenuata (`weaken`), dove si salvano (`CorrectionsStore`).
2. `video/VideoMaker.kt`: calcola i passaggi, poi `encode` mescola ogni foto al livello scelto.
3. `ui/video/CorrectionsEditor.kt`: la pagina con i cursori.
4. Test: `CorrectionsTest` (i conti) e `VideoTest.leCorrezioniSiRegolanoESiRicordano` (schermata, memoria, nome del file).

## Come funziona la miscela
Ogni correzione si calcola sempre **intera** e resta in cache. Di ognuna si prende la differenza tra dopo e prima, e se ne aggiunge una parte: niente, un quarto, metà, tre quarti, tutta.
Cambiare livello non rifà i calcoli lunghi. Con le 8 foto del maiale, sull'emulatore: primo video 18 secondi, i successivi meno di 2.

Quanto cambia il video del maiale togliendo una sola correzione, in media su 255: luce finale 25, riflessi 4,6, ombre 1,9, colori 1,0.

## Concetti, con paragoni PHP
- **Cache dei passaggi:** come `Cache::remember()` con la parte costosa dentro e la formattazione fuori. I livelli sono la formattazione.
- **`Stages` contro `Corrections`:** il primo sono i dati calcolati, il secondo le preferenze. Tenerli separati permette di combinarli in modi nuovi senza rifare niente.
- **Estensione `fun suffix()` sul dato:** il nome del file dipende solo dai livelli, come un metodo su un value object.

## Decisioni
- **I livelli nel nome del file** (`-ombre0-colori4-riflessi2-luce4`), solo se diversi da quelli consigliati: nella galleria si capisce quale video è quale.
- **A metà riflessi** le zone già dipinte tornano a cambiare un po' da una foto all'altra: è il prezzo di una correzione parziale.
- **Le spiegazioni spariscono quando il video è pronto:** nella schermata non c'era più spazio e il video risultava minuscolo.
