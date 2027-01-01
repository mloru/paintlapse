# 31 — Zone scure di un colore solo

## Cosa e perché
In un paint by numbers ogni zona ha una tinta sola: se una parte è più chiara del resto, è luce. La correzione «Riflessi» copia la pittura pulita da un'altra foto, quindi non può niente contro un riflesso
presente in **tutte** le foto, come quello sulla fascia marrone del maiale. Mirko ha confrontato le due versioni e ha giudicato più fedele quella uniformata (01/01/2027).

In «Regola» c'è il cursore **«Zone scure»**, da «No» a «Tutto». Di base è su «No»: finora è provato su un quadro solo.

## Ordine di lettura
1. `video/ZoneLeveler.kt`: `insides()` trova le zone, `level()` misura lo schiarimento, `apply()` lo toglie da una foto.
2. `video/VideoMaker.kt`, `lookOf()`: le correzioni uguali per tutto il video (luce finale e zone scure).
3. Test: `ZoneLevelerTest`, con una tela disegnata: la fascia torna uniforme, il cielo e la tela non dipinta restano identici.

## Come funziona
1. Nell'ultima foto si cercano i confini: lì il colore salta di colpo, mentre un riflesso cambia piano. Quello che sta tra i confini è una zona.
2. Si tengono solo le zone **scure** e grandi tra lo 0,08% e il 5% della tela. Il cielo resta fuori: azzurri diversi si somigliano e sembrerebbero una zona sola, che verrebbe ingrigita.
3. Il colore giusto è quello del quarto più scuro della zona, perché un riflesso schiarisce soltanto. Si toglie la differenza, per ogni canale, così torna anche la tinta.
4. La correzione è la stessa per tutte le foto, e si applica solo dove la pittura è già quella dell'ultima. Dove c'è ancora tela bianca non cambia niente.

## Risultato sul maiale (rosso/verde/blu della fascia, da sinistra a destra)
| | a sinistra | punto più lontano |
|---|---|---|
| senza | 92/42/55 | 130/72/80 |
| con «Tutto» | 92/42/55 | 97/46/59 |

Otto zone corrette; cambia il 3-5% della tela. Sull'emulatore costa poco più di un secondo la prima volta.

## Limiti
- Due colori scuri molto simili che si toccano possono sembrare una zona sola e avvicinarsi. Per questo è spenta di base, e la pagina dice di tornare a «No».
- Una sfumatura dipinta apposta in una zona scura verrebbe appiattita. Nei kit non c'è, ma chi dipinge potrebbe farla.
- Vale per tutto il video e non foto per foto: la zona deve restare ferma.

## Concetti, con paragoni PHP
- **Componenti connesse:** come un `GROUP BY` sui pixel vicini. Ogni zona ha un numero, un'area e un riquadro.
- **`FloatArray` invece di `List<Float>`:** numeri uno accanto all'altro in memoria, come `SplFixedArray`. Con un milione di pixel fa la differenza.
