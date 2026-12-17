import 'dart:async';
import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../browser/native.dart';
import '../core/scope.dart';
import '../core/theme.dart';

enum _Kind { all, images, videos, docs, other }

/// Downloaded and dropped files, as a grid of previews. Long-press a file to
/// drag it into another app.
class DownloadsSheet extends StatefulWidget {
  const DownloadsSheet({super.key});

  @override
  State<DownloadsSheet> createState() => _DownloadsSheetState();
}

class _DownloadsSheetState extends State<DownloadsSheet> {
  List<Map<String, dynamic>> _items = [];
  StreamSubscription<Map<String, dynamic>>? _sub;
  _Kind _kind = _Kind.all;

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

  static _Kind kindOf(Map<String, dynamic> d) {
    final mime = d['mime'] as String? ?? '';
    if (mime.startsWith('image/')) return _Kind.images;
    if (mime.startsWith('video/')) return _Kind.videos;
    if (mime.contains('pdf') || mime.startsWith('text/') || mime.contains('document') ||
        mime.contains('sheet') || mime.contains('presentation') || mime.contains('msword')) {
      return _Kind.docs;
    }
    return _Kind.other;
  }

  String _label(_Kind k) => switch (k) {
    _Kind.all => 'All',
    _Kind.images => 'Pictures',
    _Kind.videos => 'Videos',
    _Kind.docs => 'Documents',
    _Kind.other => 'Other',
  };

  Future<void> _act(String method, String id) async {
    await Scope.of(context).browser.native.call<void>(method, {'id': id});
    if (method == 'downloadDelete' || method == 'downloadCancel') {
      FileThumb.forget(id);
      if (mounted) setState(() => _items.removeWhere((x) => x['id'] == id));
    }
  }

  @override
  Widget build(BuildContext context) {
    final running = _items.where((d) => d['status'] == 'running').toList();
    final finished = _items.where((d) => d['status'] != 'running').toList();
    final shown = _kind == _Kind.all ? finished : finished.where((d) => kindOf(d) == _kind).toList();
    final totalBytes = finished
        .where((d) => d['status'] == 'done')
        .fold<num>(0, (sum, d) => sum + ((d['total'] as num?) ?? 0));
    final counts = {for (final k in _Kind.values) k: k == _Kind.all ? finished.length : finished.where((d) => kindOf(d) == k).length};
    final text = Theme.of(context).textTheme;

    return DraggableScrollableSheet(
      expand: false,
      initialChildSize: 0.7,
      maxChildSize: 0.95,
      builder: (context, scroll) => CustomScrollView(
        controller: scroll,
        slivers: [
          SliverToBoxAdapter(
            child: Padding(
              padding: const EdgeInsets.fromLTRB(20, 0, 20, 4),
              child: Row(
                children: [
                  Container(
                    width: 44,
                    height: 44,
                    decoration: const BoxDecoration(gradient: AppTheme.brandGradient, shape: BoxShape.circle),
                    child: const Icon(Icons.folder_rounded, color: Colors.white),
                  ),
                  const SizedBox(width: 14),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text('Files', style: text.titleLarge),
                        Text(
                          finished.isEmpty
                              ? 'Downloads and files you drop here'
                              : '${finished.length} ${finished.length == 1 ? 'file' : 'files'} · ${fileSize(totalBytes)}',
                          style: text.bodySmall?.copyWith(color: context.colors.onSurfaceVariant),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
            ),
          ),
          if (finished.isNotEmpty)
            SliverToBoxAdapter(
              child: SizedBox(
                height: 52,
                child: ListView(
                  scrollDirection: Axis.horizontal,
                  padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
                  children: [
                    for (final k in _Kind.values)
                      if (k == _Kind.all || counts[k]! > 0)
                        Padding(
                          padding: const EdgeInsets.only(right: 8),
                          child: ChoiceChip(
                            label: Text('${_label(k)} ${counts[k]}'),
                            selected: _kind == k,
                            onSelected: (_) => setState(() => _kind = k),
                          ),
                        ),
                  ],
                ),
              ),
            ),
          for (final d in running)
            SliverToBoxAdapter(child: _RunningCard(d: d, onCancel: () => _act('downloadCancel', d['id'] as String))),
          if (_items.isEmpty)
            SliverFillRemaining(
              hasScrollBody: false,
              child: Center(
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(Icons.download_for_offline_outlined, size: 56, color: context.colors.outline),
                    const SizedBox(height: 12),
                    Text('No files yet', style: text.titleMedium),
                    const SizedBox(height: 4),
                    Text(
                      'Downloads and pictures you drop on secur-ify show up here',
                      style: text.bodySmall?.copyWith(color: context.colors.onSurfaceVariant),
                    ),
                  ],
                ),
              ),
            )
          else
            SliverPadding(
              padding: const EdgeInsets.fromLTRB(16, 8, 16, 24),
              sliver: SliverGrid(
                gridDelegate: const SliverGridDelegateWithMaxCrossAxisExtent(
                  maxCrossAxisExtent: 180,
                  mainAxisSpacing: 12,
                  crossAxisSpacing: 12,
                  childAspectRatio: 0.78,
                ),
                delegate: SliverChildBuilderDelegate(
                  (context, i) => _FileCard(d: shown[i], onAction: _act),
                  childCount: shown.length,
                ),
              ),
            ),
          if (finished.isNotEmpty)
            SliverToBoxAdapter(
              child: Padding(
                padding: const EdgeInsets.fromLTRB(20, 0, 20, 24),
                child: Text(
                  'Long-press a file to drag it into an app beside this one',
                  textAlign: TextAlign.center,
                  style: text.bodySmall?.copyWith(color: context.colors.onSurfaceVariant),
                ),
              ),
            ),
        ],
      ),
    );
  }
}

String fileSize(num bytes) {
  if (bytes <= 0) return '0 B';
  const units = ['B', 'KB', 'MB', 'GB'];
  var v = bytes.toDouble();
  var u = 0;
  while (v >= 1024 && u < units.length - 1) {
    v /= 1024;
    u++;
  }
  return '${v.toStringAsFixed(u == 0 ? 0 : 1)} ${units[u]}';
}

String _ago(num? ms) {
  if (ms == null || ms <= 0) return '';
  final d = DateTime.now().difference(DateTime.fromMillisecondsSinceEpoch(ms.toInt()));
  if (d.inMinutes < 1) return 'just now';
  if (d.inHours < 1) return '${d.inMinutes} min ago';
  if (d.inDays < 1) return '${d.inHours} h ago';
  if (d.inDays < 7) return '${d.inDays} d ago';
  final t = DateTime.fromMillisecondsSinceEpoch(ms.toInt());
  return '${t.day}/${t.month}/${t.year}';
}

String _ext(String name) {
  final dot = name.lastIndexOf('.');
  if (dot < 0 || dot == name.length - 1) return 'FILE';
  final e = name.substring(dot + 1).toUpperCase();
  return e.length > 4 ? e.substring(0, 4) : e;
}

({IconData icon, Color color}) _look(String mime) {
  if (mime.startsWith('image/')) return (icon: Icons.image_rounded, color: const Color(0xFF3D7BFF));
  if (mime.startsWith('video/')) return (icon: Icons.movie_rounded, color: const Color(0xFFE0457B));
  if (mime.startsWith('audio/')) return (icon: Icons.music_note_rounded, color: const Color(0xFF9C5BFF));
  if (mime.contains('pdf')) return (icon: Icons.picture_as_pdf_rounded, color: const Color(0xFFE5533D));
  if (mime.contains('zip') || mime.contains('compressed') || mime.contains('tar')) {
    return (icon: Icons.folder_zip_rounded, color: const Color(0xFFF2A33A));
  }
  if (mime.contains('android.package')) return (icon: Icons.android_rounded, color: const Color(0xFF19C2A0));
  if (mime.startsWith('text/') || mime.contains('document') || mime.contains('msword')) {
    return (icon: Icons.description_rounded, color: const Color(0xFF2F9BD6));
  }
  return (icon: Icons.insert_drive_file_rounded, color: const Color(0xFF7A8499));
}

class _FileCard extends StatelessWidget {
  const _FileCard({required this.d, required this.onAction});

  final Map<String, dynamic> d;
  final Future<void> Function(String method, String id) onAction;

  @override
  Widget build(BuildContext context) {
    final id = d['id'] as String;
    final name = d['name'] as String? ?? id;
    final mime = d['mime'] as String? ?? '';
    final status = d['status'] as String? ?? 'done';
    final done = status == 'done';
    final native = Scope.of(context).browser.native;
    final text = Theme.of(context).textTheme;
    final info = done ? '${fileSize((d['total'] as num?) ?? 0)} · ${_ago(d['time'] as num?)}' : (status == 'failed' ? 'Failed' : 'Cancelled');

    return GestureDetector(
      onLongPressStart: done ? (_) => native.call<bool>('downloadDrag', {'id': id}) : null,
      child: Material(
        color: context.colors.surfaceContainerHigh,
        borderRadius: BorderRadius.circular(18),
        clipBehavior: Clip.antiAlias,
        child: InkWell(
          onTap: done ? () => onAction('downloadOpen', id) : null,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Expanded(
                child: Stack(
                  fit: StackFit.expand,
                  children: [
                    FileThumb(native: native, id: id, name: name, mime: mime, enabled: done, total: (d['total'] as num?) ?? 0),
                    if (mime.startsWith('video/') && done)
                      const Center(
                        child: CircleAvatar(
                          radius: 18,
                          backgroundColor: Color(0x99000000),
                          child: Icon(Icons.play_arrow_rounded, color: Colors.white),
                        ),
                      ),
                    Positioned(
                      left: 8,
                      bottom: 8,
                      child: Container(
                        padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 3),
                        decoration: BoxDecoration(
                          color: const Color(0xB3000000),
                          borderRadius: BorderRadius.circular(8),
                        ),
                        child: Text(
                          _ext(name),
                          style: const TextStyle(color: Colors.white, fontSize: 10, fontWeight: FontWeight.w700, letterSpacing: 0.5),
                        ),
                      ),
                    ),
                    Positioned(
                      right: 2,
                      top: 2,
                      child: PopupMenuButton<String>(
                        icon: const CircleAvatar(
                          radius: 14,
                          backgroundColor: Color(0x80000000),
                          child: Icon(Icons.more_horiz_rounded, size: 18, color: Colors.white),
                        ),
                        onSelected: (v) => onAction(v, id),
                        itemBuilder: (_) => [
                          if (done) const PopupMenuItem(value: 'downloadOpen', child: Text('Open')),
                          if (done) const PopupMenuItem(value: 'downloadShare', child: Text('Share')),
                          const PopupMenuItem(value: 'downloadDelete', child: Text('Delete')),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
              Padding(
                padding: const EdgeInsets.fromLTRB(10, 8, 10, 10),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(name, maxLines: 1, overflow: TextOverflow.ellipsis, style: text.labelLarge),
                    const SizedBox(height: 2),
                    Text(
                      info,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: text.labelSmall?.copyWith(
                        color: done ? context.colors.onSurfaceVariant : context.colors.error,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _RunningCard extends StatelessWidget {
  const _RunningCard({required this.d, required this.onCancel});

  final Map<String, dynamic> d;
  final VoidCallback onCancel;

  @override
  Widget build(BuildContext context) {
    final name = d['name'] as String? ?? '';
    final total = (d['total'] as num?) ?? 0;
    final received = (d['received'] as num?) ?? 0;
    final value = total > 0 ? (received / total).clamp(0.0, 1.0).toDouble() : null;
    final look = _look(d['mime'] as String? ?? '');
    final text = Theme.of(context).textTheme;
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 4, 16, 4),
      child: Material(
        color: context.colors.primaryContainer.withValues(alpha: 0.5),
        borderRadius: BorderRadius.circular(18),
        child: Padding(
          padding: const EdgeInsets.fromLTRB(14, 10, 6, 12),
          child: Row(
            children: [
              CircleAvatar(backgroundColor: look.color, child: Icon(look.icon, color: Colors.white)),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(name, maxLines: 1, overflow: TextOverflow.ellipsis, style: text.labelLarge),
                    const SizedBox(height: 6),
                    ClipRRect(
                      borderRadius: BorderRadius.circular(4),
                      child: LinearProgressIndicator(value: value, minHeight: 6),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      value == null
                          ? 'Downloading · ${fileSize(received)}'
                          : '${(value * 100).round()}% · ${fileSize(received)} of ${fileSize(total)}',
                      style: text.labelSmall?.copyWith(color: context.colors.onSurfaceVariant),
                    ),
                  ],
                ),
              ),
              IconButton(tooltip: 'Cancel', onPressed: onCancel, icon: const Icon(Icons.close_rounded)),
            ],
          ),
        ),
      ),
    );
  }
}

/// A file's preview (picture, video frame, song cover or first PDF page),
/// or a coloured tile with its type icon when there is none.
class FileThumb extends StatefulWidget {
  const FileThumb({
    super.key,
    required this.native,
    required this.id,
    required this.name,
    required this.mime,
    required this.enabled,
    required this.total,
  });

  final NativeBrowser native;
  final String id;
  final String name;
  final String mime;
  final bool enabled;
  final num total;

  static final Map<String, Uint8List?> _cache = {};

  static void forget(String id) => _cache.removeWhere((k, _) => k.startsWith('$id|'));

  @override
  State<FileThumb> createState() => _FileThumbState();
}

class _FileThumbState extends State<FileThumb> {
  Uint8List? _bytes;

  String get _key => '${widget.id}|${widget.total}';

  @override
  void initState() {
    super.initState();
    _fetch();
  }

  @override
  void didUpdateWidget(FileThumb old) {
    super.didUpdateWidget(old);
    if (old.id != widget.id || old.total != widget.total || old.enabled != widget.enabled) _fetch();
  }

  /// Uses the cached preview right away (build runs next), else asks Android.
  void _fetch() {
    _bytes = FileThumb._cache[_key];
    if (!widget.enabled || FileThumb._cache.containsKey(_key)) return;
    final m = widget.mime;
    final canPreview = m.startsWith('image/') || m.startsWith('video/') || m.startsWith('audio/') ||
        m.contains('pdf') || widget.name.toLowerCase().endsWith('.pdf');
    if (canPreview) _ask(_key);
  }

  Future<void> _ask(String key) async {
    Uint8List? bytes;
    try {
      bytes = await widget.native.call<Uint8List>('downloadThumb', {'id': widget.id, 'size': 360});
    } catch (_) {}
    FileThumb._cache[key] = bytes;
    if (mounted && key == _key) setState(() => _bytes = bytes);
  }

  @override
  Widget build(BuildContext context) {
    final bytes = _bytes;
    if (bytes != null) {
      return Image.memory(
        bytes,
        fit: BoxFit.cover,
        gaplessPlayback: true,
        frameBuilder: (context, child, frame, sync) => sync
            ? child
            : AnimatedOpacity(opacity: frame == null ? 0 : 1, duration: const Duration(milliseconds: 200), child: child),
      );
    }
    final look = _look(widget.mime);
    return DecoratedBox(
      decoration: BoxDecoration(
        gradient: LinearGradient(
          colors: [look.color.withValues(alpha: 0.85), look.color.withValues(alpha: 0.55)],
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
        ),
      ),
      child: Center(child: Icon(look.icon, size: 44, color: Colors.white)),
    );
  }
}
