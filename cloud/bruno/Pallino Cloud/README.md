# Test utenti con Bruno

Aprire questa cartella come collezione Bruno e selezionare l'ambiente **Local**.
`base_url` punta a `http://localhost:8080`; modificarlo per usare un'altra porta.

Eseguire la cartella **Local** in ordine, senza parallelismo:

1. **Health**, **Ready**: controlli del servizio e del database.
2. **Register**: crea un account di test con email, nome, cognome e password.
3. **Login**: salva il token Bearer in una variabile runtime.
4. **Me**, **Update Profile**: legge e modifica il profilo autenticato.
5. **Change Password**: cambia la password e revoca tutte le sessioni.
6. **Me After Password Change**: verifica che il vecchio token restituisca `401`.
7. **Login With New Password**: ottiene un nuovo token.
8. **Logout**, **Me After Logout**: revoca il token e verifica il successivo `401`.
9. **Login Before Delete**, **Delete Account**, **Me After Delete**: elimina l'account di test (la password è
   richiesta di nuovo) e verifica che il suo token non valga più.

I `401` delle richieste di controllo sono risultati attesi e fanno passare
i relativi test. Tutte le richieste hanno controlli automatici sul risultato.

L'ambiente contiene credenziali dimostrative. Con `email` vuota, **Register**
genera un indirizzo univoco per rendere ripetibile il flusso. Ogni esecuzione
completa elimina alla fine l'account di test che ha creato; un'esecuzione
interrotta lo lascia. Usare un database di sviluppo.

Per provare un account di test esistente, impostare `email` e `password`
nell'ambiente Local e iniziare da **Login**. **Register** restituisce `409` se
l'indirizzo configurato è già registrato. **Change Password** modifica realmente
la password dell'account: per accedervi in una sessione successiva aggiornare
`password` nell'ambiente oppure usare **Login With New Password**.

Il token, l'ID e le modifiche alla password usate durante il flusso rimangono
in variabili runtime: gli script non scrivono credenziali nei file. Non usare
credenziali reali nei valori dimostrativi versionati dell'ambiente.

Con la CLI Bruno installata, dalla cartella della collezione:

```sh
bru run Local --env Local --bail
```

Per una porta differente:

```sh
bru run Local --env Local --env-var base_url=http://localhost:18080 --bail
```

## Space

La cartella **Spaces** è indipendente da **Local**. Eseguirla in ordine con
l'ambiente Local: crea un account con username ed email casuali, esegue login
tramite username e refresh, crea uno space, lo legge nell'elenco, lo modifica
con la versione attesa, lo elimina e verifica il `404`. **Sync Spaces** carica uno
space presente solo sul client e verifica che una modifica precedente
all'eliminazione non riporti lo space eliminato, e che il `look` dell'owner sia
ignorato (la sua scelta è la `palette` dello space). Infine chiude la sessione
owner. L'account di test e lo space caricato rimangono.

```sh
bru run Spaces --env Local --bail
```

Gli space appartengono soltanto all'account che li crea: la condivisione è
rinviata (vedere [la proposta](../../docs/proposals/shared-spaces.md)). Non
esportare variabili runtime o report con credenziali. SSE e concorrenza sono
verificati nei test Go con PostgreSQL reale.
