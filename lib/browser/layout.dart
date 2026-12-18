import 'package:material_ui/material_ui.dart';

/// How the panes are arranged: a tree of splits. A split puts its children
/// side by side ([Axis.horizontal]) or on top of each other
/// ([Axis.vertical]), sized by [SplitNode.weights].
sealed class LayoutNode {
  /// Pane ids in reading order.
  List<String> get panes;
}

class PaneNode extends LayoutNode {
  PaneNode(this.id);
  final String id;

  @override
  List<String> get panes => [id];
}

class SplitNode extends LayoutNode {
  SplitNode(this.axis, this.children, [List<double>? weights])
    : weights = weights ?? List.filled(children.length, 1.0, growable: true);

  final Axis axis;
  final List<LayoutNode> children;
  final List<double> weights;

  @override
  List<String> get panes => [for (final c in children) ...c.panes];
}

/// Layouts you can pick in one tap.
enum LayoutPreset {
  single('One', 1),
  columns2('Side by side', 2),
  rows2('Top and bottom', 2),
  columns3('Three columns', 3),
  onePlusTwo('One plus two', 3),
  grid2x2('2 x 2', 4),
  grid3x2('3 x 2', 6);

  const LayoutPreset(this.label, this.count);
  final String label;
  final int count;
}

class Layouts {
  /// Builds [preset] using [ids] (must have at least `preset.count` ids).
  static LayoutNode build(LayoutPreset preset, List<String> ids) {
    PaneNode p(int i) => PaneNode(ids[i]);
    switch (preset) {
      case LayoutPreset.single:
        return p(0);
      case LayoutPreset.columns2:
        return SplitNode(Axis.horizontal, [p(0), p(1)]);
      case LayoutPreset.rows2:
        return SplitNode(Axis.vertical, [p(0), p(1)]);
      case LayoutPreset.columns3:
        return SplitNode(Axis.horizontal, [p(0), p(1), p(2)]);
      case LayoutPreset.onePlusTwo:
        return SplitNode(Axis.horizontal, [
          p(0),
          SplitNode(Axis.vertical, [p(1), p(2)]),
        ], [1.4, 1]);
      case LayoutPreset.grid2x2:
        return SplitNode(Axis.vertical, [
          SplitNode(Axis.horizontal, [p(0), p(1)]),
          SplitNode(Axis.horizontal, [p(2), p(3)]),
        ]);
      case LayoutPreset.grid3x2:
        return SplitNode(Axis.vertical, [
          SplitNode(Axis.horizontal, [p(0), p(1), p(2)]),
          SplitNode(Axis.horizontal, [p(3), p(4), p(5)]),
        ]);
    }
  }

  /// Splits pane [target], putting [newId] after it along [axis] (or before
  /// it, when [before] is true). Returns the new root.
  static LayoutNode split(LayoutNode root, String target, String newId, Axis axis, {bool before = false}) {
    List<LayoutNode> pair(LayoutNode a) => before ? [PaneNode(newId), a] : [a, PaneNode(newId)];
    if (root is PaneNode) {
      return root.id == target ? SplitNode(axis, pair(root)) : root;
    }
    final node = root as SplitNode;
    for (var i = 0; i < node.children.length; i++) {
      final child = node.children[i];
      if (child is PaneNode && child.id == target) {
        if (node.axis == axis) {
          final half = node.weights[i] / 2;
          node.weights[i] = half;
          node.children.insert(before ? i : i + 1, PaneNode(newId));
          node.weights.insert(before ? i : i + 1, half);
        } else {
          node.children[i] = SplitNode(axis, pair(child));
        }
        return root;
      }
      if (child.panes.contains(target)) {
        node.children[i] = split(child, target, newId, axis, before: before);
        return root;
      }
    }
    return root;
  }

  /// Removes pane [target]; its space goes to its neighbours. The last pane can't be removed.
  static LayoutNode remove(LayoutNode root, String target) {
    if (root is PaneNode) return root;
    final node = root as SplitNode;
    for (var i = 0; i < node.children.length; i++) {
      final child = node.children[i];
      if (child is PaneNode && child.id == target) {
        node.children.removeAt(i);
        node.weights.removeAt(i);
        return node.children.length == 1 ? node.children.first : node;
      }
      if (child.panes.contains(target)) {
        node.children[i] = remove(child, target);
        return node;
      }
    }
    return node;
  }

  /// Moves the divider between children [i] and [i + 1] by [fraction] of the
  /// split's size, keeping each child at least [min] of it.
  static void resize(SplitNode node, int i, double fraction, {double min = 0.12}) {
    final total = node.weights.fold<double>(0, (a, b) => a + b);
    final a = node.weights[i] / total;
    final b = node.weights[i + 1] / total;
    final na = (a + fraction).clamp(min, a + b - min);
    node.weights[i] = na * total;
    node.weights[i + 1] = (a + b - na) * total;
  }

  /// Gives every child of every split the same size.
  static void even(LayoutNode node) {
    if (node is SplitNode) {
      for (var i = 0; i < node.weights.length; i++) {
        node.weights[i] = 1;
      }
      node.children.forEach(even);
    }
  }

  /// Where each pane sits, as a fraction of the whole screen (0 to 1).
  static Map<String, Rect> rects(LayoutNode node, [Rect area = const Rect.fromLTWH(0, 0, 1, 1)]) {
    if (node is PaneNode) return {node.id: area};
    final split = node as SplitNode;
    final total = split.weights.fold<double>(0, (a, b) => a + b);
    final out = <String, Rect>{};
    var start = 0.0;
    for (var i = 0; i < split.children.length; i++) {
      final share = split.weights[i] / total;
      final part = split.axis == Axis.horizontal
          ? Rect.fromLTWH(area.left + area.width * start, area.top, area.width * share, area.height)
          : Rect.fromLTWH(area.left, area.top + area.height * start, area.width, area.height * share);
      out.addAll(rects(split.children[i], part));
      start += share;
    }
    return out;
  }

  /// Plain names for where each pane is: Top, Bottom left, Right and so on.
  static Map<String, String> positionNames(LayoutNode root) {
    final r = rects(root);
    String axisName(double c, String a, String mid, String b) => c < 0.34 ? a : (c > 0.66 ? b : mid);
    final names = <String, String>{};
    for (final e in r.entries) {
      final c = e.value.center;
      final fullW = e.value.width > 0.9;
      final fullH = e.value.height > 0.9;
      final v = fullH ? '' : axisName(c.dy, 'top', 'middle', 'bottom');
      final h = fullW ? '' : axisName(c.dx, 'left', 'center', 'right');
      var name = [v, h].where((x) => x.isNotEmpty).join(' ');
      if (name.isEmpty) name = 'whole screen';
      names[e.key] = name[0].toUpperCase() + name.substring(1);
    }
    // Two panes can land on the same name in odd layouts; number those.
    final counts = <String, int>{};
    for (final n in names.values) {
      counts[n] = (counts[n] ?? 0) + 1;
    }
    final seen = <String, int>{};
    for (final id in root.panes) {
      final n = names[id]!;
      if (counts[n]! > 1) {
        seen[n] = (seen[n] ?? 0) + 1;
        names[id] = '$n ${seen[n]}';
      }
    }
    return names;
  }
}
