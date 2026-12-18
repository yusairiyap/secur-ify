import 'dart:io';
import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';
import 'package:path_provider/path_provider.dart';

import '../core/url.dart';

/// Site icons for the home shortcuts, fetched once and kept on disk.
/// A site with no readable icon is tried again after a day.
class SiteIcons extends ChangeNotifier {
  SiteIcons._();
  static final SiteIcons instance = SiteIcons._();

  Future<Uint8List?> Function(String url)? _fetch;
  Directory? _dir;
  final Map<String, Uint8List?> _memory = {};
  final Set<String> _pending = {};
  final List<String> _queue = [];
  int _running = 0;

  void init(Future<Uint8List?> Function(String url) fetch) => _fetch = fetch;

  Future<Directory> _folder() async {
    final d = _dir;
    if (d != null) return d;
    final dir = Directory('${(await getApplicationSupportDirectory()).path}/site_icons');
    await dir.create(recursive: true);
    return _dir = dir;
  }

  String _key(String url) => UrlUtil.host(url).replaceAll(RegExp(r'[^a-zA-Z0-9.\-]'), '_');

  /// The icon for [url] if it's ready. Starts loading it when it isn't.
  Uint8List? iconFor(String url) {
    final key = _key(url);
    if (key.isEmpty) return null;
    if (_memory.containsKey(key)) return _memory[key];
    if (!_pending.contains(key)) {
      _pending.add(key);
      _load(key, url);
    }
    return null;
  }

  /// Forget the saved icon for [url] and fetch it again.
  Future<void> refresh(String url) async {
    final key = _key(url);
    if (key.isEmpty) return;
    _memory.remove(key);
    final dir = await _folder();
    for (final ext in ['png', 'none']) {
      final f = File('${dir.path}/$key.$ext');
      if (f.existsSync()) await f.delete();
    }
    _pending.remove(key);
    notifyListeners();
  }

  Future<void> _load(String key, String url) async {
    final dir = await _folder();
    final png = File('${dir.path}/$key.png');
    if (png.existsSync()) {
      _memory[key] = await png.readAsBytes();
      _pending.remove(key);
      notifyListeners();
      return;
    }
    final miss = File('${dir.path}/$key.none');
    if (miss.existsSync() && DateTime.now().difference(miss.lastModifiedSync()) < const Duration(days: 1)) {
      _memory[key] = null;
      _pending.remove(key);
      notifyListeners();
      return;
    }
    _queue.add(url);
    _pump();
  }

  void _pump() {
    while (_running < 3 && _queue.isNotEmpty) {
      final url = _queue.removeAt(0);
      _running++;
      _download(url).whenComplete(() {
        _running--;
        _pump();
      });
    }
  }

  Future<void> _download(String url) async {
    final key = _key(url);
    final fetch = _fetch;
    Uint8List? bytes;
    try {
      if (fetch != null && url.startsWith('http')) bytes = await fetch(url);
    } catch (_) {}
    final dir = await _folder();
    if (bytes != null && bytes.isNotEmpty) {
      await File('${dir.path}/$key.png').writeAsBytes(bytes);
    } else {
      await File('${dir.path}/$key.none').writeAsString('');
    }
    _memory[key] = bytes;
    _pending.remove(key);
    notifyListeners();
  }
}
