<p align="center"><img src="docs/readme/hero.webp" width="100%" alt="secur-ify, a private Android browser, on a tablet and a phone"></p>

<p align="center">
  <b>Private browsing for Android phones and tablets.</b><br>
  <a href="docs/BUILDING.md#getting-the-apk">Get the APK</a> ·
  <a href="docs/FEATURES.md">All features</a> ·
  <a href="docs/PRIVACY.md">What it can't protect</a>
</p>

<p align="center"><img src="docs/readme/secure.webp" width="100%" alt="One tap makes a secure tab, with its own storage, its own route through Tor and no history"></p>
<p align="center"><img src="docs/readme/split.webp" width="100%" alt="Two pages side by side on a tablet, up to eight at once"></p>
<p align="center"><img src="docs/readme/themes.webp" width="100%" alt="Six of the ten built-in themes on phones"></p>
<p align="center">
  <img src="docs/readme/home.webp" width="49%" alt="Home page with a photo, shortcuts and widgets">
  <img src="docs/readme/widgets.webp" width="49%" alt="Weather, speed, clock, ads blocked and now playing widgets floating over a page">
</p>
<p align="center">
  <img src="docs/readme/translate.webp" width="49%" alt="Held text translated in a card on the page">
  <img src="docs/readme/ads.webp" width="49%" alt="Ad blocking settings, with a count of the ads and trackers stopped">
</p>
<p align="center">
  <img src="docs/readme/studio.webp" width="49%" alt="Theme studio on a tablet">
  <img src="docs/readme/tools.webp" width="49%" alt="Developer tools beside a page on a tablet">
</p>

Also on board: Chrome extensions and userscripts (beta), a fingerprint lock, a reader, saved pages, a tab overview with search and groups, encrypted DNS, downloads, keyboard shortcuts and Google Drive backup.

## Build it

```bash
tools/setup.sh                 # Android SDK, on Linux (needs JDK 17)
./gradlew assembleRelease      # app/build/outputs/apk/release/
```

Kotlin, Jetpack Compose and Android WebView, for Android 10 and newer. [Building and signing](docs/BUILDING.md) · [How the code fits together](docs/ARCHITECTURE.md)

<sub>The screens are the real app on made-up pages. `tools/readme/make.sh` makes these pictures again.</sub>
