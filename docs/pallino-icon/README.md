# pallino: icona app «Pop»

Evoluzione dell'icona **Notte**: lo stesso mezzo pallino beige, stupito, su fondo marrone scuro, con i pensieri a pallini
che gli saltano sopra la testa e uno solo bianco, il pallino diverso. Rispetto a Notte:

- i pensieri stanno su tre archi intorno alla testa e crescono verso di lei, con il pallino bianco al centro;
- la testa ha gli angoli arrotondati, un'ombra in basso a destra e un filo di luce sul taglio;
- gli occhi sono più grandi, con un riflesso, e guardano in su verso il pallino bianco; le guance sono rosa;
- il fondo notte ha una luce morbida dietro i pensieri.

Ogni forma è un tracciato, un cerchio o un'ellisse, senza clip né filtri; solo la versione monocromatica usa una maschera
per bucare occhi e bocca, come in Notte.

## Colori

| Ruolo | Hex |
|---|---|
| Sfondo (sfumatura radiale dal centro in alto) | `#4A3A2C` → `#3B2F25` → `#2F251D` |
| Sfondo a tinta unita (fallback) | `#3B2F25` |
| Brand (testa e pallini) | `#CBAE8B` |
| Ombra della testa | `#B5946F` |
| Luce sul taglio della testa | `#DCC4A4` al 75% |
| Pallino diverso | `#FFFFFF`, ombra `#EFE5D8` |
| Occhi e bocca | `#3B2F25` |
| Guance | `#E8927C` al 55% |

Tipografia del marchio: DM Sans.

## Contenuto

```
svg/
  icon.svg                 sorgente master, quadrato a tutta pagina (senza angoli arrotondati)
  icon-rounded.svg         con angoli arrotondati (raggio 22,5%), per web e materiali
  icon-animated.svg        versione animata per il web (ferma se il sistema chiede meno animazioni)
  android-foreground.svg   livello in primo piano dell'icona adattiva (trasparente, dentro l'area sicura)
  android-background.svg   livello di sfondo dell'icona adattiva (la sfumatura notte)
  android-monochrome.svg   versione monocromatica per le icone a tema (Android 13+)
png/ios/                   icon-1024 … icon-20: opachi, senza canale alfa, quadrati
png/android/               ic_launcher_foreground/background/monochrome 432×432, play-store-512
png/web/                   favicon.ico (16/32/48), favicon.svg, apple-touch-icon (180), icon-16 … icon-512
```

## Istruzioni per l'integrazione

Stessi nomi e stesse misure di `docs/pallino-icon/`: si sostituisce la cartella.

**iOS (Xcode).** In `Assets.xcassets/AppIcon.appiconset` usa `png/ios/icon-1024.png` come icona a dimensione singola
(Xcode 14+). Non arrotondare gli angoli: lo fa il sistema.

**Android.** L'icona adattiva ora ha uno sfondo a immagine, non più solo un colore. In
`res/mipmap-anydpi/ic_launcher.xml`:

```xml
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@mipmap/ic_launcher_background"/>
    <foreground android:drawable="@mipmap/ic_launcher_foreground"/>
    <monochrome android:drawable="@mipmap/ic_launcher_monochrome"/>
</adaptive-icon>
```

Metti i tre PNG da 432 px in `mipmap-nodpi` (o ridimensionali per densità: xxxhdpi 432, xxhdpi 324, xhdpi 216, hdpi
162, mdpi 108), oppure importa gli SVG come Vector Asset. Se preferisci lo sfondo a tinta unita, lascia
`@color/ic_launcher_background` (`#3B2F25`): si perde solo la luce morbida. Per il Play Store usa `play-store-512.png`.

**Logo dentro l'app.** `res/drawable/pallino_logo.xml` va rigenerato da `svg/icon-rounded.svg` (Vector Asset).

**Web / PWA.**

```html
<link rel="icon" href="/favicon.ico" sizes="any">
<link rel="icon" href="/favicon.svg" type="image/svg+xml">
<link rel="apple-touch-icon" href="/apple-touch-icon.png">
```

Nel manifest usa `icon-192.png` e `icon-512.png`, con `theme_color` e `background_color` `#3B2F25`. Per un'intestazione o
una schermata di caricamento c'è `svg/icon-animated.svg`, da usare in un `<img>`.

## La mascotte (PallinoMascot.kt)

La mascotte in Focus disegna Pallino con le misure dell'icona, nella stessa scatola 120 × 120. Con Pop cambiano così:

- testa: centro (60, 73), raggio 28,5 (era 60, 68 e 28), angoli arrotondati di 2,6;
- occhi: (50, 80,5) e (70, 80,5), ellissi 3,6 × 4,2 con riflesso bianco di raggio 1,25 in alto a destra (erano a y 78);
- bocca: centro (60, 92,5), ellisse 2,9 × 3,5 piena (era un anello a y 88);
- guance: (42,8, 89,4) e (77,2, 89,4), ellissi 3,4 × 2,3.

`DOTS`, il primo è il pallino bianco (x, y, raggio, opacità):

```kotlin
internal val DOTS = floatArrayOf(
    60f, 40f, 10.5f, 1f,
    38.81f, 55.73f, 5.2f, 1f,
    81.19f, 55.73f, 5.2f, 1f,
    30.84f, 44.22f, 3.9f, 0.85f,
    89.16f, 44.22f, 3.9f, 0.85f,
    41.9f, 26.35f, 3.1f, 0.7f,
    78.1f, 26.35f, 3.1f, 0.7f,
    60f, 16f, 2.5f, 0.55f,
)
```

## Rigenerare i PNG

```sh
rsvg-convert -w 1024 -h 1024 svg/icon.svg -o icon-1024.png
```

I PNG per iOS, `apple-touch-icon` e `play-store-512` vanno salvati senza canale alfa.
