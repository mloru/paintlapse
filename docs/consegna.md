# Consegna: scheda da tenere sul telefono

**Consegnata il 24/12/2026.** La scheda resta com'era quel giorno; la regola unica vale sempre.

**Regola unica:** sul suo telefono solo `adb install -r` con un APK di `rilasci/`. Mai «disinstalla», mai «Cancella dati», mai Android Studio.

## Prima di partire
- [ ] 1.3.1 aggiornata e provata sul Pixel (video, galleria e WhatsApp già provati con la 1.3.0)
- [ ] Backup della chiave fatto
- [ ] PC carico, cavo USB **dati**, wifi disponibile
- [ ] Emulatore spento, Pixel scollegato

## 1. Preparare il telefono (con lei)
- [ ] Impostazioni → Informazioni sul telefono → Informazioni sul software: annota **versione Android e One UI**
- [ ] Lì tocca 7 volte «Numero build» (chiede il PIN)
- [ ] Impostazioni → Opzioni sviluppatore → **Debug USB** attivo
- [ ] Impostazioni, cerca «**Blocco automatico**» → spento
- [ ] Collega il cavo, accetta «Consentire il debug USB?»

I nomi dei menu possono cambiare un po': se non trovi una voce, usa la ricerca delle Impostazioni.

## 2. Installare
Si installa apposta la **1.2.0**, così si vede subito se l'app si aggiorna da sola alla 1.3.1.

```
cd ~/code/PaintLapse
adb devices
adb install -r rilasci/4/paintlapse-1.2.0.apk
```
- [ ] `adb devices` mostra **una sola riga** con `device`
- [ ] L'installazione risponde `Success`
- Se compare `INSTALL_FAILED_…`: fermati, non disinstallare nulla, annota il messaggio.

## 3. Provare l'aggiornamento (il controllo più importante)
- [ ] Apri PaintLapse, con il wifi attivo
- [ ] Alla richiesta tocca **Apri impostazioni** → «Consenti da questa origine» → torna indietro
- [ ] Se serve, tocca **Installa ora**. L'installazione parte **uscendo dall'app**. Play Protect probabilmente apre una sua finestra: accetta l'analisi e aspetta (sul Pixel circa 30 secondi)
- [ ] ⋮ → **Aggiornamenti**: versione installata **1.3.1**
- Se non si aggiorna: riprova una volta con «Installa ora», poi installa a mano dal PC:
  `adb install -r rilasci/6/paintlapse-1.3.1.apk`

## 4. Due foto di prova
- [ ] «Nuovo quadro» → «Prova», concedi la fotocamera
- [ ] Fotografa un quadro o un foglio rettangolare, **tutto intero**, su uno sfondo diverso
- [ ] Seconda foto spostandoti un po'
- [ ] «Foto»: le due immagini devono restare ferme passando dall'una all'altra
- [ ] «Video» → «Crea il video» → deve partire l'anteprima
- [ ] ⋮ → Aggiornamenti: fai uno screenshot della riga «Fotocamera»

## 5. Chiudere
- [ ] **Debug USB** spento, cavo scollegato
- [ ] Blocco automatico: **lasciarlo spento** se lei è d'accordo. Da acceso può bloccare gli aggiornamenti (l'app lo segnala)

## Da dire a lei
- La **prima foto** di ogni quadro è la più importante: tela vuota, tutta intera, luce diffusa.
- Poi **una foto a fine sessione**, più o meno dallo stesso punto. Se l'app chiede di rifarla, conviene.
- Quando l'app si aggiorna può apparire **Play Protect**: basta accettare l'analisi e aspettare.
- Le foto restano solo sul suo telefono. **Disinstallando l'app si perdono.**
