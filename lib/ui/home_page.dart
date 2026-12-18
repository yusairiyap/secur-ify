import 'dart:io';

import 'package:flutter/gestures.dart';
import 'package:flutter/services.dart';
import 'package:image_picker/image_picker.dart';
import 'package:material_ui/material_ui.dart';
import 'package:path_provider/path_provider.dart';

import '../browser/tab.dart';
import '../core/scope.dart';
import '../core/theme.dart';
import '../data/home_layout.dart';
import '../data/library.dart';
import 'home_shortcuts.dart';
import 'home_widgets.dart';

/// The new-tab screen: your background photo and widgets you can move,
/// resize, add and remove. Hold an empty spot, or tap the edit button, to
/// change it.
class HomePage extends StatefulWidget {
  const HomePage({super.key, required this.tab, required this.paneId});

  final BrowserTab tab;
  final String paneId;

  @override
  State<HomePage> createState() => _HomePageState();
}

class _HomePageState extends State<HomePage> {
  bool _editing = false;
  SiteLink? _lifted;

  // The widget being moved or resized, and where it would land.
  String? _activeId;
  bool _resizing = false;
  Offset _delta = Offset.zero;
  List<HomeItem>? _base;
  List<HomeItem>? _preview;
  (int, int, int, int)? _snap;

  double _colW = 40;
  double _rowH = 44;

  List<HomeItem> _items() => HomeLayout.parse(Scope.of(context).settings.homeLayout);

  void _save(List<HomeItem> items) {
    final json = HomeLayout.encode(items);
    Scope.of(context).settings.update((s) => s.homeLayout = json);
  }

  void _change(String id, void Function(HomeItem item) change) {
    final items = _items();
    for (final i in items) {
      if (i.id == id) change(i);
    }
    _save(items);
  }

  void _setEditing(bool on) {
    if (on) HapticFeedback.mediumImpact();
    setState(() => _editing = on);
  }

  // Moving and resizing

  void _begin(HomeItem item, {required bool resize}) {
    HapticFeedback.selectionClick();
    setState(() {
      _base = _items();
      _activeId = item.id;
      _resizing = resize;
      _delta = Offset.zero;
      _preview = null;
      _snap = (item.x, item.y, item.w, item.h);
    });
  }

  void _drag(Offset d) {
    final base = _base;
    final id = _activeId;
    if (base == null || id == null) return;
    final item = base.firstWhere((i) => i.id == id);
    final kind = HomeKinds.all[item.type]!;
    _delta += d;
    var (x, y, w, h) = (item.x, item.y, item.w, item.h);
    if (_resizing) {
      w = ((item.w * _colW + _delta.dx) / _colW).round().clamp(kind.minW, HomeLayout.columns - item.x);
      h = ((item.h * _rowH + _delta.dy) / _rowH).round().clamp(kind.minH, 24);
    } else {
      x = ((item.x * _colW + _delta.dx) / _colW).round().clamp(0, HomeLayout.columns - item.w);
      y = ((item.y * _rowH + _delta.dy) / _rowH).round().clamp(0, 400);
    }
    final snap = (x, y, w, h);
    if (snap != _snap) {
      HapticFeedback.selectionClick();
      final moved = [
        for (final i in base)
          if (i.id == id) (i.copy()..x = x..y = y..w = w..h = h) else i,
      ];
      _preview = HomeLayout.settle(moved, id);
      _snap = snap;
    }
    setState(() {});
  }

  void _end() {
    final result = _preview;
    if (result != null) _save(result);
    setState(() {
      _activeId = null;
      _base = null;
      _preview = null;
      _snap = null;
      _delta = Offset.zero;
    });
  }

  // Changing widgets

  void _remove(HomeItem item) {
    final before = Scope.of(context).settings.homeLayout;
    _save(_items()..removeWhere((i) => i.id == item.id));
    final kind = HomeKinds.all[item.type]!;
    ScaffoldMessenger.maybeOf(context)
      ?..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(
        content: Text('Removed ${kind.label}'),
        action: SnackBarAction(
          label: 'Undo',
          onPressed: () => Scope.of(context).settings.update((s) => s.homeLayout = before),
        ),
      ));
  }

  Future<void> _add(HomeKind kind) async {
    final items = _items();
    final (x, y) = HomeLayout.freeSpot(items, kind.w, kind.h);
    final item = HomeItem(id: '${kind.type}_${DateTime.now().microsecondsSinceEpoch}', type: kind.type, x: x, y: y, w: kind.w, h: kind.h);
    _save([...items, item]);
    if (kind.type == 'photo') await _pickPhoto(item);
    if (kind.type == 'note') await _editNote(item);
  }

  Future<void> _pickPhoto(HomeItem item) async {
    final path = await pickWidgetPhoto();
    if (path == null || !mounted) return;
    final old = item.text('path');
    _change(item.id, (i) => i.config['path'] = path);
    if (old != null) File(old).delete().ignore();
  }

  Future<void> _editNote(HomeItem item) async {
    final field = TextEditingController(text: item.text('text') ?? '');
    var tint = (item.config['tint'] as num?)?.toInt() ?? 0;
    final ok = await showDialog<bool>(
      context: context,
      builder: (dialog) => StatefulBuilder(
        builder: (dialog, setInner) => AlertDialog(
          title: const Text('Note'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(
                controller: field,
                autofocus: true,
                minLines: 3,
                maxLines: 8,
                textCapitalization: TextCapitalization.sentences,
                decoration: const InputDecoration(hintText: 'Write something'),
              ),
              const SizedBox(height: 14),
              Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  for (var t = 0; t < NoteView.tints.length; t++)
                    GestureDetector(
                      onTap: () => setInner(() => tint = t),
                      child: Container(
                        width: 30,
                        height: 30,
                        margin: const EdgeInsets.symmetric(horizontal: 4),
                        decoration: BoxDecoration(
                          color: NoteView.tints[t],
                          shape: BoxShape.circle,
                          border: Border.all(
                            color: t == tint ? context.colors.primary : Colors.black12,
                            width: t == tint ? 3 : 1,
                          ),
                        ),
                      ),
                    ),
                ],
              ),
            ],
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(dialog, false), child: const Text('Cancel')),
            FilledButton(onPressed: () => Navigator.pop(dialog, true), child: const Text('Save')),
          ],
        ),
      ),
    );
    final text = field.text;
    field.dispose();
    if (ok == true && mounted) {
      _change(item.id, (i) => i
        ..config['text'] = text
        ..config['tint'] = tint);
    }
  }

  Future<void> _clockOptions(HomeItem item) {
    return showModalBottomSheet<void>(
      context: context,
      builder: (sheet) {
        var style = item.text('style') ?? 'digital';
        var seconds = item.flag('seconds');
        return StatefulBuilder(
          builder: (sheet, setInner) => SafeArea(
            child: Padding(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text('Clock', style: Theme.of(sheet).textTheme.titleMedium),
                  const SizedBox(height: 12),
                  SegmentedButton<String>(
                    segments: const [
                      ButtonSegment(value: 'digital', label: Text('Digital'), icon: Icon(Icons.looks_one_outlined)),
                      ButtonSegment(value: 'analog', label: Text('With hands'), icon: Icon(Icons.schedule_rounded)),
                    ],
                    selected: {style},
                    onSelectionChanged: (v) {
                      setInner(() => style = v.first);
                      _change(item.id, (i) => i.config['style'] = style);
                    },
                  ),
                  if (style == 'digital')
                    SwitchListTile(
                      contentPadding: EdgeInsets.zero,
                      title: const Text('Show seconds'),
                      value: seconds,
                      onChanged: (v) {
                        setInner(() => seconds = v);
                        _change(item.id, (i) => i.config['seconds'] = v);
                      },
                    ),
                ],
              ),
            ),
          ),
        );
      },
    );
  }

  void _configure(HomeItem item) {
    switch (item.type) {
      case 'clock':
        _clockOptions(item);
      case 'photo':
        _pickPhoto(item);
      case 'note':
        _editNote(item);
      default:
        context.toast('Hold and drag to move it. Drag the corner to resize.');
    }
  }

  Future<void> _showAddSheet() {
    return showModalBottomSheet<void>(
      context: context,
      showDragHandle: true,
      isScrollControlled: true,
      builder: (sheet) => SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.fromLTRB(12, 0, 12, 16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Padding(
                padding: const EdgeInsets.fromLTRB(8, 0, 8, 12),
                child: Text('Add a widget', style: Theme.of(sheet).textTheme.titleMedium),
              ),
              LayoutBuilder(
                builder: (context, box) {
                  final cols = box.maxWidth > 520 ? 3 : 2;
                  final w = (box.maxWidth - (cols - 1) * 10) / cols;
                  return Wrap(
                    spacing: 10,
                    runSpacing: 10,
                    children: [
                      for (final kind in HomeKinds.list)
                        SizedBox(
                          width: w,
                          child: Card.filled(
                            margin: EdgeInsets.zero,
                            child: InkWell(
                              borderRadius: BorderRadius.circular(12),
                              onTap: () {
                                Navigator.pop(sheet);
                                _add(kind);
                              },
                              child: Padding(
                                padding: const EdgeInsets.all(14),
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Icon(kind.icon, color: context.colors.primary),
                                    const SizedBox(height: 10),
                                    Text(kind.label, style: Theme.of(context).textTheme.titleSmall),
                                    const SizedBox(height: 2),
                                    Text(
                                      kind.about,
                                      maxLines: 2,
                                      style: Theme.of(context).textTheme.bodySmall?.copyWith(
                                            color: context.colors.onSurfaceVariant,
                                          ),
                                    ),
                                  ],
                                ),
                              ),
                            ),
                          ),
                        ),
                    ],
                  );
                },
              ),
            ],
          ),
        ),
      ),
    );
  }

  Future<void> _reset() async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (dialog) => AlertDialog(
        title: const Text('Reset the home screen?'),
        content: const Text('Your widgets go back to the greeting, search and shortcuts. Your shortcuts stay.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(dialog, false), child: const Text('Cancel')),
          FilledButton(onPressed: () => Navigator.pop(dialog, true), child: const Text('Reset')),
        ],
      ),
    );
    if (ok == true && mounted) Scope.of(context).settings.update((s) => s.homeLayout = '');
  }

  @override
  Widget build(BuildContext context) {
    final scope = Scope.of(context);
    final settings = scope.settings;
    return ListenableBuilder(
      listenable: Listenable.merge([settings, scope.browser]),
      builder: (context, _) {
        final photo = settings.homeBackground;
        final hasPhoto = photo != null && File(photo).existsSync();
        final onBg = hasPhoto ? Colors.white : context.colors.onSurface;
        final items = _preview ?? _base ?? _items();
        return LayoutBuilder(
          builder: (context, constraints) {
            final compact = constraints.maxHeight < 420 || constraints.maxWidth < 300;
            final gridW = (constraints.maxWidth - 24).clamp(200.0, 640.0);
            _colW = gridW / HomeLayout.columns;
            _rowH = compact ? 40 : 44;
            final rows = HomeLayout.rows(items) + (_editing ? 4 : 0);
            final topPad = _editing ? 72.0 : (compact ? 12.0 : constraints.maxHeight * 0.08);
            return Stack(
              fit: StackFit.expand,
              children: [
                _Background(photo: hasPhoto ? photo : null, dim: settings.homeDim),
                GestureDetector(
                  behavior: HitTestBehavior.translucent,
                  onLongPress: _editing ? null : () => _setEditing(true),
                  child: SingleChildScrollView(
                    padding: EdgeInsets.only(top: topPad, bottom: 96),
                    child: Center(
                      child: SizedBox(
                        width: gridW,
                        height: rows * _rowH,
                        child: Stack(
                          clipBehavior: Clip.none,
                          children: [
                            if (_editing) Positioned.fill(child: CustomPaint(painter: _GridDots(_colW, _rowH, onBg))),
                            if (_activeId != null && _snap != null) _ghost(),
                            for (final item in items) _place(item, onBg, hasPhoto),
                          ],
                        ),
                      ),
                    ),
                  ),
                ),
                if (_editing) _toolbar(context),
                _dropBar(context),
                if (!_editing)
                  Positioned(
                    right: 12,
                    bottom: 12,
                    child: IconButton.filledTonal(
                      tooltip: 'Edit home',
                      onPressed: () => _setEditing(true),
                      icon: const Icon(Icons.dashboard_customize_outlined),
                    ),
                  ),
              ],
            );
          },
        );
      },
    );
  }

  Widget _ghost() {
    final (x, y, w, h) = _snap!;
    return Positioned(
      left: x * _colW,
      top: y * _rowH,
      width: w * _colW,
      height: h * _rowH,
      child: Padding(
        padding: const EdgeInsets.all(4),
        child: DecoratedBox(
          decoration: BoxDecoration(
            color: context.colors.primary.withValues(alpha: 0.14),
            borderRadius: BorderRadius.circular(22),
            border: Border.all(color: context.colors.primary.withValues(alpha: 0.6), width: 1.5),
          ),
        ),
      ),
    );
  }

  Widget _place(HomeItem item, Color onBg, bool shadow) {
    final active = item.id == _activeId;
    final base = active ? _base!.firstWhere((i) => i.id == item.id) : item;
    final kind = HomeKinds.all[item.type]!;
    var left = base.x * _colW;
    var top = base.y * _rowH;
    var width = base.w * _colW;
    var height = base.h * _rowH;
    if (active && !_resizing) {
      left += _delta.dx;
      top += _delta.dy;
    } else if (active) {
      width = (width + _delta.dx).clamp(kind.minW * _colW, (HomeLayout.columns - base.x) * _colW);
      height = (height + _delta.dy).clamp(kind.minH * _rowH, 24 * _rowH);
    }
    final content = Padding(
      padding: const EdgeInsets.all(4),
      child: _content(item, onBg, shadow),
    );
    return AnimatedPositioned(
      key: ValueKey(item.id),
      duration: active ? Duration.zero : const Duration(milliseconds: 220),
      curve: Curves.easeOutCubic,
      left: left,
      top: top,
      width: width,
      height: height,
      child: _editing ? _editChrome(item, content, active) : content,
    );
  }

  Widget _content(HomeItem item, Color onBg, bool shadow) {
    final tab = widget.tab;
    return switch (item.type) {
      'greeting' => GreetingView(tab: tab, onBg: onBg, shadow: shadow),
      'clock' => ClockView(item: item, onBg: onBg, shadow: shadow),
      'search' => SearchView(tab: tab),
      'shortcuts' => ShortcutsGrid(
          tab: tab,
          onBg: onBg,
          shadow: shadow,
          editing: _editing,
          onDrag: (link) => setState(() => _lifted = link),
        ),
      'photo' => PhotoView(item: item, onPick: () => _pickPhoto(item)),
      'note' => NoteView(item: item, onEdit: () => _editNote(item)),
      'bookmarks' => BookmarksView(tab: tab),
      'status' => StatusView(tab: tab),
      _ => const SizedBox.shrink(),
    };
  }

  Widget _editChrome(HomeItem item, Widget content, bool active) {
    final c = context.colors;
    return Stack(
      clipBehavior: Clip.none,
      children: [
        Positioned.fill(
          child: _DragArea(
            delay: const Duration(milliseconds: 160),
            onStart: () => _begin(item, resize: false),
            onUpdate: _drag,
            onEnd: _end,
            child: GestureDetector(
              onTap: () => _configure(item),
              child: AnimatedScale(
                duration: const Duration(milliseconds: 160),
                scale: active && !_resizing ? 1.03 : 1,
                child: Stack(
                  fit: StackFit.expand,
                  children: [
                    IgnorePointer(child: content),
                    Padding(
                      padding: const EdgeInsets.all(2),
                      child: DecoratedBox(
                        decoration: BoxDecoration(
                          borderRadius: BorderRadius.circular(24),
                          border: Border.all(color: c.primary.withValues(alpha: active ? 1 : 0.55), width: active ? 2 : 1.5),
                          color: c.primary.withValues(alpha: 0.04),
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ),
        Positioned(
          left: -4,
          top: -4,
          child: _Badge(
            icon: Icons.close_rounded,
            color: c.error,
            onTap: () => _remove(item),
          ),
        ),
        Positioned(
          right: -4,
          bottom: -4,
          child: _DragArea(
            onStart: () => _begin(item, resize: true),
            onUpdate: _drag,
            onEnd: _end,
            child: const _Badge(icon: Icons.open_in_full_rounded, quarterTurns: 1),
          ),
        ),
      ],
    );
  }

  Widget _toolbar(BuildContext context) {
    final c = context.colors;
    return Positioned(
      left: 8,
      right: 8,
      top: 8,
      child: Material(
        color: c.surfaceContainerHigh,
        elevation: 4,
        borderRadius: BorderRadius.circular(28),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 4),
          child: Row(
            children: [
              TextButton.icon(
                onPressed: _showAddSheet,
                icon: const Icon(Icons.add_rounded),
                label: const Text('Add widget'),
              ),
              IconButton(
                tooltip: 'Background',
                onPressed: () => showBackgroundSheet(context),
                icon: const Icon(Icons.wallpaper_rounded),
              ),
              IconButton(
                tooltip: 'Reset',
                onPressed: _reset,
                icon: const Icon(Icons.restart_alt_rounded),
              ),
              const Spacer(),
              FilledButton(onPressed: () => _setEditing(false), child: const Text('Done')),
            ],
          ),
        ),
      ),
    );
  }

  /// While a shortcut is held: drop it on Edit or Remove.
  Widget _dropBar(BuildContext context) {
    final link = _lifted;
    final c = context.colors;
    Widget target(String label, IconData icon, Color color, void Function(SiteLink) onDrop) => Expanded(
      child: DragTarget<SiteLink>(
        onAcceptWithDetails: (d) {
          HapticFeedback.mediumImpact();
          setState(() => _lifted = null);
          onDrop(d.data);
        },
        builder: (context, cand, _) => AnimatedContainer(
          duration: const Duration(milliseconds: 150),
          height: 52,
          margin: const EdgeInsets.symmetric(horizontal: 4),
          decoration: BoxDecoration(
            color: cand.isEmpty ? c.surfaceContainerHigh : color,
            borderRadius: BorderRadius.circular(26),
            boxShadow: const [BoxShadow(color: Colors.black26, blurRadius: 10)],
          ),
          child: Row(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              Icon(icon, color: cand.isEmpty ? c.onSurface : Colors.white),
              const SizedBox(width: 8),
              Text(label, style: TextStyle(color: cand.isEmpty ? c.onSurface : Colors.white, fontWeight: FontWeight.w600)),
            ],
          ),
        ),
      ),
    );
    return AnimatedPositioned(
      duration: const Duration(milliseconds: 200),
      curve: Curves.easeOutCubic,
      left: 8,
      right: 8,
      top: link == null ? -80 : 8,
      child: Row(
        children: [
          target('Edit', Icons.edit_outlined, c.primary, (l) => editShortcutDialog(context, l)),
          target('Remove', Icons.delete_outline_rounded, c.error, (l) => removeShortcutWithUndo(context, l)),
        ],
      ),
    );
  }
}

class _Badge extends StatelessWidget {
  const _Badge({required this.icon, this.color, this.onTap, this.quarterTurns = 0});

  final IconData icon;
  final Color? color;
  final VoidCallback? onTap;
  final int quarterTurns;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    final badge = Container(
      width: 30,
      height: 30,
      decoration: BoxDecoration(
        color: color ?? c.primary,
        shape: BoxShape.circle,
        border: Border.all(color: c.surface, width: 2),
        boxShadow: const [BoxShadow(color: Colors.black26, blurRadius: 6)],
      ),
      child: RotatedBox(quarterTurns: quarterTurns, child: Icon(icon, size: 16, color: Colors.white)),
    );
    if (onTap == null) return badge;
    return GestureDetector(onTap: onTap, child: badge);
  }
}

/// Drag that starts at once ([delay] null) or after a short hold, so a quick
/// swipe still scrolls the page.
class _DragArea extends StatelessWidget {
  const _DragArea({required this.onStart, required this.onUpdate, required this.onEnd, required this.child, this.delay});

  final VoidCallback onStart;
  final ValueChanged<Offset> onUpdate;
  final VoidCallback onEnd;
  final Widget child;
  final Duration? delay;

  @override
  Widget build(BuildContext context) {
    Drag start(Offset _) {
      onStart();
      return _CallbackDrag(onUpdate, onEnd);
    }

    final hold = delay;
    return RawGestureDetector(
      behavior: HitTestBehavior.opaque,
      gestures: {
        if (hold == null)
          ImmediateMultiDragGestureRecognizer: GestureRecognizerFactoryWithHandlers<ImmediateMultiDragGestureRecognizer>(
            ImmediateMultiDragGestureRecognizer.new,
            (r) => r.onStart = start,
          )
        else
          DelayedMultiDragGestureRecognizer: GestureRecognizerFactoryWithHandlers<DelayedMultiDragGestureRecognizer>(
            () => DelayedMultiDragGestureRecognizer(delay: hold),
            (r) => r.onStart = start,
          ),
      },
      child: child,
    );
  }
}

class _CallbackDrag extends Drag {
  _CallbackDrag(this.onUpdate, this.onEnd);

  final ValueChanged<Offset> onUpdate;
  final VoidCallback onEnd;

  @override
  void update(DragUpdateDetails details) => onUpdate(details.delta);

  @override
  void end(DragEndDetails details) => onEnd();

  @override
  void cancel() => onEnd();
}

/// Faint dots on the grid while editing, so you can see where things snap.
class _GridDots extends CustomPainter {
  _GridDots(this.colW, this.rowH, this.color);

  final double colW;
  final double rowH;
  final Color color;

  @override
  void paint(Canvas canvas, Size size) {
    final p = Paint()..color = color.withValues(alpha: 0.22);
    for (var y = 0.0; y <= size.height + 0.5; y += rowH) {
      for (var x = 0.0; x <= size.width + 0.5; x += colW) {
        canvas.drawCircle(Offset(x, y), 1.6, p);
      }
    }
  }

  @override
  bool shouldRepaint(_GridDots old) => old.colW != colW || old.rowH != rowH || old.color != color;
}

class _Background extends StatelessWidget {
  const _Background({required this.photo, required this.dim});

  final String? photo;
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
          ColoredBox(color: Colors.black.withValues(alpha: dim)),
        ],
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
