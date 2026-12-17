import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../browser/layout.dart';

/// Draws a [LayoutNode] tree. Drag a divider to resize, double-tap it to make
/// the panes even again.
class SplitView extends StatefulWidget {
  const SplitView({
    super.key,
    required this.node,
    required this.paneBuilder,
    this.paneKeys,
    this.gap = 10,
    this.live = true,
  });

  final LayoutNode node;
  final Widget Function(String paneId) paneBuilder;

  /// Keeps each pane's widgets (and its page) alive when the layout changes shape.
  final Map<String, GlobalKey>? paneKeys;
  final double gap;

  /// True: panes resize as a divider moves. False: an outline follows the
  /// finger and the panes resize once, when it lets go (smoother with pages).
  final bool live;

  @override
  State<SplitView> createState() => _SplitViewState();
}

class _SplitViewState extends State<SplitView> {
  /// The divider being dragged in outline mode: its split, index and travel.
  SplitNode? _dragNode;
  int _dragIndex = 0;
  double _dragDelta = 0;

  @override
  Widget build(BuildContext context) => _build(widget.node);

  Widget _build(LayoutNode node) {
    switch (node) {
      case PaneNode():
        final key = widget.paneKeys?.putIfAbsent(node.id, GlobalKey.new);
        return KeyedSubtree(
          key: key ?? ValueKey('pane-${node.id}'),
          child: widget.paneBuilder(node.id),
        );
      case SplitNode():
        return LayoutBuilder(
          builder: (context, constraints) {
            final horizontal = node.axis == Axis.horizontal;
            final extent = (horizontal ? constraints.maxWidth : constraints.maxHeight) -
                widget.gap * (node.children.length - 1);
            final safeExtent = extent.clamp(1.0, double.infinity);
            final total = node.weights.fold<double>(0, (a, b) => a + b);
            final children = <Widget>[];
            for (var i = 0; i < node.children.length; i++) {
              final flex = (node.weights[i] / total * 10000).round().clamp(1, 10000);
              children.add(Expanded(flex: flex, child: _build(node.children[i])));
              if (i < node.children.length - 1) {
                children.add(
                  _Divider(
                    axis: node.axis,
                    size: widget.gap,
                    onStart: () {
                      if (widget.live) return;
                      setState(() {
                        _dragNode = node;
                        _dragIndex = i;
                        _dragDelta = 0;
                      });
                    },
                    onDrag: (delta) {
                      if (widget.live) {
                        setState(() => Layouts.resize(node, i, delta / safeExtent));
                      } else if (_dragNode == node) {
                        setState(() => _dragDelta = _clampDelta(node, i, _dragDelta + delta, safeExtent));
                      }
                    },
                    onEnd: () {
                      if (_dragNode != node) return;
                      setState(() {
                        Layouts.resize(node, _dragIndex, _dragDelta / safeExtent);
                        _dragNode = null;
                        _dragDelta = 0;
                      });
                    },
                    onReset: () => setState(() {
                      for (var j = 0; j < node.weights.length; j++) {
                        node.weights[j] = 1;
                      }
                    }),
                  ),
                );
              }
            }
            final flexBox = Flex(direction: node.axis, children: children);
            // The tree keeps the same shape whether or not a drag is under
            // way, so the divider being dragged keeps its gesture.
            return Stack(
              children: [
                Positioned.fill(child: flexBox),
                if (_dragNode == node)
                  Positioned.fill(
                  child: IgnorePointer(
                    child: CustomPaint(
                      painter: _OutlinePainter(
                        axis: node.axis,
                        weights: List.of(node.weights),
                        index: _dragIndex,
                        delta: _dragDelta,
                        gap: widget.gap,
                        color: Theme.of(context).colorScheme.primary,
                      ),
                    ),
                  ),
                ),
              ],
            );
          },
        );
    }
  }

  /// Keeps the outline within the sizes [Layouts.resize] allows (12% at least).
  double _clampDelta(SplitNode node, int i, double delta, double extent) {
    final total = node.weights.fold<double>(0, (a, b) => a + b);
    final a = node.weights[i] / total;
    final b = node.weights[i + 1] / total;
    final na = (a + delta / extent).clamp(0.12, a + b - 0.12);
    return (na - a) * extent;
  }
}

/// Outline mode: the two panes beside the dragged divider, at their new sizes.
class _OutlinePainter extends CustomPainter {
  _OutlinePainter({
    required this.axis,
    required this.weights,
    required this.index,
    required this.delta,
    required this.gap,
    required this.color,
  });

  final Axis axis;
  final List<double> weights;
  final int index;
  final double delta;
  final double gap;
  final Color color;

  @override
  void paint(Canvas canvas, Size size) {
    final horizontal = axis == Axis.horizontal;
    final full = horizontal ? size.width : size.height;
    final cross = horizontal ? size.height : size.width;
    final extent = full - gap * (weights.length - 1);
    final total = weights.fold<double>(0, (a, b) => a + b);
    double startOf(int i) {
      var pos = 0.0;
      for (var j = 0; j < i; j++) {
        pos += weights[j] / total * extent + gap;
      }
      return pos;
    }

    final start = startOf(index);
    final end = startOf(index + 1) + weights[index + 1] / total * extent;
    final split = startOf(index) + weights[index] / total * extent + delta;
    Rect span(double a, double b) =>
        horizontal ? Rect.fromLTWH(a, 0, b - a, cross) : Rect.fromLTWH(0, a, cross, b - a);

    final fill = Paint()..color = color.withValues(alpha: 0.10);
    final stroke = Paint()
      ..color = color
      ..style = PaintingStyle.stroke
      ..strokeWidth = 2.5;
    for (final r in [span(start, split), span(split + gap, end)]) {
      final rr = RRect.fromRectAndRadius(r.deflate(2), const Radius.circular(10));
      canvas.drawRRect(rr, fill);
      canvas.drawRRect(rr, stroke);
    }
    final bar = Paint()..color = color;
    final mid = split + gap / 2;
    final barRect = horizontal
        ? Rect.fromCenter(center: Offset(mid, cross / 2), width: 6, height: 64)
        : Rect.fromCenter(center: Offset(cross / 2, mid), width: 64, height: 6);
    canvas.drawRRect(RRect.fromRectAndRadius(barRect, const Radius.circular(4)), bar);
  }

  @override
  bool shouldRepaint(_OutlinePainter old) =>
      old.delta != delta || old.index != index || old.color != color || old.axis != axis;
}

class _Divider extends StatefulWidget {
  const _Divider({
    required this.axis,
    required this.size,
    required this.onStart,
    required this.onDrag,
    required this.onEnd,
    required this.onReset,
  });

  final Axis axis;
  final double size;
  final VoidCallback onStart;
  final ValueChanged<double> onDrag;
  final VoidCallback onEnd;
  final VoidCallback onReset;

  @override
  State<_Divider> createState() => _DividerState();
}

class _DividerState extends State<_Divider> {
  bool _active = false;

  @override
  Widget build(BuildContext context) {
    final horizontal = widget.axis == Axis.horizontal;
    final color = Theme.of(context).colorScheme;
    void start() {
      HapticFeedback.selectionClick();
      setState(() => _active = true);
      widget.onStart();
    }

    void end() {
      setState(() => _active = false);
      widget.onEnd();
    }

    final handle = AnimatedContainer(
      duration: const Duration(milliseconds: 150),
      width: horizontal ? (_active ? 6 : 4) : (_active ? 56 : 36),
      height: horizontal ? (_active ? 56 : 36) : (_active ? 6 : 4),
      decoration: BoxDecoration(
        color: _active ? color.primary : color.outlineVariant,
        borderRadius: BorderRadius.circular(4),
      ),
    );

    return MouseRegion(
      cursor: horizontal ? SystemMouseCursors.resizeColumn : SystemMouseCursors.resizeRow,
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onDoubleTap: widget.onReset,
        onHorizontalDragStart: horizontal ? (_) => start() : null,
        onHorizontalDragUpdate: horizontal ? (d) => widget.onDrag(d.primaryDelta ?? 0) : null,
        onHorizontalDragEnd: horizontal ? (_) => end() : null,
        onHorizontalDragCancel: horizontal ? end : null,
        onVerticalDragStart: horizontal ? null : (_) => start(),
        onVerticalDragUpdate: horizontal ? null : (d) => widget.onDrag(d.primaryDelta ?? 0),
        onVerticalDragEnd: horizontal ? null : (_) => end(),
        onVerticalDragCancel: horizontal ? null : end,
        child: SizedBox(
          width: horizontal ? widget.size : double.infinity,
          height: horizontal ? double.infinity : widget.size,
          child: OverflowBox(
            maxWidth: horizontal ? 24 : double.infinity,
            maxHeight: horizontal ? double.infinity : 24,
            child: Center(child: handle),
          ),
        ),
      ),
    );
  }
}
