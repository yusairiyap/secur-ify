import 'package:material_ui/material_ui.dart';

import '../core/scope.dart';
import '../core/theme.dart';
import 'menu_items.dart';

Future<void> openMenuEditor(BuildContext context) => Navigator.of(context).push(
  MaterialPageRoute<void>(builder: (_) => const MenuEditorScreen()),
);

/// Reorder, hide and rename the page menu's items.
class MenuEditorScreen extends StatelessWidget {
  const MenuEditorScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final settings = Scope.of(context).settings;
    return ListenableBuilder(
      listenable: settings,
      builder: (context, _) {
        final items = MenuItems.ordered(settings.menuOrder);
        final shown = items.where((d) => !settings.menuHidden.contains(d.id)).length;
        final c = context.colors;
        final text = Theme.of(context).textTheme;

        void save(List<String> order) => settings.update((s) => s.menuOrder = order);

        return Scaffold(
          appBar: AppBar(
            title: const Text('Edit menu'),
            actions: [
              TextButton(
                onPressed: () => settings.update((s) {
                  s.menuOrder = const [];
                  s.menuHidden = const {};
                  s.menuLabels = const {};
                }),
                child: const Text('Reset'),
              ),
              const SizedBox(width: 8),
            ],
          ),
          body: ReorderableListView.builder(
            padding: const EdgeInsets.fromLTRB(12, 0, 12, 32),
            header: Padding(
              padding: const EdgeInsets.fromLTRB(8, 4, 8, 12),
              child: Text(
                '$shown of ${items.length} showing. Drag the handle to move an item, '
                'tap its name to rename it, and use the switch to show or hide it.',
                style: text.bodyMedium?.copyWith(color: c.onSurfaceVariant),
              ),
            ),
            itemCount: items.length,
            buildDefaultDragHandles: false,
            onReorder: (from, to) {
              final ids = [for (final d in items) d.id];
              if (to > from) to -= 1;
              ids.insert(to, ids.removeAt(from));
              save(ids);
            },
            proxyDecorator: (child, _, anim) => Material(
              elevation: 6,
              color: c.surfaceContainerHighest,
              borderRadius: BorderRadius.circular(20),
              child: child,
            ),
            itemBuilder: (context, i) {
              final d = items[i];
              final visible = !settings.menuHidden.contains(d.id);
              final label = settings.menuLabels[d.id] ?? d.label;
              return Padding(
                key: ValueKey(d.id),
                padding: const EdgeInsets.symmetric(vertical: 3),
                child: Material(
                  color: visible ? c.surfaceContainerLow : c.surface,
                  borderRadius: BorderRadius.circular(20),
                  child: ListTile(
                    contentPadding: const EdgeInsets.only(left: 6, right: 4),
                    shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(20)),
                    leading: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        ReorderableDragStartListener(
                          index: i,
                          child: Padding(
                            padding: const EdgeInsets.all(8),
                            child: Icon(Icons.drag_indicator_rounded, color: c.outline),
                          ),
                        ),
                        AnimatedOpacity(
                          duration: const Duration(milliseconds: 180),
                          opacity: visible ? 1 : 0.4,
                          child: Container(
                            width: 40,
                            height: 40,
                            decoration: BoxDecoration(
                              color: c.secondaryContainer,
                              borderRadius: BorderRadius.circular(14),
                            ),
                            child: Icon(d.icon, size: 22, color: c.onSecondaryContainer),
                          ),
                        ),
                      ],
                    ),
                    title: Text(
                      label,
                      style: TextStyle(color: visible ? null : c.onSurfaceVariant),
                    ),
                    subtitle: d.note == null && label == d.label
                        ? null
                        : Text(
                            [if (label != d.label) 'Was ${d.label}', ?d.note].join(' · '),
                            style: text.bodySmall?.copyWith(color: c.onSurfaceVariant),
                          ),
                    onTap: () => _rename(context, d, label),
                    trailing: Switch(
                      value: visible,
                      onChanged: (on) => settings.update((s) {
                        final hidden = {...s.menuHidden};
                        on ? hidden.remove(d.id) : hidden.add(d.id);
                        s.menuHidden = hidden;
                      }),
                    ),
                  ),
                ),
              );
            },
          ),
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
