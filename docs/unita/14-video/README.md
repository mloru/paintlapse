# Unità 14 — video timelapse (feature 3, per la 1.3.0)

## Cosa fa
«Foto» → «Video»: si sceglie **stop-motion** (predefinita) o **dissolvenza**, «Crea il video», anteprima in ciclo, «Condividi». Entrano solo le foto
raddrizzate; ne servono almeno due. Il file sta nella cache dell'app e si può sempre rifare.

## Come rivederla
1. `video/VideoTimeline.kt`: la scaletta, pura aritmetica. Tela vuota 1,2 s, quadro finale 2,5 s; stop-motion 0,4 s a foto; dissolvenza 0,4 s + 0,45 s ferma.
2. `video/VideoMaker.kt`: legge i fotogrammi, li mescola, li passa all'encoder. Come un generatore PHP: in memoria restano due foto, non tutte.
3. `video/VideoEncoder.kt`: `MediaCodec` è l'encoder del telefono, asincrono: si riempiono buffer in ingresso e si ritirano quelli in uscita quando sono pronti.
   `MediaMuxer` li impacchetta in un MP4.
4. `video/YuvFrame.kt`: i video non usano RGB ma luminosità + colore a mezza risoluzione.
5. `ui/video/`: schermata e ViewModel. `FileProvider` (nel manifest) dà all'app scelta l'accesso a quel solo file.

Le foto con la tela tagliata sono escluse finché lei non sceglie di usarle: vedi il README 13.

## Verifiche (emulatore)
**83 test strumentati su 83**, unitari e lint OK. `VideoMakerTest` rilegge il file prodotto: codec, dimensioni, durata, colori al centro e negli angoli, stacchi al
fotogramma esatto, annullamento senza file a metà. Con le 20 foto vere: 19,7 s, 1360×1080, 30 fps, BT.709, controllato con `ffprobe`. Build firmata provata sopra
la 1.2.0: video e condivisione funzionano.

## Decisioni prese in autonomia
- Larghezza arrotondata a multipli di 16 (al massimo 8 px): alcuni encoder hardware danno strisce verdi con altre misure.
- 8 Mbit/s: circa 1 MB al secondo.
- Il montaggio si annulla uscendo dalla schermata; niente WorkManager, perché dura poco e lei sta guardando.
- «Salva nella galleria» (chiesto da Mirko): una copia in Movies/PaintLapse con `MediaStore`, senza permessi nuovi (`video/VideoGallery.kt`).

## Da provare
Sul Pixel e sull'A25 (encoder hardware, mai usati finora), galleria Samsung e WhatsApp: sono il criterio di completamento.
