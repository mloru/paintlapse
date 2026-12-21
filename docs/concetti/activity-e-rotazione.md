# Ciclo di vita dell'Activity e rotazione

Android crea una `Activity` per ogni schermata di sistema (qui ne basta una, `MainActivity`).
Ruotando il telefono l'Activity viene **distrutta e ricreata**: tutto lo stato in memoria sparisce,
a meno che sia salvato (`rememberSaveable`, `rememberNavBackStack`, `SavedStateHandle`).
Paragone: è come se ogni rotazione fosse una nuova richiesta HTTP; la sessione è ciò che sopravvive.

Peggio: se il sistema ha bisogno di memoria, uccide il **processo** dell'app in background. Alla
riapertura Android ricrea l'Activity e restituisce lo stato salvato. Per provarlo:
`scripts/riavvia-processo.sh` (HOME + `am kill` + riavvio).

Il test strumentato `NavigationTest` usa `scenario.recreate()` per simulare la rotazione.
