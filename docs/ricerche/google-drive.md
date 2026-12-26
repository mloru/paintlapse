# Copia di sicurezza su Google Drive: ricerca

26/12/2026. Solo ricerca, niente codice. Pagine ufficiali lette quel giorno; dove una cosa è dedotta o viene da altre fonti, c'è scritto.

## In breve
**Si può fare, senza costi e senza una verifica lunga di Google**, con il permesso `drive.file`: l'app vede solo i file che ha creato lei.
Serve un progetto Google Cloud di Mirko, **pubblicato «In produzione»**: se resta «In prova» l'accesso scade ogni 7 giorni.
Il selettore di cartelle di Android non basta: serve l'API di Drive.

## Le domande
**Quale permesso?** `https://www.googleapis.com/auth/drive.file`: creare file, e modificare quelli creati dall'app o scelti apposta da lei [1].
Google lo classifica «non sensibile»: basta la verifica di base [1]. Il resto del suo Drive resta invisibile all'app, anche per errore.

C'è anche `drive.appdata`, una cartella nascosta. **Sconsigliata:** lei non vedrebbe i file, e la cartella si cancella quando toglie l'app dal suo Drive [2].
Una copia di sicurezza deve essere visibile e apribile anche senza PaintLapse, come quella di oggi.

**Serve un progetto Google Cloud?** Sì. Va creato un client OAuth di tipo Android con `applicationId` e impronta SHA-1 della chiave di firma [3].
Quindi uno per la release; per provare con la build di debug ne serve un secondo, perché la firma è diversa.
La «verifica della proprietà dell'app» richiede il Play Store [3], che non usiamo. Dalla pagina non sembra obbligatoria: **da controllare creando il client**.

**L'accesso scade?**
- «In prova»: dopo 7 giorni [4]. Da evitare: la copia si fermerebbe ogni settimana.
- «In produzione»: niente scadenza fissa. Può smettere se lei toglie l'accesso, o se non si usa per sei mesi [4].
- L'avviso «app non verificata» e il limite di 100 utenti riguardano i permessi sensibili o con restrizioni [5]: con il solo `drive.file` non dovrebbero comparire.

**Funziona in background?** Sì, con `AuthorizationClient` (Google Play services). La prima volta lei sceglie l'account e accetta; poi la stessa chiamata dà un accesso
nuovo senza chiedere niente, finché non lo revoca [3]. Se serve di nuovo il suo consenso, il lavoro in background si ferma e l'app mostra un avviso nella lista, come già fa
quando la copia locale non riesce. L'accesso dura poco e non va salvato.

**Il selettore di cartelle accetta Drive?** Probabilmente no. La documentazione di Android non lo dice [6]; che Drive non offra cartelle lo riportano solo sviluppatori, in risposte
anche vecchie. **Prova da un minuto sul Pixel:** ⋮ → «Backup/ripristino» → «Scegli la cartella» e guardare se nel menu laterale c'è Drive. Se ci fosse, basterebbe il codice di oggi.

**File grandi?** Per quelli oltre 5 MB Google consiglia l'invio «riprendibile»: se cade la rete non si ricomincia da capo [7]. I nostri zip possono essere di decine di MB.

## Come si farebbe
1. `DriveFolder`, una nuova classe che realizza `BackupFolder` (list, read, write, delete, rename). `BackupManager`, formato e regole di protezione restano quelli.
2. Chiamate HTTP dirette all'API v3, come fa già `Downloader`: sono cinque, la libreria completa di Google non serve. Dipendenza nuova: solo `play-services-auth`.
3. Cartella visibile «PaintLapse copia» nel suo Drive.
4. Un lavoro separato da quello locale: solo rete non a consumo, meno frequente. La copia locale non deve mai aspettare Drive.
5. Interruttore spento all'inizio, con una frase chiara: **partono le foto originali, con la stanza intorno**.

**Differenze da gestire** rispetto a una cartella: in Drive due file possono avere lo stesso nome (si lavora con gli id), e gli zip vecchi vanno eliminati davvero
o riempiono il cestino. Con lo spazio finito va mostrato un errore comprensibile.

**Da provare per primo:** dopo aver disinstallato e reinstallato l'app, i file creati prima si vedono ancora? Il permesso è legato al progetto e non
all'installazione, quindi dovrebbe essere così, ma è una deduzione. Se fosse falso, tutto il progetto perderebbe senso.

## Privacy e vincoli
`CLAUDE.md` va cambiato («Tutto in locale», «l'unica chiamata esterna è l'LLM»), con l'ok di Mirko. Le foto vanno nel Drive **di lei**; Mirko non le vede.

## Cosa serve da Mirko
1. La prova da un minuto sul Pixel. 2. L'ok a cambiare il vincolo. 3. Creare il progetto Google Cloud e pubblicarlo «In produzione».

## Fonti
1. [Permessi dell'API di Drive](https://developers.google.com/workspace/drive/api/guides/api-specific-auth)
2. [Cartella dei dati dell'app](https://developers.google.com/workspace/drive/api/guides/appdata)
3. [Autorizzare l'accesso ai dati Google su Android](https://developer.android.com/identity/authorization)
4. [OAuth 2.0, scadenza dei token](https://developers.google.com/identity/protocols/oauth2)
5. [App non verificate](https://support.google.com/cloud/answer/7454865) e [stato di pubblicazione](https://support.google.com/cloud/answer/15549945)
6. [Selettore di cartelle di Android](https://developer.android.com/training/data-storage/shared/documents-files)
7. [Invio dei file a Drive](https://developers.google.com/workspace/drive/api/guides/manage-uploads)
