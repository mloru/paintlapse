# Icona dell'app

Scelta da Mirko il 25/12/2026: **B · La tela intera** (il maiale del quadro e la mano che lo dipinge).

- `proposte.png`, `proposte-b.png`: i fogli di confronto. `proposta-*.svg`: i singoli disegni.
- `genera.py`: disegna le proposte. `in_android.py`: traduce la B nei file dell'app.

## Come funziona un'icona Android
Non è un'immagine sola, come una favicon. È fatta di livelli (`mipmap-anydpi/ic_launcher.xml`):
- **sfondo** e **primo piano**: disegni di 108 punti; il telefono ne mostra solo i 72 centrali, ritagliati a cerchio (Pixel) o quadrato
  arrotondato (Samsung). Perciò la parte importante sta al centro;
- **monocromatica**: per le «icone a tema». Android usa solo la forma e ci mette i colori dello sfondo scelto dall'utente.

I disegni sono vettoriali (parenti stretti dell'SVG), quindi un solo file va bene per ogni schermo. Le vecchie copie `.webp` per densità
servivano solo ad Android 7 e precedenti: tolte, perché l'app parte da Android 16.

Per ritoccarla: modificare `genera.py`, poi `python3 docs/icona/in_android.py`. I file `ic_launcher_*.xml` non si modificano a mano.
