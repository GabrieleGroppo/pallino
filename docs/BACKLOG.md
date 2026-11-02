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
- **App Android e link.** Integrare username, refresh serializzati per sessione,
  account/server e membership autonome, link/QR con confronto e approvazione,
  recupero membership e SSE con snapshot. Implementare la pagina di invito
  `/invite` o un gestore dei link nel client. Mantenere le credenziali nel Keystore.
- **Contenuti degli space.** Definire API e sincronizzazione offline di note,
  task, progetti e meeting; mantenere il comportamento offline esistente.
- **Backup delle credenziali.** Progettare backup cifrato lato client e recupero
  compatibile con rotazione/revoca. Per ora recupero tramite owner.
- **Scala e operatività.** Misurare contesa del lock transazionale comune prima
  di introdurre lock per space/sessione, metriche dedicate o un broker.
- **Gestione account.** Recupero account e trasferimento della proprietà degli
  space. L'abbinamento di recupero è limitato alle membership autonome.
