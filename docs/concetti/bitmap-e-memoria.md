# Bitmap, memoria ed EXIF

## Il problema
Un sensore da 50 MP produce un JPEG di ~12,5 MP (4080×3060 o più). **Decodificato** occupa `larghezza × altezza × 4 byte`
(ARGB_8888): 12,5 MP = 50 MB nell'heap, con un limite per app di qualche centinaio di MB. Due o tre bitmap così e arriva
`OutOfMemoryError`. Paragone PHP: Intervention Image/GD con un `memory_limit` stretto: `imagecreatefromjpeg` di una foto
enorme esaurisce la memoria prima ancora di ridimensionare.

## Decodificare già ridotto
`ImageDecoder.decodeBitmap(source) { decoder, info, _ -> decoder.setTargetSize(w, h) }`: libjpeg riduce direttamente solo
a 1/2, 1/4 o 1/8, poi Skia ridimensiona fino alla misura richiesta: può esistere un bitmap intermedio (per esempio 2040×1530)
oltre a quello finale ~2000×1500 (12 MB). Il picco resta ~25 MB, e mai i 50 MP interi. `info.size` dà le
dimensioni dall'header, senza decodificare. Il calcolo di `w` e `h` è una funzione pura, `scaledToLongSide`
(`photo/PhotoSizing.kt`), provata con test JVM (mai ingrandire, proporzioni mantenute, arrotondamento).
`ALLOCATOR_SOFTWARE` serve perché un bitmap *hardware* non si può comprimere con `Bitmap.compress`.

## EXIF e orientamento
Il sensore scrive sempre l'immagine nell'orientamento fisico (orizzontale); se tieni il telefono in verticale CameraX
aggiunge un tag EXIF `Orientation` («ruota di 90°»). `ImageDecoder` **applica da solo** quel tag e `info.size` è già nelle
dimensioni ruotate (lo ha dimostrato `ShotSaverTest`: sorgente 4080×3060 con EXIF 6 → 1500×2000 con il rosso al posto
giusto). Il JPEG che salviamo (`Bitmap.compress`) **non ha EXIF**: i pixel sono già dritti, niente da reinterpretare in
seguito (OpenCV, video). Un solo punto gestisce l'orientamento.
Attenzione: `android.media.ExifInterface` risponde `"0"` (non `null`) per «orientamento non indicato».

## Riciclare
`bitmap.recycle()` in un `finally` appena finito di usarlo libera subito la memoria nativa; non si aspetta il garbage
collector.

## Bitmap hardware, overlay (unità 10)
Con l'allocatore di **default** `ImageDecoder` crea un bitmap *hardware*: i pixel stanno in memoria grafica (GPU), non
nell'heap dell'app, e si possono solo disegnare (non leggere pixel per pixel, non `compress`). È ciò che serve a un overlay
mostrato e basta: l'overlay dell'ultimo scatto si decodifica con `setTargetSize(fitWithin(foto, schermo))`, cioè alla misura dello
schermo (mai ingrandita) e non a quella del file. `fitWithin` (`photo/PhotoSizing.kt`) è la gemella di `scaledToLongSide`:
stessa idea, ma il limite è un rettangolo e non un lato.
- **Niente `recycle()` con Compose:** il bitmap è in uno `StateFlow` e Compose potrebbe ancora disegnarlo; basta togliere il
  riferimento (il garbage collector libera il resto). `recycle()` vale per bitmap tenuti in mano da noi in un blocco `try/finally`.
- **Decodifica su `Dispatchers.IO`** ([io-bloccante-dispatchers-io.md](io-bloccante-dispatchers-io.md)); file mancante o illeggibile
  → `IOException` → nessun overlay e un `Log.w`. Nei test strumentati un bitmap hardware si controlla solo per presenza.
