import 'dart:ui' show FontFeature;

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../browser/tab.dart';
import '../core/scope.dart';
import '../core/theme.dart';
import '../core/url.dart';
import 'actions.dart';
import 'widgets.dart';

/// The site sheet: a picture of how this tab reaches the site (you, the
/// address sites see, the site's server, each with its country), then the
/// tab's privacy controls.
class SiteSheet extends StatefulWidget {
  const SiteSheet({super.key, required this.tab, required this.outer});

  final BrowserTab tab;

  /// The screen that opened the sheet; actions run there after it closes.
  final BuildContext outer;

  @override
  State<SiteSheet> createState() => _SiteSheetState();
}

class _SiteSheetState extends State<SiteSheet> {
  Map<String, dynamic>? _info;
  bool _loading = true;

  BrowserTab get tab => widget.tab;
  bool get _hasPage => tab.created && !tab.showHome && tab.url.startsWith('http');

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _lookUp());
  }

  Future<void> _lookUp() async {
    if (!mounted) return;
    setState(() => _loading = true);
    final browser = Scope.of(context).browser;
    final res = await browser.native.call<Map<Object?, Object?>>('connectionInfo', {
      'id': tab.id,
      'url': _hasPage ? tab.url : '',
    });
    if (!mounted) return;
    setState(() {
      _loading = false;
      _info = res == null ? null : _plain(res);
    });
  }

  static Map<String, dynamic> _plain(Map<Object?, Object?> m) => {
        for (final e in m.entries)
          '${e.key}': e.value is Map ? _plain(e.value! as Map<Object?, Object?>) : e.value,
      };

  @override
  Widget build(BuildContext context) {
    final scope = Scope.of(context);
    final browser = scope.browser;
    final s = scope.settings;
    final https = UrlUtil.isHttps(tab.url);
    final host = UrlUtil.host(tab.url);
    final text = Theme.of(context).textTheme;

    return SafeArea(
      child: ConstrainedBox(
        constraints: BoxConstraints(maxHeight: MediaQuery.sizeOf(context).height * 0.9),
        child: SingleChildScrollView(
          padding: const EdgeInsets.only(bottom: 12),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              ListTile(
                leading: tab.showHome
                    ? BrandMark(size: 36, secure: tab.secure)
                    : SiteIcon(url: tab.url, bytes: tab.favicon, title: tab.title, size: 36),
                title: Text(tab.showHome ? tab.label : host, maxLines: 1, overflow: TextOverflow.ellipsis),
                subtitle: Row(
                  children: [
                    if (tab.secure) ...[
                      const Icon(Icons.shield_rounded, size: 14, color: AppTheme.teal),
                      const SizedBox(width: 4),
                    ],
                    Text(tab.secure ? 'Secure tab' : 'Normal tab'),
                    if (_hasPage) ...[
                      const Text('  ·  '),
                      Text('${tab.blocked} trackers blocked'),
                    ],
                  ],
                ),
              ),
              Padding(
                padding: const EdgeInsets.fromLTRB(16, 4, 16, 8),
                child: _RouteCard(
                  info: _info,
                  loading: _loading,
                  onRefresh: _lookUp,
                  mode: s.networkMode,
                  torReady: browser.torReady,
                  torProgress: browser.torProgress,
                  dnsName: s.dohUrl.isEmpty ? null : (DnsProviders.all[s.dns]?.$1.split('(').first.trim() ?? 'encrypted DNS'),
                  secureTab: tab.secure,
                  hasPage: _hasPage,
                  https: https,
                  host: host,
                  siteIcon: _hasPage
                      ? SiteIcon(url: tab.url, bytes: tab.favicon, title: tab.title, size: 22)
                      : null,
                ),
              ),
              SwitchListTile(
                secondary: const Icon(Icons.shield_outlined),
                title: const Text('Secure mode'),
                subtitle: const Text('Own storage, fingerprint noise, no WebRTC, fake location'),
                value: tab.secure,
                onChanged: (_) {
                  Navigator.pop(context);
                  toggleSecure(widget.outer, tab);
                },
              ),
              if (_hasPage)
                ListTile(
                  leading: Icon(tab.secure ? Icons.cleaning_services_rounded : Icons.delete_sweep_outlined),
                  title: Text(tab.secure ? 'New identity' : 'Clear this site\'s data'),
                  subtitle: Text(tab.secure
                      ? 'Wipes everything in this tab and reloads as someone new'
                      : 'Cookies, storage and cache for $host'),
                  onTap: () {
                    Navigator.pop(context);
                    final outer = widget.outer;
                    tab.secure ? resetTab(outer, tab) : clearSite(outer, tab);
                  },
                ),
              Padding(
                padding: const EdgeInsets.fromLTRB(20, 4, 20, 0),
                child: Text(
                  'Places come from ipwho.is, asked the same way this page loads, only when you open this sheet.',
                  style: text.bodySmall?.copyWith(color: context.colors.onSurfaceVariant),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// You -> the address sites see -> the site's server, drawn top to bottom.
class _RouteCard extends StatelessWidget {
  const _RouteCard({
    required this.info,
    required this.loading,
    required this.onRefresh,
    required this.mode,
    required this.torReady,
    required this.torProgress,
    required this.dnsName,
    required this.secureTab,
    required this.hasPage,
    required this.https,
    required this.host,
    required this.siteIcon,
  });

  final Map<String, dynamic>? info;
  final bool loading;
  final VoidCallback onRefresh;
  final String mode;
  final bool torReady;
  final int torProgress;
  final String? dnsName;
  final bool secureTab;
  final bool hasPage;
  final bool https;
  final String host;
  final Widget? siteIcon;

  @override
  Widget build(BuildContext context) {
    final tor = mode == 'tor';
    final perTab = info?['perTab'] == true;
    final routeColor = tor ? AppTheme.teal : AppTheme.blue;
    final routeLabel = switch (mode) {
      'tor' when !torReady => 'Tor connecting ($torProgress%)',
      'tor' => perTab ? 'Tor · own circuit for this tab' : 'Tor · own circuit for this site',
      'socks' => 'Your SOCKS5 proxy',
      'http' => 'Your HTTP proxy',
      _ => dnsName == null ? 'Direct · phone DNS' : 'Direct · $dnsName',
    };
    final you = info?['you'] as Map<String, dynamic>?;
    final site = info?['site'] as Map<String, dynamic>?;

    return Container(
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(20),
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: [
            routeColor.withValues(alpha: context.isDark ? 0.16 : 0.10),
            context.colors.surfaceContainerHigh,
          ],
        ),
        border: Border.all(color: routeColor.withValues(alpha: 0.35)),
      ),
      padding: const EdgeInsets.fromLTRB(14, 10, 6, 14),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              Icon(Icons.hub_rounded, size: 18, color: routeColor),
              const SizedBox(width: 8),
              Text('Connection', style: Theme.of(context).textTheme.titleSmall),
              const Spacer(),
              IconButton(
                tooltip: 'Look up again',
                onPressed: loading ? null : onRefresh,
                icon: loading
                    ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2))
                    : const Icon(Icons.refresh_rounded, size: 20),
              ),
            ],
          ),
          _Node(
            badge: Icon(Icons.tablet_android_rounded, color: context.colors.onSurface),
            title: 'This device',
            lines: [secureTab ? 'Secure tab' : 'Normal tab'],
          ),
          _Link(color: routeColor, label: routeLabel, icon: tor ? Icons.alt_route_rounded : Icons.bolt_rounded),
          _place(
            context,
            data: you,
            title: 'Sites see you as',
            fallbackBadge: Icon(Icons.public_rounded, color: routeColor),
          ),
          if (hasPage) ...[
            _Link(
              color: https ? AppTheme.teal : Colors.orange,
              label: https ? 'Encrypted (HTTPS)' : 'Not encrypted',
              icon: https ? Icons.lock_rounded : Icons.lock_open_rounded,
            ),
            _place(
              context,
              data: site,
              title: host,
              fallbackBadge: siteIcon ?? const Icon(Icons.dns_rounded),
              server: true,
            ),
          ],
        ],
      ),
    );
  }

  Widget _place(
    BuildContext context, {
    required Map<String, dynamic>? data,
    required String title,
    required Widget fallbackBadge,
    bool server = false,
  }) {
    if (data == null) {
      return _Node(
        badge: fallbackBadge,
        title: title,
        lines: [loading ? 'Looking up…' : 'Not available'],
        faded: true,
      );
    }
    final error = data['error'] as String?;
    if (error != null) {
      return _Node(badge: fallbackBadge, title: title, lines: [error], faded: true);
    }
    final ip = (data['ip'] as String?) ?? '';
    final code = (data['code'] as String?) ?? '';
    final country = (data['country'] as String?)?.trim();
    final city = (data['city'] as String?)?.trim();
    final isp = (data['isp'] as String?)?.trim();
    final where = [
      if (city != null && city.isNotEmpty) city,
      if (country != null && country.isNotEmpty) country else if (code.isNotEmpty) code,
    ].join(', ');
    return _Node(
      badge: code.length == 2
          ? Text(_flag(code), style: const TextStyle(fontSize: 26))
          : fallbackBadge,
      title: title,
      ip: ip,
      lines: [
        if (where.isNotEmpty) where,
        if (isp != null && isp.isNotEmpty) server ? 'Hosted by $isp' : isp,
      ],
    );
  }

  static String _flag(String code) => String.fromCharCodes(
        code.toUpperCase().codeUnits.map((c) => 0x1F1E6 + c - 0x41),
      );
}

class _Node extends StatelessWidget {
  const _Node({required this.badge, required this.title, this.ip, this.lines = const [], this.faded = false});

  final Widget badge;
  final String title;
  final String? ip;
  final List<String> lines;
  final bool faded;

  @override
  Widget build(BuildContext context) {
    final muted = context.colors.onSurfaceVariant;
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Container(
          width: 44,
          height: 44,
          alignment: Alignment.center,
          decoration: BoxDecoration(
            shape: BoxShape.circle,
            color: context.colors.surface,
            border: Border.all(color: context.colors.outlineVariant),
          ),
          child: badge,
        ),
        const SizedBox(width: 12),
        Expanded(
          child: Padding(
            padding: const EdgeInsets.only(top: 2, right: 8),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(title,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(fontSize: 12.5, color: muted, fontWeight: FontWeight.w500)),
                if (ip != null && ip!.isNotEmpty)
                  GestureDetector(
                    onLongPress: () {
                      Clipboard.setData(ClipboardData(text: ip!));
                      context.toast('Copied $ip');
                    },
                    child: Text(
                      ip!,
                      style: const TextStyle(
                        fontSize: 18,
                        fontWeight: FontWeight.w700,
                        fontFeatures: [FontFeature.tabularFigures()],
                        letterSpacing: 0.2,
                      ),
                    ),
                  ),
                for (final l in lines)
                  Text(
                    l,
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(fontSize: 13, color: faded ? muted : context.colors.onSurface),
                  ),
              ],
            ),
          ),
        ),
      ],
    );
  }
}

/// The line between two places, with what the hop is.
class _Link extends StatelessWidget {
  const _Link({required this.color, required this.label, required this.icon});

  final Color color;
  final String label;
  final IconData icon;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      height: 40,
      child: Row(
        children: [
          SizedBox(
            width: 44,
            child: Center(
              child: Container(
                width: 3,
                decoration: BoxDecoration(
                  borderRadius: BorderRadius.circular(2),
                  gradient: LinearGradient(
                    begin: Alignment.topCenter,
                    end: Alignment.bottomCenter,
                    colors: [color.withValues(alpha: 0.25), color, color.withValues(alpha: 0.25)],
                  ),
                ),
              ),
            ),
          ),
          const SizedBox(width: 12),
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
            decoration: BoxDecoration(
              color: color.withValues(alpha: 0.14),
              borderRadius: BorderRadius.circular(20),
            ),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                Icon(icon, size: 14, color: color),
                const SizedBox(width: 6),
                Text(label, style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: color)),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
