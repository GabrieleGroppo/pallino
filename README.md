# Pallino · sito web

Sito statico di Pallino, in inglese e in italiano: [pallino.me](https://pallino.me). HTML, CSS e JavaScript senza dipendenze, build, tracker o risorse esterne.

- `index.html`: la pagina principale. I pulsanti *Open the web app* / *Open Pallino* portano alla PWA, [cloud.pallino.me](https://cloud.pallino.me).
- `docs/index.html` (guida), `docs/writing/` (sintassi di Add e Markdown) e `docs/api/` (API con le chiavi), su [pallino.me/docs](https://pallino.me/docs): pagine a sé, con lo stile dentro. Il riferimento completo dell'API è `docs/API.md` di pallino-cloud; la pagina `api/` ne riassume la parte per le chiavi.
- `it/index.html` e `it/docs/index.html`: le stesse pagine in italiano, su [pallino.me/it](https://pallino.me/it/). Hanno `data-root="../"` su `<html>` (lo script ne ricava il percorso degli asset) e caricano `strings.it.js` al posto di `strings.js`. Una modifica al testo va fatta in entrambe le lingue; il selettore IT/EN è nell'intestazione e nel footer.
- Il codice dell'app è open source su [GitHub](https://github.com/GabrieleGroppo/pallino) (AGPL v3): i pulsanti *Download* portano all'APK dell'ultima release.

## Dominio

Il sito è pubblicato da GitHub Actions (`.github/workflows/pages.yml`). Con questo tipo di deploy il dominio è quello scritto in Settings → Pages del repository (`pallino.me`), non quello del file `CNAME`, che resta per memoria.

## Anteprima locale

Dalla cartella del progetto:

```sh
python3 -m http.server 8080
```

Apri http://localhost:8080. Puoi anche aprire direttamente `index.html`.

## Testi (strings)

Il copy statico è in `index.html`; tutto ciò che scrive JavaScript (nomi e colori degli spazi, le 4 schermate dello showcase, le 6 della webapp, etichette ARIA, pulsante animazioni) sta in `strings.js` (`window.STRINGS`), caricato prima di `script.js`.

## Contenuti e asset originali

Tutti gli asset grafici provengono da `~/Repositories/pallino`:

- **Icona Pop** (dicembre 2026, sostituisce Notte; anche la mascotte della sezione Privacy è l'icona): `assets/app-icon.svg`, `assets/favicon.svg`, `assets/favicon.ico`, `assets/apple-touch-icon.png`, `assets/icon-192.png` e `assets/icon-512.png` da `pallino-icon/`.
- **Wordmark**: `assets/wordmark.svg` ricavato dal tracciato DM Sans Bold `pallino_wordmark.xml` e dal componente `PallinoWordmark` (`#2E2014` con il pallino `#CBAE8B` sulla «i»).
- **Galleria rifatta il 15 dicembre 2026** su Pallino 0.28.0 (Pixel 10a, 1080 × 2424, barra di stato in demo mode alle 9:41): `task-detail`, `review`, `filters`, `search`, `note-menu`, `space-people`, `space-prompt`, `space-invite` (account di prova eliminato), `api-keys`, `profile`, `welcome-offline`.
- **Schermate di Pallino 0.27** (dicembre 2026): `add`, `tasks`, `focus`, `notes` nello showcase e `timeline`, `note`, `menu`, `themes` in testa alla galleria, da `docs/preview/` del repo dell'app (540 × 1212, tema Material You). Le schermate per colore di spazio (`capture-*`) non ci sono più.
- **Schermate precedenti**: `assets/screenshots/`, rifatte il 23 novembre 2026 con i dati demo (la demo dell’app più due spazi, qualche nota e un profilo inventato):
  - **Android** (1080 × 2424): Pallino 0.15.0 sull’emulatore Pixel 10a.
    - Showcase a 4 tab (ora sostituito dalle schermate 0.27).
    - Galleria (11 schermate, dopo le 4 nuove): `task-detail`, `review`, `filters`, `search`, `note-writing`, `note-menu`, `space-invite`, `space-people`, `api-keys`, `profile`, `welcome-offline`.
  - **Webapp**: sezione *On every screen* a 6 tab, rifatta il 15 dicembre 2026 su pallino-web allineato a Pallino 0.28 (temi, icona Pop, task nelle note), con la demo dell’app più due spazi (Ideas, Travel), qualche nota e un profilo inventato (Giulia Conti), Chromium da Playwright:
    - `web-*.webp` (2200 × 1375): sul computer, finestra 1440 × 900; tema Pallino chiaro, `web-space` in Fireworks, `web-dark` in Pallino scuro.
    - `pwa-*.webp` (1080 × 2424): finestra da telefono 360 × 740 a 3×, con barra di stato (9:41) e barra dei gesti disegnate sopra e sotto.
- I pulsanti Google Play sono per ora «Coming soon» e bloccati (`.is-locked`, senza link). Quando l’app sarà pubblicata, sostituire gli `<span class="… is-locked">` con `<a href="https://play.google.com/store/apps/details?id=it.gabrielegroppo.pallino">`.

## Interazioni e accessibilità

Quattro viste interattive nella sezione *Inside the app* (Capture, Tasks, Notes, Focus), sei nella sezione *On every screen* (computer e telefono insieme), galleria di 12 schermate di dettaglio, lightbox `<dialog>` per ingrandire qualsiasi schermata, task dimostrativa spuntabile, FAQ espandibili, animazioni allo scorrimento. Le tab supportano frecce, Home ed End; i controlli sono accessibili da tastiera. Le animazioni rispettano `prefers-reduced-motion` e possono essere messe in pausa dal pulsante in basso a destra.
