# strings.xml

I testi dell'interfaccia stanno in `app/src/main/res/values/strings.xml`, non nel codice.
Paragone: `lang/it.json` e `__('...')` in Laravel.
- Uso in Compose: `stringResource(R.string.lista_titolo)`; `R` è la classe generata con gli id.
- Segnaposto: `%1$d` (numero) o `%1$s` (testo), passati come argomenti:
  `stringResource(R.string.camera_segnaposto, id)`.
- Utile per la localizzazione (cartelle `values-en/`) e per i test, che leggono lo stesso testo.
  L'app è solo in italiano, ma mettere i testi qui è la pratica standard.
