# Dialog e stato di un form

`AlertDialog` è una finestra modale di Material 3. In Compose un dialog **esiste solo se lo componi**:
```kotlin
var dialogOpen by rememberSaveable { mutableStateOf(false) }
if (dialogOpen) NewPaintingDialog(onConfirm = { dialogOpen = false; ... }, onDismiss = { dialogOpen = false })
```
Niente `show()`/`dismiss()`: lo stato `dialogOpen` decide tutto (paragone: `@if($aperto)` in Blade/Livewire).

## Il campo di testo è «controllato»
`OutlinedTextField(value = text, onValueChange = { text = it.take(60) })`: il campo non ha un testo suo, mostra `value` e
ti dice cosa l'utente ha digitato; sei tu a decidere cosa salvare. Il limite di 60 caratteri si applica nel `onValueChange`
(il campo semplicemente non accetta oltre). Paragone: `wire:model` con una regola applicata a ogni modifica.

## `remember` contro `rememberSaveable`
- `remember`: sopravvive alle ricomposizioni, ma **non** a rotazione né a morte del processo.
- `rememberSaveable`: sopravvive anche a quelle (finisce nel `Bundle` salvato dal sistema). Paragone: `old('titolo')`
  di Laravel dopo un redirect con errori. Usato per «dialog aperto» e per il testo; quando il dialog si chiude lo stato
  del testo sparisce, quindi la volta dopo il campo è vuoto.

## Validazione
Qui nessun errore da mostrare: il titolo vuoto è ammesso e diventa «Quadro del 21 dicembre» (mostrato come suggerimento nel
campo). La regola sta in `normalizeTitle` (trim, spazi multipli → uno, max 60, vuoto → predefinito): una funzione pura,
testata sulla JVM. Paragone: una *form request* di Laravel, ma lato client e con `prepareForValidation` al posto delle regole.

## Tastiera
`KeyboardOptions(capitalization = Sentences, imeAction = Done)` e `KeyboardActions(onDone = ...)`: la maiuscola iniziale
e il tasto «Fatto» che conferma. `FocusRequester` + `LaunchedEffect(Unit)` danno il fuoco al campo all'apertura.
