# 30 — Correzioni foto per foto (proposta, 01/01/2027)

**Stato: proposta, in attesa dell'ok di Mirko.** Idea sua: decidere se e quanto applicare ogni correzione su ogni singola foto, prima di fare il video.

## Foto vecchie e nuove sono nello stesso stato
Per ogni foto l'app tiene due file: l'originale e il fotogramma raddrizzato con la luce uniformata. Ombre, colori, riflessi e luce finale si calcolano **solo mentre si fa il video**, in cache, e non si scrivono mai sulle foto.
Quindi non ci saranno foto «corrette» e «non corrette»: anche i quadri fatti con la 1.7.0 o prima possono usare tutte le correzioni, a qualunque livello.

## Proposta
- I cursori generali (unità 29) valgono per tutte le foto. Una singola foto può avere i suoi: «Come le altre» oppure livelli propri.
- **Tre cursori per foto: ombre, colori, riflessi.** La luce finale resta unica: diversa da foto a foto, farebbe lampeggiare il video.
- Pagina con una foto alla volta, scorrendo, e l'anteprima che cambia con i cursori: calcolati una volta i passaggi, mescolare una foto sola è rapido (`Stages.mix`).
- I calcoli restano interi: cambiare una foto non cambia le altre, che possono continuare a prendere da lei la pittura senza riflesso.
- Abbassare i riflessi su una foto sola fa di nuovo cambiare le zone già dipinte in quel punto del video: va scritto nella pagina.

## Da decidere
Dove salvare le eccezioni: nel database (entrano nella copia di sicurezza, ma serve una migrazione e `BackupCompatibilityTest` deve restare verde) o nelle preferenze (più semplice, ma si perdono cambiando telefono). Consigliato: database.
