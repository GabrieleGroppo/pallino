# Backlog

- **Passkey / WebAuthn (priorità futura).** Registrazione della passkey dopo
  autenticazione recente, accesso con user verification obbligatoria, challenge
  persistenti a scadenza e monouso, credenziali pubbliche, revoca e gestione di più
  dispositivi. Valutare e approvare la libreria al momento dell'implementazione.
  Per Android configurare dominio HTTPS, RP ID, origin delle firme effettive e
  Digital Asset Links. Le tabelle dedicate verranno introdotte solo allora.
- **Email.** Integrazione mail server, verifica dell'indirizzo, cambio email
  verificato e reset password con token casuali conservati come digest,
  monouso e a scadenza. Risposte uniformi per evitare enumerazione account.
- **Deploy dev.** Definire host, dominio, TLS, credenziali/segreti e modalità di
  distribuzione; aggiungere il deploy alla pipeline quando disponibili.
- **Protezione accessi distribuita.** Prima di esporre più repliche configurare
  limiti all'edge e proxy fidati. Il limite attuale è per processo e IP remoto.
- **App Android.** Collegare account e sessioni tramite i repository esistenti;
  usare storage protetto per il token. Nessuna sincronizzazione in questo bootstrap.
- **Altri domini.** Definire separatamente API e schema di note, task, spazi e
  meeting; mantenere il comportamento offline esistente.
