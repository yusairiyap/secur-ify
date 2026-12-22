# CLAUDE.md

Quick map of secur-ify for AI sessions. Read this first; open files only when the task needs them.

## What it is
Native Kotlin Android privacy browser (Jetpack Compose UI + Android WebView). Package `com.zr.securify`, minSdk 29, targetSdk 36. Tabs, secure tabs (own WebView profile each, Tor by default), split panes on tablets, tab groups, home page with widgets, downloads, Google Drive backup.

## Build and ship
- Signed builds run only in GitHub Actions (`.github/workflows/build-apk.yml`) on PR pushes and `main`. A new push cancels the running build for the same PR.
- Each run uploads artifact `securify-<run_number>` (a signed APK). Version code is `100000 + run_number`, version name is the short commit hash.
- Signing key comes from repo secrets (same key every build, installs over the last). Never change `applicationId` or the signing setup.
- AI sessions can't start the workflow by hand (403): CI needs a PR, or the owner pressing Run workflow.
- Unit tests: `app/src/test` (`./gradlew testDebugUnitTest`, runs in CI). `DevToolsLiveTest` drives a real Chromium and skips itself unless `CHROMIUM` is set (`tools/gw` sets it). Emulator tests in `app/src/androidTest` are skipped: the owner tests on their own phone and tablet.
- Check a build: `gh api "repos/yusairiyap/secur-ify/actions/runs?branch=<branch>&per_page=3"`, then the failed job's log for `e: file:///...` Kotlin errors.

## Fast loop in an AI session
Needs `dl.google.com` allowed. There is no emulator (no `/dev/kvm`), so this is how to check work before the owner tries it:
1. `tools/setup.sh`: installs the Android SDK in `/opt/android`, about 15 s; does nothing if it's there.
2. `tools/gw compileDebugKotlin`: Gradle through Google's Maven mirror (Central answers 429 here), printing only errors. 5 to 15 s after the first run. Compile after each file or two, not at the end.
3. `tools/gw testDebugUnitTest`: every unit test, about 20 s. One class: add `--tests '*KeysTest*'`.
4. `tools/shots.sh`: starts the real `MainActivity` without a phone and saves pictures of the screens, about 70 s the first time and 20 s after. Do this early for any UI work: it finds crashes, clipped text and broken focus that compiling can't. Add your screen to `tools/shots/ScreensTest.kt`, then view several at once with `tools/shots/sheet.py`. WebView pages are blank there; page behaviour needs the owner's device.
5. Before pushing a big change: `tools/gw -PbuildNumber=1 minifyReleaseWithR8`, about 2.5 min. It catches what only breaks in the shrunk release build. Run it in the background while writing docs.

Good to know:
- Don't run two Gradle builds in the same folder at once; `tools/shots.sh` works in its own copy, so it can run beside `tools/gw`.
- Keep logic out of composables (`Shortcut.of`, `TabSearch`, `CodeFormat`) so plain unit tests cover it.
- Unit tests use desktop `org.json`, whose printing differs a little from Android's.
- `Settings.kt`, `SettingsScreen.kt`, `BrowserModel.kt` and `PaneView.kt` are long: grep for the spot, then read that part.

## Working on it
- Improving the app: if a PR is open, keep working on its branch; otherwise branch from the latest `main`. Use `.github/pull_request_template.md`. The owner merges.
- Every PR that changes how the app looks shows screenshots, without being asked, and they're retaken when a later push changes those screens:
  1. Take them with `tools/shots.sh`, adding the screen to `ScreensTest.kt` if it isn't there. Cover light and dark, phone and tablet, where they differ. Look at each one before using it.
  2. Join them with `tools/shots/sheet.py` into a few JPGs in `docs/screenshots/<feature>-<what>.jpg`, under about 200 KB each. Replace a feature's old pictures instead of adding more. The repo is public: demo content only.
  3. Commit them with the change in one push (each push restarts the build), then put them in the PR's Screenshots section, each with a line saying what it shows: `![...](https://raw.githubusercontent.com/yusairiyap/secur-ify/<full commit hash>/docs/screenshots/<file>.jpg)`. The hash keeps them working after the branch is gone.
  4. Under them, list the checks that ran and their results, and say what the pictures can't prove: they come from a simulated screen with made-up data, not a phone.
- Report every build with the PR link, the Actions run link and the artifact name.
- Keep `README.md` feature rows up to date when adding features.

## Layout (app/src/main/java/com/zr/securify)
- `MainActivity.kt`: start-up, intents, Google backup object, daily auto backup.
- `browser/`: `BrowserModel` (tabs, groups, panes, focus, events from WebViews, open-tab and layout saving), `Layout.kt` (split tree `PaneNode`/`SplitNode`, `Layouts.rects/positionNames`), `Tab.kt` (`BrowserTab` Compose state), `Native.kt` (`model.native.send/call/tab(...)` into `web/BrowserHost`).
- `web/`: `BrowserHost` (WebView registry `host.tabs[id]`, method dispatch), `TabHolder` (one WebView: profile, user agent, document-start scripts, clients, snapshot), `Downloads` (through `LocalProxy`; `Downloads.open(url, ua, cookie, referer, proxyKey)` makes a request on a tab's route), `MediaCenter` (media notification + background play; a tab that `holds` the media keeps its page in the window, parked off to the side by `BrowserHost.park`, because WebView stops video once a page is hidden), `VideoScript` (web player skin JS), `PrivacyScript`, `PageView` (the WebView; adds the app's buttons to the menu over selected text, hides other apps' Translate there, and keeps that menu out of sight while translating right away), `HeldScript` (reads held text for translating). `Downloads.ask(url, proxyKey, body)` asks a web service something as text.
- `dev/`: developer tools without UI. `Cdp` (Chrome DevTools Protocol over WebView's local debug socket), `DevSession` (one per inspected tab: document, styles, console, network, device, storage as Compose state), `DevModels`, `CodeFormat`, `PageScripts` (JS it runs). WebView debugging is switched on only while tools are open.
- `net/`: `LocalProxy` (127.0.0.1 proxy every WebView uses; tab named in Proxy-Authorization), `Router` (direct/Tor/SOCKS/HTTP per tab), `DohResolver`, `TorManager`, `Online` (`state`/`now`: on, no internet, or not connected, looking under a VPN), `PageProblem` (why a page failed), `AdFilter`/`Blocklist`, `RuleStore` (filter lists stay in memory-mapped files; only an 8-byte index entry per rule is kept, and rules are read when needed. Never keep an object per rule: that ran the app out of memory).
- `data/`: `Settings` (all settings as Compose state; add a field = var + load line + save line), `Library` (bookmarks with folders, history, home shortcuts, open tabs), `HomeLayout` (home widgets grid), `ToolWidgets` (toolbar/floating widgets model and kinds; own colours are config keys `ToolWidget.COLORS`, missing means follow the theme), `WidgetMath` (their sums and wording), `Translation` (`Languages`, `HeldText` word/sentence/paragraph, `TranslateWire` requests and answers of each service), `SavedPrefs` (shared prefs file `FlutterSharedPreferences`, keys prefixed `flutter.`).
- `data/ThemeLook.kt`: `ThemeArea` (the parts that can be themed), `AreaStyle` (colour, picture, framing, ink, accent), `LookSide` (one version: accent + areas), `ThemeLook` (a theme: a `light` and a `dark` side), `Looks` (built in, `mate()` makes the matching other side), `Ink` (readable text colours). `Settings.lightLook/darkLook/look(dark)/savedLooks/applyLook/pickAccent` keep them; pictures are `filesDir/theme_*`.
- `core/`: `GoogleBackup` + `BackupData` (export/import of every pref plus home pictures as base64), `DocFiles` (system file picker save/open), `Theme` (`App.colors`, `isTablet()`), `ThemeChange` (the spreading circle when the theme changes), `Url`, `Photos`, `Diagnostics`.
- `ui/`: every screen. Key ones: `AppState` (holds model, host, ui, settings; `TabDrag` for dragging tabs to panes), `Overlays` (`ui.screen/sheet/dialog/popup`, `ui.live` for a card that leaves the page usable, `ui.covers` keeps mouse buttons from reaching the page under a menu, `ui.notify/toast/snack`), `Common` (`SiteIcon`, `ui.confirm/prompt/choose`, `TabDraw` snapshots), `Tips.kt` (shadow `IconButton`/`Icon` with long-press tooltips), `BrowserScreen`, `PaneView` (toolbar, page, drop hints), `SplitView` (dividers, pane motion), `TabStrip`, `TabSwitcher`, `BottomBar`, `HomePage`/`HomeWidgets`/`HomeShortcuts`, `SettingsScreen` (pages enum `SettingsPage`), `BackupPage`, `BookmarkEditor` (edit/move dialog, folder tree, `pickFolder`), `BookmarksPane`, `BookmarkBar`, `ToolWidgetsUi` (`NetMeter`, `IpInfo`, bar and floating widgets, options sheet), `ToolFaces` (the other widget faces and what drives them: `AutoScroll`, `WidgetTimers`, `WebFacts`, `DataMeter`), `TopBarButtons`, `MenuItems`, `ZoomRow` (zoom as a line in the menu), `DownloadsSheet`, `OfflineUi` (`FailedPage` covers WebView's own error page while `tab.failed` is set and tries again by itself, `OnlineWatcher`, `OnlineChip`), `Translate` (card, panel, `HeldCard` that follows the selection when translating right away, `pickLanguage`, its settings page), `VideoPlayer`, `Omnibox`. Shared pieces: `Areas` (`ThemedArea`, `Modifier.areaBackground`, `Motion`, `LocalSidePanel`, `panelShare`), `SettingsKit`, `PanelKit` (`Panel`: fixed header, scrolling body, `pinned` for a preview that stays put, use it for every sheet; `PanelHeader`, `EmptyState`, `FilterPill`, `CookieShape`), `Picker` (`ui.pick(title, icon, choices, current)` for choosing one of many, `FlagBadge`), `Brands` (`BrandBadge` logos, bundled), `Expressive` (`WavyProgress`, `WavyRing`, `PopVisible`), `Thumbs` (`ThumbStore`, `rememberThumb`), `ColorBoard`, `ThemeCards`, `ThemeStudio`, `Onboarding`. Developer tools: `DevTools` (`app.dev.show/close/of`), `DevDock` (the panel in `PaneView`), `DevElements`, `DevConsole`, `DevNetwork`, `DevMore` (device, sources, storage, page check), `DevKit`. Keyboard and mouse: `Shortcuts` (every shortcut, one enum), `Keys` (`app.keys` runs them), `Mouse`. `TabBoard` + `TabSearch` (tablet tab overview; phones and the switched-off setting use `TabSwitcher`).

## Conventions
- In `ui/`, do NOT import `androidx.compose.material3.Icon` or `IconButton`: the package has its own (`Tips.kt`) that add tooltips. `IconButton(onClick, modifier, enabled, colors, interactionSource, tip, onLongClick, content)`.
- User-facing text: plain, friendly sentences in sentence case; no jargon.
- Comments explain why, in plain English. Keep the existing style.
- Dialogs in the app's look: `AskCard`, or `DialogCard` + `DialogHeader` (BookmarkEditor.kt); always give an icon. No `AlertDialog`. Floating menus: `FloatingCard`/`FloatingRow` (PopupMenu.kt). Settings rows (SettingsKit.kt): `SettingsGroup`, `SettingRow`, `SwitchRow`, `Segments`, `AppSwitch`. A row shows a title and at most a value; anything longer goes in `help`, which shows when the row is held, or always with `Settings.showHelp`. Give every row a `help`.
- Show, don't explain: graphics first, few words. Give each row an icon, and use pictures, previews, icons or motion to show what something does. A `help` is one short line, about 35 characters at most ("Off: colours blend together"), saying what the setting does or the one catch that matters, such as where text is sent. Don't repeat the title, list exceptions or explain how it works; details belong in `README.md`. Same for notices, dialogs and hints. Check it in the pictures with `showHelp` on: no line should wrap on a phone.
- Panels: open with `ui.sheet(area = ThemeArea.X)`, size with `fillMaxHeight(panelShare(0.9f))` so they fill the right-hand pane on tablets. `fromLeft = true` opens on the left, for something opened from a button there. Names in `titleSmall`, details in `bodySmall`. Animate with `Motion.move/lively/fade`.
- Single-action notices: tapping the whole card runs its first action.
- Secure tabs never keep history or open-tab state; anything leaving the phone goes through `LocalProxy` on the tab's route.
- New shortcut: add it to `enum Shortcut` and handle it in `KeyDesk`; the help list fills itself. Anything with a long-press menu also opens it on right click: use `Modifier.tapMenu` or `otherClicks` (Mouse.kt).
- New toolbar/floating widget: add a `ToolWidgetKind`, a face (start from `LineFace`), and its line in `FaceOf`, `toolIcon` and, if a tap does something, `tapWidget`. In the toolbar it has about 112 dp. Beside a phone's address bar it has as little as 80: give `LineFace` a `short` (and `cut` for titles), and it drops parts to fit (`FaceFit`) without changing the text size.
- Toolbar room without a tab strip is shared by `BarPlan` (WidgetMath.kt): two of the user's buttons and one widget come first. `BarButtons.usable` leaves out buttons with nothing to show, so they never take a place.
- Settings tiles: a new `SettingsPage` needs a `summary` and a small live picture in `CategoryBadge` (SettingsBadges.kt).
- New menu item: add it to `MenuItems.all` where it belongs and in `build`. To start it hidden, add its id to `MenuHiding.OFF` (Settings.kt).
- Watch for spring overshoot making padding or sizes negative (crashes); clamp with `coerceIn`.
- Battery: avoid polling loops; start timers only while something on screen needs them (see `NetMeter.acquire/release`). Anything that asks the web by itself waits for `Online.state` to be `ON`, backs off after failures (`WidgetMath.backOff`) and shows no endless spinner.

## Things that need the owner
- Google backup needs their Google Cloud project (Drive API, consent screen test users, Android OAuth client for `com.zr.securify` with the release SHA-1). It's set up.
- No DRM or YouTube download bypass.
