import 'dart:io';

import 'package:image_picker/image_picker.dart';
import 'package:material_ui/material_ui.dart';
import 'package:path_provider/path_provider.dart';

import '../browser/tab.dart';
import '../core/scope.dart';
import '../core/theme.dart';
import '../data/library.dart';
import 'actions.dart';
import 'widgets.dart';

/// The new-tab screen: your background photo, a search pill and shortcuts.
class HomePage extends StatelessWidget {
  const HomePage({super.key, required this.tab, required this.paneId});

  final BrowserTab tab;
  final String paneId;

  String _greeting() {
    final h = DateTime.now().hour;
    if (h < 5) return 'Good night';
    if (h < 12) return 'Good morning';
    if (h < 18) return 'Good afternoon';
    return 'Good evening';
  }

  @override
  Widget build(BuildContext context) {
    final scope = Scope.of(context);
    final settings = scope.settings;
    return ListenableBuilder(
      listenable: Listenable.merge([settings, scope.library, scope.browser]),
      builder: (context, _) {
        final photo = settings.homeBackground;
        final hasPhoto = photo != null && File(photo).existsSync();
        final onBg = hasPhoto || tab.secure ? Colors.white : context.colors.onSurface;
        return LayoutBuilder(
          builder: (context, constraints) {
            final compact = constraints.maxHeight < 420 || constraints.maxWidth < 300;
            return Stack(
              fit: StackFit.expand,
              children: [
                _Background(photo: hasPhoto ? photo : null, secure: tab.secure, dim: settings.homeDim),
                SingleChildScrollView(
                  padding: EdgeInsets.symmetric(
                    horizontal: 20,
                    vertical: compact ? 16 : constraints.maxHeight * 0.12,
                  ),
                  child: Center(
                    child: ConstrainedBox(
                      constraints: const BoxConstraints(maxWidth: 560),
                      child: Column(
                        children: [
                          if (!compact) ...[
                            BrandMark(size: 56, secure: tab.secure),
                            const SizedBox(height: 14),
                          ],
                          Text(
                            tab.secure ? 'Secure tab' : _greeting(),
                            style: Theme.of(context).textTheme.headlineSmall?.copyWith(
                              color: onBg,
                              fontWeight: FontWeight.w700,
                              shadows: hasPhoto ? const [Shadow(blurRadius: 12, color: Colors.black45)] : null,
                            ),
                          ),
                          const SizedBox(height: 18),
                          _SearchPill(tab: tab),
                          if (tab.secure) ...[
                            const SizedBox(height: 16),
                            _SecureCard(onBg: onBg),
                          ],
                          const SizedBox(height: 24),
                          _Shortcuts(tab: tab, onBg: onBg, shadow: hasPhoto),
                        ],
                      ),
                    ),
                  ),
                ),
                Positioned(
                  right: 12,
                  bottom: 12,
                  child: IconButton.filledTonal(
                    tooltip: 'Change background',
                    onPressed: () => showBackgroundSheet(context),
                    icon: const Icon(Icons.wallpaper_rounded),
                  ),
                ),
              ],
            );
          },
        );
      },
    );
  }
}

class _Background extends StatelessWidget {
  const _Background({required this.photo, required this.secure, required this.dim});

  final String? photo;
  final bool secure;
  final double dim;

  @override
  Widget build(BuildContext context) {
    final path = photo;
    if (path != null) {
      final width = (MediaQuery.sizeOf(context).width * MediaQuery.devicePixelRatioOf(context)).round();
      return Stack(
        fit: StackFit.expand,
        children: [
          Image.file(File(path), fit: BoxFit.cover, cacheWidth: width, gaplessPlayback: true),
          ColoredBox(color: (secure ? AppTheme.indigo : Colors.black).withValues(alpha: secure ? dim + 0.25 : dim)),
        ],
      );
    }
    if (secure) {
      return const DecoratedBox(
        decoration: BoxDecoration(
          gradient: LinearGradient(
            colors: [Color(0xFF1E2063), Color(0xFF1F5C7A), Color(0xFF13806F)],
            begin: Alignment.topLeft,
            end: Alignment.bottomRight,
          ),
        ),
      );
    }
    final dark = context.isDark;
    return DecoratedBox(
      decoration: BoxDecoration(
        gradient: LinearGradient(
          colors: dark
              ? const [Color(0xFF151A2B), Color(0xFF101418), Color(0xFF0F2522)]
              : const [Color(0xFFE8EEFF), Color(0xFFF6F7FB), Color(0xFFE3F7F2)],
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
        ),
      ),
    );
  }
}

class _SearchPill extends StatelessWidget {
  const _SearchPill({required this.tab});

  final BrowserTab tab;

  @override
  Widget build(BuildContext context) {
    final dark = context.isDark;
    return Material(
      color: dark ? const Color(0xFF232733) : Colors.white,
      elevation: 6,
      shadowColor: Colors.black26,
      borderRadius: BorderRadius.circular(28),
      child: InkWell(
        borderRadius: BorderRadius.circular(28),
        onTap: () => openOmnibox(context, tab),
        child: SizedBox(
          height: 56,
          child: Row(
            children: [
              const SizedBox(width: 20),
              Icon(Icons.search_rounded, color: context.colors.primary),
              const SizedBox(width: 12),
              Expanded(
                child: Text(
                  tab.secure ? 'Search without a trace' : 'Search or type a web address',
                  style: TextStyle(color: context.colors.onSurfaceVariant, fontSize: 16),
                  overflow: TextOverflow.ellipsis,
                ),
              ),
              const SizedBox(width: 20),
            ],
          ),
        ),
      ),
    );
  }
}

class _SecureCard extends StatelessWidget {
  const _SecureCard({required this.onBg});

  final Color onBg;

  @override
  Widget build(BuildContext context) {
    final scope = Scope.of(context);
    final s = scope.settings;
    final browser = scope.browser;
    final network = switch (s.networkMode) {
      'tor' => browser.torReady ? 'Tor: new IP per site' : 'Tor: connecting ${browser.torProgress}%',
      'socks' || 'http' => 'Your proxy',
      _ => s.dohUrl.isEmpty ? 'Phone DNS' : 'Encrypted DNS',
    };
    final chips = <(IconData, String)>[
      (Icons.inventory_2_outlined, 'Own storage'),
      (Icons.fingerprint_rounded, 'Fingerprint noise'),
      if (s.blockWebRtcSecure) (Icons.videocam_off_outlined, 'WebRTC off'),
      if (s.spoofLocationSecure) (Icons.place_outlined, 'Location: ${s.locationName}'),
      (Icons.public_rounded, network),
    ];
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: Colors.white.withValues(alpha: 0.12),
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: Colors.white.withValues(alpha: 0.18)),
      ),
      child: Column(
        children: [
          Text(
            'Nothing from this tab is kept. Tap the broom to wipe it and get a new identity.',
            textAlign: TextAlign.center,
            style: TextStyle(color: onBg.withValues(alpha: 0.9), height: 1.35),
          ),
          const SizedBox(height: 10),
          Wrap(
            alignment: WrapAlignment.center,
            spacing: 6,
            runSpacing: 6,
            children: [
              for (final (icon, label) in chips)
                Container(
                  padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                  decoration: BoxDecoration(
                    color: Colors.white.withValues(alpha: 0.14),
                    borderRadius: BorderRadius.circular(14),
                  ),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Icon(icon, size: 14, color: Colors.white),
                      const SizedBox(width: 5),
                      Text(label, style: const TextStyle(color: Colors.white, fontSize: 12)),
                    ],
                  ),
                ),
            ],
          ),
        ],
      ),
    );
  }
}

class _Shortcuts extends StatelessWidget {
  const _Shortcuts({required this.tab, required this.onBg, required this.shadow});

  final BrowserTab tab;
  final Color onBg;
  final bool shadow;

  @override
  Widget build(BuildContext context) {
    final scope = Scope.of(context);
    final links = scope.library.shortcuts;
    return Wrap(
      alignment: WrapAlignment.center,
      spacing: 8,
      runSpacing: 12,
      children: [
        for (final link in links)
          _Shortcut(
            link: link,
            onBg: onBg,
            shadow: shadow,
            onTap: () => scope.browser.navigate(tab, link.url),
            onLongPress: () => _remove(context, link),
          ),
      ],
    );
  }

  Future<void> _remove(BuildContext context, SiteLink link) async {
    final library = Scope.of(context).library;
    final ok = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text('Remove ${link.title}?'),
        content: const Text('It goes off your home screen. You can add it back from the page menu.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Keep')),
          FilledButton(onPressed: () => Navigator.pop(context, true), child: const Text('Remove')),
        ],
      ),
    );
    if (ok == true) library.removeShortcut(link);
  }
}

class _Shortcut extends StatelessWidget {
  const _Shortcut({
    required this.link,
    required this.onBg,
    required this.shadow,
    required this.onTap,
    required this.onLongPress,
  });

  final SiteLink link;
  final Color onBg;
  final bool shadow;
  final VoidCallback onTap;
  final VoidCallback onLongPress;

  @override
  Widget build(BuildContext context) {
    final dark = context.isDark;
    return InkWell(
      borderRadius: BorderRadius.circular(18),
      onTap: onTap,
      onLongPress: onLongPress,
      child: SizedBox(
        width: 78,
        child: Padding(
          padding: const EdgeInsets.symmetric(vertical: 6),
          child: Column(
            children: [
              Container(
                width: 54,
                height: 54,
                alignment: Alignment.center,
                decoration: BoxDecoration(
                  color: dark ? const Color(0xFF232733) : Colors.white,
                  borderRadius: BorderRadius.circular(18),
                  boxShadow: const [BoxShadow(color: Colors.black12, blurRadius: 10, offset: Offset(0, 3))],
                ),
                child: SiteIcon(url: link.url, title: link.title, size: 30),
              ),
              const SizedBox(height: 6),
              Text(
                link.title,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(
                  color: onBg,
                  fontSize: 12,
                  shadows: shadow ? const [Shadow(blurRadius: 8, color: Colors.black54)] : null,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// Pick, remove or dim the home background photo.
Future<void> showBackgroundSheet(BuildContext context) {
  final settings = Scope.of(context).settings;
  return showModalBottomSheet<void>(
    context: context,
    builder: (sheet) => ListenableBuilder(
      listenable: settings,
      builder: (sheet, _) => SafeArea(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            ListTile(
              leading: const Icon(Icons.photo_library_outlined),
              title: const Text('Choose a photo'),
              onTap: () async {
                Navigator.pop(sheet);
                await pickBackground(context);
              },
            ),
            if (settings.homeBackground != null)
              ListTile(
                leading: const Icon(Icons.hide_image_outlined),
                title: const Text('Use the plain background'),
                onTap: () {
                  final old = settings.homeBackground;
                  settings.update((s) => s.homeBackground = null);
                  if (old != null) File(old).delete().ignore();
                  Navigator.pop(sheet);
                },
              ),
            if (settings.homeBackground != null)
              ListTile(
                leading: const Icon(Icons.brightness_6_outlined),
                title: const Text('Darken the photo'),
                subtitle: Slider(
                  value: settings.homeDim,
                  max: 0.7,
                  onChanged: (v) => settings.update((s) => s.homeDim = v),
                ),
              ),
            const SizedBox(height: 8),
          ],
        ),
      ),
    ),
  );
}

Future<void> pickBackground(BuildContext context) async {
  final settings = Scope.of(context).settings;
  final picked = await ImagePicker().pickImage(source: ImageSource.gallery, maxWidth: 2560, imageQuality: 88);
  if (picked == null) return;
  final dir = await getApplicationSupportDirectory();
  final ext = picked.path.contains('.') ? picked.path.substring(picked.path.lastIndexOf('.')) : '.jpg';
  final target = '${dir.path}/home_bg_${DateTime.now().millisecondsSinceEpoch}$ext';
  await File(picked.path).copy(target);
  final old = settings.homeBackground;
  settings.update((s) => s.homeBackground = target);
  if (old != null && old != target) File(old).delete().ignore();
}
