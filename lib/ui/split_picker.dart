import 'package:material_ui/material_ui.dart';

import '../core/scope.dart';
import '../core/theme.dart';

enum SplitSide { left, right, top, bottom }

extension on SplitSide {
  String get label => switch (this) {
    SplitSide.left => 'Left',
    SplitSide.right => 'Right',
    SplitSide.top => 'Top',
    SplitSide.bottom => 'Bottom',
  };

  IconData get icon => switch (this) {
    SplitSide.left => Icons.west_rounded,
    SplitSide.right => Icons.east_rounded,
    SplitSide.top => Icons.north_rounded,
    SplitSide.bottom => Icons.south_rounded,
  };

  Axis get axis => this == SplitSide.left || this == SplitSide.right ? Axis.horizontal : Axis.vertical;

  bool get before => this == SplitSide.left || this == SplitSide.top;
}

/// Covers the screen with four zones. Tapping one opens a new pane on that
/// side of [paneId], showing [url] if given.
Future<void> showSplitPicker(BuildContext context, String paneId, {String? url, bool? secure}) {
  final browser = Scope.of(context).browser;
  if (!browser.canSplit) {
    context.toast('You already have the most panes this screen can hold');
    return Future.value();
  }
  return showGeneralDialog<void>(
    context: context,
    barrierDismissible: true,
    barrierLabel: 'Close',
    barrierColor: Colors.black.withValues(alpha: 0.55),
    transitionDuration: const Duration(milliseconds: 260),
    transitionBuilder: (context, anim, a2, child) {
      final curved = CurvedAnimation(parent: anim, curve: Curves.easeOutBack, reverseCurve: Curves.easeIn);
      return FadeTransition(
        opacity: anim,
        child: ScaleTransition(scale: Tween(begin: 0.94, end: 1.0).animate(curved), child: child),
      );
    },
    pageBuilder: (dialog, a1, a2) => _SplitPicker(
      onPick: (side) {
        Navigator.pop(dialog);
        browser.splitPane(paneId, side.axis, before: side.before, url: url, secure: secure);
      },
    ),
  );
}

class _SplitPicker extends StatefulWidget {
  const _SplitPicker({required this.onPick});

  final void Function(SplitSide side) onPick;

  @override
  State<_SplitPicker> createState() => _SplitPickerState();
}

class _SplitPickerState extends State<_SplitPicker> {
  SplitSide? _hot;

  void _pick(SplitSide side) async {
    setState(() => _hot = side);
    await Future<void>.delayed(const Duration(milliseconds: 140));
    widget.onPick(side);
  }

  @override
  Widget build(BuildContext context) {
    final text = Theme.of(context).textTheme;
    return SafeArea(
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: LayoutBuilder(
          builder: (context, box) {
            final band = (box.maxHeight * 0.22).clamp(96.0, 180.0);
            final side = (box.maxWidth * 0.26).clamp(88.0, 220.0);
            const gap = 10.0;
            return Stack(
              children: [
                Positioned(left: 0, right: 0, top: 0, height: band, child: _zone(SplitSide.top)),
                Positioned(left: 0, right: 0, bottom: 0, height: band, child: _zone(SplitSide.bottom)),
                Positioned(left: 0, top: band + gap, bottom: band + gap, width: side, child: _zone(SplitSide.left)),
                Positioned(right: 0, top: band + gap, bottom: band + gap, width: side, child: _zone(SplitSide.right)),
                Positioned(
                  left: side + gap,
                  right: side + gap,
                  top: band + gap,
                  bottom: band + gap,
                  child: GestureDetector(
                    behavior: HitTestBehavior.opaque,
                    onTap: () => Navigator.pop(context),
                    child: Center(
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Icon(Icons.splitscreen_rounded, color: Colors.white.withValues(alpha: 0.9), size: 36),
                        const SizedBox(height: 10),
                        Text(
                          'Where should the new pane go?',
                          textAlign: TextAlign.center,
                          style: text.titleMedium?.copyWith(color: Colors.white),
                        ),
                        const SizedBox(height: 4),
                        Text(
                          'Tap a side, or tap here to cancel',
                          textAlign: TextAlign.center,
                          style: text.bodySmall?.copyWith(color: Colors.white70),
                        ),
                      ],
                    ),
                  ),
                  ),
                ),
              ],
            );
          },
        ),
      ),
    );
  }

  Widget _zone(SplitSide side) {
    final c = context.colors;
    final hot = _hot == side;
    final vertical = side.axis == Axis.horizontal;
    final content = [
      Icon(side.icon, color: hot ? c.onPrimary : c.onPrimaryContainer),
      const SizedBox(width: 8, height: 8),
      Text(
        side.label,
        style: Theme.of(context).textTheme.labelLarge?.copyWith(color: hot ? c.onPrimary : c.onPrimaryContainer),
      ),
    ];
    return Semantics(
      button: true,
      label: 'New pane on the ${side.label.toLowerCase()}',
      child: GestureDetector(
        onTap: () => _pick(side),
        child: AnimatedContainer(
          duration: const Duration(milliseconds: 140),
          decoration: BoxDecoration(
            color: hot ? c.primary : c.primaryContainer.withValues(alpha: 0.88),
            borderRadius: BorderRadius.circular(28),
            border: Border.all(color: c.primary.withValues(alpha: hot ? 1 : 0.5), width: 2),
          ),
          child: Center(
            child: vertical
                ? Column(mainAxisSize: MainAxisSize.min, children: content)
                : Row(mainAxisSize: MainAxisSize.min, children: content),
          ),
        ),
      ),
    );
  }
}
