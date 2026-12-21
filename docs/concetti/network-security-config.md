# Network security config

Android 9+ vieta il traffico HTTP in chiaro per le app. L'eccezione si dichiara in un file XML
(`res/xml/network_security_config.xml`) agganciato dal manifest con `android:networkSecurityConfig`.

In questo progetto il file esiste **solo in `src/staging/`**: consente `cleartextTrafficPermitted` per il dominio
`127.0.0.1` (il server di prova raggiunto con `adb reverse`). La release non ha il file → solo HTTPS, anche se un
manifest malevolo puntasse a un `http://`. In più `parseManifest` rifiuta un `apkUrl` http quando il manifest è https.
Paragone PHP: la differenza tra `http://localhost` in sviluppo e il redirect forzato a https in produzione.
