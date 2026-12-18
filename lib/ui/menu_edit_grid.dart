import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../core/scope.dart';
import '../core/theme.dart';
import 'menu_items.dart';

/// The menu's own edit mode: long-press and drag to move, the minus badge
/// hides an item, the plus badge brings it back, and tapping a name renames it.
class MenuEditGrid extends StatefulWidget {
  const MenuEditGrid({super.key, required this.onDone});

  final VoidCallback onDone;

  @override
  State<MenuEditGrid> createState() => _MenuEditGridState();
}

class _MenuEditGridState extends State<MenuEditGrid> {
  String? _dragging;
  String? _over;

  @override
  Widget build(BuildContext context) {
    final settings = Scope.of(context).settings;
    final c = context.colors;
    final text = Theme.of(context).textTheme;
    return ListenableBuilder(
      listenable: settings,
      builder: (context, _) {
        final items = MenuItems.ordered(settings.menuOrder);
        final shown = [for (final d in items) if (!settings.menuHidden.contains(d.id)) d];
        final hidden = [for (final d in items) if (settings.menuHidden.contains(d.id)) d];

        void moveTo(String id, String target) {
          final ids = [for (final d in items) d.id];
          final from = ids.indexOf(id);
          final to = ids.indexOf(target);
          if (from < 0 || to < 0 || from == to) return;
          // Take the target's place: after it when moving forward, before it when moving back.
          ids.removeAt(from);
          ids.insert(to, id);
          settings.update((s) => s.menuOrder = ids);
        }

        void moveToEnd(String id) {
          final ids = [for (final d in items) d.id]..remove(id);
          final lastShown = shown.isEmpty ? -1 : ids.indexOf(shown.last.id);
          ids.insert(lastShown + 1, id);
          settings.update((s) => s.menuOrder = ids);
        }

        void setHidden(String id, bool hide) {
          HapticFeedback.selectionClick();
          settings.update((s) {
            final set = {...s.menuHidden};
            hide ? set.add(id) : set.remove(id);
            s.menuHidden = set;
          });
        }

        return LayoutBuilder(
          builder: (context, box) {
            final cols = (box.maxWidth / 88).floor().clamp(4, 6);
            final w = box.maxWidth / cols;
            Widget tile(MenuDef d, {required bool isHidden}) {
              final label = settings.menuLabels[d.id] ?? d.label;
              final face = _EditTile(
                def: d,
                label: label,
                badge: isHidden ? Icons.add_circle_rounded : Icons.remove_circle_rounded,
                badgeColor: isHidden ? c.primary : c.error,
                dim: isHidden,
                highlight: _over == d.id,
                onBadge: () => setHidden(d.id, !isHidden),
                onRename: () => _rename(context, d, label),
              );
              if (isHidden) return SizedBox(width: w, child: face);
              return SizedBox(
                width: w,
                child: DragTarget<String>(
                  onWillAcceptWithDetails: (det) {
                    if (det.data == d.id) return false;
                    setState(() => _over = d.id);
                    return true;
                  },
                  onLeave: (_) => setState(() => _over = null),
                  onAcceptWithDetails: (det) {
                    setState(() => _over = null);
                    HapticFeedback.lightImpact();
                    moveTo(det.data, d.id);
                  },
                  builder: (context, _, _) => LongPressDraggable<String>(
                    data: d.id,
                    hapticFeedbackOnStart: true,
                    onDragStarted: () => setState(() => _dragging = d.id),
                    onDragEnd: (_) => setState(() => _dragging = null),
                    feedback: Material(
                      color: Colors.transparent,
                      child: Transform.scale(
                        scale: 1.1,
                        child: SizedBox(width: w, child: _EditTile(def: d, label: label, lifted: true)),
                      ),
                    ),
                    childWhenDragging: Opacity(opacity: 0.25, child: face),
                    child: AnimatedScale(
                      duration: const Duration(milliseconds: 160),
                      scale: _dragging != null && _dragging != d.id ? 0.96 : 1,
                      child: face,
                    ),
                  ),
                ),
              );
            }

            return ConstrainedBox(
              constraints: BoxConstraints(maxHeight: MediaQuery.sizeOf(context).height * 0.55),
              child: SingleChildScrollView(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Padding(
                      padding: const EdgeInsets.fromLTRB(8, 4, 8, 8),
                      child: Text(
                        'Hold and drag to move. Tap a name to rename it.',
                        style: text.bodySmall?.copyWith(color: c.onSurfaceVariant),
                      ),
                    ),
                    Wrap(children: [for (final d in shown) tile(d, isHidden: false)]),
                    DragTarget<String>(
                      onAcceptWithDetails: (det) => moveToEnd(det.data),
                      builder: (context, cand, _) => AnimatedContainer(
                        duration: const Duration(milliseconds: 160),
                        height: _dragging == null ? 0 : 40,
                        margin: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
                        alignment: Alignment.center,
                        decoration: BoxDecoration(
                          borderRadius: BorderRadius.circular(14),
                          border: _dragging == null
                              ? null
                              : Border.all(color: cand.isEmpty ? c.outlineVariant : c.primary),
                        ),
                        child: _dragging == null
                            ? null
                            : Text('Drop here to move to the end', style: text.labelMedium),
                      ),
                    ),
                    if (hidden.isNotEmpty) ...[
                      Padding(
                        padding: const EdgeInsets.fromLTRB(8, 12, 8, 4),
                        child: Text('Hidden', style: text.titleSmall?.copyWith(color: c.onSurfaceVariant)),
                      ),
                      Wrap(children: [for (final d in hidden) tile(d, isHidden: true)]),
                    ],
                    Padding(
                      padding: const EdgeInsets.fromLTRB(4, 8, 4, 0),
                      child: Row(
                        children: [
                          TextButton(
                            onPressed: () => settings.update((s) {
                              s.menuOrder = const [];
                              s.menuHidden = const {};
                              s.menuLabels = const {};
                            }),
                            child: const Text('Reset'),
                          ),
                          const Spacer(),
                          FilledButton.icon(
                            onPressed: widget.onDone,
                            icon: const Icon(Icons.check_rounded),
                            label: const Text('Done'),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
            );
          },
        );
      },
    );
  }

  Future<void> _rename(BuildContext context, MenuDef d, String current) async {
    final settings = Scope.of(context).settings;
    final field = TextEditingController(text: current);
    final result = await showDialog<String>(
      context: context,
      builder: (dialog) => AlertDialog(
        icon: Icon(d.icon),
        title: const Text('Rename'),
        content: TextField(
          controller: field,
          autofocus: true,
          maxLength: 18,
          textCapitalization: TextCapitalization.sentences,
          decoration: InputDecoration(helperText: 'Default: ${d.label}'),
          onSubmitted: (v) => Navigator.pop(dialog, v),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(dialog, ''), child: const Text('Use default')),
          FilledButton(onPressed: () => Navigator.pop(dialog, field.text), child: const Text('Save')),
        ],
      ),
    );
    field.dispose();
    if (result == null) return;
    final name = result.trim();
    settings.update((s) {
      final labels = {...s.menuLabels};
      if (name.isEmpty || name == d.label) {
        labels.remove(d.id);
      } else {
        labels[d.id] = name;
      }
      s.menuLabels = labels;
    });
  }
}

class _EditTile extends StatelessWidget {
  const _EditTile({
    required this.def,
    required this.label,
    this.badge,
    this.badgeColor,
    this.onBadge,
    this.onRename,
    this.dim = false,
    this.highlight = false,
    this.lifted = false,
  });

  final MenuDef def;
  final String label;
  final IconData? badge;
  final Color? badgeColor;
  final VoidCallback? onBadge;
  final VoidCallback? onRename;
  final bool dim;
  final bool highlight;
  final bool lifted;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 6),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          SizedBox(
            width: 60,
            height: 56,
            child: Stack(
              clipBehavior: Clip.none,
              alignment: Alignment.center,
              children: [
                AnimatedContainer(
                  duration: const Duration(milliseconds: 160),
                  width: 48,
                  height: 48,
                  decoration: BoxDecoration(
                    color: highlight ? c.primaryContainer : c.surfaceContainerHighest,
                    borderRadius: BorderRadius.circular(16),
                    border: highlight ? Border.all(color: c.primary, width: 2) : null,
                    boxShadow: lifted
                        ? [BoxShadow(color: c.shadow.withValues(alpha: 0.25), blurRadius: 12, offset: const Offset(0, 4))]
                        : null,
                  ),
                  child: Icon(def.icon, color: dim ? c.outline : c.onSurfaceVariant),
                ),
                if (badge != null)
                  Positioned(
                    top: -4,
                    right: -2,
                    child: GestureDetector(
                      onTap: onBadge,
                      child: Container(
                        decoration: BoxDecoration(color: c.surface, shape: BoxShape.circle),
                        child: Icon(badge, size: 22, color: badgeColor),
                      ),
                    ),
                  ),
              ],
            ),
          ),
          const SizedBox(height: 4),
          GestureDetector(
            onTap: onRename,
            child: Text(
              label,
              textAlign: TextAlign.center,
              maxLines: 2,
              style: Theme.of(context).textTheme.labelSmall?.copyWith(
                    color: dim ? c.outline : null,
                    decoration: onRename == null ? null : TextDecoration.underline,
                    decorationStyle: TextDecorationStyle.dotted,
                  ),
            ),
          ),
        ],
      ),
    );
  }
}
