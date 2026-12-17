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
import 'tab_switcher.dart';
import 'widgets.dart';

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

Future<void> openTabs(BuildContext context, String paneId) async {
  final browser = Scope.of(context).browser;
  final navigator = Navigator.of(context);
  await browser.captureThumbnails();
  await navigator.push(MaterialPageRoute<void>(builder: (_) => TabSwitcher(paneId: paneId)));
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
  final scope = Scope.of(context);
  final browser = scope.browser;
  final s = scope.settings;
  final https = UrlUtil.isHttps(tab.url);
  final hasPage = tab.created && !tab.showHome && tab.url.startsWith('http');
  final route = switch (s.networkMode) {
    'tor' => browser.torReady ? 'Through Tor, with its own circuit for this site' : 'Tor is connecting (${browser.torProgress}%)',
    'socks' => 'Through your SOCKS5 proxy',
    'http' => 'Through your HTTP proxy',
    _ => s.dohUrl.isEmpty ? 'Direct, with your phone\'s DNS' : 'Direct, with encrypted DNS',
  };
  return showModalBottomSheet<void>(
    context: context,
    builder: (sheet) => SafeArea(
      child: Padding(
        padding: const EdgeInsets.only(bottom: 12),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            ListTile(
              leading: tab.showHome
                  ? BrandMark(size: 36, secure: tab.secure)
                  : SiteIcon(url: tab.url, bytes: tab.favicon, title: tab.title, size: 36),
              title: Text(tab.showHome ? tab.label : UrlUtil.host(tab.url)),
              subtitle: Text(tab.secure ? 'Secure tab' : 'Normal tab'),
            ),
            if (hasPage)
              ListTile(
                leading: Icon(https ? Icons.lock_rounded : Icons.lock_open_rounded,
                    color: https ? AppTheme.teal : Colors.orange),
                title: Text(https ? 'Connection is encrypted' : 'Connection is not encrypted'),
                subtitle: https ? null : const Text('Others on the network can see this page.'),
              ),
            ListTile(
              leading: const Icon(Icons.alt_route_rounded),
              title: const Text('Network route'),
              subtitle: Text(route),
            ),
            if (hasPage)
              ListTile(
                leading: const Icon(Icons.block_rounded),
                title: Text('${tab.blocked} trackers blocked on this page'),
              ),
            SwitchListTile(
              secondary: const Icon(Icons.shield_outlined),
              title: const Text('Secure mode'),
              subtitle: const Text('Own storage, fingerprint noise, no WebRTC, fake location'),
              value: tab.secure,
              onChanged: (_) {
                Navigator.pop(sheet);
                toggleSecure(context, tab);
              },
            ),
            if (hasPage)
              ListTile(
                leading: Icon(tab.secure ? Icons.cleaning_services_rounded : Icons.delete_sweep_outlined),
                title: Text(tab.secure ? 'New identity' : 'Clear this site\'s data'),
                subtitle: Text(tab.secure
                    ? 'Wipes everything in this tab and reloads as someone new'
                    : 'Cookies, storage and cache for ${UrlUtil.host(tab.url)}'),
                onTap: () {
                  Navigator.pop(sheet);
                  tab.secure ? resetTab(context, tab) : clearSite(context, tab);
                },
              ),
          ],
        ),
      ),
    ),
  );
}
