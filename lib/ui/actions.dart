import 'package:material_ui/material_ui.dart';

import '../browser/tab.dart';
import '../core/scope.dart';
import '../core/theme.dart';
import '../core/url.dart';
import 'downloads_sheet.dart';
import 'library_screen.dart';
import 'menu_sheet.dart';
import 'omnibox.dart';
import 'settings_screen.dart';
import 'site_sheet.dart';
import 'tab_switcher.dart';

/// Things the toolbar, menu and home screen do. Kept together so every
/// pane behaves the same.

Future<void> openOmnibox(BuildContext context, BrowserTab tab) async {
  final browser = Scope.of(context).browser;
  browser.focusPane(browser.paneOfTab(tab.id) ?? browser.focusedPane);
  final input = await Navigator.of(context).push<String>(
    MaterialPageRoute(
      builder: (_) => OmniboxPage(
        initial: tab.showHome ? '' : tab.url,
        secure: tab.secure,
      ),
    ),
  );
  if (input != null && input.isNotEmpty) await browser.navigate(tab, input);
}

/// Opens the tab overview. It slides in from the edge the gesture came from:
/// down from the top bar, up from the bottom navigation bar.
Future<void> openTabs(BuildContext context, String paneId, {bool fromBottom = false}) async {
  final browser = Scope.of(context).browser;
  final navigator = Navigator.of(context);
  // Pictures of the open pages are taken side by side; the switcher opens as
  // soon as they're in, or after a short wait at most, and late ones fill in.
  await browser.captureThumbnails().timeout(const Duration(milliseconds: 140), onTimeout: () {});
  await navigator.push(
    PageRouteBuilder<void>(
      transitionDuration: const Duration(milliseconds: 240),
      reverseTransitionDuration: const Duration(milliseconds: 190),
      pageBuilder: (_, _, _) => TabSwitcher(paneId: paneId),
      transitionsBuilder: (context, animation, secondary, child) {
        final curved = CurvedAnimation(
          parent: animation,
          curve: Curves.easeOutQuart,
          reverseCurve: Curves.easeInQuad,
        );
        return FadeTransition(
          opacity: curved,
          child: SlideTransition(
            position: Tween(begin: Offset(0, fromBottom ? 0.08 : -0.08), end: Offset.zero).animate(curved),
            child: ScaleTransition(
              scale: Tween(begin: 0.97, end: 1.0).animate(curved),
              alignment: fromBottom ? Alignment.bottomCenter : Alignment.topCenter,
              child: child,
            ),
          ),
        );
      },
    ),
  );
}

Future<void> openMenu(BuildContext context, String paneId) {
  Scope.of(context).browser.focusPane(paneId);
  return showModalBottomSheet<void>(
    context: context,
    isScrollControlled: true,
    builder: (_) => MenuSheet(paneId: paneId, parent: context),
  );
}

Future<void> openLibrary(BuildContext context, BrowserTab tab, int page) async {
  final browser = Scope.of(context).browser;
  final url = await Navigator.of(context).push<String>(
    MaterialPageRoute(builder: (_) => LibraryScreen(initialPage: page)),
  );
  if (url != null) await browser.navigate(tab, url);
}

Future<void> openDownloads(BuildContext context) => showModalBottomSheet<void>(
  context: context,
  isScrollControlled: true,
  builder: (_) => const DownloadsSheet(),
);

Future<void> openSettings(BuildContext context) => Navigator.of(context).push(
  MaterialPageRoute<void>(builder: (_) => const SettingsScreen()),
);

Future<void> toggleSecure(BuildContext context, BrowserTab tab) async {
  final browser = Scope.of(context).browser;
  final turningOn = !tab.secure;
  await browser.setSecure(tab, turningOn);
  if (!context.mounted) return;
  context.toast(
    turningOn
        ? 'Secure mode on: this tab now has its own storage and identity'
        : 'Secure mode off: the secure data was wiped',
  );
}

Future<void> resetTab(BuildContext context, BrowserTab tab) async {
  final scope = Scope.of(context);
  await scope.browser.reset(tab);
  if (!context.mounted) return;
  final tor = scope.settings.networkMode == 'tor';
  context.toast(
    tor
        ? 'New identity: data wiped, new fingerprint and new Tor exit IP'
        : 'New identity: data wiped and new fingerprint',
  );
}

Future<void> clearSite(BuildContext context, BrowserTab tab) async {
  await Scope.of(context).browser.clearSite(tab);
  if (!context.mounted) return;
  context.toast('Cleared cookies, storage and cache for ${UrlUtil.host(tab.url)}');
}

/// What we know about the page, and the privacy switches for it.
Future<void> openSiteSheet(BuildContext context, BrowserTab tab) {
  return showModalBottomSheet<void>(
    context: context,
    isScrollControlled: true,
    showDragHandle: true,
    builder: (_) => SiteSheet(tab: tab, outer: context),
  );
}
