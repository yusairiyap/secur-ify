# secur-ify

A light, good-looking privacy browser for Android phones and tablets, written in
Flutter. It has tabs and everyday browsing like Chrome, plus a **secure mode**
per tab, split panes for tablets, and a home screen with your own photo.

## Features

| Area | What it does |
| --- | --- |
| Tabs | Unlimited tabs, a tab grid with live thumbnails, close all, restore open tabs on start. Tabs keep running when you switch away. |
| Tablet tab strips | Chrome-style tabs above every pane, each pane with its own tabs: tap to switch, x to close, long-press and drag to reorder or onto another pane to move it, and a menu (tap the open tab or hold it) with duplicate, new tab to the right, move to pane, secure mode, close and close others. Can be turned off in Settings. |
| Browsing | Back, forward, reload, find in page, desktop site, downloads, file uploads, camera, mic and location prompts, full-screen video, print, share, add to home, bookmarks and history, open links in other apps. |
| Secure mode | One tap on the shield turns a tab secure; a teal shield shows it's on. A secure tab gets its own private storage, a fake location, a fingerprint shield, HTTPS only, no WebRTC leaks and no history. |
| Reset (broom) | One tap wipes everything the site stored in that tab and gives it a new identity: new storage, new fingerprint seed, new Tor circuit. |
| Network | Direct, Tor (built in), or your own SOCKS5 or HTTP proxy. Encrypted DNS (DNS over HTTPS) with Cloudflare (default), Mullvad, Quad9, AdGuard, Google or your own. Tor identity can change on a timer. |
| Tracker blocking | Built-in list of ad and tracker hosts, plus an optional hosts list you can load from a URL. Tracking parameters (`utm_*`, `fbclid`, `gclid` and others) are stripped from links. |
| Split panes | 2 side by side, 2 stacked, 3 columns, 1 + 2, 2 x 2 and 3 x 2, or split any pane right or below (up to 8). Drag dividers to resize, double-tap a divider to even it out. |
| Drag and drop | Drag a tab's icon onto another pane to show it there. Drop links or files from other apps onto a pane. Long-press a download to drag the file into another app. |
| Windows | Open a new window (opens beside the current one on tablets and foldables). |
| Home screen | Your own background photo with a dim slider, or a gradient. Greeting, search, shortcuts. |
| Look | Light, dark or system theme. Pages can be darkened too. |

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
| **Tracker blocking** | Blocks requests to known ad and tracker hosts and strips tracking parameters from links. | It works by host name, not by full filter rules like uBlock Origin. Downloading the optional list goes direct, not through Tor. |
| **No traces** | Secure tabs leave no history, no suggestions and no saved open tabs. Permission prompts are denied. | Screenshots aren't blocked, and downloads are kept until you delete them. |

Other limits: `blob:` downloads aren't supported yet, and dropping files straight
into a page depends on the WebView version (dropping links always works).

## Architecture

```
lib/
  main.dart                 Loads settings and library, starts the app
  core/
    theme.dart              Light and dark themes, gradients, toast helper, tablet breakpoint
    url.dart                Address bar input to URL, search engines, DNS providers
    scope.dart              Scope (InheritedWidget) that shares settings, library and browser
  data/
    settings.dart           Settings (ChangeNotifier, saved with shared_preferences)
    library.dart            Bookmarks, history, shortcuts, open tabs
  browser/
    native.dart             MethodChannel to the Kotlin side, event stream
    tab.dart                One tab's state (url, title, progress, secure...)
    layout.dart             Pane layout as a split tree, presets, resize
    browser.dart            BrowserModel: tabs, panes, focus, Tor state, events
  ui/
    browser_screen.dart     Main screen: panes, dialogs, drops, back button
    split_view.dart         Draws the split tree with draggable dividers
    pane_view.dart          One pane: toolbar, progress, find bar, page or home
    web_tab_view.dart       Embeds the native WebView (hybrid composition)
    home_page.dart          Home screen and background photo picker
    omnibox.dart            Address bar search page with suggestions
    tab_switcher.dart       Tab grid
    menu_sheet.dart         Main menu and layout picker
    downloads_sheet.dart    Downloads list, open, share, drag out
    library_screen.dart     Bookmarks and history
    settings_screen.dart    All settings
    privacy_info.dart       In-app version of the table above
android/app/src/main/kotlin/com/zr/securify/
  MainActivity.kt           Flutter activity, intents, drag and drop
  web/
    BrowserHost.kt          Channel handler: tabs, prompts, downloads, network
    TabHolder.kt            One tab's WebView, its profile, clients and reset
    TabPlatformView.kt      Puts a tab's WebView into a Flutter pane
    PrivacyScript.kt        The fingerprint and location shield (runs at document start)
    Downloads.kt            Downloads through the local proxy, file sharing
    Prefs.kt                Settings the native side needs
  net/
    LocalProxy.kt           Local HTTP proxy all WebViews use
    Router.kt               Picks Direct, Tor, SOCKS5 or HTTP per connection
    DohResolver.kt          DNS over HTTPS with a small cache
    TorManager.kt           Starts Tor, new circuits, status
    Blocklist.kt            Tracker host list
android/                    Only the files we customise (manifest, styles, Gradle, Kotlin)
test/                       Address bar, pane layout and split view tests
```

How it fits together:

- **Flutter draws all the chrome** (toolbars, tabs, home, settings). Each page is
  a native Android WebView shown inside a pane. WebViews live in a registry on the
  Kotlin side, so a tab keeps its page when you move it to another pane.
- **Secure tabs** use the `androidx.webkit` profile API: each secure tab gets a
  profile named `sec_<tab>_<n>`. Reset deletes it and makes `n + 1`.
- **All traffic** goes through `LocalProxy` (127.0.0.1) using WebView's proxy
  override. The proxy blocks trackers, resolves names with DoH, and sends each
  connection Direct, through Tor (SOCKS with a per-site user name, which Tor turns
  into a separate circuit), or through your proxy. If the chosen route is down it
  fails closed instead of going direct.
- **Tor** comes from the Guardian Project's `tor-android` library, so nothing
  else needs installing.

For a .NET developer: think of `BrowserModel` as the view model, `Scope` as a
simple DI container, and the MethodChannel as an RPC boundary to the Kotlin
"service" layer.

## Building in the cloud (GitHub Actions)

Same recipe as zrGallery. Only the Android files we change are in the repository.
On the runner, `flutter create` fills in the rest (Gradle wrapper and so on), then
the workflow runs `flutter analyze`, `flutter test`, and
`flutter build apk --release --split-per-abi`.

The workflow (`.github/workflows/build-apk.yml`) runs on every pull request, on
pushes to `main`, and by hand from the Actions tab ("Run workflow").

### Getting the APK

1. Open the repository's **Actions** tab and pick the latest green **Build APK** run.
2. Under **Artifacts**, download `securify-arm64-<run number>` (most phones and
   tablets). Pushes to `main` and manual runs also upload `securify-armv7-<run number>`
   for older 32-bit devices.
3. Unzip it to get `app-arm64-v8a-release.apk`, copy it to the device and open it.
   Android will ask you to allow installs from that app the first time.

Artifacts are kept for 30 days. Android 10 or newer is needed.

### Optional release signing

Without secrets the APK is signed with the debug key, which is fine for your own
devices. To sign with your own key, add these repository secrets:

- `ANDROID_KEYSTORE_BASE64` (the `.jks` file, base64 encoded)
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

An APK signed with one key can't be installed over one signed with another, so
uninstall the debug build once if you switch. Keep the `.jks` file and its
password backed up outside the repository: losing them means users have to
uninstall before they can update. Key files are listed in `.gitignore` so they
can't be committed by accident.

## Building locally

Needs Flutter 3.50 (stable) and the Android SDK.

```bash
flutter pub get
flutter create --org com.zr --project-name securify --platforms=android .
flutter analyze
flutter test
flutter run            # on a connected device
flutter build apk --release --split-per-abi
```

## Permissions

Internet and network state. Camera, microphone and location are asked only when a
normal tab's site asks and you allow it; secure tabs never get them.
