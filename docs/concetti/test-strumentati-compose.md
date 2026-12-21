# Test strumentati Compose

Girano **sul dispositivo/emulatore** (cartella `androidTest`), non sulla JVM del computer.
Paragone: test browser con Dusk, non test unitari PHPUnit. Più lenti, ma provano l'app vera.

```kotlin
val rule = createAndroidComposeRule<MainActivity>()
rule.onNodeWithText("Faro al tramonto").performClick()   // trova per testo e tocca
rule.onNodeWithText(...).assertExists()
rule.activityRule.scenario.recreate()                     // simula la rotazione
```
- `onNode...` cerca nell'albero semantico; `perform...` agisce; `assert...` verifica.
- I testi si leggono da `R.string` per non duplicarli.
- Esecuzione: `scripts/emulatore.sh && scripts/verifica.sh connectedDebugAndroidTest`.
  Attenzione: lo script stampa "verifica OK" anche se non trova test; controllare
  `app/build/outputs/androidTest-results/connected/`.
