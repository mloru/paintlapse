# Changelog

Cosa cambia in ogni versione di PaintLapse, dalla più recente. Sta solo qui: nell'app si vede solo la nota breve dell'aggiornamento.

**Ultima versione pubblicata: 1.3.1.**

**Come si aggiorna:** chi finisce una modifica che si nota usando l'app aggiunge una riga a «In preparazione», nello stesso ramo. Solo al rilascio, dopo le
prove, quel titolo diventa `## <versionName> (versionCode <N>) — gg/mm/aaaa` e si aggiorna la riga qui sopra: senza titolo, `scripts/rilascia.sh` si ferma.
Le versioni già pubblicate non si riscrivono.

## In preparazione (non pubblicato)
Scritto ma non ancora provato sui telefoni.
### Novità
- Si può eliminare una foto, con conferma. Se è la prima, le altre vengono riallineate a partire dalla successiva.
- Dal menu di ogni quadro: rinomina, segna come finito (e torna indietro), elimina con tutte le sue foto.
- Copia di sicurezza di quadri e foto in una cartella a scelta, aggiornata da sola. Dopo una reinstallazione si recupera tutto da lì.
- Data delle foto nel video, spenta all'inizio: formato, posizione, colore, carattere e stile a scelta, con anteprima.
- Icona nuova: il quadro del maiale e la mano che lo dipinge.
### Migliorie
- Promemoria più chiaro: la prima foto va fatta alla tela ancora bianca. Compare quando si dà il nome al quadro e nella fotocamera.

## 1.3.1 (versionCode 6) — 24/12/2026
La versione consegnata.
### Correzioni
- Dopo ogni foto l'app dice sempre se è venuta bene, anche quando il controllo è lento. Con «Non aspettare» si può andare avanti subito.

## 1.3.0 (versionCode 5) — 24/12/2026
### Novità
- Video del quadro, in stop-motion o in dissolvenza: si guarda, si salva nella galleria e si condivide.
- Se nella foto manca un pezzo di tela, l'app lo dice e propone di rifarla. La foto resta fuori dal video, salvo scelta esplicita.
### Correzioni
- La barra del cavalletto non viene più scambiata per il bordo della tela.
- Niente più riga scura dove si completa una tela tagliata.

## 1.2.0 (versionCode 4) — 23/12/2026
### Novità
- Le foto vengono raddrizzate, allineate e portate alla stessa luce da sole. In «Foto» si vede solo la tela, oppure la foto intera.
- Se l'app non trova i bordi della tela, si possono indicare a mano i quattro angoli.
- Se una foto non si allinea, l'app propone di rifarla.

## 1.1.1 (versionCode 3) — 23/12/2026
### Correzioni
- I pulsanti degli aggiornamenti non finiscono più sotto la barra di navigazione.

## 1.1.0 (versionCode 2) — 23/12/2026
### Novità
- Si possono rivedere le foto precedenti di ogni quadro.

## 1.0 (versionCode 1) — 23/12/2026
Prima versione.
- Lista dei quadri e «Nuovo quadro».
- Scatto con la foto precedente in trasparenza, a opacità regolabile. Esposizione e bianco bloccati, se il telefono lo permette.
- Aggiornamenti automatici da GitHub, con verifica del file scaricato.
