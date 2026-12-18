import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../core/scope.dart';
import '../core/theme.dart';
import '../core/url.dart';
import '../data/settings.dart';
import '../browser/browser.dart';
import 'home_page.dart';
import '../core/diagnostics.dart';
import 'diagnostics_screen.dart';
import 'privacy_info.dart';
import 'widgets.dart';

enum SettingsPage { security, network, pages, look, layout, speed, tabs, downloads, diagnostics }

typedef _Look = ({String title, IconData icon, Color color});

_Look _lookOf(SettingsPage p) => switch (p) {
  SettingsPage.network => (title: 'Network', icon: Icons.public_rounded, color: AppTheme.primary),
  SettingsPage.security => (title: 'Security', icon: Icons.shield_rounded, color: AppTheme.secondary),
  SettingsPage.pages => (title: 'Pages', icon: Icons.web_rounded, color: AppTheme.tone(1)),
  SettingsPage.look => (title: 'Look and search', icon: Icons.palette_rounded, color: AppTheme.tone(2)),
  SettingsPage.layout => (title: 'Toolbar, menu and panes', icon: Icons.space_dashboard_rounded, color: AppTheme.tone(3)),
  SettingsPage.speed => (title: 'Speed and display', icon: Icons.speed_rounded, color: AppTheme.tone(4)),
  SettingsPage.tabs => (title: 'Tabs and history', icon: Icons.tab_rounded, color: AppTheme.tone(5)),
  SettingsPage.downloads => (title: 'Downloads', icon: Icons.download_rounded, color: AppTheme.tone(6)),
  SettingsPage.diagnostics => (title: 'Diagnostics', icon: Icons.bug_report_rounded, color: AppTheme.tone(7)),
};

String _summary(SettingsPage p, Settings s, BrowserModel b) => switch (p) {
  SettingsPage.network => [
    switch (s.networkMode) {
      'tor' => b.torReady ? 'Tor, connected' : 'Tor',
      'socks' => 'SOCKS5 proxy',
      'http' => 'HTTP proxy',
      _ => 'Direct, ${DnsProviders.all[s.dns]?.$1 ?? 'custom'} DNS',
    },
  ].join(' · '),
  SettingsPage.security => [
    if (s.blockTrackers) 'Trackers blocked',
    if (s.spoofLocationSecure) 'secure tabs appear in ${s.locationName}' else 'real location',
  ].join(' · '),
  SettingsPage.pages => [
    if (s.blockPopups) 'Pop-ups blocked',
    if (!s.javaScript) 'JavaScript off',
    'text ${s.textZoom}%',
  ].join(' · '),
  SettingsPage.look => '${switch (s.themeMode) { ThemeMode.light => 'Light', ThemeMode.dark => 'Dark', _ => 'System' }} theme · ${AppTheme.accents[s.accent.clamp(0, AppTheme.accents.length - 1)].name} · ${UrlUtil.engineName(s.searchEngine)}',
  SettingsPage.layout => s.bottomBar ? 'Bottom navigation bar' : 'Toolbar at the top',
  SettingsPage.speed => s.highRefresh ? 'Fastest refresh rate' : 'Standard refresh rate',
  SettingsPage.tabs => [s.restoreTabs ? 'Tabs reopen' : 'Fresh start', s.history ? 'history on' : 'no history'].join(' · '),
  SettingsPage.downloads => s.saveToPhone ? 'Also saved to Download/secur-ify' : 'Kept inside the app',
  SettingsPage.diagnostics => switch (Diagnostics.instance.errorCount) {
    0 => Diagnostics.instance.enabled ? 'No errors logged' : 'Log is off',
    1 => '1 error logged',
    final n => '$n errors logged',
  },
};

/// What the settings home can open: a category, or the privacy guide.
const _about = 'about';

Widget _screenFor(Object target) => switch (target) {
  SettingsPage.diagnostics => const DiagnosticsScreen(),
  final SettingsPage page => SettingsPageScreen(page: page),
  _ => const PrivacyInfoScreen(),
};

/// The settings home: one row per category. On a wide screen the list stays
/// on the left and the chosen category opens beside it.
class SettingsScreen extends StatefulWidget {
  const SettingsScreen({super.key});

  /// Wide enough for the list and a category side by side.
  static bool twoPane(BuildContext context) => MediaQuery.sizeOf(context).width >= 720;

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> {
  Object _open = SettingsPage.values.first;

  void _show(Object target) {
    if (SettingsScreen.twoPane(context)) {
      if (target != _open) setState(() => _open = target);
      return;
    }
    Navigator.push(context, MaterialPageRoute<void>(builder: (_) => _screenFor(target)));
  }

  @override
  Widget build(BuildContext context) {
    if (!SettingsScreen.twoPane(context)) {
      return Scaffold(
        appBar: AppBar(title: const Text('Settings')),
        body: _SettingsList(selected: null, onOpen: _show),
      );
    }
    final width = MediaQuery.sizeOf(context).width;
    final c = context.colors;
    return Scaffold(
      body: Row(
        children: [
          SizedBox(
            width: (width * 0.38).clamp(300.0, 400.0),
            child: Scaffold(
              appBar: AppBar(title: const Text('Settings')),
              body: _SettingsList(selected: _open, onOpen: _show),
            ),
          ),
          VerticalDivider(width: 1, thickness: 1, color: c.outlineVariant),
          Expanded(
            child: ClipRect(
              child: AnimatedSwitcher(
                duration: const Duration(milliseconds: 180),
                child: Navigator(
                  key: ValueKey(_open),
                  onGenerateRoute: (_) => MaterialPageRoute<void>(builder: (_) => _screenFor(_open)),
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _SettingsList extends StatelessWidget {
  const _SettingsList({required this.selected, required this.onOpen});

  /// The open category when it shows beside the list, otherwise null.
  final Object? selected;
  final void Function(Object target) onOpen;

  @override
  Widget build(BuildContext context) {
    final scope = Scope.of(context);
    final s = scope.settings;
    final browser = scope.browser;
    final text = Theme.of(context).textTheme;
    final c = context.colors;
    final side = selected != null;
    return ListenableBuilder(
      listenable: Listenable.merge([s, browser, Diagnostics.instance]),
      builder: (context, _) => ListView(
        padding: const EdgeInsets.only(bottom: 32),
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 4, 16, 8),
            child: Material(
              color: selected == _about ? c.primary.withValues(alpha: 0.22) : c.primaryContainer,
              borderRadius: BorderRadius.circular(28),
              clipBehavior: Clip.antiAlias,
              child: InkWell(
                onTap: () => onOpen(_about),
                child: Padding(
                  padding: const EdgeInsets.all(18),
                  child: Row(
                    children: [
                      BrandMark(size: side ? 44 : 52),
                      const SizedBox(width: 16),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text('secur-ify', style: text.titleLarge?.copyWith(color: c.onPrimaryContainer)),
                            const SizedBox(height: 2),
                            Text(
                              'What each protection does, and what it can\'t do',
                              style: text.bodyMedium?.copyWith(color: c.onPrimaryContainer.withValues(alpha: 0.8)),
                            ),
                          ],
                        ),
                      ),
                      if (!side) Icon(Icons.chevron_right_rounded, color: c.onPrimaryContainer),
                    ],
                  ),
                ),
              ),
            ),
          ),
          SettingsGroup(
            children: [
              for (final page in SettingsPage.values)
                _CategoryTile(
                  page: page,
                  summary: _summary(page, s, browser),
                  selected: selected == page,
                  showArrow: !side,
                  onTap: () => onOpen(page),
                ),
            ],
          ),
          const SizedBox(height: 16),
          Center(child: Text('secur-ify 1.0', style: text.labelSmall?.copyWith(color: c.outline))),
        ],
      ),
    );
  }
}

class _CategoryTile extends StatelessWidget {
  const _CategoryTile({
    required this.page,
    required this.summary,
    required this.selected,
    required this.showArrow,
    required this.onTap,
  });

  final SettingsPage page;
  final String summary;
  final bool selected;
  final bool showArrow;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final look = _lookOf(page);
    final c = context.colors;
    return ListTile(
      selected: selected,
      selectedColor: c.onSurface,
      selectedTileColor: look.color.withValues(alpha: 0.16),
      contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
      leading: Container(
        width: 42,
        height: 42,
        decoration: BoxDecoration(color: look.color, shape: BoxShape.circle),
        child: Icon(look.icon, color: Colors.white, size: 22),
      ),
      title: Text(look.title, style: selected ? const TextStyle(fontWeight: FontWeight.w700) : null),
      subtitle: Text(summary, maxLines: 1, overflow: TextOverflow.ellipsis),
      trailing: showArrow ? const Icon(Icons.chevron_right_rounded) : null,
      onTap: onTap,
    );
  }
}

/// Rows in one rounded block, the way Android's own settings group them.
class SettingsGroup extends StatelessWidget {
  const SettingsGroup({super.key, required this.children, this.title});

  final List<Widget> children;
  final String? title;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 8),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (title != null)
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 8, 16, 8),
              child: Text(title!, style: Theme.of(context).textTheme.labelLarge?.copyWith(color: c.primary)),
            ),
          Material(
            color: c.surfaceContainerLow,
            borderRadius: BorderRadius.circular(28),
            clipBehavior: Clip.antiAlias,
            child: Padding(
              padding: const EdgeInsets.symmetric(vertical: 6),
              child: Column(children: children),
            ),
          ),
        ],
      ),
    );
  }
}

/// One settings category.
class SettingsPageScreen extends StatelessWidget {
  const SettingsPageScreen({super.key, required this.page});

  final SettingsPage page;

  @override
  Widget build(BuildContext context) {
    final scope = Scope.of(context);
    final s = scope.settings;
    final browser = scope.browser;
    final look = _lookOf(page);
    return Scaffold(
      appBar: AppBar(title: Text(look.title)),
      body: ListenableBuilder(
        listenable: Listenable.merge([s, browser]),
        builder: (context, _) => ListView(
          padding: const EdgeInsets.only(bottom: 32),
          children: _groups(context),
        ),
      ),
    );
  }

  List<Widget> _groups(BuildContext context) {
    final scope = Scope.of(context);
    final s = scope.settings;
    final browser = scope.browser;
    final tablet = Breakpoints.isTablet(context);

    void prefs(void Function(Settings s) change) {
      s.update(change);
      browser.applyPrefs();
    }

    void network(void Function(Settings s) change) {
      s.update(change);
      browser.applyNetwork();
    }

    switch (page) {
      case SettingsPage.network:
        return [
          SettingsGroup(title: 'Applies to the whole app', children: [
            const SizedBox(height: 8),
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
              child: SegmentedButton<String>(
                segments: const [
                  ButtonSegment(value: 'direct', label: Text('Direct'), icon: Icon(Icons.bolt_rounded)),
                  ButtonSegment(value: 'tor', label: Text('Tor'), icon: Icon(Icons.alt_route_rounded)),
                  ButtonSegment(value: 'socks', label: Text('SOCKS5')),
                  ButtonSegment(value: 'http', label: Text('HTTP')),
                ],
                selected: {s.networkMode},
                showSelectedIcon: false,
                onSelectionChanged: (v) => network((s) => s.networkMode = v.first),
              ),
            ),
            Padding(
              padding: const EdgeInsets.fromLTRB(20, 6, 20, 4),
              child: Text(
                switch (s.networkMode) {
                  'tor' => 'Every site gets its own Tor circuit, so sites see different IP addresses, and each secure tab can get its own too. '
                      'The broom in a secure tab and the timer below give new ones. Slower, and some sites ask for captchas.',
                  'socks' => 'Everything goes through your SOCKS5 proxy (for example Orbot, or a VPN provider\'s proxy). '
                      'Site names are looked up by the proxy.',
                  'http' => 'Everything goes through your HTTP proxy.',
                  _ => 'Your own IP address. Site names are looked up with the DNS below.',
                },
                style: Theme.of(context).textTheme.bodySmall,
              ),
            ),
            if (s.networkMode == 'tor') ...[
              ListTile(
                leading: Icon(
                  browser.torReady ? Icons.check_circle_rounded : Icons.sync_rounded,
                  color: browser.torReady ? AppTheme.secondary : null,
                ),
                title: Text(switch (browser.torStatus) {
                  'on' => 'Connected to Tor',
                  'failed' => 'Tor could not connect',
                  'starting' => 'Connecting to Tor (${browser.torProgress}%)',
                  _ => 'Tor is off',
                }),
                subtitle: browser.torReady
                    ? null
                    : Padding(
                        padding: const EdgeInsets.only(top: 6),
                        child: LinearProgressIndicator(value: browser.torProgress / 100),
                      ),
                trailing: TextButton(
                  onPressed: browser.torReady
                      ? () {
                          browser.newIdentity();
                          context.toast('New Tor circuits for new connections');
                        }
                      : null,
                  child: const Text('New IPs'),
                ),
              ),
              SwitchListTile(
                secondary: const Icon(Icons.call_split_rounded),
                title: const Text('Own Tor circuit for each secure tab'),
                subtitle: const Text('Every secure tab shows sites a different IP. Normal tabs share one per site'),
                value: s.torPerTab,
                onChanged: (v) => network((s) => s.torPerTab = v),
              ),
              ListTile(
                title: const Text('Change IPs automatically'),
                subtitle: Padding(
                  padding: const EdgeInsets.only(top: 8),
                  child: SegmentedButton<int>(
                    segments: const [
                      ButtonSegment(value: 0, label: Text('Off')),
                      ButtonSegment(value: 5, label: Text('5 min')),
                      ButtonSegment(value: 10, label: Text('10 min')),
                      ButtonSegment(value: 30, label: Text('30 min')),
                    ],
                    selected: {s.rotateMinutes},
                    showSelectedIcon: false,
                    onSelectionChanged: (v) => network((s) => s.rotateMinutes = v.first),
                  ),
                ),
              ),
            ],
            if (s.networkMode == 'socks' || s.networkMode == 'http') _ProxyForm(onSave: network),
            if (s.networkMode == 'direct')
              ListTile(
                leading: const Icon(Icons.dns_outlined),
                title: const Text('Encrypted DNS'),
                subtitle: Text(DnsProviders.all[s.dns]?.$1 ?? s.dns),
                onTap: () => _pickDns(context, network),
              ),
          ]),
        ];
      case SettingsPage.security:
        return [
          SettingsGroup(title: 'All tabs', children: [
            SwitchListTile(
              secondary: const Icon(Icons.block_rounded),
              title: const Text('Block trackers and ads'),
              subtitle: const Text('Built-in list of common trackers, plus the list below'),
              value: s.blockTrackers,
              onChanged: (v) => network((s) => s.blockTrackers = v),
            ),
            _BlocklistTile(),
            SwitchListTile(
              secondary: const Icon(Icons.cookie_outlined),
              title: const Text('Block third-party cookies'),
              value: s.blockThirdPartyCookies,
              onChanged: (v) => prefs((s) => s.blockThirdPartyCookies = v),
            ),
            SwitchListTile(
              secondary: const Icon(Icons.link_off_rounded),
              title: const Text('Remove tracking from links'),
              subtitle: const Text('Strips utm_, fbclid, gclid and similar'),
              value: s.stripTrackingParams,
              onChanged: (v) => prefs((s) => s.stripTrackingParams = v),
            ),
            SwitchListTile(
              secondary: const Icon(Icons.fingerprint_rounded),
              title: const Text('Fingerprint noise in normal tabs too'),
              subtitle: const Text('Secure tabs always have it'),
              value: s.fingerprintAllTabs,
              onChanged: (v) => prefs((s) => s.fingerprintAllTabs = v),
            ),
          ]),
          SettingsGroup(title: 'Secure tabs only', children: [
            SwitchListTile(
              secondary: const Icon(Icons.shield_outlined),
              title: const Text('New tabs start in secure mode'),
              value: s.newTabsSecure,
              onChanged: (v) => s.update((s) => s.newTabsSecure = v),
            ),
            SwitchListTile(
              secondary: const Icon(Icons.videocam_off_outlined),
              title: const Text('Turn off WebRTC'),
              subtitle: const Text('Stops video-call tech from revealing your real IP. Video calls won\'t work.'),
              value: s.blockWebRtcSecure,
              onChanged: (v) => prefs((s) => s.blockWebRtcSecure = v),
            ),
            SwitchListTile(
              secondary: const Icon(Icons.place_outlined),
              title: const Text('Fake location'),
              subtitle: Text('Sites that ask see ${s.locationName}'),
              value: s.spoofLocationSecure,
              onChanged: (v) => prefs((s) => s.spoofLocationSecure = v),
            ),
            if (s.spoofLocationSecure)
              ListTile(
                leading: const SizedBox(width: 24),
                title: const Text('Pretend to be in'),
                subtitle: Text('${s.locationName} (${s.latitude.toStringAsFixed(3)}, ${s.longitude.toStringAsFixed(3)})'),
                onTap: () => _pickPlace(context, prefs),
              ),
            SwitchListTile(
              secondary: const Icon(Icons.https_outlined),
              title: const Text('HTTPS only'),
              subtitle: const Text('Upgrades plain http links'),
              value: s.httpsOnlySecure,
              onChanged: (v) => prefs((s) => s.httpsOnlySecure = v),
            ),
          ]),
        ];
      case SettingsPage.pages:
        return [
          SettingsGroup(children: [
            SwitchListTile(
              secondary: const Icon(Icons.web_asset_off_outlined),
              title: const Text('Block pop-ups'),
              value: s.blockPopups,
              onChanged: (v) => prefs((s) => s.blockPopups = v),
            ),
            SwitchListTile(
              secondary: const Icon(Icons.refresh_rounded),
              title: const Text('Pull down to refresh'),
              subtitle: const Text('Pull down at the top of a page to reload it'),
              value: s.pullToRefresh,
              onChanged: (v) => prefs((s) => s.pullToRefresh = v),
            ),
            SwitchListTile(
              secondary: const Icon(Icons.javascript_rounded),
              title: const Text('JavaScript'),
              subtitle: const Text('Most sites need it. Applies to new tabs.'),
              value: s.javaScript,
              onChanged: (v) => prefs((s) => s.javaScript = v),
            ),
            SwitchListTile(
              secondary: const Icon(Icons.dark_mode_outlined),
              title: const Text('Darken pages in dark mode'),
              subtitle: const Text('Applies to new tabs'),
              value: s.darkPages,
              onChanged: (v) => prefs((s) => s.darkPages = v),
            ),
            ListTile(
              leading: const Icon(Icons.format_size_rounded),
              title: Text('Text size ${s.textZoom}%'),
              subtitle: Slider(
                value: s.textZoom.toDouble(),
                min: 50,
                max: 200,
                divisions: 15,
                onChanged: (v) => prefs((s) => s.textZoom = v.round()),
              ),
            ),
          ]),
        ];
      case SettingsPage.look:
        return [
          SettingsGroup(children: [
            ListTile(
              leading: const Icon(Icons.palette_outlined),
              title: const Text('Theme'),
              subtitle: Padding(
                padding: const EdgeInsets.only(top: 8),
                child: SegmentedButton<ThemeMode>(
                  segments: const [
                    ButtonSegment(value: ThemeMode.system, label: Text('System')),
                    ButtonSegment(value: ThemeMode.light, label: Text('Light')),
                    ButtonSegment(value: ThemeMode.dark, label: Text('Dark')),
                  ],
                  selected: {s.themeMode},
                  showSelectedIcon: false,
                  onSelectionChanged: (v) => s.update((s) => s.themeMode = v.first),
                ),
              ),
            ),
            ListTile(
              leading: const Icon(Icons.color_lens_outlined),
              title: const Text('Accent colour'),
              subtitle: Padding(
                padding: const EdgeInsets.only(top: 10, bottom: 4),
                child: AccentPicker(
                  selected: s.accent,
                  onPick: (i) => prefs((s) => s.accent = i),
                ),
              ),
            ),
            ListTile(
              leading: const Icon(Icons.search_rounded),
              title: const Text('Search engine'),
              subtitle: Text(UrlUtil.engineName(s.searchEngine)),
              onTap: () => _pickEngine(context),
            ),
            ListTile(
              leading: const Icon(Icons.wallpaper_rounded),
              title: const Text('Home background'),
              subtitle: Text(s.homeBackground == null ? 'Plain' : 'Your photo'),
              onTap: () => showBackgroundSheet(context),
            ),
            SwitchListTile(
              secondary: const Icon(Icons.apps_rounded),
              title: const Text('Site icons on shortcuts'),
              subtitle: const Text('Loads each home shortcut\'s icon from the site, over your chosen network'),
              value: s.siteIcons,
              onChanged: (v) => s.update((s) => s.siteIcons = v),
            ),
            ListTile(
              leading: const Icon(Icons.dashboard_customize_outlined),
              title: const Text('Home widgets'),
              subtitle: const Text('Hold an empty spot on the home screen, or tap its edit button, to move, resize and add widgets'),
              trailing: TextButton(
                onPressed: s.homeLayout.isEmpty ? null : () => s.update((s) => s.homeLayout = ''),
                child: const Text('Reset'),
              ),
            ),
          ]),
        ];
      case SettingsPage.layout:
        return [
          SettingsGroup(title: 'Toolbar', children: [
            if (!tablet)
              SwitchListTile(
                secondary: const Icon(Icons.call_to_action_outlined),
                title: const Text('Bottom navigation bar'),
                subtitle: const Text('Back, Home, New tab, your tabs and the menu sit at the bottom, in thumb reach'),
                value: s.bottomBar,
                onChanged: (v) => s.update((s) => s.bottomBar = v),
              ),
            SwitchListTile(
              secondary: const Icon(Icons.swipe_rounded),
              title: const Text('Swipe the address bar to change tabs'),
              subtitle: const Text('Swipe left or right for the next tab, down to see them all'),
              value: s.swipeTabs,
              onChanged: (v) => s.update((s) => s.swipeTabs = v),
            ),
            ListTile(
              leading: const Icon(Icons.edit_note_rounded),
              title: const Text('Menu'),
              subtitle: const Text('Tap the pencil in the menu to move, hide or rename items'),
              trailing: TextButton(
                onPressed: s.menuOrder.isEmpty && s.menuHidden.isEmpty && s.menuLabels.isEmpty
                    ? null
                    : () {
                        s.update((s) => s
                          ..menuOrder = []
                          ..menuHidden = {}
                          ..menuLabels = {});
                        context.toast('Menu is back to how it started');
                      },
                child: const Text('Reset'),
              ),
            ),
          ]),
          SettingsGroup(title: 'Split panes', children: [
            if (Breakpoints.isTablet(context))
              SwitchListTile(
                secondary: const Icon(Icons.tab_rounded),
                title: const Text('Tab strip above each pane'),
                subtitle: const Text('Chrome-style tabs on tablets. Turn off to use the tab button instead'),
                value: s.tabStrip,
                onChanged: (v) => s.update((s) => s.tabStrip = v),
              ),
            SwitchListTile(
              secondary: const Icon(Icons.vertical_split_outlined),
              title: const Text('Live resize of split panes'),
              subtitle: const Text('Off: show an outline while you drag a divider, then resize when you let go. Smoother with heavy pages'),
              value: s.liveResize,
              onChanged: (v) => s.update((s) => s.liveResize = v),
            ),
          ]),
        ];
      case SettingsPage.speed:
        return [
          SettingsGroup(children: [
            SwitchListTile(
              secondary: const Icon(Icons.bolt_rounded),
              title: const Text('High refresh rate'),
              subtitle: const Text('Use your screen\'s fastest rate, like 90 or 120 Hz. Off saves battery'),
              value: s.highRefresh,
              onChanged: (v) => s.update((s) => s.highRefresh = v),
            ),
            SwitchListTile(
              secondary: const Icon(Icons.speed_rounded),
              title: const Text('Fast page drawing'),
              subtitle: const Text('Smoother scrolling and typing. Turn off if a page looks wrong or video flickers'),
              value: s.fastPages,
              onChanged: (v) => s.update((s) => s.fastPages = v),
            ),
          ]),
        ];
      case SettingsPage.tabs:
        return [
          SettingsGroup(children: [
            SwitchListTile(
              secondary: const Icon(Icons.restore_rounded),
              title: const Text('Reopen normal tabs on start'),
              subtitle: const Text('Secure tabs are never reopened'),
              value: s.restoreTabs,
              onChanged: (v) => s.update((s) => s.restoreTabs = v),
            ),
            SwitchListTile(
              secondary: const Icon(Icons.history_rounded),
              title: const Text('Save history of normal tabs'),
              value: s.history,
              onChanged: (v) => s.update((s) => s.history = v),
            ),
          ]),
        ];
      case SettingsPage.downloads:
        return [
          SettingsGroup(children: [
            SwitchListTile(
              secondary: const Icon(Icons.download_done_rounded),
              title: const Text('Save downloads to your phone'),
              subtitle: const Text('Also puts them in Download/secur-ify, where your gallery and file apps see them'),
              value: s.saveToPhone,
              onChanged: (v) => prefs((s) => s.saveToPhone = v),
            ),
          ]),
        ];
      case SettingsPage.diagnostics:
        return const [];
    }
  }

  Future<void> _pickDns(BuildContext context, void Function(void Function(Settings)) network) async {
    final s = Scope.of(context).settings;
    final key = await showDialog<String>(
      context: context,
      builder: (d) => SimpleDialog(
        title: const Text('Encrypted DNS'),
        children: [
          for (final e in DnsProviders.all.entries)
            SimpleDialogOption(
              onPressed: () => Navigator.pop(d, e.key),
              child: Row(
                children: [
                  Icon(e.key == s.dns ? Icons.radio_button_checked : Icons.radio_button_unchecked, size: 20),
                  const SizedBox(width: 12),
                  Expanded(child: Text(e.value.$1)),
                ],
              ),
            ),
        ],
      ),
    );
    if (key == null || !context.mounted) return;
    if (key == 'custom') {
      final url = await _ask(context, 'DNS over HTTPS address', s.dnsCustom, 'https://example.com/dns-query');
      if (url == null) return;
      network((s) {
        s.dns = 'custom';
        s.dnsCustom = url;
      });
    } else {
      network((s) => s.dns = key);
    }
  }

  Future<void> _pickPlace(BuildContext context, void Function(void Function(Settings)) prefs) async {
    final picked = await showDialog<(String, double, double)>(
      context: context,
      builder: (d) => SimpleDialog(
        title: const Text('Pretend to be in'),
        children: [
          for (final p in Places.all)
            SimpleDialogOption(onPressed: () => Navigator.pop(d, p), child: Text(p.$1)),
          SimpleDialogOption(
            onPressed: () => Navigator.pop(d, ('Custom', double.nan, double.nan)),
            child: const Text('Custom coordinates'),
          ),
        ],
      ),
    );
    if (picked == null || !context.mounted) return;
    if (picked.$2.isNaN) {
      final text = await _ask(context, 'Latitude, longitude', '', '3.139, 101.687');
      final parts = text?.split(',').map((e) => double.tryParse(e.trim())).toList();
      if (parts == null || parts.length != 2 || parts.contains(null)) return;
      final lat = parts[0]!;
      final lon = parts[1]!;
      if (lat.abs() > 90 || lon.abs() > 180) return;
      prefs((s) {
        s.locationName = 'Custom';
        s.latitude = lat;
        s.longitude = lon;
      });
      return;
    }
    prefs((s) {
      s.locationName = picked.$1;
      s.latitude = picked.$2;
      s.longitude = picked.$3;
    });
  }

  Future<void> _pickEngine(BuildContext context) async {
    final s = Scope.of(context).settings;
    final key = await showDialog<String>(
      context: context,
      builder: (d) => SimpleDialog(
        title: const Text('Search engine'),
        children: [
          for (final e in SearchEngines.all.entries)
            SimpleDialogOption(
              onPressed: () => Navigator.pop(d, e.key),
              child: Row(
                children: [
                  Icon(e.key == s.searchEngine ? Icons.radio_button_checked : Icons.radio_button_unchecked, size: 20),
                  const SizedBox(width: 12),
                  Text(e.value.$1),
                ],
              ),
            ),
        ],
      ),
    );
    if (key != null) s.update((s) => s.searchEngine = key);
  }
}

Future<String?> _ask(BuildContext context, String title, String initial, String hint) {
  final text = TextEditingController(text: initial);
  return showDialog<String>(
    context: context,
    builder: (d) => AlertDialog(
      title: Text(title),
      content: TextField(
        controller: text,
        autofocus: true,
        decoration: InputDecoration(hintText: hint),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.pop(d), child: const Text('Cancel')),
        FilledButton(onPressed: () => Navigator.pop(d, text.text.trim()), child: const Text('Save')),
      ],
    ),
  ).whenComplete(text.dispose);
}

class _ProxyForm extends StatefulWidget {
  const _ProxyForm({required this.onSave});

  final void Function(void Function(Settings)) onSave;

  @override
  State<_ProxyForm> createState() => _ProxyFormState();
}

class _ProxyFormState extends State<_ProxyForm> {
  final _host = TextEditingController();
  final _port = TextEditingController();
  final _user = TextEditingController();
  final _pass = TextEditingController();
  bool _loaded = false;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_loaded) return;
    _loaded = true;
    final s = Scope.of(context).settings;
    _host.text = s.proxyHost;
    _port.text = s.proxyPort == 0 ? '' : '${s.proxyPort}';
    _user.text = s.proxyUser;
    _pass.text = s.proxyPass;
  }

  @override
  void dispose() {
    for (final c in [_host, _port, _user, _pass]) {
      c.dispose();
    }
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(20, 4, 20, 8),
      child: Column(
        children: [
          Row(
            children: [
              Expanded(
                flex: 3,
                child: TextField(
                  controller: _host,
                  decoration: const InputDecoration(labelText: 'Host', hintText: '127.0.0.1'),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: TextField(
                  controller: _port,
                  keyboardType: TextInputType.number,
                  decoration: const InputDecoration(labelText: 'Port', hintText: '9050'),
                ),
              ),
            ],
          ),
          Row(
            children: [
              Expanded(
                child: TextField(
                  controller: _user,
                  decoration: const InputDecoration(labelText: 'User (optional)'),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: TextField(
                  controller: _pass,
                  obscureText: true,
                  decoration: const InputDecoration(labelText: 'Password (optional)'),
                ),
              ),
            ],
          ),
          const SizedBox(height: 10),
          Align(
            alignment: Alignment.centerRight,
            child: FilledButton(
              onPressed: () {
                widget.onSave((s) {
                  s.proxyHost = _host.text.trim();
                  s.proxyPort = int.tryParse(_port.text.trim()) ?? 0;
                  s.proxyUser = _user.text;
                  s.proxyPass = _pass.text;
                });
                FocusScope.of(context).unfocus();
                context.toast('Proxy saved');
              },
              child: const Text('Save proxy'),
            ),
          ),
        ],
      ),
    );
  }
}

class _BlocklistTile extends StatefulWidget {
  @override
  State<_BlocklistTile> createState() => _BlocklistTileState();
}

class _BlocklistTileState extends State<_BlocklistTile> {
  bool _busy = false;

  Future<void> _update() async {
    final scope = Scope.of(context);
    final url = await _ask(context, 'Tracker list address', scope.settings.blocklistUrl,
        'A hosts file or an adblock domain list');
    if (url == null || url.isEmpty || !mounted) return;
    scope.settings.update((s) => s.blocklistUrl = url);
    setState(() => _busy = true);
    try {
      final count = await scope.browser.native.call<int>('blocklistUpdate', {'url': url});
      if (mounted) context.toast('Tracker list updated: ${count ?? 0} sites');
    } catch (e) {
      if (mounted) context.toast('Could not download the list');
    }
    if (mounted) setState(() => _busy = false);
  }

  @override
  Widget build(BuildContext context) {
    return ListTile(
      leading: const SizedBox(width: 24),
      title: const Text('Download a bigger tracker list'),
      subtitle: const Text('For example the StevenBlack hosts list (free). Kept on your phone.'),
      trailing: _busy
          ? const SizedBox(width: 22, height: 22, child: CircularProgressIndicator(strokeWidth: 2))
          : IconButton(
              tooltip: 'Remove downloaded list',
              icon: const Icon(Icons.delete_outline),
              onPressed: () async {
                await Scope.of(context).browser.native.call<void>('blocklistClear');
                if (context.mounted) context.toast('Using the built-in list only');
              },
            ),
      onTap: _busy ? null : _update,
    );
  }
}

/// Round swatches, one per accent. The app recolours as soon as one is picked.
class AccentPicker extends StatelessWidget {
  const AccentPicker({super.key, required this.selected, required this.onPick});

  final int selected;
  final ValueChanged<int> onPick;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    return Wrap(
      spacing: 12,
      runSpacing: 12,
      children: [
        for (final (i, a) in AppTheme.accents.indexed)
          Tooltip(
            message: a.name,
            child: GestureDetector(
              onTap: () {
                HapticFeedback.selectionClick();
                onPick(i);
              },
              child: AnimatedContainer(
                duration: const Duration(milliseconds: 200),
                curve: Curves.easeOut,
                width: 42,
                height: 42,
                padding: const EdgeInsets.all(3),
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  border: Border.all(color: i == selected ? c.onSurface : Colors.transparent, width: 2),
                ),
                child: DecoratedBox(
                  decoration: BoxDecoration(shape: BoxShape.circle, gradient: AppTheme.gradientOf(a)),
                  child: i == selected ? const Icon(Icons.check_rounded, color: Colors.white, size: 20) : null,
                ),
              ),
            ),
          ),
      ],
    );
  }
}
