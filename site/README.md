# Pallino · sito web

Sito statico di Pallino, in inglese e in italiano: [pallino.me](https://pallino.me). HTML, CSS e JavaScript senza dipendenze, build, tracker o risorse esterne.

- `index.html`: la pagina principale. I pulsanti *Open the web app* / *Open Pallino* portano alla PWA, [cloud.pallino.me](https://cloud.pallino.me).
- `docs/index.html` (guida), `docs/writing/` (sintassi di Add e Markdown) e `docs/api/` (API con le chiavi), su [pallino.me/docs](https://pallino.me/docs): pagine a sé, con lo stile dentro. Il riferimento completo dell'API è [`cloud/docs/API.md`](../cloud/docs/API.md); la pagina `api/` ne riassume la parte per le chiavi.
- `it/index.html` e `it/docs/index.html`: le stesse pagine in italiano, su [pallino.me/it](https://pallino.me/it/). Hanno `data-root="../"` su `<html>` (lo script ne ricava il percorso degli asset) e caricano `strings.it.js` al posto di `strings.js`. Una modifica al testo va fatta in entrambe le lingue; il selettore IT/EN è nell'intestazione e nel footer.
- Il codice dell'app è open source su [GitHub](https://github.com/GabrieleGroppo/pallino) (AGPL v3): i pulsanti *Download* portano all'APK dell'ultima release.

## Dominio

Il sito è pubblicato su GitHub Pages da GitHub Actions ([site.yml](../.github/workflows/site.yml)), quando una release porta su `main` una modifica di questa cartella o lanciando il workflow a mano. Prima di dicembre 2026 era nel repository `openburst/pallino-website`. Con questo tipo di deploy il dominio è quello scritto in Settings → Pages del repository (`pallino.me`), non quello del file `CNAME`, che resta per memoria.

## Anteprima locale

Da questa cartella:

```sh
python3 -m http.server 8080
```

Apri http://localhost:8080. Puoi anche aprire direttamente `index.html`.

## Testi (strings)

Il copy statico è in `index.html`; tutto ciò che scrive JavaScript (nomi e colori degli spazi, le 4 schermate dello showcase, le 7 della webapp, etichette ARIA, pulsante animazioni) sta in `strings.js` (`window.STRINGS`), caricato prima di `script.js`.

## Contenuti e asset originali

Tutti gli asset grafici provengono dall'app Android e da Pallino Web:

- **Icona Pop** (dicembre 2026, sostituisce Notte; anche la mascotte della sezione Privacy è l'icona): `assets/app-icon.svg`, `assets/favicon.svg`, `assets/favicon.ico`, `assets/apple-touch-icon.png`, `assets/icon-192.png` e `assets/icon-512.png` da `docs/pallino-icon/`.
- **Wordmark**: `assets/wordmark.svg` ricavato dal tracciato DM Sans Bold `pallino_wordmark.xml` e dal componente `PallinoWordmark` (`#2E2014` con il pallino `#CBAE8B` sulla «i»).
- **Schermate di Pallino 0.31** (24 dicembre 2026, 1080 × 2424): disegnate dal codice dell’app con Robolectric (grafica nativa, senza emulatore), ramo `feature/new-task-sheet`, dati di `android/demo/pallino-demo.json` (con un profilo inventato, Giulia Conti, e qualche riga in più nella nota della tesi e nella Timeline), tema Pallino chiaro. Barra di stato e barra dei gesti sono aggiunte sopra e sotto. `space-invite` e `api-keys` rendono il solo componente con dati inventati.
- **Webapp**: sezione *On every screen* a 7 tab (`Tasks`, `Board`, `Add`, `Notes`, `Note`, `Spaces`, `Dark`), rifatta il 24 dicembre 2026 su `dev` di `pallino-web` a `1f6b7ea`, con la demo dell'app, una nota in più e lo stesso profilo inventato, Chromium da Playwright:
  - `web-*.webp` (2200 × 1375): sul computer, finestra 1440 × 900; tema Pallino chiaro, `web-dark` in Pallino scuro (`web-board` sostituisce `web-home`).
  - `pwa-*.webp` (1080 × 2424): finestra da telefono 360 × 740 a 3×, con barra di stato (9:41) e barra dei gesti disegnate sopra e sotto.
- I pulsanti Google Play sono per ora «Coming soon» e bloccati (`.is-locked`, senza link). Quando l’app sarà pubblicata, sostituire gli `<span class="… is-locked">` con `<a href="https://play.google.com/store/apps/details?id=it.gabrielegroppo.pallino">`.

## Interazioni e accessibilità

Quattro viste interattive nella sezione *Inside the app* (Write, Tasks, Notes, Focus), sette nella sezione *On every screen* (computer e telefono insieme), galleria di 16 schermate di dettaglio, lightbox `<dialog>` per ingrandire qualsiasi schermata, task dimostrativa spuntabile, FAQ espandibili, animazioni allo scorrimento. Le tab supportano frecce, Home ed End; i controlli sono accessibili da tastiera. Le animazioni rispettano `prefers-reduced-motion` e possono essere messe in pausa dal pulsante in basso a destra.
