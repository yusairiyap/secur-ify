import 'dart:async';
import 'dart:io';
import 'dart:math' as math;

import 'package:image_picker/image_picker.dart';
import 'package:material_ui/material_ui.dart';
import 'package:path_provider/path_provider.dart';

import '../browser/tab.dart';
import '../core/scope.dart';
import '../core/theme.dart';
import '../data/home_layout.dart';
import 'actions.dart';
import 'widgets.dart';

/// Text on the home background: white with a soft shadow over a photo.
TextStyle homeText(Color onBg, bool shadow, {double? size, FontWeight? weight}) => TextStyle(
  color: onBg,
  fontSize: size,
  fontWeight: weight,
  height: 1.1,
  shadows: shadow ? const [Shadow(blurRadius: 12, color: Colors.black45)] : null,
);

/// A rounded panel for widgets that hold a list or a picture.
class HomeCard extends StatelessWidget {
  const HomeCard({super.key, required this.child, this.padding = const EdgeInsets.all(12), this.color});

  final Widget child;
  final EdgeInsets padding;
  final Color? color;

  @override
  Widget build(BuildContext context) {
    final dark = context.isDark;
    return Container(
      padding: padding,
      clipBehavior: Clip.antiAlias,
      decoration: BoxDecoration(
        color: color ?? (dark ? const Color(0xE6232733) : const Color(0xF2FFFFFF)),
        borderRadius: BorderRadius.circular(22),
        boxShadow: const [BoxShadow(color: Colors.black12, blurRadius: 12, offset: Offset(0, 3))],
      ),
      child: child,
    );
  }
}

class GreetingView extends StatelessWidget {
  const GreetingView({super.key, required this.tab, required this.onBg, required this.shadow});

  final BrowserTab tab;
  final Color onBg;
  final bool shadow;

  static String greeting() {
    final h = DateTime.now().hour;
    if (h < 5) return 'Good night';
    if (h < 12) return 'Good morning';
    if (h < 18) return 'Good afternoon';
    return 'Good evening';
  }

  @override
  Widget build(BuildContext context) {
    return LayoutBuilder(
      builder: (context, box) {
        final wide = box.maxWidth > box.maxHeight * 2.6;
        final mark = BrandMark(size: math.min(56, box.maxHeight * 0.5), secure: tab.secure);
        final title = Text(
          tab.secure ? 'Secure tab' : greeting(),
          style: homeText(onBg, shadow, size: 24, weight: FontWeight.w700),
        );
        final sub = tab.secure
            ? Text('Nothing from this tab is kept', style: homeText(onBg.withValues(alpha: 0.8), shadow, size: 13))
            : null;
        return FittedBox(
          fit: BoxFit.scaleDown,
          child: wide && box.maxHeight < 110
              ? Row(mainAxisSize: MainAxisSize.min, children: [
                  mark,
                  const SizedBox(width: 12),
                  Column(crossAxisAlignment: CrossAxisAlignment.start, mainAxisSize: MainAxisSize.min, children: [title, ?sub]),
                ])
              : Column(mainAxisSize: MainAxisSize.min, children: [
                  mark,
                  const SizedBox(height: 10),
                  title,
                  if (sub != null) ...[const SizedBox(height: 4), sub],
                ]),
        );
      },
    );
  }
}

class ClockView extends StatefulWidget {
  const ClockView({super.key, required this.item, required this.onBg, required this.shadow});

  final HomeItem item;
  final Color onBg;
  final bool shadow;

  @override
  State<ClockView> createState() => _ClockViewState();
}

class _ClockViewState extends State<ClockView> {
  Timer? _timer;
  DateTime _now = DateTime.now();

  bool get _seconds => widget.item.flag('seconds') || widget.item.text('style') == 'analog';

  @override
  void initState() {
    super.initState();
    _schedule();
  }

  @override
  void didUpdateWidget(ClockView old) {
    super.didUpdateWidget(old);
    _schedule();
  }

  void _schedule() {
    _timer?.cancel();
    final now = DateTime.now();
    final wait = _seconds
        ? Duration(milliseconds: 1000 - now.millisecond)
        : Duration(seconds: 60 - now.second, milliseconds: -now.millisecond);
    _timer = Timer(wait, () {
      if (!mounted) return;
      setState(() => _now = DateTime.now());
      _schedule();
    });
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  static const _days = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];
  static const _months = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

  @override
  Widget build(BuildContext context) {
    final onBg = widget.onBg;
    final date = '${_days[_now.weekday - 1]}, ${_now.day} ${_months[_now.month - 1]}';
    if (widget.item.text('style') == 'analog') {
      return LayoutBuilder(
        builder: (context, box) {
          final side = math.min(box.maxWidth, box.maxHeight - 22).clamp(40.0, 400.0);
          return Column(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              SizedBox.square(
                dimension: side,
                child: CustomPaint(painter: _ClockFace(_now, onBg, context.colors.primary, widget.shadow)),
              ),
              const SizedBox(height: 4),
              Text(date, maxLines: 1, style: homeText(onBg.withValues(alpha: 0.85), widget.shadow, size: 12)),
            ],
          );
        },
      );
    }
    final h24 = MediaQuery.alwaysUse24HourFormatOf(context);
    final hour = h24 ? _now.hour : (_now.hour % 12 == 0 ? 12 : _now.hour % 12);
    final hh = h24 ? hour.toString().padLeft(2, '0') : '$hour';
    final mm = _now.minute.toString().padLeft(2, '0');
    final ss = _now.second.toString().padLeft(2, '0');
    return FittedBox(
      fit: BoxFit.scaleDown,
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Row(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.baseline,
            textBaseline: TextBaseline.alphabetic,
            children: [
              Text('$hh:$mm', style: homeText(onBg, widget.shadow, size: 64, weight: FontWeight.w300).copyWith(
                fontFeatures: const [FontFeature.tabularFigures()],
              )),
              if (widget.item.flag('seconds'))
                Text(':$ss', style: homeText(onBg.withValues(alpha: 0.7), widget.shadow, size: 28, weight: FontWeight.w300)),
              if (!h24)
                Padding(
                  padding: const EdgeInsets.only(left: 6),
                  child: Text(_now.hour < 12 ? 'AM' : 'PM', style: homeText(onBg.withValues(alpha: 0.8), widget.shadow, size: 18)),
                ),
            ],
          ),
          Text(date, style: homeText(onBg.withValues(alpha: 0.85), widget.shadow, size: 16)),
        ],
      ),
    );
  }
}

class _ClockFace extends CustomPainter {
  _ClockFace(this.now, this.color, this.accent, this.shadow);

  final DateTime now;
  final Color color;
  final Color accent;
  final bool shadow;

  @override
  void paint(Canvas canvas, Size size) {
    final c = size.center(Offset.zero);
    final r = size.shortestSide / 2;
    canvas.drawCircle(c, r, Paint()..color = color.withValues(alpha: 0.08));
    canvas.drawCircle(c, r - 1, Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = 1.5
      ..color = color.withValues(alpha: 0.3));
    for (var i = 0; i < 12; i++) {
      final a = i * math.pi / 6;
      final outer = c + Offset(math.sin(a), -math.cos(a)) * (r - 6);
      final inner = c + Offset(math.sin(a), -math.cos(a)) * (r - (i % 3 == 0 ? 16 : 11));
      canvas.drawLine(inner, outer, Paint()
        ..strokeWidth = i % 3 == 0 ? 3 : 1.5
        ..strokeCap = StrokeCap.round
        ..color = color.withValues(alpha: 0.6));
    }
    void hand(double turns, double length, double width, Color col) {
      final a = turns * 2 * math.pi;
      canvas.drawLine(c, c + Offset(math.sin(a), -math.cos(a)) * length, Paint()
        ..strokeWidth = width
        ..strokeCap = StrokeCap.round
        ..color = col);
    }
    final s = now.second / 60;
    final m = (now.minute + s) / 60;
    final h = ((now.hour % 12) + m) / 12;
    hand(h, r * 0.5, 5, color);
    hand(m, r * 0.75, 3.5, color);
    hand(s, r * 0.82, 1.5, accent);
    canvas.drawCircle(c, 4, Paint()..color = accent);
  }

  @override
  bool shouldRepaint(_ClockFace old) => old.now != now || old.color != color;
}

class SearchView extends StatelessWidget {
  const SearchView({super.key, required this.tab});

  final BrowserTab tab;

  @override
  Widget build(BuildContext context) {
    final dark = context.isDark;
    return LayoutBuilder(
      builder: (context, box) {
        final h = math.min(56.0, box.maxHeight);
        return Center(
          child: SizedBox(
            height: h,
            child: Material(
              color: dark ? const Color(0xFF232733) : Colors.white,
              elevation: 6,
              shadowColor: Colors.black26,
              borderRadius: BorderRadius.circular(h / 2),
              child: InkWell(
                borderRadius: BorderRadius.circular(h / 2),
                onTap: () => openOmnibox(context, tab),
                child: Row(
                  children: [
                    const SizedBox(width: 18),
                    Icon(Icons.search_rounded, color: context.colors.primary),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Text(
                        tab.secure ? 'Search without a trace' : 'Search or type a web address',
                        style: TextStyle(color: context.colors.onSurfaceVariant, fontSize: 16),
                        overflow: TextOverflow.ellipsis,
                      ),
                    ),
                    const SizedBox(width: 18),
                  ],
                ),
              ),
            ),
          ),
        );
      },
    );
  }
}

class PhotoView extends StatelessWidget {
  const PhotoView({super.key, required this.item, required this.onPick});

  final HomeItem item;
  final VoidCallback onPick;

  @override
  Widget build(BuildContext context) {
    final path = item.text('path');
    final file = path == null ? null : File(path);
    if (file == null || !file.existsSync()) {
      return HomeCard(
        child: InkWell(
          onTap: onPick,
          child: Center(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Icon(Icons.add_photo_alternate_outlined, color: context.colors.primary, size: 32),
                const SizedBox(height: 6),
                const Text('Choose a photo', textAlign: TextAlign.center),
              ],
            ),
          ),
        ),
      );
    }
    final width = (MediaQuery.sizeOf(context).width * MediaQuery.devicePixelRatioOf(context)).round();
    return HomeCard(
      padding: EdgeInsets.zero,
      child: Image.file(file, fit: BoxFit.cover, cacheWidth: width, gaplessPlayback: true, width: double.infinity, height: double.infinity),
    );
  }
}

/// Picks a photo for a Photo widget and keeps a copy in the app.
Future<String?> pickWidgetPhoto() async {
  final picked = await ImagePicker().pickImage(source: ImageSource.gallery, maxWidth: 1600, imageQuality: 88);
  if (picked == null) return null;
  final dir = await getApplicationSupportDirectory();
  final ext = picked.path.contains('.') ? picked.path.substring(picked.path.lastIndexOf('.')) : '.jpg';
  final target = '${dir.path}/widget_${DateTime.now().millisecondsSinceEpoch}$ext';
  await File(picked.path).copy(target);
  return target;
}

class NoteView extends StatelessWidget {
  const NoteView({super.key, required this.item, required this.onEdit});

  final HomeItem item;
  final VoidCallback onEdit;

  static const tints = [Color(0xFFFFE7A3), Color(0xFFCDEBFF), Color(0xFFD7F5DF), Color(0xFFFFD6E0), Color(0xFFE6DCFF)];

  @override
  Widget build(BuildContext context) {
    final text = item.text('text') ?? '';
    final tint = tints[((item.config['tint'] as num?)?.toInt() ?? 0) % tints.length];
    return HomeCard(
      color: tint,
      child: InkWell(
        onTap: onEdit,
        child: SizedBox.expand(
          child: SingleChildScrollView(
            child: Text(
              text.isEmpty ? 'Tap to write a note' : text,
              style: TextStyle(
                color: text.isEmpty ? Colors.black45 : Colors.black87,
                fontSize: 15,
                height: 1.35,
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class BookmarksView extends StatelessWidget {
  const BookmarksView({super.key, required this.tab});

  final BrowserTab tab;

  @override
  Widget build(BuildContext context) {
    final scope = Scope.of(context);
    return ListenableBuilder(
      listenable: scope.library,
      builder: (context, _) {
        final marks = scope.library.bookmarks;
        return HomeCard(
          padding: const EdgeInsets.fromLTRB(4, 10, 4, 4),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Padding(
                padding: const EdgeInsets.fromLTRB(10, 0, 10, 4),
                child: Text('Bookmarks', style: Theme.of(context).textTheme.titleSmall),
              ),
              Expanded(
                child: marks.isEmpty
                    ? Center(
                        child: Text(
                          'Tap the star on a page to keep it here',
                          textAlign: TextAlign.center,
                          style: TextStyle(color: context.colors.onSurfaceVariant, fontSize: 13),
                        ),
                      )
                    : ListView(
                        padding: EdgeInsets.zero,
                        children: [
                          for (final m in marks.take(20))
                            ListTile(
                              dense: true,
                              visualDensity: VisualDensity.compact,
                              leading: SiteIcon(url: m.url, title: m.title, size: 22),
                              title: Text(m.title, maxLines: 1, overflow: TextOverflow.ellipsis),
                              onTap: () => scope.browser.navigate(tab, m.url),
                            ),
                        ],
                      ),
              ),
            ],
          ),
        );
      },
    );
  }
}

class StatusView extends StatelessWidget {
  const StatusView({super.key, required this.tab});

  final BrowserTab tab;

  @override
  Widget build(BuildContext context) {
    final scope = Scope.of(context);
    final s = scope.settings;
    final browser = scope.browser;
    final c = context.colors;
    final network = switch (s.networkMode) {
      'tor' => browser.torReady ? 'Tor: new IP per site' : 'Tor: connecting ${browser.torProgress}%',
      'socks' || 'http' => 'Your proxy',
      _ => s.dohUrl.isEmpty ? 'Phone DNS' : 'Encrypted DNS',
    };
    final chips = <(IconData, String)>[
      (Icons.public_rounded, network),
      if (s.blockTrackers) (Icons.block_rounded, 'Trackers blocked'),
      if (s.blockThirdPartyCookies) (Icons.cookie_outlined, 'Third-party cookies off'),
      if (tab.secure || s.fingerprintAllTabs) (Icons.fingerprint_rounded, 'Fingerprint noise'),
      if (tab.secure) (Icons.inventory_2_outlined, 'Own storage'),
      if (tab.secure && s.blockWebRtcSecure) (Icons.videocam_off_outlined, 'WebRTC off'),
      if (tab.secure && s.spoofLocationSecure) (Icons.place_outlined, 'Location: ${s.locationName}'),
    ];
    return HomeCard(
      child: SingleChildScrollView(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Icon(tab.secure ? Icons.shield_rounded : Icons.shield_outlined, color: c.primary, size: 20),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    tab.secure ? 'Secure tab: nothing is kept' : 'Protection is on',
                    style: Theme.of(context).textTheme.titleSmall,
                  ),
                ),
              ],
            ),
            const SizedBox(height: 10),
            Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                for (final (icon, label) in chips)
                  Container(
                    padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                    decoration: BoxDecoration(
                      color: c.surfaceContainerHighest,
                      borderRadius: BorderRadius.circular(14),
                    ),
                    child: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Icon(icon, size: 14, color: c.onSurfaceVariant),
                        const SizedBox(width: 5),
                        Text(label, style: TextStyle(color: c.onSurface, fontSize: 12)),
                      ],
                    ),
                  ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

