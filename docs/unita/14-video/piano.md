# Unità 14 — video timelapse (feature 3, versione 1.3.0)
1. `video/VideoTimeline`: tempi delle due transizioni, funzione pura.
2. `video/VideoMaker`: fotogrammi allineati → MP4 H.264 1080 px, 30 fps, con `MediaCodec` + `MediaMuxer`. Colori BT.709 dichiarati nel file.
3. `ui/video`: scelta della transizione, avanzamento, anteprima, «Condividi» con `FileProvider`. Il file sta in cache: si può sempre rifare.
4. Prove: durata, dimensioni, codec, colori e transizioni riletti dal file prodotto; `ffprobe` sul PC; release sotto R8.
Non si pubblica: decide Mirko dopo la prova sul Pixel.
