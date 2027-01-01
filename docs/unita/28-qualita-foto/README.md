# 28 — Avviso se la foto è mossa o la luce è sbilanciata

## Cosa e perché
Idea di Mirko (01/01/2027): accorgersi subito di una foto venuta male, senza AI. Dopo lo scatto, se la foto si allinea, l'app misura nitidezza e luce. Se qualcosa non va compare la stessa finestra degli altri
avvisi, con «Rifai la foto» e «Tienila così». Se la foto è buona, niente.

## Ordine di lettura
1. `photo/PhotoInspector.kt`: le due domande e le soglie.
2. `align/PhotoQuality.kt`: le misure.
3. `CameraViewModel`: `awaitCheck` e `retakeReplacing`; poi `AppContainer.replacePhoto`.
4. Test: `PhotoInspectorTest` (foto vere, anche rovinate apposta) e `CaptureTest.la_foto_mossa_si_rifa_e_la_nuova_prende_il_suo_posto`.

## Come si misura
- **Nitidezza:** quanto cambia la luminosità fra due punti vicini, diviso quanto cambia fra due punti distanti 8. Se il contorno è netto il salto avviene subito. Si guarda in orizzontale e in verticale e vale la
  peggiore, perché il mosso rovina una direzione sola. Foto vere: 0,34-0,56. Sfocate o mosse: 0,15-0,27. Soglia 0,25.
- **Luce, prima foto:** la zona più scura della tela contro la più chiara. Foto vere 0,66-0,73, soglia 0,6. Vale solo se la tela è ancora bianca (`PhotoQuality.isBlank`): sul Pixel la prima foto di un quadro già cominciato dava un
  avviso falso, perché il verde sembrava ombra. Bianca vuol dire tinta uguale quasi dappertutto: un'ombra abbassa rosso, verde e blu insieme e la tinta resta, la pittura la cambia. Foto vere: 0% di tela con tinta diversa se
  bianca, dal 25% in su se dipinta; soglia 10%. Di tele bianche vere ne abbiamo una sola: se sbaglia, tace.
- **Luce, dalla seconda:** la differenza di luce con la prima foto, così i colori del quadro non contano. Foto buone da 0,87 in su, sbilanciate da 0,79 in giù, soglia 0,83. Su 13 foto i bianchi, misurati a
  parte, danno lo stesso verdetto: nelle segnalate i più scuri arrivano al 48-66% dei più chiari, nelle altre almeno al 74%.

## Concetti, con paragoni PHP
- **`Job`:** la ricevuta di un lavoro in corso. `join()` aspetta che finisca, come attendere una promise. `replacePhoto` gira nello scope dell'app, come un job in coda: finisce anche se lei chiude la schermata.
- **Funzioni passate al costruttore** (`inspect`, `replacePhoto`): come iniettare una `callable` al posto di un servizio intero.

## Decisioni e limiti
- **La foto venuta male si sostituisce.** Una che non si allinea resta fuori dal video da sola; una mossa ci entrerebbe. La vecchia si elimina solo quando la nuova è allineata: se lei esce o la nuova non va, resta.
- **Se era la prima del quadro,** la nuova diventa il riferimento e le altre si riallineano.
- **Nel dubbio si tace:** senza contorni, senza originale o con un errore, nessun avviso.
- Un mosso leggero può sfuggire: la soglia sta bassa per non disturbare quando la foto è buona. Provato sul Pixel (01/01/2027): avviso solo con i numeri sdoppiati (0,19); una foto nitida dava 0,28, quindi la soglia non si alza.
- Chi dipinge con una lampada forte da un lato vedrà spesso l'avviso sulla luce. Da provare prima di pubblicare.
- Tempo in più dopo lo scatto, sull'emulatore: circa 0,3 secondi.
