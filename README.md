<p align="center"><img src="docs/readme/banner.webp" width="100%" alt="secur-ify on a tablet with two pages side by side, and on two phones: a secure tab and the home page"></p>

<p align="center">
  <a href="docs/BUILDING.md#getting-the-apk"><b>Get the APK</b></a>
  &nbsp;·&nbsp;
  <a href="docs/FEATURES.md"><b>See everything it does</b></a>
  &nbsp;·&nbsp; no account &nbsp;·&nbsp; no history from secure tabs &nbsp;·&nbsp; Android 10 or newer
</p>

# secur-ify

A browser that minds its own business. Read the news in one tab, open a **secure tab** for the things nobody needs to know about, and put two pages side by side when one isn't enough. It fits a phone in one hand and makes good use of a tablet.

## Start in a minute

1. [Get the APK](docs/BUILDING.md#getting-the-apk) and open it on your phone or tablet.
2. Pick a look and where you want your buttons. The setup guide asks, and you can change your mind later.
3. Tap the shield beside the address bar whenever a tab should be private.

## What you can do

- 👥 **Keep work and home apart.** Give each its own profile, with its own bookmarks, settings and sign-ins, or share the parts you want everywhere. They can stay in sync between your devices.
- 🕵️ **Go private with one tap.** A secure tab keeps its own cookies, goes through Tor and leaves no history. Tap the broom and it starts over as someone new.
- 🧹 **Browse without the noise.** Ads, trackers, pop-ups and many video ads are stopped before you see them. Pick how strict to be, or add your own lists.
- 🪟 **See more than one page.** Split the screen in two, or in up to eight on a tablet. Drag a tab, a link or a bookmark to where you want it.
- 🎨 **Make it look like yours.** Ten themes, each light and dark, and a studio for changing every part, with your own photos if you like.
- 🏠 **Come home to something nice.** A photo or slideshow behind your shortcuts, with a clock, notes and widgets where you put them.
- 🌍 **Read it in your language.** Hold a word, a sentence or a paragraph and the translation shows right there.
- 📌 **Keep an eye on things.** Weather, internet speed, what's playing, a timer: 16 little widgets that sit in the toolbar or float over the page.
- 📥 **Find your files again.** Downloads with folders, previews and drag and drop, and the rest of the phone's storage beside them. Pin them next to the page, and fix a crooked photo on the spot.
- 📝 **Write it down.** Notes for a site or for anything, with colours and pictures. A little number tells you when you're back where you left one.
- 📖 **Read in peace.** A clean reader that can also read aloud, and whole pages saved for when there's no signal.
- 🔒 **Lend your phone without worry.** Lock the app, or only the secure tabs, with your fingerprint, face or PIN.
- 🛠️ **Tinker.** Developer tools on the device itself, keyboard shortcuts, and Chrome extensions and userscripts (both still in beta).

Moving to a new phone? Turn on sync and it has your bookmarks and settings in seconds, through your own Google Drive. You can also back everything up there or to a file, and bring it back whenever you like.

## Good to know

- **Private doesn't mean invisible.** Android sets limits on what a browser like this can hide, and a site you sign in to still knows it's you. [What it protects, and what it can't](docs/PRIVACY.md) says so plainly.
- **Tor takes its time.** Secure tabs are slower for it, and some sites ask for a captcha or turn Tor away. You can use your own proxy, or a direct connection, instead.
- **Extensions are hit and miss.** Many from the Chrome Web Store work, some don't. You see what won't work before you add one.
- **It isn't in the Play Store.** Android asks once whether you trust the app you're installing it from.

## Build it yourself

```bash
tools/setup.sh                 # Android SDK, on Linux (needs JDK 17)
./gradlew assembleRelease      # app/build/outputs/apk/release/
```

It's written in Kotlin with Jetpack Compose, on top of Android's WebView. Start with [CLAUDE.md](CLAUDE.md), which maps the code for people as well as AI assistants. [Building and signing](docs/BUILDING.md) and [how the code fits together](docs/ARCHITECTURE.md) have the rest.

<sub>The banner shows the real app on made-up pages. `tools/readme/make.sh` makes it again.</sub>
