# secur-ify

A light, good-looking privacy browser for Android phones and tablets, written in
Kotlin with Jetpack Compose. It has tabs and everyday browsing like Chrome, plus a **secure mode**
per tab, split panes for tablets, and a home screen with your own photo.

## Features

| Area | What it does |
| --- | --- |
| Tabs | Unlimited tabs, a tab grid with live thumbnails and a search bar, close all, restore open tabs on start. Tabs keep running when you switch away. |
| Tablet tab strips | Chrome-style tabs above every pane, each pane with its own tabs (can hide while split, and the All tabs button can go): tap to switch, x to close, long-press and drag to reorder or onto another pane to move it, and a menu (tap the open tab or hold it) with duplicate, new tab to the right, move to pane, secure mode, close and close others. Can be turned off in Settings. |
| Tablet tab overview | On tablets, All tabs shows every pane side by side with its own tabs, and lists for each pane, groups, secure tabs and tabs you closed lately. Search by name or address (arrows and Enter pick one), switch between cards and a list, and drag a tab onto another pane. Settings > Layout > Tablet tab overview turns it off and brings back the cards phones use. |
| Browsing | Back, forward, reload, find in page, text zoom for each tab with − and + right in the menu, which can be hidden with Edit menu (the text reflows; pinch still magnifies), desktop site, downloads, file uploads, camera, mic and location prompts, full-screen video, print, share, add to home, bookmarks and history, open links in other apps. |
| Secure mode | One tap on the shield turns a tab secure; a teal shield shows it's on. A secure tab gets its own private storage, a fake location, a fingerprint shield, HTTPS only, no WebRTC leaks and no history. |
| Reset (broom) | One tap wipes everything the site stored in that tab and gives it a new identity: new storage, new fingerprint seed, new Tor circuit. |
| Network | Direct, Tor (built in), or your own SOCKS5 or HTTP proxy. Encrypted DNS (DNS over HTTPS) with Cloudflare (default), Mullvad, Quad9, AdGuard, Google or your own, picked separately for normal and secure tabs while they connect directly. Tor identity can change on a timer. |
| Ad blocking | The filter lists Brave and uBlock Origin use, read the way their engines read them: network rules (regex, important, redirect to harmless stand-ins, badfilter, denyallow), hiding rules including `:style()` and procedural ones like `:has-text()`, and the lists' script fixes (`##+js`) that stop video ads, pop-unders and anti-adblock walls. Settings > Security: Standard or Aggressive (adds AdGuard, mobile ad, cookie notice and annoyance lists), switch any list on or off, add lists by address, write your own rules, and turn off blocking for chosen sites. An optional hosts list adds more blocked sites. |
| Split panes | 2 side by side, 2 stacked, 3 columns, 1 + 2, 2 x 2 and 3 x 2, or split any pane right or below (up to 8). Drag dividers to resize (the handle grows when you touch it, and takes touches across a wider strip), double-tap a divider to even it out, drag one all the way to an edge and let go to close the pane there (a close sign fills the pane first, and dragging back cancels), tap one for a menu to swap the two sides, turn them top and bottom, even them out, bookmark the page in every pane at once (skipping ones already saved) or close one. Drag a tab, a bookmark off the bookmark bar, a home shortcut to a pane's edge, or hold a link on a page (or drag one in from another app) and move it: the pane under your finger lights up, and near an edge the half a new pane would take slides into view, so you can drop it into that pane or a new pane on any side. Panes glide into place when they open, close or swap. The bars slide away while you scroll down a page and come back when you scroll up (Settings > Look, on by default). |
| Drag and drop | Drag any tab (its icon, its strip tab or its tab in the title bar) onto another pane to show it there, or near an edge of any pane's page to open it in a new pane on that side; markers at each edge show the choices while you drag. In All tabs, hold a card for drop spots: new group, leave group, close, and a small map of the panes to drop it into a pane or a new one. Drop links or files from other apps onto a pane. Long-press a download to drag the file into another app. |
| Offline | The home page shows when you're offline and when you're back, and pages say so in a short notice. A page that can't be opened gets an error page in the app's look, saying what went wrong: offline, a site that isn't answering or can't be found, a wrong certificate, a blocked site, or Tor still connecting. Offline pages open by themselves once the connection is back, and Downloads is one tap away. The site panel shows where the connection stops. Widgets stop asking the web until then. |
| Windows | Open a new window (opens beside the current one on tablets and foldables). |
| Home screen | Your own background photo with a dim slider, or a gradient. Or a slideshow of photos, videos and whole folders that fades between them, starting on a different picture in each new tab if you like. Widgets you can add, move and resize on a grid: greeting, clock, search, shortcuts, photo, slideshow, video, note, bookmarks and status. Slideshows can be framed by dragging and pinching, play part of each video on a loop, and turn each picture (or all of them) a quarter at a time; photos load the right way up. Shortcuts use the site's own icon, a letter or your photo, and can be dragged to reorder, edit or remove. Pictures are kept in memory so new and switched tabs show them at once, and a pin button keeps the current slideshow picture on every new tab. |
| Look | Light, dark or automatic, with a dark mode button in the menu, ready-made themes that each have a light and a dark version, and your own accent. A new look spreads across the screen from where you tapped. Hold a theme to see both versions and use, customise, rename or delete it. **Theme studio** (Settings > Appearance): pick any part of the app (tab strip, address bar, bookmark bar, bottom bar, all tabs, menus, downloads, bookmarks, settings, notices) on a live model and give it a colour or its own picture, pinch and drag to frame it, dim it, and change its text and accent colours. Text and icons switch between light and dark by themselves to stay readable. Light and dark are customised separately inside one theme, or one can be made to match the other. Save what you make as a theme and pick it from a row of small previews. Pages can be darkened too. |
| Setup guide | A short guide on the first start: look, layout, protection and search engine, or bring back a backup. Run it again from the secur-ify card at the top of Settings. |
| Panels | Downloads, bookmarks, history, menus and the other sheets open as a pane on the right on tablets. Drag its edge to resize it, or turn it off in Settings > Layout to get sheets from the bottom. The page information pane opens from the left, next to its button. |
| Downloads and previews | Progress as a moving wave, a toolbar that slides back into view when a download starts or a tab opens in the background, a count of finished files on the Downloads button, and a dot (or a number, in Settings > Layout) on Save from page when there's something to save, filters by kind, a grid or a list, sharp previews of pictures, videos, PDFs and song covers. Settings > Performance picks light, balanced or sharp previews. |
| Keyboard and mouse | The shortcuts you know from a computer: tabs, address bar, find, zoom, panes, whole screen (press Ctrl + / for the list, or add it to the menu with Edit menu). Start typing on the home page to search. Right-click for menus, middle-click to open links in a new tab or close tabs, Ctrl + wheel to zoom, drag dividers with a resize pointer, and rest the pointer on a button to see its name. |
| Developer tools | Off until you turn them on in Settings > Browsing. Then open them from the menu, with Inspect in the menu you get by holding or right-clicking a page, or with F12. Elements with live style editing, Console that runs JavaScript, Network with timing and responses, Device to try other screen sizes, slower connections and dark mode, Sources, Storage and a Page check. They sit beside the page on tablets and under it on phones. No breakpoints. |
| Settings | Tiles and short names. Hold a setting to read what it does, or turn on Show descriptions in Appearance to always see a short line under each one. Tiles carry small live badges: the theme, ads blocked, open tabs, search engine, widgets in use, backup and more. Choices open in a pane with flags and logos. |
| Backup | Sign in with Google in Settings > Backup and restore to back up settings, bookmarks, history and the home screen (shortcuts, widgets, background and widget photos) to a private secur-ify folder in your own Google Drive, and restore them on this or another phone. Optional daily backup. Or save the same backup as a file and restore from it, with no Google account. |
| Translate | Hold text on a page and tap Translate, or have it translate right away: the card then stays beside the text while you drag the ends to pick more lines, and follows along. The translation shows in a floating card by the text, or in a panel: switch between the word, its sentence and the paragraph, change or swap languages, hear it, copy or share it. Links can be translated from their hold menu, and the menu can have a translator for typing or pasting. Settings > Translate has the languages (about 70, with one to use when text is already in yours), what to show and the service: Google, MyMemory or your own LibreTranslate server. Text leaves on the tab's own route, and secure tabs never send any unless you tap Translate. |
| Widgets | Settings > Widgets, 15 kinds: your extensions, network speed (down, up, units, graph as a fill, line or bars), your country flag and IP address as sites see them for the tab you're on, slideshow, reading progress with minutes left (tap to jump to the top and back), auto scroll, ads blocked, now playing (previous, next, play and pause, skipping, volume and download buttons, each on or off, over a colour or a picture from the video), timer or stopwatch, clock for any of 30 cities, weather (Open-Meteo), currency (Frankfurter, daily rates), browsing data used, battery and a quick note. Each can have its own background, text, icon and graph colours, picked as in the theme studio, or follow the theme. Put each in the toolbar (the tab strip on tablets, several side by side when there's room), where on a phone they shrink step by step beside the address bar, down to a number or an icon, so two of your own buttons still fit, or floating over pages, where you drag it anywhere and it settles against the nearer side. Drag them into the order you like in Settings > Widgets, where thin lines between toolbar widgets can be switched on too; without them, their colours and pictures blend into each other. Hold a widget for its options. |
| Extensions | Add extensions from the Chrome Web Store or Edge Add-ons (open one and tap **Add to secur-ify**), or from a CRX or ZIP file. You see what each one can do, and what won't work here, before it's added. Settings > Extensions switches them on and off, per site and in secure tabs (off there until you say so), opens their own settings, and shows problems. They update once a day; an update that wants more than before waits for your OK. The **Extensions widget** puts their icons, with their numbers, in the toolbar or floating over pages: on tablets a popup opens beside its icon, on phones (or when it's too big) it slides down from the top and can be dragged taller or shut. See [what extensions can't do here](#extensions-what-works-and-what-cant). |
| Scripts | A userscript manager in the style of Tampermonkey: tap a `.user.js` link to add one, or write your own in an editor with colours, undo, find and a row of code keys. Supports `@match`, `@include`, `@exclude`, `@require`, `@resource`, `@run-at`, `@connect` and the common `GM_` calls, including menu commands. A script asks before it reaches a site its header doesn't name. |
| Lock | Lock the whole app, or only secure tabs, with the phone's own fingerprint, face or PIN (Settings > Security > Lock). Pick how long you can be away first. Locked secure tabs hide their pages, names and previews. The app's picture in the recent apps list and screenshots can be hidden too. |
| Reader | Turns an article into a clean page with your choice of paper, font, size, width and spacing, and can read it aloud. The article never runs scripts there. Finds articles with Mozilla's [Readability](https://github.com/mozilla/readability) (Apache 2.0). |
| Saved pages | Save a whole page to read without internet, from the menu. Offline, the error page offers the saved copy. Pages in secure tabs are only saved when you ask for it. |
| Bookmarks | Folders, a bookmark bar, import and export. One editor for a bookmark's name, address and folder, with a folder tree and new folders right there. Edit straight from the Added to bookmarks notice. Add any bookmark or history page to the home screen from its menu. Any bookmark can show as its icon alone on the bookmark bar, and the bar's folder list slides between folders. Hold and drag a bookmark, from the bar or from a folder's list, onto a pane or its edge to open it there. |

## What secure mode protects, and what it can't

Android's WebView is not Chromium with full control, so some things Brave or Tor
Browser can do are not possible here. This table is honest about both sides.

| Protection | What it does | What it can't do |
| --- | --- | --- |
| **Separate storage per secure tab** | Each secure tab gets its own WebView profile: cookies, local storage, IndexedDB, cache, service workers. Sites can't link two secure tabs, or a secure tab and a normal tab, through storage. | Needs a WebView that supports profiles (recent Android System WebView or Chrome). On older ones the app tells you, and secure tabs share one storage. A closed tab's profile folder is fully deleted at the next app start, because Android only deletes profiles that aren't in use. |
| **Reset (broom)** | Secure tab: throws away the whole WebView and its profile and starts a fresh one. Normal tab: deletes that site's data (cookies, storage, cache) only. | It can't remove what the site already sent to its servers, such as your IP or account logins. |
| **Changing IP** | With Tor on, every site gets its own Tor circuit, so two sites see two different exit IPs. Reset and "New IPs" ask Tor for new circuits. Rotation can do it every few minutes. | Android lets an app set **one proxy for all its WebViews**, so two tabs on the same site share an IP. A real VPN (WireGuard and so on) needs a separate VPN app; secur-ify can point at its SOCKS5 or HTTP proxy instead. Some sites show captchas or block Tor. |
| **Encrypted DNS** | All page traffic goes through a small local proxy that looks names up over DNS over HTTPS, so your network provider can't see which sites you visit by DNS. | The DoH server's own name is looked up once with normal DNS. If a VPN or ad blocker blocks the DoH server, pages fall back to the phone's DNS and a message says so. With Tor on, Tor does the lookups instead. |
| **Fake location** | Secure tabs answer the location API with the place you pick (city list or your own coordinates), with a little random jitter. | It doesn't change your IP's country; use Tor or a proxy for that. The time zone is not changed, so a careful site can still compare the two. |
| **Fingerprint shield** | Runs before any page script: adds tiny random noise to canvas, WebGL and audio reads, hides the real GPU name, reports common memory and CPU numbers, and sends a common user agent and client hints. The noise seed changes on every reset, like Brave's "farbling". | Scripts in web workers and OffscreenCanvas aren't covered, and screen size and installed fonts aren't changed. Very advanced fingerprinting can still narrow you down. It can be turned on for all tabs in settings. |
| **WebRTC** | Secure tabs block WebRTC so your real IP can't leak around the proxy. | Video calls won't work in secure tabs. Turn this off in settings if you need them. |
| **HTTPS only** | Secure tabs upgrade http links to https. | A site with no https version won't load in a secure tab. |
| **Ad and tracker blocking** | Blocks requests the filter lists name (EasyList, EasyPrivacy, uBlock Origin, AdGuard and more), hides what's left, and runs the lists' small script fixes before each page's own scripts. | Header and HTML rewriting rules are skipped, and general script fixes meant for every site are left out to keep pages fast. Downloading the lists goes direct, not through Tor. |
| **No traces** | Secure tabs leave no history, no suggestions and no saved open tabs. Permission prompts are denied. | Downloads, and pages you choose to save, are kept until you delete them. Screenshots are blocked while a secure tab shows, unless you change that in Settings > Security > Lock. |

Other limits: `blob:` downloads aren't supported yet, and dropping files straight
into a page depends on the WebView version (dropping links always works).

## Extensions: what works and what can't

Android's WebView can't run Chrome extensions by itself. secur-ify downloads and checks the
package, then plays Chrome's part: it gives the extension's scripts, popup, settings page and
background page the `chrome.*` calls they expect. Many extensions work, not all.

| | |
| --- | --- |
| **Works** | Content scripts and styles, popups, options pages, side panels, background pages and service workers (run as a page), messages and ports, storage, tabs, scripting, badges, page menus, alarms, notifications, cookies, simple block rules, web requests from the extension |
| **Doesn't** | Changing or holding back requests while they load (`webRequest` blocking, so ad blockers and script blockers do little here; secur-ify has its own), programs on a computer (native messaging), pages inside Developer tools, recording tabs, replacing the new tab page |
| **Privacy** | An extension's own traffic uses the normal route, not Tor. That's one reason they stay out of secure tabs until you allow them. |
| **While closed** | Nothing runs when the app isn't open, so alarms wait until it is. |

Popups and pages of an extension live in a storage of their own, apart from every tab.

## Architecture

```
app/src/main/java/com/zr/securify/
  MainActivity.kt           Starts everything, intents, drag and drop, permissions
  core/
    Theme.kt                Light and dark themes, accent colours
    Url.kt                  Address bar input to URL, search engines, DNS providers
    SavedPrefs.kt           Settings storage, reads what the Flutter version saved
    Diagnostics.kt          Timestamped log shown in Settings, Diagnostics
    Photos.kt               Android's photo picker for the home screen
  data/
    Settings.kt             All settings (Compose state, saved on change)
    Library.kt              Bookmarks, history, shortcuts, open tabs
    HomeLayout.kt           Home widgets on an 8 column grid
    IconCache.kt            Site icons for shortcuts and lists
  browser/
    BrowserModel.kt         Tabs, groups, panes, focus, Tor state, events
    Layout.kt               Pane layout as a split tree, presets, resize
    Tab.kt                  One tab's state (url, title, progress, secure...)
    Native.kt               Calls into the WebView layer
  ui/                       Every screen in Compose: browser, panes, tab switcher,
                            menu, home page and widgets, settings, library,
                            downloads, picture viewer, photo picker, site sheet
  ext/                      Extensions and userscripts: store packages, the chrome.* calls
  dev/                      Developer tools: talks to the page's own debugger
  web/
    BrowserHost.kt          Tabs, prompts, downloads, network, media
    TabHolder.kt            One tab's WebView, its profile, clients and reset
    PrivacyScript.kt        The fingerprint and location shield (runs at document start)
    Downloads.kt            Downloads through the local proxy, file sharing
  net/
    LocalProxy.kt           Local HTTP proxy all WebViews use
    Router.kt               Picks Direct, Tor, SOCKS5 or HTTP per connection
    DohResolver.kt          DNS over HTTPS with a small cache
    TorManager.kt           Starts Tor, new circuits, status
    Blocklist.kt            Tracker host list
app/src/test/               Address bar, pane layout and saved settings tests
app/src/androidTest/        Emulator tests that open every screen
tools/                      Set-up, short build output and screen pictures without a phone
```

How it fits together:

- **Compose draws all the chrome** (toolbars, tabs, home, settings). Each page is
  a native Android WebView shown inside a pane. WebViews live in a registry, so a
  tab keeps its page when you move it to another pane.
- **Secure tabs** use the `androidx.webkit` profile API: each secure tab gets a
  profile named `sec_<tab>_<n>`. Reset deletes it and makes `n + 1`.
- **All traffic** goes through `LocalProxy` (127.0.0.1) using WebView's proxy
  override. The proxy blocks trackers, resolves names with DoH, and sends each
  connection Direct, through Tor (SOCKS with a per-site user name, which Tor turns
  into a separate circuit), or through your proxy. If the chosen route is down it
  fails closed instead of going direct.
- **Tor** comes from the Guardian Project's `tor-android` library, so nothing
  else needs installing.
- **Coming from Flutter**: the app id and signing key are the same, so it installs
  over the Flutter version and keeps settings, bookmarks, history, shortcuts and
  downloads.

For a .NET developer: think of `BrowserModel` as the view model, `AppState` as a
simple DI container, and `BrowserHost` as the service layer under it.

## Building in the cloud (GitHub Actions)

The workflow (`.github/workflows/build-apk.yml`) runs on every pull request, on
pushes to `main` and `feature/**` branches, and by hand from the Actions tab. It
has two jobs:

- **Build secur-ify APK**: unit tests, then one signed release APK.
- **Smoke test on an emulator**: opens every screen and flips every setting on an
  Android emulator, then taps around the shrunk release build at random. A crash
  fails the job.

### Getting the APK

1. Open the repository's **Actions** tab and pick the latest green **Build APK** run.
2. Under **Artifacts**, download `securify-<run number>`.
3. Unzip it to get `securify-<run number>.apk`, copy it to the device and open it.
   Android will ask you to allow installs from that app the first time.

Artifacts are kept for 30 days. Android 10 or newer is needed.

### Release signing

The APK is signed with the key in these repository secrets, so each build installs
over the last one:

- `ANDROID_KEYSTORE_BASE64` (the `.jks` file, base64 encoded)
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

Without them the APK is signed with the debug key. Keep the `.jks` file and its
password backed up outside the repository: losing them means users have to
uninstall before they can update. Key files are listed in `.gitignore`.

### Google backup set-up

Backup uses Google Play services sign-in and the Drive API's private app folder
(`drive.appdata` scope). It needs, once, in a Google Cloud project:

1. The Google Drive API turned on.
2. An OAuth consent screen (External, Testing is fine; add your own Google account as a test user).
3. An OAuth client of type Android, for package `com.zr.securify` and the SHA-1 of the release signing key.

No client ID goes in the code: Play services matches the app by its package and key.

## Building locally

Needs JDK 17 and the Android SDK (platform 37). On Linux, `tools/setup.sh` installs the SDK.

```bash
tools/shots.sh                       # pictures of the main screens, no phone needed
./gradlew testDebugUnitTest          # unit tests
./gradlew connectedDebugAndroidTest  # emulator tests, with a device running
./gradlew assembleRelease            # app/build/outputs/apk/release/
```

## Permissions

Internet and network state. Camera, microphone and location are asked only when a
normal tab's site asks and you allow it; secure tabs never get them.
