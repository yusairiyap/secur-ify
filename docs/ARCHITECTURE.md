# Architecture

```
app/src/main/java/com/zr/securify/
  MainActivity.kt           Starts everything, intents, drag and drop, permissions
  core/
    Theme.kt                Light and dark themes, accent colours
    Url.kt                  Address bar input to URL, search engines, DNS providers
    Profiles.kt             The profiles, and where each one keeps its files
    Sharing.kt              What profiles have together, and merging it
    BackupData.kt           What a backup holds: every profile
    GoogleBackup.kt         Google sign-in, and the app's private folder in Google Drive
    SyncDoc.kt              What devices have in common, and joining two versions of it
    SyncEngine.kt           One round of sync: what changed here, what changed there
    SyncRunner.kt           When a round runs: only while the app is on the screen
    SavedPrefs.kt           Settings storage, reads what the Flutter version saved
    Diagnostics.kt          Timestamped log shown in Settings, Diagnostics
    Photos.kt               Android's photo picker for the home screen
  data/
    Settings.kt             All settings (Compose state, saved on change)
    Library.kt              Bookmarks, history, shortcuts, open tabs
    HomeLayout.kt           Home widgets on an 8 column grid
    PhotoEdit.kt            Picture edits as plain data, and the perspective sums
    Favourites.kt           Starred files and folders
    IconCache.kt            Site icons for shortcuts and lists
  browser/
    BrowserModel.kt         Tabs, groups, panes, focus, Tor state, events
    Layout.kt               Pane layout as a split tree, presets, resize
    Tab.kt                  One tab's state (url, title, progress, secure...)
    Native.kt               Calls into the WebView layer
  ui/                       Every screen in Compose: browser, panes, tab switcher,
                            menu, home page and widgets, settings, library,
                            downloads, picture viewer and editor, photo picker, site sheet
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
- **Profiles**: the open one is read when the app starts, and everything it owns
  (settings, library, extensions, pictures, cookies) is in files with its ID in the
  name, so switching saves, changes the ID and starts the app again. Normal tabs of
  every profile but the first use a WebView profile named `user_<id>`.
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

[Back to the README](../README.md)
