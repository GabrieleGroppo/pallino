# Sicurezza

## Versioni supportate

Pallino è in beta: le correzioni di sicurezza arrivano solo nell'ultima versione pubblicata nelle
[Release](../../releases/latest). Aggiorna sempre all'ultima.

## Segnalare una vulnerabilità

**Non aprire una issue pubblica.** Usa la segnalazione privata di GitHub: scheda **Security** del repository →
**Report a vulnerability**. La segnalazione la vede solo il maintainer.

Scrivi:

- la versione di Pallino e il flavor (`foss` o `play`), il telefono e la versione di Android;
- cosa si può fare sfruttando il problema e i passi per riprodurlo;
- se riguarda Pallino Cloud, se succede con il server ufficiale, con uno self-hosted o con entrambi.

Rispondo appena posso, di solito entro una settimana. Ti aggiorno finché il problema non è corretto, e dopo il rilascio
della correzione posso citarti nel CHANGELOG, se vuoi.

## Cosa rientra

- l'app Android di questo repository: dati sul telefono, backup ed export, file `.pallino`, token e chiavi salvati
  (cifrati con il Keystore di Android), permessi, link e intent;
- il client di Pallino Cloud nell'app e il protocollo di sync.

Il server di Pallino Cloud sarà pubblicato in un repository a parte, con le sue istruzioni. Le vulnerabilità delle
librerie di terze parti vanno segnalate anche ai loro progetti.
