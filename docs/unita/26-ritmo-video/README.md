# 26 — Ritmo del video

## Cosa e perché
Chiesto da Mirko (01/01/2027): scegliere quanto dura il video. Lunghezza, durata di una foto e durata della dissolvenza sono legate: lunghezza = foto × (ferma + dissolvenza) + inizio
e fine. Sceglierle tutte e tre darebbe richieste impossibili. Quindi si sceglie il **ritmo**, e accanto si legge la durata che ne esce con le foto di adesso.

| Ritmo | Stop-motion, ogni foto | Dissolvenza: ferma + passaggio |
|---|---|---|
| Lento | 0,8 s | 0,9 + 0,8 s |
| Normale (come prima) | 0,4 s | 0,45 + 0,4 s |
| Veloce | 0,2 s | 0,25 + 0,2 s |
| Su misura | da 0,2 a 3 s | da 0,2 a 3 s + da 0,2 a 2 s |

Prima e ultima foto restano 1,2 e 2,5 secondi, o più se le altre durano di più. La scelta si ricorda per tutti i quadri.

## Ordine di lettura
1. `video/Timing.kt`: la scelta (`Timing`) e dove si salva (`TimingStore`).
2. `video/VideoTimeline.kt`: `tempo()` traduce il ritmo in secondi, `timeline()` in fotogrammi, `videoSeconds()` dà la durata da mostrare.
3. `ui/video/TimingEditor.kt`: la pagina «Ritmo del video».
4. Test: `VideoTimelineTest` (conti) e `VideoTest.ilRitmoSiScegliESiRicorda` (schermata, e il file dura quanto promesso).

## Concetti, con paragoni PHP
- **`enum class` + `when`:** come un `enum` e un `match` di PHP 8. Senza `else`, se domani si aggiunge un ritmo il compilatore segnala ogni punto da completare.
- **`copy(photo = 10)`:** copia un oggetto cambiando un campo, come `clone` con una proprietà diversa. Lo stato non si modifica mai sul posto.
- **SharedPreferences:** un piccolo archivio chiave/valore sul telefono, come `Cache::forever()`. I valori letti si riportano nei limiti (`coerceIn`), come una validazione.

## Decisioni
- I cursori vanno a decimi di secondo. Il minimo è 0,2: più in fretta, foto con luci diverse farebbero lampeggiare lo schermo.
- Una pagina a parte, come per la data: nella schermata del video c'è già molto.
