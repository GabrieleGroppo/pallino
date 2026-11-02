# pallino: icona app «Notte»

Icona ufficiale dell'app **pallino**: un mezzo pallino beige, stupito, su fondo marrone scuro. Sopra la testa gli saltano i pensieri a pallini, e uno solo è bianco: il pallino diverso.

## Colori

| Ruolo | Hex |
|---|---|
| Sfondo | `#3B2F25` |
| Brand (testa e pallini) | `#CBAE8B` |
| Pallino diverso | `#FFFFFF` |
| Occhi e bocca | `#3B2F25` |

Tipografia del marchio: DM Sans.

## Contenuto

```
svg/
  icon.svg                 sorgente master, quadrato a tutta pagina (senza angoli arrotondati)
  icon-rounded.svg         con angoli arrotondati (raggio 22,5%), per web e materiali
  android-foreground.svg   livello in primo piano dell'icona adattiva (trasparente, dentro l'area sicura)
  android-monochrome.svg   versione monocromatica per le icone a tema (Android 13+)
png/ios/                   icon-1024 … icon-20: opachi, senza canale alfa, quadrati
png/android/               ic_launcher_foreground/background/monochrome 432×432, play-store-512
png/web/                   favicon.ico (16/32/48), favicon.svg, apple-touch-icon (180), icon-16 … icon-512
```

## Istruzioni per l'integrazione (per il coding agent)

**iOS (Xcode).** In `Assets.xcassets/AppIcon.appiconset` usa `png/ios/icon-1024.png` come icona a dimensione singola (Xcode 14+). Le altre misure servono solo per i progetti più vecchi. Non arrotondare gli angoli: lo fa il sistema.

**Android.** Crea `res/mipmap-anydpi-v26/ic_launcher.xml`:

```xml
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background"/>
    <foreground android:drawable="@mipmap/ic_launcher_foreground"/>
    <monochrome android:drawable="@mipmap/ic_launcher_monochrome"/>
</adaptive-icon>
```

Imposta `<color name="ic_launcher_background">#3B2F25</color>` e ridimensiona i PNG da 432 px per le densità (xxxhdpi 432, xxhdpi 324, xhdpi 216, hdpi 162, mdpi 108). In alternativa importa gli SVG come Vector Asset da Android Studio. Per il Play Store usa `play-store-512.png`.

**Expo / React Native.** In `app.json`:

```json
{
  "expo": {
    "icon": "./assets/icon/png/ios/icon-1024.png",
    "android": {
      "adaptiveIcon": {
        "foregroundImage": "./assets/icon/png/android/ic_launcher_foreground.png",
        "monochromeImage": "./assets/icon/png/android/ic_launcher_monochrome.png",
        "backgroundColor": "#3B2F25"
      }
    },
    "web": { "favicon": "./assets/icon/png/web/icon-48.png" }
  }
}
```

**Flutter.** Usa `flutter_launcher_icons` con `image_path: png/ios/icon-1024.png`, `adaptive_icon_background: "#3B2F25"`, `adaptive_icon_foreground: png/android/ic_launcher_foreground.png` e `adaptive_icon_monochrome: png/android/ic_launcher_monochrome.png`.

**Web / PWA.**

```html
<link rel="icon" href="/favicon.ico" sizes="any">
<link rel="icon" href="/favicon.svg" type="image/svg+xml">
<link rel="apple-touch-icon" href="/apple-touch-icon.png">
```

Nel manifest usa `icon-192.png` e `icon-512.png`, con `theme_color` e `background_color` `#3B2F25`.

## Rigenerare i PNG

```sh
rsvg-convert -w 1024 -h 1024 svg/icon.svg -o icon-1024.png
```
