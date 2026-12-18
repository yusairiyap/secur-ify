import 'dart:io';
import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

class ViewerItem {
  const ViewerItem({required this.id, required this.name, this.file, this.load, this.video = false});

  final String id;
  final String name;

  /// A file on disk, or [load] for pictures that come as bytes.
  final File? file;
  final Future<Uint8List?> Function()? load;

  /// Videos show their first frame with a play badge.
  final bool video;
}

/// Full-screen pictures: swipe between them, pinch or double-tap to zoom,
/// drag to pan, and swipe down to close.
class ImageViewer extends StatefulWidget {
  const ImageViewer({
    super.key,
    required this.items,
    required this.initial,
    this.onShare,
    this.onOpenElsewhere,
    this.onDelete,
    this.pickLabel,
    this.onPick,
  });

  final List<ViewerItem> items;
  final int initial;
  final void Function(String id)? onShare;
  final void Function(String id)? onOpenElsewhere;
  final Future<void> Function(String id)? onDelete;

  /// When set, the viewer shows a button with this label that picks the
  /// current picture (used by the picture picker).
  final String? pickLabel;
  final void Function(int index)? onPick;

  @override
  State<ImageViewer> createState() => _ImageViewerState();
}

class _ImageViewerState extends State<ImageViewer> {
  late final PageController _pages = PageController(initialPage: widget.initial);
  late final List<ViewerItem> _items = [...widget.items];
  late int _index = widget.initial;
  bool _chrome = true;
  bool _zoomed = false;
  double _drag = 0;

  @override
  void dispose() {
    _pages.dispose();
    super.dispose();
  }

  Future<void> _delete() async {
    final item = _items[_index];
    await widget.onDelete?.call(item.id);
    if (!mounted) return;
    setState(() {
      _items.removeAt(_index);
      if (_index >= _items.length) _index = _items.length - 1;
    });
    if (_items.isEmpty) Navigator.pop(context);
  }

  @override
  Widget build(BuildContext context) {
    if (_items.isEmpty) return const SizedBox.shrink();
    final item = _items[_index];
    final fade = (1 - (_drag.abs() / 400)).clamp(0.0, 1.0);
    return Scaffold(
      backgroundColor: Colors.black.withValues(alpha: fade),
      body: Stack(
        children: [
          GestureDetector(
            onTap: () => setState(() => _chrome = !_chrome),
            onVerticalDragUpdate: _zoomed ? null : (d) => setState(() => _drag += d.delta.dy),
            onVerticalDragEnd: _zoomed
                ? null
                : (d) {
                    if (_drag.abs() > 120 || (d.primaryVelocity ?? 0).abs() > 900) {
                      Navigator.pop(context);
                    } else {
                      setState(() => _drag = 0);
                    }
                  },
            child: Transform.translate(
              offset: Offset(0, _drag),
              child: PageView.builder(
                controller: _pages,
                physics: _zoomed ? const NeverScrollableScrollPhysics() : null,
                itemCount: _items.length,
                onPageChanged: (i) => setState(() => _index = i),
                itemBuilder: (context, i) => _ZoomImage(
                  key: ValueKey(_items[i].id),
                  item: _items[i],
                  onZoomed: (z) {
                    if (z != _zoomed) setState(() => _zoomed = z);
                  },
                ),
              ),
            ),
          ),
          AnimatedOpacity(
            opacity: _chrome && _drag == 0 ? 1 : 0,
            duration: const Duration(milliseconds: 180),
            child: IgnorePointer(
              ignoring: !_chrome,
              child: Column(
                children: [
                  Container(
                    decoration: const BoxDecoration(
                      gradient: LinearGradient(
                        begin: Alignment.topCenter,
                        end: Alignment.bottomCenter,
                        colors: [Color(0xAA000000), Color(0x00000000)],
                      ),
                    ),
                    child: SafeArea(
                      bottom: false,
                      child: Row(
                        children: [
                          IconButton(
                            tooltip: 'Close',
                            color: Colors.white,
                            onPressed: () => Navigator.pop(context),
                            icon: const Icon(Icons.close_rounded),
                          ),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  item.name,
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w600),
                                ),
                                Text(
                                  '${_index + 1} of ${_items.length}',
                                  style: const TextStyle(color: Colors.white70, fontSize: 12),
                                ),
                              ],
                            ),
                          ),
                          if (widget.onShare != null)
                            IconButton(
                              tooltip: 'Share',
                              color: Colors.white,
                              onPressed: () => widget.onShare!(item.id),
                              icon: const Icon(Icons.share_outlined),
                            ),
                          if (widget.onOpenElsewhere != null)
                            IconButton(
                              tooltip: 'Open in another app',
                              color: Colors.white,
                              onPressed: () => widget.onOpenElsewhere!(item.id),
                              icon: const Icon(Icons.open_in_new_rounded),
                            ),
                          if (widget.onDelete != null)
                            IconButton(
                              tooltip: 'Delete',
                              color: Colors.white,
                              onPressed: _delete,
                              icon: const Icon(Icons.delete_outline_rounded),
                            ),
                        ],
                      ),
                    ),
                  ),
                  const Spacer(),
                  if (widget.pickLabel != null)
                    SafeArea(
                      top: false,
                      child: Padding(
                        padding: const EdgeInsets.all(16),
                        child: FilledButton.icon(
                          style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(52)),
                          onPressed: () => widget.onPick?.call(widget.items.indexOf(item)),
                          icon: const Icon(Icons.check_rounded),
                          label: Text(widget.pickLabel!),
                        ),
                      ),
                    ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

/// One picture you can pinch, double-tap and pan.
class _ZoomImage extends StatefulWidget {
  const _ZoomImage({super.key, required this.item, required this.onZoomed});

  final ViewerItem item;
  final void Function(bool zoomed) onZoomed;

  @override
  State<_ZoomImage> createState() => _ZoomImageState();
}

class _ZoomImageState extends State<_ZoomImage> with SingleTickerProviderStateMixin {
  final _transform = TransformationController();
  late final AnimationController _anim = AnimationController(vsync: this, duration: const Duration(milliseconds: 240));
  late final Future<Uint8List?>? _bytes = widget.item.file == null ? widget.item.load?.call() : null;
  Animation<Matrix4>? _tween;
  Offset _tap = Offset.zero;

  @override
  void initState() {
    super.initState();
    _anim.addListener(() {
      final t = _tween;
      if (t != null) _transform.value = t.value;
    });
    _transform.addListener(() => widget.onZoomed(_transform.value.getMaxScaleOnAxis() > 1.01));
  }

  @override
  void dispose() {
    _anim.dispose();
    _transform.dispose();
    super.dispose();
  }

  void _toggleZoom() {
    final zoomed = _transform.value.getMaxScaleOnAxis() > 1.01;
    final Matrix4 end;
    if (zoomed) {
      end = Matrix4.identity();
    } else {
      const scale = 2.5;
      end = Matrix4.identity()
        ..translateByDouble(-_tap.dx * (scale - 1), -_tap.dy * (scale - 1), 0, 1)
        ..scaleByDouble(scale, scale, 1, 1);
    }
    _tween = Matrix4Tween(begin: _transform.value, end: end)
        .animate(CurvedAnimation(parent: _anim, curve: Curves.easeOutCubic));
    _anim.forward(from: 0);
  }

  Widget _picture() {
    Widget broken(BuildContext context, Object e, StackTrace? s) => const Center(
      child: Icon(Icons.broken_image_outlined, color: Colors.white54, size: 56),
    );
    final file = widget.item.file;
    final Widget image;
    if (file != null) {
      image = Image.file(file, fit: BoxFit.contain, filterQuality: FilterQuality.medium, errorBuilder: broken);
    } else {
      image = FutureBuilder<Uint8List?>(
        future: _bytes,
        builder: (context, snap) {
          final bytes = snap.data;
          if (bytes != null) {
            return Image.memory(bytes, fit: BoxFit.contain, gaplessPlayback: true, errorBuilder: broken);
          }
          if (snap.connectionState == ConnectionState.done) return broken(context, 'none', null);
          return const Center(child: CircularProgressIndicator());
        },
      );
    }
    if (!widget.item.video) return image;
    return Stack(
      fit: StackFit.expand,
      children: [
        image,
        const Center(
          child: CircleAvatar(
            radius: 30,
            backgroundColor: Color(0x99000000),
            child: Icon(Icons.play_arrow_rounded, color: Colors.white, size: 36),
          ),
        ),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onDoubleTapDown: (d) => _tap = d.localPosition,
      onDoubleTap: _toggleZoom,
      child: InteractiveViewer(
        transformationController: _transform,
        minScale: 1,
        maxScale: 8,
        child: SizedBox.expand(child: _picture()),
      ),
    );
  }
}
