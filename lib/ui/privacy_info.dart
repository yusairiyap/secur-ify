import 'package:material_ui/material_ui.dart';

import '../core/theme.dart';

/// Plain words on what each protection does, and where it stops.
class PrivacyInfoScreen extends StatelessWidget {
  const PrivacyInfoScreen({super.key});

  static const _items = <(IconData, String, String, String)>[
    (
      Icons.inventory_2_outlined,
      'Own storage per secure tab',
      'Each secure tab has its own cookies, local storage, cache, service workers and saved site permissions. '
          'Sites in it can\'t see anything from your other tabs. The broom wipes it and starts fresh.',
      'Needs a recent Android System WebView (it supports separate profiles). On an older WebView, secure tabs '
          'share storage and the broom wipes everything instead. The empty profile folder is removed the next time the app starts.',
    ),
    (
      Icons.fingerprint_rounded,
      'Fingerprint noise',
      'Like Brave: canvas, WebGL and audio readings get tiny random changes that differ per site and per identity. '
          'The phone model is hidden, and the graphics card, CPU cores, memory, battery and media devices are hidden or made generic.',
      'Pages can still measure screen size, fonts and timing. Background workers and OffscreenCanvas aren\'t covered. '
          'Your time zone is your real one.',
    ),
    (
      Icons.alt_route_rounded,
      'Tor (changing IP)',
      'All traffic goes through Tor, which is built in. Each site gets its own circuit, so sites see different IPs '
          'and can\'t link you by IP. The broom, the "New IPs" button and the timer give new ones. Site names are looked up inside Tor.',
      'It\'s for the whole app, not per tab (Android only allows one proxy for all web pages). Slower, and some sites block Tor '
          'or show captchas. This is not the Tor Browser: your browser itself looks different from Tor Browser users.',
    ),
    (
      Icons.dns_outlined,
      'Encrypted DNS',
      'In Direct mode, site names are looked up over HTTPS with the provider you pick, so your network can\'t see or change them.',
      'Your network still sees which IP addresses you connect to and, usually, the site name during the encrypted handshake. '
          'The DNS provider\'s own name is looked up once with your phone\'s DNS. If a VPN or ad blocker blocks the provider, pages fall back to your phone\'s DNS and you\'re told.',
    ),
    (
      Icons.vpn_lock_outlined,
      'Your own proxy or VPN',
      'SOCKS5 or HTTP proxy mode sends everything through a proxy you run or pay for. A free option is Orbot in proxy mode.',
      'secur-ify doesn\'t include a VPN service. For WireGuard, use your provider\'s app; secur-ify then goes through it like every other app.',
    ),
    (
      Icons.block_rounded,
      'Tracker blocking',
      'Blocks well-known trackers, ads and fingerprinting scripts, and you can download a bigger free list (for example StevenBlack hosts).',
      'It works by site name, so trackers served from the site\'s own domain still load.',
    ),
    (
      Icons.videocam_off_outlined,
      'WebRTC off',
      'Removes WebRTC in secure tabs so it can\'t reveal your real IP behind Tor or a proxy.',
      'Video calls in the browser don\'t work in secure tabs while it\'s on.',
    ),
    (
      Icons.place_outlined,
      'Fake location',
      'In secure tabs, sites that ask for your location get the city you picked, with a little random drift. Your real location is never shared there.',
      'Your IP address can still hint where you are, unless you use Tor or a proxy.',
    ),
    (
      Icons.link_off_rounded,
      'Clean links and headers',
      'Removes utm_ and click-id tracking from links, sends Global Privacy Control and Do Not Track, hides which app you\'re using, '
          'and blocks third-party cookies.',
      'Sites can ignore Global Privacy Control and Do Not Track.',
    ),
  ];

  @override
  Widget build(BuildContext context) {
    final text = Theme.of(context).textTheme;
    return Scaffold(
      appBar: AppBar(title: const Text('How secur-ify protects you')),
      body: ListView.separated(
        padding: const EdgeInsets.fromLTRB(16, 8, 16, 32),
        itemCount: _items.length,
        separatorBuilder: (_, _) => const SizedBox(height: 12),
        itemBuilder: (context, i) {
          final (icon, title, does, limits) = _items[i];
          return Card(
            elevation: 0,
            color: context.colors.surfaceContainerHighest.withValues(alpha: 0.5),
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      Icon(icon, color: context.colors.primary),
                      const SizedBox(width: 10),
                      Expanded(child: Text(title, style: text.titleMedium)),
                    ],
                  ),
                  const SizedBox(height: 10),
                  _Line(icon: Icons.check_circle_outline_rounded, color: AppTheme.secondary, text: does),
                  const SizedBox(height: 8),
                  _Line(icon: Icons.info_outline_rounded, color: Colors.orange, text: limits),
                ],
              ),
            ),
          );
        },
      ),
    );
  }
}

class _Line extends StatelessWidget {
  const _Line({required this.icon, required this.color, required this.text});

  final IconData icon;
  final Color color;
  final String text;

  @override
  Widget build(BuildContext context) => Row(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      Icon(icon, size: 18, color: color),
      const SizedBox(width: 8),
      Expanded(child: Text(text, style: const TextStyle(height: 1.35))),
    ],
  );
}
