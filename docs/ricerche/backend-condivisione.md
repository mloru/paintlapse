# Seguire il quadro di un'altra persona: progetto

26/12/2026. Solo progetto, niente codice. Prezzi letti quel giorno sui siti dei fornitori.

## In breve
**Consiglio: Laravel, su un servizio gestito da circa 5 dollari al mese, con la sola tela raddrizzata cifrata sul telefono.** L'invito è un link.
Prima però conviene provare per un mese con il **video condiviso su WhatsApp**, che c'è già: se basta quello, il backend non serve.

## Cosa deve fare
Chi dipinge attiva «Condividi» su un quadro e manda un link. Chi lo riceve, con PaintLapse, vede titolo e tele in ordine, con le date. Sola lettura.
Chi dipinge può smettere: le foto spariscono dal server. Niente account, notifiche, commenti o «mi piace».

## Laravel, Ktor o KMP
| | Laravel | Ktor (Kotlin sul server) |
|---|---|---|
| Chi lo mantiene | Mirko, da solo | Mirko dovrebbe prima imparare Kotlin sul server |
| Codice in comune con l'app | nessuno | poche classi di dati |
| Ospitarlo | ovunque ci sia PHP | serve un processo Java sempre acceso |

KMP non è un'alternativa a Laravel: serve a usare lo stesso codice in più app, per esempio Android e iPhone [1]. Con un'app sola non dà vantaggi.
Se arrivasse la versione per iPhone, KMP starebbe nelle app e il server potrebbe restare in Laravel. **Scelta: Laravel**, con un contratto JSON piccolo e scritto.

## Come funziona
**Invito senza account.** Alla condivisione il telefono crea tre valori casuali: identificativo, chiave di scrittura (resta sul telefono, il server ne tiene solo l'impronta)
e chiave di cifratura. Il link è `https://…/q/<id>#<chiave>`: la parte dopo `#` non arriva mai al server.
Chi ha il link vede il quadro, quindi va mandato solo alla persona giusta; per toglierlo si smette di condividere e se ne crea un altro.

**Cosa si invia.** Solo il fotogramma allineato (alto 1080 px, senza la stanza), data e titolo, tutto cifrato con AES-GCM sul telefono.
Il server conserva file che non sa leggere: se venisse violato, non ci sarebbe niente da vedere. Contropartita: niente anteprima nel browser e, perso il link, si ricondivide.

**API**

| Metodo | Percorso | Chi | Cosa fa |
|---|---|---|---|
| `PUT` | `/quadri/{id}` | chi dipinge | crea o aggiorna i dati cifrati |
| `PUT` | `/quadri/{id}/foto/{n}` | chi dipinge | carica una foto; ripeterlo non crea doppioni |
| `DELETE` | `/quadri/{id}/foto/{n}` | chi dipinge | foto eliminata nell'app |
| `DELETE` | `/quadri/{id}` | chi dipinge | smette di condividere: cancella tutto |
| `GET` | `/quadri/{id}` e `/quadri/{id}/foto/{n}` | chi ha il link | legge |

Due tabelle (`quadri`, `foto`) e un disco. Limiti necessari, perché chiunque può chiamare l'API: dimensione per foto, foto per quadro, richieste al minuto, spazio totale.
Un quadro senza aggiornamenti da 12 mesi si cancella da solo.

**Nell'app:** un lavoro in background che invia le foto nuove (rete non a consumo), una lista separata «Quadri che segui», una cache locale. Nessuna modifica alla copia di sicurezza.

## Dove ospitarlo e quanto costa
Spazio, stima: 25 quadri da 90 foto a circa 300 KB l'una fanno 0,7 GB. Traffico trascurabile. (I 300 KB sono da misurare sui fotogrammi veri.)

| Opzione | Costo | Note |
|---|---|---|
| **Laravel Cloud, Starter** | 5 dollari al mese più il consumo, con 5 dollari di consumo inclusi [2] | si spegne quando non serve, ha un limite di spesa. Il disco va messo su un servizio a oggetti |
| Hetzner CX23 | 5,99 € al mese, IVA esclusa [3] | più potente, ma aggiornamenti, sicurezza e copie sono di Mirko. **Risultava non disponibile** il 26/12/2026 |
| Hosting PHP che Mirko ha già | forse zero | da valutare per primo: carico minimo, bastano PHP e un database |

Da aggiungere il dominio, se non ce n'è già uno.

## Confronto con una cartella Drive condivisa
| | Backend | Cartella Drive |
|---|---|---|
| Lavoro | server + app, alcune unità | parte del lavoro è in comune con la [copia su Drive](google-drive.md) |
| Costo e manutenzione | circa 5 al mese, per sempre | zero |
| Chi guarda | dentro PaintLapse | nell'app Drive, come una cartella di immagini |
| Account | nessuno | Google per chi dipinge; per chi guarda dipende da come si condivide |
| Chi può leggere le foto | nessuno, sono cifrate | Google |

Con il permesso `drive.file` l'app **di chi guarda** non vedrebbe da sola i file creati dall'altra persona: andrebbero scelti a mano uno per uno. Per questo con Drive si
guarda nell'app Drive, non in PaintLapse. (Dedotto dalla descrizione del permesso, da provare.)

## Ordine consigliato
1. Un mese con il video su WhatsApp. 2. Se non basta e la copia su Drive esiste già: cartella condivisa. 3. Se si vuole seguire dentro l'app: backend Laravel.

## Da decidere (Mirko)
- Chi seguirebbe chi? Se è una coppia sola, il punto 1 o 2 probabilmente basta.
- Cambiare i vincoli «niente backend» e «Tutto in locale» di `CLAUDE.md`.
- Spegnerlo un giorno: l'app deve continuare a funzionare senza, dicendo solo che la condivisione non c'è più.

## Fonti
1. [Kotlin Multiplatform](https://kotlinlang.org/docs/multiplatform/native-and-cross-platform.html), [Ktor con KMP](https://ktor.io/docs/full-stack-development-with-kotlin-multiplatform.html) (lette solo in estratto)
2. [Prezzi di Laravel Cloud](https://laravel.com/cloud/pricing)
3. [Prezzi di Hetzner Cloud](https://www.hetzner.com/cloud/cost-optimized)
