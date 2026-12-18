import 'dart:io';
import 'dart:typed_data';

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../browser/native.dart';
import '../core/scope.dart';
import '../core/theme.dart';
import 'downloads_sheet.dart';
import 'image_viewer.dart';

/// What the page's file box will take.
class PickRequest {
  const PickRequest({required this.images, required this.videos, required this.multiple});

  final bool images;
  final bool videos;
  final bool multiple;
}

class _Picked {
  const _Picked({this.uris = const [], this.downloads = const [], this.system = false});

  final List<String> uris;
  final List<String> downloads;
  final bool system;
}

/// A page asked for a photo or video: show secur-ify's picker, then tell
/// Android what was chosen (or hand over to Android's own picker).
Future<void> runFilePicker(BuildContext context, Map<String, dynamic> e) async {
  final native = Scope.of(context).browser.native;
  final request = PickRequest(
    images: e['images'] as bool? ?? true,
    videos: e['videos'] as bool? ?? false,
    multiple: e['multiple'] as bool? ?? false,
  );
  final picked = await Navigator.of(context).push<_Picked>(
    MaterialPageRoute(fullscreenDialog: true, builder: (_) => MediaPicker(request: request)),
  );
  if (picked == null) {
    await native.call<void>('filePick', {'uris': <String>[]});
  } else if (picked.system) {
    await native.call<void>('filePick', {'system': true});
  } else {
    await native.call<void>('filePick', {'uris': picked.uris, 'downloads': picked.downloads});
  }
}

const _all = '';
const _downloads = '__downloads__';

/// Albums across the top, the album's pictures in a grid below. Tap to pick
/// (or to select, when the page takes several); the corner button opens a
/// preview you can zoom and pan.
class MediaPicker extends StatefulWidget {
  const MediaPicker({super.key, required this.request});

  final PickRequest request;

  @override
  State<MediaPicker> createState() => _MediaPickerState();
}

class _MediaPickerState extends State<MediaPicker> {
  late final NativeBrowser _native = Scope.of(context).browser.native;
  final _scroll = ScrollController();

  String? _access;
  List<Map<String, dynamic>> _albums = [];
  List<Map<String, dynamic>> _downloadItems = [];
  String _album = _all;
  final List<Map<String, dynamic>> _items = [];
  bool _loading = false;
  bool _end = false;
  final Map<String, Map<String, dynamic>> _selected = {};

  PickRequest get _req => widget.request;

  @override
  void initState() {
    super.initState();
    _scroll.addListener(() {
      if (_scroll.position.extentAfter < 800) _more();
    });
    WidgetsBinding.instance.addPostFrameCallback((_) => _start());
  }

  @override
  void dispose() {
    _scroll.dispose();
    super.dispose();
  }

  Future<void> _start() async {
    final access = await _native.call<String>('mediaAccess') ?? 'none';
    await _loadDownloads();
    if (!mounted) return;
    setState(() => _access = access);
    if (access != 'none') await _reload();
  }

  Future<void> _allow() async {
    final access = await _native.call<String>('mediaRequest') ?? 'none';
    if (!mounted) return;
    setState(() => _access = access);
    if (access != 'none') await _reload();
  }

  Future<void> _loadDownloads() async {
    final list = await _native.call<List<Object?>>('downloads') ?? const [];
    _downloadItems = [
      for (final m in list)
        if (m is Map)
          if (_fits(Map<String, dynamic>.from(m))) Map<String, dynamic>.from(m),
    ];
  }

  bool _fits(Map<String, dynamic> d) {
    if (d['status'] != 'done' || d['path'] == null) return false;
    final mime = d['mime'] as String? ?? '';
    return (_req.images && mime.startsWith('image/')) || (_req.videos && mime.startsWith('video/'));
  }

  Future<void> _reload() async {
    final albums = await _native.call<List<Object?>>('mediaAlbums', {
      'images': _req.images,
      'videos': _req.videos,
    });
    if (!mounted) return;
    setState(() {
      _albums = [for (final a in albums ?? const []) Map<String, dynamic>.from(a as Map)];
      _items.clear();
      _end = false;
    });
    await _more();
  }

  Future<void> _more() async {
    if (_loading || _end || _album == _downloads || _access == 'none' || _access == null) return;
    _loading = true;
    final album = _album;
    final page = await _native.call<List<Object?>>('mediaItems', {
      'images': _req.images,
      'videos': _req.videos,
      'album': album == _all ? null : album,
      'offset': _items.length,
      'limit': 120,
    });
    _loading = false;
    if (!mounted || album != _album) return;
    final list = [for (final m in page ?? const []) Map<String, dynamic>.from(m as Map)];
    setState(() {
      _items.addAll(list);
      if (list.length < 120) _end = true;
    });
  }

  void _openAlbum(String id) {
    if (id == _album) return;
    setState(() {
      _album = id;
      _items.clear();
      _end = false;
    });
    if (_scroll.hasClients) _scroll.jumpTo(0);
    _more();
  }

  String _keyOf(Map<String, dynamic> d) => d['uri'] as String? ?? 'dl:${d['id']}';

  List<Map<String, dynamic>> get _shown => _album == _downloads ? _downloadItems : _items;

  void _tap(Map<String, dynamic> d) {
    HapticFeedback.selectionClick();
    if (!_req.multiple) return _finish([d]);
    setState(() {
      final key = _keyOf(d);
      if (_selected.remove(key) == null) _selected[key] = d;
    });
  }

  void _finish(List<Map<String, dynamic>> chosen) {
    Navigator.pop(
      context,
      _Picked(
        uris: [for (final d in chosen) if (d['uri'] != null) d['uri'] as String],
        downloads: [for (final d in chosen) if (d['uri'] == null) d['id'] as String],
      ),
    );
  }

  void _preview(int index) {
    final shown = _shown;
    Navigator.of(context).push(PageRouteBuilder<void>(
      opaque: false,
      transitionDuration: const Duration(milliseconds: 220),
      pageBuilder: (viewer, a1, a2) => FadeTransition(
        opacity: a1,
        child: Builder(
          builder: (viewer) => ImageViewer(
            items: [
              for (final d in shown)
                d['uri'] != null
                    ? ViewerItem(
                        id: _keyOf(d),
                        name: d['name'] as String? ?? '',
                        video: d['video'] == true,
                        load: () => _native.call<Uint8List>('mediaThumb', {'uri': d['uri'], 'size': 2048}),
                      )
                    : ViewerItem(
                        id: _keyOf(d),
                        name: d['name'] as String? ?? '',
                        file: File(d['path'] as String),
                        video: (d['mime'] as String? ?? '').startsWith('video/'),
                      ),
            ],
            initial: index,
            pickLabel: _req.multiple ? 'Select or unselect' : 'Use this one',
            onPick: (i) {
              Navigator.pop(viewer);
              _tap(shown[i]);
            },
          ),
        ),
      ),
    ));
  }

  String get _title => switch ((_req.images, _req.videos)) {
    (true, true) => _req.multiple ? 'Choose photos or videos' : 'Choose a photo or video',
    (false, true) => _req.multiple ? 'Choose videos' : 'Choose a video',
    _ => _req.multiple ? 'Choose photos' : 'Choose a photo',
  };

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    final text = Theme.of(context).textTheme;
    final shown = _shown;
    return Scaffold(
      appBar: AppBar(
        leading: IconButton(
          tooltip: 'Cancel',
          onPressed: () => Navigator.pop(context),
          icon: const Icon(Icons.close_rounded),
        ),
        title: Text(_title),
        actions: [
          TextButton.icon(
            onPressed: () => Navigator.pop(context, const _Picked(system: true)),
            icon: const Icon(Icons.folder_open_rounded),
            label: const Text('Other files'),
          ),
          const SizedBox(width: 8),
        ],
      ),
      body: Column(
        children: [
          SizedBox(
            height: 132,
            child: ListView(
              scrollDirection: Axis.horizontal,
              padding: const EdgeInsets.fromLTRB(12, 4, 12, 8),
              children: [
                if (_access != null && _access != 'none')
                  _AlbumCard(
                    name: 'All',
                    count: _albums.fold<int>(0, (n, a) => n + ((a['count'] as int?) ?? 0)),
                    cover: _albums.isEmpty ? null : _albums.first['cover'] as String?,
                    icon: Icons.photo_library_rounded,
                    selected: _album == _all,
                    onTap: () => _openAlbum(_all),
                  ),
                if (_downloadItems.isNotEmpty)
                  _AlbumCard(
                    name: 'Downloads',
                    count: _downloadItems.length,
                    icon: Icons.download_rounded,
                    selected: _album == _downloads,
                    onTap: () => _openAlbum(_downloads),
                  ),
                for (final a in _albums)
                  _AlbumCard(
                    name: a['name'] as String? ?? '',
                    count: (a['count'] as int?) ?? 0,
                    cover: a['cover'] as String?,
                    selected: _album == a['id'],
                    onTap: () => _openAlbum(a['id'] as String),
                  ),
              ],
            ),
          ),
          if (_access == 'partial' && _album != _downloads)
            Container(
              margin: const EdgeInsets.fromLTRB(16, 0, 16, 8),
              padding: const EdgeInsets.fromLTRB(16, 4, 4, 4),
              decoration: BoxDecoration(
                color: c.secondaryContainer,
                borderRadius: BorderRadius.circular(20),
              ),
              child: Row(
                children: [
                  Expanded(
                    child: Text(
                      'secur-ify only sees the photos you chose',
                      style: text.bodyMedium?.copyWith(color: c.onSecondaryContainer),
                    ),
                  ),
                  TextButton(onPressed: _allow, child: const Text('Change')),
                ],
              ),
            ),
          Expanded(
            child: _access == null
                ? const Center(child: CircularProgressIndicator())
                : _access == 'none' && _album != _downloads
                    ? _NoAccess(
                        onAllow: _allow,
                        onSystem: () => Navigator.pop(context, const _Picked(system: true)),
                        onDownloads: _downloadItems.isEmpty ? null : () => _openAlbum(_downloads),
                      )
                    : shown.isEmpty && (_end || _album == _downloads)
                        ? Center(child: Text('Nothing here yet', style: text.bodyLarge))
                        : GridView.builder(
                            controller: _scroll,
                            padding: const EdgeInsets.fromLTRB(4, 0, 4, 96),
                            gridDelegate: const SliverGridDelegateWithMaxCrossAxisExtent(
                              maxCrossAxisExtent: 128,
                              mainAxisSpacing: 4,
                              crossAxisSpacing: 4,
                            ),
                            itemCount: shown.length,
                            itemBuilder: (context, i) {
                              final d = shown[i];
                              final key = _keyOf(d);
                              final order = _selected.keys.toList().indexOf(key);
                              return _Tile(
                                d: d,
                                native: _native,
                                selectedNumber: order < 0 ? null : order + 1,
                                multiple: _req.multiple,
                                onTap: () => _tap(d),
                                onPreview: () => _preview(i),
                              );
                            },
                          ),
          ),
        ],
      ),
      floatingActionButtonLocation: FloatingActionButtonLocation.centerFloat,
      floatingActionButton: _req.multiple && _selected.isNotEmpty
          ? FloatingActionButton.extended(
              onPressed: () => _finish(_selected.values.toList()),
              icon: const Icon(Icons.check_rounded),
              label: Text('Add ${_selected.length}'),
            )
          : null,
    );
  }
}

class _NoAccess extends StatelessWidget {
  const _NoAccess({required this.onAllow, required this.onSystem, this.onDownloads});

  final VoidCallback onAllow;
  final VoidCallback onSystem;
  final VoidCallback? onDownloads;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    final text = Theme.of(context).textTheme;
    return Center(
      child: SingleChildScrollView(
        padding: const EdgeInsets.all(32),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Container(
              width: 88,
              height: 88,
              decoration: const BoxDecoration(gradient: AppTheme.brandGradient, shape: BoxShape.circle),
              child: const Icon(Icons.photo_library_rounded, color: Colors.white, size: 40),
            ),
            const SizedBox(height: 20),
            Text('Show your albums here?', style: text.titleLarge, textAlign: TextAlign.center),
            const SizedBox(height: 8),
            Text(
              'secur-ify needs to see your photos to list them. The page only gets what you pick.',
              textAlign: TextAlign.center,
              style: text.bodyMedium?.copyWith(color: c.onSurfaceVariant),
            ),
            const SizedBox(height: 24),
            FilledButton.icon(
              style: FilledButton.styleFrom(minimumSize: const Size(220, 48)),
              onPressed: onAllow,
              icon: const Icon(Icons.lock_open_rounded),
              label: const Text('Allow access'),
            ),
            const SizedBox(height: 8),
            OutlinedButton(
              style: OutlinedButton.styleFrom(minimumSize: const Size(220, 48)),
              onPressed: onSystem,
              child: const Text("Use Android's picker"),
            ),
            if (onDownloads != null) ...[
              const SizedBox(height: 8),
              TextButton(onPressed: onDownloads, child: const Text('Pick from Downloads')),
            ],
          ],
        ),
      ),
    );
  }
}

class _AlbumCard extends StatelessWidget {
  const _AlbumCard({
    required this.name,
    required this.count,
    required this.selected,
    required this.onTap,
    this.cover,
    this.icon,
  });

  final String name;
  final int count;
  final bool selected;
  final VoidCallback onTap;
  final String? cover;
  final IconData? icon;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    final text = Theme.of(context).textTheme;
    final native = Scope.of(context).browser.native;
    return Padding(
      padding: const EdgeInsets.only(right: 10),
      child: InkWell(
        borderRadius: BorderRadius.circular(22),
        onTap: onTap,
        child: SizedBox(
          width: 84,
          child: Column(
            children: [
              AnimatedContainer(
                duration: const Duration(milliseconds: 200),
                width: 76,
                height: 76,
                padding: EdgeInsets.all(selected ? 3 : 0),
                decoration: BoxDecoration(
                  borderRadius: BorderRadius.circular(selected ? 26 : 22),
                  border: Border.all(color: selected ? c.primary : Colors.transparent, width: 2.5),
                ),
                child: ClipRRect(
                  borderRadius: BorderRadius.circular(selected ? 20 : 22),
                  child: cover != null
                      ? _MediaThumb(native: native, uri: cover!)
                      : Container(
                          decoration: const BoxDecoration(gradient: AppTheme.brandGradient),
                          child: Icon(icon ?? Icons.photo_album_rounded, color: Colors.white),
                        ),
                ),
              ),
              const SizedBox(height: 6),
              Text(
                name,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: text.labelMedium?.copyWith(
                  color: selected ? c.primary : c.onSurface,
                  fontWeight: selected ? FontWeight.w700 : null,
                ),
              ),
              Text('$count', style: text.labelSmall?.copyWith(color: c.onSurfaceVariant)),
            ],
          ),
        ),
      ),
    );
  }
}

class _Tile extends StatelessWidget {
  const _Tile({
    required this.d,
    required this.native,
    required this.selectedNumber,
    required this.multiple,
    required this.onTap,
    required this.onPreview,
  });

  final Map<String, dynamic> d;
  final NativeBrowser native;
  final int? selectedNumber;
  final bool multiple;
  final VoidCallback onTap;
  final VoidCallback onPreview;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    final selected = selectedNumber != null;
    final uri = d['uri'] as String?;
    final mime = d['mime'] as String? ?? '';
    final video = d['video'] == true || mime.startsWith('video/');
    final ms = (d['duration'] as num?)?.toInt() ?? 0;
    return GestureDetector(
      onTap: onTap,
      onLongPress: onPreview,
      child: Stack(
        fit: StackFit.expand,
        children: [
          AnimatedPadding(
            duration: const Duration(milliseconds: 160),
            curve: Curves.easeOutBack,
            padding: EdgeInsets.all(selected ? 10 : 0),
            child: ClipRRect(
              borderRadius: BorderRadius.circular(selected ? 20 : 6),
              child: uri != null
                  ? _MediaThumb(native: native, uri: uri)
                  : FileThumb(
                      native: native,
                      id: d['id'] as String,
                      name: d['name'] as String? ?? '',
                      mime: mime,
                      enabled: true,
                      total: (d['total'] as num?) ?? 0,
                    ),
            ),
          ),
          if (video)
            Positioned(
              left: 6,
              bottom: 6,
              child: Container(
                padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                decoration: BoxDecoration(color: const Color(0x99000000), borderRadius: BorderRadius.circular(8)),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    const Icon(Icons.play_arrow_rounded, color: Colors.white, size: 14),
                    if (ms > 0)
                      Text(
                        '${ms ~/ 60000}:${((ms ~/ 1000) % 60).toString().padLeft(2, '0')}',
                        style: const TextStyle(color: Colors.white, fontSize: 11, fontWeight: FontWeight.w600),
                      ),
                  ],
                ),
              ),
            ),
          if (multiple)
            Positioned(
              top: 6,
              right: 6,
              child: AnimatedContainer(
                duration: const Duration(milliseconds: 160),
                width: 24,
                height: 24,
                alignment: Alignment.center,
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  color: selected ? c.primary : const Color(0x55000000),
                  border: Border.all(color: Colors.white, width: 2),
                ),
                child: selected
                    ? Text(
                        '$selectedNumber',
                        style: TextStyle(color: c.onPrimary, fontSize: 12, fontWeight: FontWeight.w700),
                      )
                    : null,
              ),
            ),
          Positioned(
            right: 2,
            bottom: 2,
            child: IconButton(
              tooltip: 'Preview',
              visualDensity: VisualDensity.compact,
              onPressed: onPreview,
              icon: const CircleAvatar(
                radius: 13,
                backgroundColor: Color(0x80000000),
                child: Icon(Icons.zoom_out_map_rounded, size: 15, color: Colors.white),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

/// A phone picture's thumbnail, cached while the picker is open.
class _MediaThumb extends StatefulWidget {
  const _MediaThumb({required this.native, required this.uri});

  final NativeBrowser native;
  final String uri;

  static final Map<String, Uint8List?> _cache = {};

  @override
  State<_MediaThumb> createState() => _MediaThumbState();
}

class _MediaThumbState extends State<_MediaThumb> {
  Uint8List? _bytes;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void didUpdateWidget(_MediaThumb old) {
    super.didUpdateWidget(old);
    if (old.uri != widget.uri) _load();
  }

  Future<void> _load() async {
    final uri = widget.uri;
    if (_MediaThumb._cache.containsKey(uri)) {
      _bytes = _MediaThumb._cache[uri];
      return;
    }
    _bytes = null;
    Uint8List? bytes;
    try {
      bytes = await widget.native.call<Uint8List>('mediaThumb', {'uri': uri, 'size': 256});
    } catch (_) {}
    if (_MediaThumb._cache.length > 600) _MediaThumb._cache.remove(_MediaThumb._cache.keys.first);
    _MediaThumb._cache[uri] = bytes;
    if (mounted && uri == widget.uri) setState(() => _bytes = bytes);
  }

  @override
  Widget build(BuildContext context) {
    final bytes = _bytes;
    if (bytes == null) return ColoredBox(color: context.colors.surfaceContainerHighest);
    return Image.memory(
      bytes,
      fit: BoxFit.cover,
      gaplessPlayback: true,
      frameBuilder: (context, child, frame, sync) => sync
          ? child
          : AnimatedOpacity(opacity: frame == null ? 0 : 1, duration: const Duration(milliseconds: 180), child: child),
    );
  }
}
