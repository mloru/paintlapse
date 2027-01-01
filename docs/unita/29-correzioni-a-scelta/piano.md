# 29 — Correzioni del video a scelta (piano, 01/01/2027)

**Stato (01/01/2027): codice scritto, da rifinire.** Fatti: `video/Corrections.kt` (livelli 0-4, `Stages.mix`, `weaken`, `CorrectionsStore`), `ui/video/CorrectionsEditor.kt`, riga «Correzioni» con «Regola» sotto
«Uniforma la luce», livelli nel nome del file. Prove: `CorrectionsTest` e `VideoTest.leCorrezioniSiRegolanoESiRicordano`. Il primo scatto è «No», l'ultimo «Tutto»: nessun interruttore in più (deciso da Mirko).
**Manca:** guardare i video del maiale con livelli diversi e i tempi dal secondo in poi; guardare le schermate del pannello (la schermata «Video» è già piena); README, CHANGELOG, prove sul Pixel; suite completa; unione solo in locale.
**Tempi sull'emulatore (8 foto):** primo video 18 s, i successivi con altri livelli meno di 2 s. Sette varianti del maiale e le schermate in `verifiche/primo-quadro/varianti/`, ancora da guardare.
Differenza media dal video con tutto al massimo, su 255: senza luce finale 25, senza riflessi 4,6, senza ombre 1,9, senza colori 1,0.

 Idea di Mirko: decidere se e quanto applicare ogni correzione, fare più video e tenere il più fedele o il preferito.

## Interfaccia
- Nella schermata «Video» resta «Uniforma la luce», acceso di base: chi non vuole pensarci non vede altro.
- Sotto, «Regola le correzioni» apre un pannello come quello del ritmo, con quattro cursori a scatti: **Ombre, Colori, Riflessi, Luce finale**. Valori: No, Poco, Metà, Molto, Tutto. Di base «Tutto».
- «Torna ai valori consigliati». Le scelte si ricordano, come il ritmo.
- Un'anteprima ferma dell'ultima foto che cambia muovendo i cursori, se basta il tempo di calcolo: altrimenti si sceglie alla cieca.

## Come
- Ogni correzione si calcola intera, una volta sola, e si tiene in cache. Il livello è una miscela fra la foto prima e dopo quel passaggio: cambiare livello non deve rifare i calcoli.
- **Ordine:** ogni passaggio parte dal risultato intero del precedente, e si miscelano le differenze. Con «No» la differenza vale zero.
- **Attenzione ai riflessi:** a metà forza un punto dipende di nuovo dalla propria foto, quindi la zona torna a cambiare un po'. È il compromesso scelto da chi abbassa il cursore: va scritto nel pannello.
- Nome del video con i livelli diversi dal consigliato, per distinguere le versioni.

## Prove
Tutto a «Tutto» dà lo stesso video di oggi; tutto a «No» quello con la luce uniformata e nessun ritocco; il secondo video con livelli diversi non ricalcola; i livelli si ricordano.
