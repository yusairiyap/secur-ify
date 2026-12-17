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
  });

  final LayoutNode node;
  final Widget Function(String paneId) paneBuilder;

  /// Keeps each pane's widgets (and its page) alive when the layout changes shape.
  final Map<String, GlobalKey>? paneKeys;
  final double gap;

  @override
  State<SplitView> createState() => _SplitViewState();
}

class _SplitViewState extends State<SplitView> {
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
                    onDrag: (delta) => setState(
                      () => Layouts.resize(node, i, delta / extent.clamp(1, double.infinity)),
                    ),
                    onReset: () => setState(() {
                      for (var j = 0; j < node.weights.length; j++) {
                        node.weights[j] = 1;
                      }
                    }),
                  ),
                );
              }
            }
            return Flex(direction: node.axis, children: children);
          },
        );
    }
  }
}

class _Divider extends StatefulWidget {
  const _Divider({
    required this.axis,
    required this.size,
    required this.onDrag,
    required this.onReset,
  });

  final Axis axis;
  final double size;
  final ValueChanged<double> onDrag;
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
    }

    void end() => setState(() => _active = false);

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
        onVerticalDragStart: horizontal ? null : (_) => start(),
        onVerticalDragUpdate: horizontal ? null : (d) => widget.onDrag(d.primaryDelta ?? 0),
        onVerticalDragEnd: horizontal ? null : (_) => end(),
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
