# 28 — Avviso se la foto è mossa o la luce è sbilanciata (piano, 01/01/2027)

**Stato: progettata e misurata, nessuna riga di codice scritta.** Ramo di partenza `feature/video-vivo`.

## Deciso da Mirko
- L'avviso dopo lo scatto si fa, con la possibilità di tenere la foto. I consigli prima dello scatto (già fatti) restano: le due cose non sono alternative.
- Aspetto e comportamento uniformi agli avvisi che ci sono già (foto che non si allinea, tela tagliata, bordi non trovati).

## Interfaccia
- Stesso `CheckDialog` di `CameraScreen.kt`, due voci nuove in `ShotCheck`: `BLURRED` e `UNEVEN`. Un avviso solo per volta: prima quelli esistenti, poi mossa, poi luce. Niente se la foto è buona.
- Stesse parole: «Rifai la foto» (`camera_rifai`) e «Tienila così» (`camera_tagliata_tieni`). Non «Rifalla» e «Tienila». Non si chiude toccando fuori, come gli altri.
- Testi: «La foto è mossa» / «La luce non è uguale su tutta la tela», con il motivo e che cosa fare.

## Unica differenza di comportamento
Le foto che non si allineano restano salvate ma fuori dal video. Una mossa invece si allinea e nel video ci entrerebbe: con «Rifai la foto» va **sostituita**. La vecchia si elimina (`AppContainer.deletePhoto`) solo
quando la nuova è salvata, e senza problemi di allineamento: se lei esce senza scattare non si perde niente. Attenzione alla prima foto (riferimento): `deleteSession` passa il riferimento alla prima rimasta e rifà tutto.

## Misure
Si fanno in `CameraViewModel.awaitCheck`, dopo l'allineamento riuscito; niente da salvare nel database. Nuovo `align/PhotoQuality.kt`.
- **Mossa o sfocata:** quanto sono ripidi i contorni, nella metà centrale della foto salvata: 99,5° percentile delle differenze fra punti vicini diviso quello a distanza 8, in orizzontale e in verticale, si tiene il
  minore. Foto vere 0,34-0,56; sfocate di 2 punti 0,15-0,24; mosse di 6 punti 0,18-0,27 (0,27 solo Lucilla, le altre fino a 0,20). Soglia proposta 0,25. Script: `verifiche/primo-quadro/nitidezza.py`.
  La varianza del Laplaciano, proposta prima, **non va bene**: una foto mossa di 6 punti arriva a 468 e una buona scende a 223.
- **Luce sbilanciata:** prima foto (tela bianca): zona più scura contro la più chiara, soglia proposta 0,6. Dalla seconda: sfumatura fra il fotogramma e la sua luce vera (`TrueLight` + `LightNormalizer.gain`, come in
  `FinalLight`), applicata alla luminosità della prima foto; avviso solo se il rapporto scende sotto l'80% di quello della prima. Da misurare su tutte le foto di `PhotoSet`; la foto 7 del maiale deve scattare.

## Passi
1. Prove rosse: foto vera buona nessun avviso, la stessa sfocata e mossa avviso; foto 7 del maiale luce sbilanciata, le altre no.
2. `PhotoQuality`, poi `ShotCheck`, dialogo, sostituzione della foto; prova dell'avviso e di «Rifai la foto» nell'interfaccia.
3. Misurare il tempo in più dopo lo scatto. README, CHANGELOG, BACKLOG, prove sul Pixel (una foto mossa apposta, una con ombra). Suite completa.

## Rimandati
Troppo scura o bruciata, riflessi, tinta della lampada: servono foto sbagliate apposta (vedi BACKLOG).
