# 17 — Data delle foto nel video (per la prossima versione)

Nella schermata «Video» c'è l'interruttore «Data sulle foto», spento all'inizio. Acceso, mostra un'anteprima sull'ultima foto e «Cambia aspetto della data»:
formato, posizione, colore, carattere, stile. Le scelte valgono anche per i video successivi. Cambiarne una toglie il video già pronto, che va rifatto.

## Scelte
- **Sempre ora italiana** (`Europe/Rome`, ora legale compresa), anche con il telefono in un altro fuso.
- **Una sola funzione disegna la data**, `drawDate`: la usano sia l'anteprima sia il video. Le misure sono in proporzione all'immagine, quindi
  quello che si vede è quello che esce.
- **Riempimento e bordo a scelta (chiesto da Mirko):** due colori liberi, ognuno con il suo selettore; il bordo si può togliere. All'inizio bianco con bordo
  scuro, che si legge ovunque. Senza bordo la data può sparire su uno sfondo dello stesso colore: per questo c'è l'anteprima.
- **Grassetto, corsivo e sottolineato** si combinano: sono tre interruttori, non una scelta sola.
- **Selettore nella pagina e non in una finestra**, così l'anteprima resta visibile. È scritto a mano (`ui/video/ColorPicker.kt`): Android non ne ha uno pronto,
  e una libreria per questo solo uso non valeva la pena.
- **Dissolvenza:** le foto sfumano, la data no. A metà passaggio cambia di colpo, così non si vedono mai due date insieme.
- **Tela stretta:** la scritta si rimpicciolisce invece di uscire dal bordo.
- **Caratteri già presenti in Android:** nessun file in più. Sul Samsung «A mano» potrebbe avere un aspetto diverso: da guardare sull'A25.

## Da leggere, in ordine
1. `video/DateStamp.kt`: le scelte possibili (enum), `text` e `drawDate`.
2. `video/DateLayer.kt`: come la scritta finisce su un fotogramma. Lavora solo su una striscia dell'immagine, per non rallentare.
3. `video/VideoMaker.kt`: dove si applica, nella dissolvenza e nella foto ferma.
4. `ui/video/DateStampEditor.kt`: la schermata delle scelte.
5. `video/DateStampStore.kt`: il salvataggio delle scelte.

I test sono in `DateStampTest` (fusi orari), `VideoMakerTest` (rilegge i fotogrammi del video) e `VideoTest` (dalla schermata). Scritti prima del codice e visti fallire.

## Concetti, con paragoni PHP
- **`Instant` + `ZoneId`** sono come un `DateTimeImmutable` in UTC e `setTimezone()`: si salva l'istante, il fuso si applica solo quando si scrive.
- **`enum class` con un valore** (`DateFormat.DATE.pattern`) è un backed enum di PHP 8.1.
- **`stamp.copy(fill = it)`** è come un DTO `readonly` con un metodo `with…()`: si crea una copia con un campo diverso.
- **Generics e funzioni come parametri:** `Choices<T>` disegna qualsiasi elenco di scelte; chi la chiama le passa anche come ottenere l'etichetta.
