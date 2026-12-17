import 'dart:async';

import 'package:material_ui/material_ui.dart';

import '../core/scope.dart';
import '../core/theme.dart';

/// Downloaded and dropped files. Long-press one to drag it into another app.
class DownloadsSheet extends StatefulWidget {
  const DownloadsSheet({super.key});

  @override
  State<DownloadsSheet> createState() => _DownloadsSheetState();
}

class _DownloadsSheetState extends State<DownloadsSheet> {
  List<Map<String, dynamic>> _items = [];
  StreamSubscription<Map<String, dynamic>>? _sub;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_sub != null) return;
    final browser = Scope.of(context).browser;
    _sub = browser.ui.listen((e) {
      if (e['type'] != 'download') return;
      setState(() {
        final i = _items.indexWhere((x) => x['id'] == e['id']);
        if (i >= 0) {
          _items[i] = e;
        } else {
          _items.insert(0, e);
        }
      });
    });
    _load();
  }

  Future<void> _load() async {
    final list = await Scope.of(context).browser.native.call<List<Object?>>('downloads');
    if (!mounted || list == null) return;
    setState(() => _items = [for (final m in list) Map<String, dynamic>.from(m as Map)]);
  }

  @override
  void dispose() {
    _sub?.cancel();
    super.dispose();
  }

  IconData _icon(String mime) {
    if (mime.startsWith('image/')) return Icons.image_outlined;
    if (mime.startsWith('video/')) return Icons.movie_outlined;
    if (mime.startsWith('audio/')) return Icons.music_note_outlined;
    if (mime.contains('pdf')) return Icons.picture_as_pdf_outlined;
    if (mime.contains('zip') || mime.contains('compressed')) return Icons.folder_zip_outlined;
    return Icons.insert_drive_file_outlined;
  }

  String _size(num bytes) {
    if (bytes <= 0) return '';
    const units = ['B', 'KB', 'MB', 'GB'];
    var v = bytes.toDouble();
    var u = 0;
    while (v >= 1024 && u < units.length - 1) {
      v /= 1024;
      u++;
    }
    return '${v.toStringAsFixed(u == 0 ? 0 : 1)} ${units[u]}';
  }

  @override
  Widget build(BuildContext context) {
    final native = Scope.of(context).browser.native;
    return DraggableScrollableSheet(
      expand: false,
      initialChildSize: 0.6,
      maxChildSize: 0.95,
      builder: (context, scroll) => Column(
        children: [
          ListTile(
            title: Text('Files', style: Theme.of(context).textTheme.titleLarge),
            subtitle: const Text(
              'Downloads and files you drop on secur-ify. Long-press a file to drag it into an app beside this one.',
            ),
          ),
          Expanded(
            child: _items.isEmpty
                ? const Center(child: Text('No files yet'))
                : ListView.builder(
                    controller: scroll,
                    itemCount: _items.length,
                    itemBuilder: (context, i) {
                      final d = _items[i];
                      final id = d['id'] as String;
                      final status = d['status'] as String? ?? 'done';
                      final total = (d['total'] as num?) ?? 0;
                      final received = (d['received'] as num?) ?? 0;
                      final done = status == 'done';
                      return GestureDetector(
                        onLongPressStart: done ? (_) => native.call<bool>('downloadDrag', {'id': id}) : null,
                        child: ListTile(
                          leading: CircleAvatar(
                            backgroundColor: context.colors.primaryContainer,
                            child: Icon(_icon(d['mime'] as String? ?? ''), color: context.colors.onPrimaryContainer),
                          ),
                          title: Text(d['name'] as String? ?? id, maxLines: 1, overflow: TextOverflow.ellipsis),
                          subtitle: switch (status) {
                            'running' => LinearProgressIndicator(
                              value: total > 0 ? (received / total).clamp(0.0, 1.0).toDouble() : null,
                            ),
                            'failed' => const Text('Failed'),
                            'cancelled' => const Text('Cancelled'),
                            _ => Text(_size(total)),
                          },
                          onTap: done ? () => native.call<void>('downloadOpen', {'id': id}) : null,
                          trailing: PopupMenuButton<String>(
                            onSelected: (v) async {
                              await native.call<void>(v, {'id': id});
                              if (v == 'downloadDelete' || v == 'downloadCancel') {
                                setState(() => _items.removeWhere((x) => x['id'] == id));
                              }
                            },
                            itemBuilder: (_) => [
                              if (done) const PopupMenuItem(value: 'downloadOpen', child: Text('Open')),
                              if (done) const PopupMenuItem(value: 'downloadShare', child: Text('Share')),
                              if (status == 'running')
                                const PopupMenuItem(value: 'downloadCancel', child: Text('Cancel')),
                              const PopupMenuItem(value: 'downloadDelete', child: Text('Delete')),
                            ],
                          ),
                        ),
                      );
                    },
                  ),
          ),
        ],
      ),
    );
  }
}
