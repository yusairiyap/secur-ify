import 'package:material_ui/material_ui.dart';

import '../core/scope.dart';
import '../core/theme.dart';
import '../core/url.dart';
import '../data/settings.dart';
import 'home_page.dart';
import 'privacy_info.dart';
import 'widgets.dart';

class SettingsScreen extends StatelessWidget {
  const SettingsScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final scope = Scope.of(context);
    final s = scope.settings;
    final browser = scope.browser;

    void prefs(void Function(Settings s) change) {
      s.update(change);
      browser.applyPrefs();
    }

    void network(void Function(Settings s) change) {
      s.update(change);
      browser.applyNetwork();
    }

    return Scaffold(
      appBar: AppBar(title: const Text('Settings')),
      body: ListenableBuilder(
        listenable: Listenable.merge([s, browser]),
        builder: (context, _) => ListView(
          padding: const EdgeInsets.only(bottom: 32),
          children: [
            Card(
              margin: const EdgeInsets.fromLTRB(16, 8, 16, 0),
              color: context.colors.primaryContainer,
              child: ListTile(
                leading: const Icon(Icons.info_outline_rounded),
                title: const Text('What each protection does and can\'t do'),
                trailing: const Icon(Icons.chevron_right_rounded),
                onTap: () => Navigator.push(
                  context,
                  MaterialPageRoute<void>(builder: (_) => const PrivacyInfoScreen()),
                ),
              ),
            ),

            // ---------------------------------------------------------------
            const SectionTitle('Network (whole app)'),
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
                  color: browser.torReady ? AppTheme.teal : null,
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
            SwitchListTile(
              secondary: const Icon(Icons.block_rounded),
              title: const Text('Block trackers and ads'),
              subtitle: const Text('Built-in list of common trackers, plus the list below'),
              value: s.blockTrackers,
              onChanged: (v) => network((s) => s.blockTrackers = v),
            ),
            _BlocklistTile(),

            // ---------------------------------------------------------------
            const SectionTitle('Secure tabs'),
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
              subtitle: const Text('Upgrades plain http links in secure tabs'),
              value: s.httpsOnlySecure,
              onChanged: (v) => prefs((s) => s.httpsOnlySecure = v),
            ),
            SwitchListTile(
              secondary: const Icon(Icons.fingerprint_rounded),
              title: const Text('Fingerprint noise in normal tabs too'),
              subtitle: const Text('Secure tabs always have it'),
              value: s.fingerprintAllTabs,
              onChanged: (v) => prefs((s) => s.fingerprintAllTabs = v),
            ),
            SwitchListTile(
              secondary: const Icon(Icons.shield_outlined),
              title: const Text('New tabs start in secure mode'),
              value: s.newTabsSecure,
              onChanged: (v) => s.update((s) => s.newTabsSecure = v),
            ),

            // ---------------------------------------------------------------
            const SectionTitle('Pages'),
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
              secondary: const Icon(Icons.web_asset_off_outlined),
              title: const Text('Block pop-ups'),
              value: s.blockPopups,
              onChanged: (v) => prefs((s) => s.blockPopups = v),
            ),
            SwitchListTile(
              secondary: const Icon(Icons.download_done_rounded),
              title: const Text('Save downloads to your phone'),
              subtitle: const Text('Also puts them in Download/secur-ify, where your gallery and file apps see them'),
              value: s.saveToPhone,
              onChanged: (v) => prefs((s) => s.saveToPhone = v),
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

            // ---------------------------------------------------------------
            const SectionTitle('Look and start'),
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
            SwitchListTile(
              secondary: const Icon(Icons.speed_rounded),
              title: const Text('Fast page drawing'),
              subtitle: const Text('Smoother scrolling and typing. Turn off if a page looks wrong or video flickers'),
              value: s.fastPages,
              onChanged: (v) => s.update((s) => s.fastPages = v),
            ),
            SwitchListTile(
              secondary: const Icon(Icons.bolt_rounded),
              title: const Text('High refresh rate'),
              subtitle: const Text('Use your screen\'s fastest rate, like 90 or 120 Hz. Off saves battery'),
              value: s.highRefresh,
              onChanged: (v) => s.update((s) => s.highRefresh = v),
            ),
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
            const SizedBox(height: 12),
            Center(
              child: Text(
                'secur-ify 1.0',
                style: Theme.of(context).textTheme.labelSmall,
              ),
            ),
          ],
        ),
      ),
    );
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
