# Changelog

**Ultima versione pubblicata: 1.8.0.**

**Questo file si legge anche nell'app:** da qui vengono l'avviso dopo ogni aggiornamento e la pagina «Cronologia aggiornamenti». Va scritto per chi dipinge, non per chi
programma: cosa si può fare e dove si trova, senza parole tecniche. Questa introduzione e «In preparazione» nell'app non compaiono.

**Come si aggiorna:** chi finisce una modifica che si nota usando l'app aggiunge una riga a «In preparazione», nello stesso ramo. Solo al rilascio, dopo le
prove, quel titolo diventa `## <versionName> (versionCode <N>) — gg/mm/aaaa, hh:mm` e si aggiorna la riga in cima: senza titolo, `scripts/rilascia.sh` si ferma.
Nelle versioni già pubblicate si può migliorare il testo, non i fatti. Ogni voce sta su una riga sola; il formato lo controlla `ChangelogTest`.

## 1.8.0 (versionCode 11) — 01/01/2027, 20:16
### Novità
- Puoi scegliere quanto dura il video: nella schermata «Video» tocca «Cambia ritmo» e scegli «Lento», «Normale» o «Veloce». Con «Su misura» decidi tu quanto resta ferma ogni foto e quanto dura la dissolvenza.
- Dopo lo scatto l'app ti avvisa se la foto è mossa o sfocata, o se una parte della tela è molto più scura dell'altra. Puoi tenerla così o rifarla: la nuova prende il posto di quella venuta male.
- Puoi decidere quanto correggere il video: nella schermata «Video», sotto «Uniforma la luce», tocca «Regola». Ombre, colori, riflessi e luce finale vanno ognuno da «No» a «Tutto». Così puoi fare più video dello stesso quadro e tenere quello che ti piace di più.
- Puoi correggere anche una foto sola: in «Regola» tocca «Scegli foto per foto». Vedi ogni foto come uscirà nel video e sposti i suoi cursori; le altre non cambiano. Le scelte restano con il quadro e le puoi cambiare per il video dopo.
- In «Regola» c'è anche «Zone scure», in prova e spento all'inizio: rende di un colore solo le zone scure che la lampada schiarisce in tutte le foto. Se due colori vicini diventano uguali, rimettilo su «No».
### Miglioramenti
- L'app spiega come scattare bene le due foto che contano di più per il video: la prima, quando crei il quadro, e l'ultima, quando tocchi «Segna come finito». Se l'ultima non è venuta bene, puoi rifarla subito da lì.
- Nella fotocamera, prima di scattare, vedi in alto i consigli su luce, ombre e riflessi. Si spengono con «Consigli», e la scelta resta.
- Con «Uniforma la luce» acceso il video è più luminoso e il quadro finito ha colori più vivi. Prima, se la prima foto era scura, restava spento fino alla fine.
- Con «Uniforma la luce» acceso spariscono anche i riflessi della lampada sulla pittura, che facevano sembrare il colore più chiaro per un attimo. Se ne resta uno, scatta un'altra foto spostandoti un po'.
- Nel video non si vede più la striscia di tavolo o di cavalletto lungo il bordo della tela.

## 1.7.0 (versionCode 10) — 28/12/2026, 00:10
### Novità
- Mentre inquadri, l'app disegna il contorno della tela. Quando sei nella stessa posizione della foto precedente diventa verde e il telefono dà un colpetto. Si spegne con «Contorno», accanto a «Nascondi foto».
### Miglioramenti
- Con «Uniforma la luce» acceso, dal video spariscono anche le ombre che restano fino all'ultima foto, per esempio se dipingi sempre con la stessa lampada. Se l'app non è sicura che sia un'ombra e non pittura, non tocca niente.
- Con «Uniforma la luce» acceso, i colori non cambiano più di colpo se fotografi un po' di giorno e un po' di sera. Le foto salvate restano come sono.

## 1.6.0 (versionCode 9) — 27/12/2026, 19:03
### Novità
- Quando c'è un aggiornamento da installare, l'avviso nella lista dei quadri ha anche il pulsante «Novità»: toccalo per leggere che cosa cambia prima di installarlo.
- Quando crei un video c'è un nuovo interruttore, «Uniforma la luce». Quando è acceso, luminosità e tonalità sono simili dall'inizio alla fine; spento, ogni foto appare come l'hai scattata. Quelle salvate non cambiano.
- Con «Uniforma la luce» acceso, dal video spariscono anche le ombre di passaggio, come quella della mano, del pennello o del cavalletto. Restano quelle piccole lontane dai bordi e quelle che ci sono in tutte le foto. Se ce n'è una nell'ultima foto, scattane un'altra senza ombra.
### Miglioramenti
- Quando crei un quadro, l'app ti spiega perché conviene fotografare la tela ancora bianca, prima di dipingere.
- La pagina che elenca le novità di tutte le versioni ora si chiama «Cronologia aggiornamenti». La trovi nella lista dei quadri, toccando i tre puntini in alto.
- «Installa ora» è più veloce: se l'aggiornamento è già sul telefono lo installa subito. Prima poteva scaricarlo una seconda volta.
- Recuperare una copia di sicurezza richiede meno spazio libero. Se si interrompe, puoi riprovare senza ritrovarti quadri doppi.
- La foto in trasparenza che ti guida è sempre l'ultima venuta bene, mai una rimasta fuori dal video.
### Correzioni
- Le foto con un'ombra netta, o fatte quando la tela è ancora quasi tutta bianca, ora si sovrappongono bene alle altre.
- Se tieni una foto con la tela tagliata, il pezzo aggiunto dall'app ha la stessa luce del resto. Prima si poteva vedere uno stacco. Vale per le foto nuove.
- Se crei il video subito dopo aver scattato, l'app aspetta di aver sistemato tutte le foto. Prima le ultime potevano mancare senza avviso.
- L'avviso che c'è un aggiornamento da installare resta anche quando il telefono è senza rete. Prima poteva sparire.
- Se l'app non riesce a controllare gli aggiornamenti, il messaggio dice il motivo giusto. Prima parlava di rete assente anche quando la rete funzionava.

## 1.5.0 (versionCode 8) — 25/12/2026, 18:55
### Novità
- Se fotografi con il telefono in orizzontale, puoi raddrizzare il quadro: apri «Foto» o «Video» e tocca «Ruota» finché è dritto. Vale per tutte le foto di quel quadro, anche quelle già fatte, per il video e per la cartolina.
- Nei quadri nuovi non serve: l'app capisce dalla prima foto come tieni il telefono.
### Correzioni
- La data nel video finisce al posto giusto anche se le foto sono state fatte in orizzontale.

## 1.4.0 (versionCode 7) — 25/12/2026, 18:33
### Novità
- Ogni quadro ha la sua scheda: il prima e dopo da scorrere con il dito, le date, i suoi colori e una cartolina da mandare a chi vuoi. Si apre dai tre puntini accanto al quadro oppure, se è finito, toccandolo.
- Nella scheda puoi correggere le date di inizio e di fine, aggiungere il giorno in cui hai comprato il kit e il link alla sua pagina: tocca «Modifica».
- Puoi eliminare una foto venuta male: apri «Foto» e tocca «Elimina».
- Dai tre puntini accanto a un quadro puoi cambiargli nome, segnarlo come finito o eliminarlo.
- Puoi tenere una copia di sicurezza di quadri e foto in una cartella del telefono, che si aggiorna da sola. La trovi nei tre puntini in alto, alla voce «Backup/ripristino».
- Nel video puoi mostrare la data di ogni foto. Scegli tu posizione, carattere, stile e qualsiasi colore, con o senza bordo.
- L'app ha un'icona nuova: il quadro del maialino e la mano che lo dipinge.
- Dopo ogni aggiornamento trovi qui che cosa è cambiato. Puoi rileggerlo quando vuoi: tre puntini in alto, poi «Cronologia aggiornamenti».
### Miglioramenti
- Quando inizi un quadro, l'app ti ricorda di fotografare la tela ancora bianca.

## 1.3.1 (versionCode 6) — 24/12/2026, 21:16
### Correzioni
- Dopo ogni foto l'app ti dice sempre se è venuta bene. Se il controllo è lento, con «Non aspettare» puoi andare avanti subito.

## 1.3.0 (versionCode 5) — 24/12/2026, 01:04
### Novità
- Puoi creare il video del tuo quadro che prende colore: lo guardi, lo salvi nella galleria o lo mandi a chi vuoi.
- Se nella foto manca un pezzo di tela, l'app te lo dice e ti propone di rifarla. Se la tieni, resta fuori dal video finché non decidi tu di usarla.
### Correzioni
- La barra del cavalletto non viene più scambiata per il bordo della tela.
- Nelle foto un po' tagliate non compare più una riga scura.

## 1.2.0 (versionCode 4) — 23/12/2026, 03:00
### Novità
- Le foto si raddrizzano e si allineano da sole, con la stessa luce. In «Foto» puoi vedere solo la tela oppure la foto intera.
- Se l'app non trova i bordi della tela, puoi indicarli tu spostando i quattro angoli.
- Se una foto non combacia con le altre, l'app ti propone di rifarla.

## 1.1.1 (versionCode 3) — 23/12/2026, 01:35
### Correzioni
- I pulsanti degli aggiornamenti non finiscono più sotto la barra in fondo allo schermo.

## 1.1.0 (versionCode 2) — 23/12/2026, 01:20
### Novità
- Puoi rivedere tutte le foto di ogni quadro.

## 1.0 (versionCode 1) — 23/12/2026, 01:15
### Novità
- È la prima versione: crei un quadro e lo fotografi ogni volta che dipingi.
- Mentre inquadri, vedi in trasparenza la foto precedente: ti aiuta a rimetterti nella stessa posizione.
- L'app si aggiorna da sola.
