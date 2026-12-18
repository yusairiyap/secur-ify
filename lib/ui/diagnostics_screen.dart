import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../core/diagnostics.dart';
import '../core/scope.dart';
import '../core/theme.dart';
import 'settings_screen.dart';

/// Settings > Diagnostics: the app's own log of errors, with times, ready to
/// copy into a message.
class DiagnosticsScreen extends StatefulWidget {
  const DiagnosticsScreen({super.key});

  @override
  State<DiagnosticsScreen> createState() => _DiagnosticsScreenState();
}

class _DiagnosticsScreenState extends State<DiagnosticsScreen> {
  final _diag = Diagnostics.instance;
  String _filter = 'all';
  final Set<DiagEntry> _open = {};

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      final native = Scope.of(context).browser.native;
      _diag.importNative(() => native.call<String>('diagnosticsTake'));
    });
  }

  Map<String, String> _about() {
    final scope = Scope.of(context);
    final s = scope.settings;
    return {
      'Network': s.networkMode,
      'Tabs open': '${scope.browser.tabs.length}',
      'Panes': '${scope.browser.panes.length}',
      'Bottom navigation bar': s.bottomBar ? 'on' : 'off',
    };
  }

  Future<void> _copy({required bool errorsOnly}) async {
    await Clipboard.setData(ClipboardData(text: _diag.exportText(errorsOnly: errorsOnly, about: _about())));
    if (mounted) context.toast(errorsOnly ? 'Errors copied' : 'Log copied');
  }

  Future<void> _share() => Scope.of(context).browser.native.call<void>('share', {
    'text': _diag.exportText(about: _about()),
  });

  Future<void> _clear() async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (d) => AlertDialog(
        title: const Text('Clear the log?'),
        content: const Text('Every entry is removed from this phone.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(d, false), child: const Text('Keep')),
          FilledButton(onPressed: () => Navigator.pop(d, true), child: const Text('Clear')),
        ],
      ),
    );
    if (ok == true) await _diag.clear();
  }

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    final text = Theme.of(context).textTheme;
    return Scaffold(
      appBar: AppBar(
        title: const Text('Diagnostics'),
        actions: [
          IconButton(tooltip: 'Share log', onPressed: _share, icon: const Icon(Icons.share_rounded)),
          IconButton(tooltip: 'Clear log', onPressed: _clear, icon: const Icon(Icons.delete_sweep_outlined)),
        ],
      ),
      body: ListenableBuilder(
        listenable: _diag,
        builder: (context, _) {
          final all = _diag.entries.reversed.toList();
          final errors = all.where((e) => e.level == 'error').length;
          final warnings = all.where((e) => e.level == 'warning').length;
          final shown = switch (_filter) {
            'error' => all.where((e) => e.level == 'error').toList(),
            'warning' => all.where((e) => e.level == 'warning').toList(),
            _ => all,
          };
          return CustomScrollView(
            slivers: [
              SliverToBoxAdapter(
                child: Padding(
                  padding: const EdgeInsets.fromLTRB(16, 4, 16, 4),
                  child: Row(
                    children: [
                      _Count(value: errors, label: 'Errors', color: c.error),
                      const SizedBox(width: 10),
                      _Count(value: warnings, label: 'Warnings', color: const Color(0xFFE29A12)),
                      const SizedBox(width: 10),
                      _Count(value: all.length, label: 'Entries', color: c.primary),
                    ],
                  ),
                ),
              ),
              SliverToBoxAdapter(
                child: SettingsGroup(children: [
                  SwitchListTile(
                    secondary: const Icon(Icons.receipt_long_rounded),
                    title: const Text('Keep a diagnostic log'),
                    subtitle: const Text('Errors from the app, pages, Tor and downloads, with times. Stays on this phone'),
                    value: _diag.enabled,
                    onChanged: _diag.setEnabled,
                  ),
                  SwitchListTile(
                    secondary: const Icon(Icons.timer_outlined),
                    title: const Text('Log each startup step'),
                    subtitle: const Text('Adds how long starting takes, to find slow or stuck starts'),
                    value: _diag.detailed,
                    onChanged: _diag.enabled ? _diag.setDetailed : null,
                  ),
                ]),
              ),
              SliverToBoxAdapter(
                child: Padding(
                  padding: const EdgeInsets.fromLTRB(16, 8, 16, 4),
                  child: Row(
                    children: [
                      Expanded(
                        child: FilledButton.tonalIcon(
                          onPressed: all.isEmpty ? null : () => _copy(errorsOnly: false),
                          icon: const Icon(Icons.copy_rounded),
                          label: const Text('Copy log'),
                        ),
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: OutlinedButton.icon(
                          onPressed: errors == 0 ? null : () => _copy(errorsOnly: true),
                          icon: const Icon(Icons.error_outline_rounded),
                          label: const Text('Copy errors'),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
              SliverToBoxAdapter(
                child: Padding(
                  padding: const EdgeInsets.fromLTRB(16, 8, 16, 8),
                  child: Wrap(
                    spacing: 8,
                    children: [
                      for (final (id, label) in const [('all', 'All'), ('error', 'Errors'), ('warning', 'Warnings')])
                        ChoiceChip(
                          label: Text(label),
                          selected: _filter == id,
                          onSelected: (_) => setState(() => _filter = id),
                        ),
                    ],
                  ),
                ),
              ),
              if (shown.isEmpty)
                SliverFillRemaining(
                  hasScrollBody: false,
                  child: Center(
                    child: Padding(
                      padding: const EdgeInsets.all(32),
                      child: Column(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          Icon(Icons.check_circle_outline_rounded, size: 48, color: c.outline),
                          const SizedBox(height: 12),
                          Text('Nothing logged', style: text.titleMedium),
                          const SizedBox(height: 4),
                          Text(
                            'If something goes wrong, it shows up here with the time it happened.',
                            textAlign: TextAlign.center,
                            style: text.bodyMedium?.copyWith(color: c.onSurfaceVariant),
                          ),
                        ],
                      ),
                    ),
                  ),
                )
              else
                SliverPadding(
                  padding: const EdgeInsets.fromLTRB(12, 0, 12, 32),
                  sliver: SliverList.builder(
                    itemCount: shown.length,
                    itemBuilder: (context, i) {
                      final e = shown[i];
                      return _EntryTile(
                        entry: e,
                        open: _open.contains(e),
                        onTap: () => setState(() {
                          if (!_open.remove(e)) _open.add(e);
                        }),
                        onCopy: () async {
                          await Clipboard.setData(ClipboardData(text: e.asText()));
                          if (context.mounted) context.toast('Entry copied');
                        },
                      );
                    },
                  ),
                ),
            ],
          );
        },
      ),
    );
  }
}

class _Count extends StatelessWidget {
  const _Count({required this.value, required this.label, required this.color});

  final int value;
  final String label;
  final Color color;

  @override
  Widget build(BuildContext context) {
    final text = Theme.of(context).textTheme;
    return Expanded(
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
        decoration: BoxDecoration(
          color: color.withValues(alpha: 0.12),
          borderRadius: BorderRadius.circular(20),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('$value', style: text.headlineSmall?.copyWith(color: color, fontWeight: FontWeight.w700)),
            Text(label, style: text.labelMedium?.copyWith(color: context.colors.onSurfaceVariant)),
          ],
        ),
      ),
    );
  }
}

class _EntryTile extends StatelessWidget {
  const _EntryTile({required this.entry, required this.open, required this.onTap, required this.onCopy});

  final DiagEntry entry;
  final bool open;
  final VoidCallback onTap;
  final VoidCallback onCopy;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    final text = Theme.of(context).textTheme;
    final color = switch (entry.level) {
      'error' => c.error,
      'warning' => const Color(0xFFE29A12),
      _ => c.primary,
    };
    final icon = switch (entry.level) {
      'error' => Icons.error_rounded,
      'warning' => Icons.warning_amber_rounded,
      _ => Icons.info_outline_rounded,
    };
    final t = entry.time.toLocal();
    String two(int n) => n.toString().padLeft(2, '0');
    final day = '${t.year}-${two(t.month)}-${two(t.day)}';
    final time = '${two(t.hour)}:${two(t.minute)}:${two(t.second)}';
    return Padding(
      padding: const EdgeInsets.only(bottom: 6),
      child: Material(
        color: c.surfaceContainerLow,
        borderRadius: BorderRadius.circular(18),
        clipBehavior: Clip.antiAlias,
        child: InkWell(
          onTap: entry.detail == null ? null : onTap,
          onLongPress: onCopy,
          child: Padding(
            padding: const EdgeInsets.fromLTRB(12, 10, 12, 10),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Icon(icon, color: color, size: 20),
                const SizedBox(width: 10),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          Text(time, style: text.labelMedium?.copyWith(fontWeight: FontWeight.w700)),
                          const SizedBox(width: 6),
                          Text(day, style: text.labelSmall?.copyWith(color: c.onSurfaceVariant)),
                          const Spacer(),
                          Container(
                            padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
                            decoration: BoxDecoration(
                              color: c.surfaceContainerHighest,
                              borderRadius: BorderRadius.circular(8),
                            ),
                            child: Text(entry.source, style: text.labelSmall),
                          ),
                        ],
                      ),
                      const SizedBox(height: 4),
                      Text(entry.message, style: text.bodyMedium),
                      if (entry.detail != null && open) ...[
                        const SizedBox(height: 8),
                        Container(
                          width: double.infinity,
                          padding: const EdgeInsets.all(10),
                          decoration: BoxDecoration(
                            color: c.surfaceContainerHighest,
                            borderRadius: BorderRadius.circular(12),
                          ),
                          child: SelectableText(
                            entry.detail!,
                            style: const TextStyle(fontFamily: 'monospace', fontSize: 11.5, height: 1.35),
                          ),
                        ),
                      ] else if (entry.detail != null)
                        Padding(
                          padding: const EdgeInsets.only(top: 4),
                          child: Text('Tap for details · hold to copy', style: text.labelSmall?.copyWith(color: c.outline)),
                        ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
