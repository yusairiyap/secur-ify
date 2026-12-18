import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:path_provider/path_provider.dart';
import 'package:shared_preferences/shared_preferences.dart';

/// One line of the diagnostic log.
class DiagEntry {
  DiagEntry({
    required this.time,
    required this.level,
    required this.source,
    required this.message,
    this.detail,
  });

  final DateTime time;

  /// `error`, `warning` or `info`.
  final String level;

  /// Where it happened: `app`, `startup`, `native`, `tor`, `network`, `page`...
  final String source;
  final String message;
  final String? detail;

  bool get isError => level == 'error';

  Map<String, Object?> toJson() => {
    't': time.millisecondsSinceEpoch,
    'l': level,
    's': source,
    'm': message,
    if (detail != null) 'd': detail,
  };

  static DiagEntry? fromJson(Object? raw) {
    if (raw is! Map) return null;
    return DiagEntry(
      time: DateTime.fromMillisecondsSinceEpoch((raw['t'] as num?)?.toInt() ?? 0),
      level: raw['l'] as String? ?? 'info',
      source: raw['s'] as String? ?? 'app',
      message: raw['m'] as String? ?? '',
      detail: raw['d'] as String?,
    );
  }

  String asText() {
    final t = time.toLocal();
    String two(int n) => n.toString().padLeft(2, '0');
    final stamp = '${t.year}-${two(t.month)}-${two(t.day)} ${two(t.hour)}:${two(t.minute)}:${two(t.second)}'
        '.${t.millisecond.toString().padLeft(3, '0')}';
    final head = '$stamp ${level.toUpperCase()} [$source] $message';
    return detail == null || detail!.isEmpty ? head : '$head\n$detail';
  }
}

/// The app's own diagnostic log: errors and, if you turn it on, each step
/// of starting up. Kept on the phone in the app's private storage, shown in
/// Settings > Diagnostics, and never sent anywhere.
class Diagnostics extends ChangeNotifier {
  Diagnostics._();

  static final Diagnostics instance = Diagnostics._();

  static const _max = 600;

  final List<DiagEntry> entries = [];
  bool enabled = true;
  bool detailed = false;

  File? _file;
  SharedPreferences? _sp;
  Future<void> _writing = Future.value();
  final List<DiagEntry> _early = [];
  final _clock = Stopwatch()..start();

  /// Milliseconds since the app process started this run.
  int get sinceStart => _clock.elapsedMilliseconds;

  Future<void> load() async {
    try {
      final sp = _sp = await SharedPreferences.getInstance();
      enabled = sp.getBool('diagEnabled') ?? true;
      detailed = sp.getBool('diagDetailed') ?? false;
      final dir = await getApplicationSupportDirectory();
      final file = _file = File('${dir.path}/diagnostics.log');
      if (await file.exists()) {
        final lines = await file.readAsLines();
        for (final line in lines.skip(lines.length > _max ? lines.length - _max : 0)) {
          try {
            final e = DiagEntry.fromJson(jsonDecode(line));
            if (e != null) entries.add(e);
          } catch (_) {}
        }
        if (lines.length > _max) await _rewrite();
      }
    } catch (_) {}
    // Anything logged before the file was ready.
    final early = List.of(_early);
    _early.clear();
    for (final e in early) {
      _add(e);
    }
    notifyListeners();
  }

  void error(String source, Object error, [StackTrace? stack]) {
    final lines = (stack?.toString() ?? '').split('\n').where((l) => l.trim().isNotEmpty).take(12).join('\n');
    log('error', source, error.toString(), lines.isEmpty ? null : lines);
  }

  void warning(String source, String message, [String? detail]) => log('warning', source, message, detail);

  /// A step worth knowing about only when the detailed log is on.
  void step(String source, String message) {
    if (detailed) log('info', source, message);
  }

  void log(String level, String source, String message, [String? detail]) {
    if (!enabled) return;
    final e = DiagEntry(time: DateTime.now(), level: level, source: source, message: message, detail: detail);
    if (_file == null && _sp == null) {
      _early.add(e);
      return;
    }
    _add(e);
    notifyListeners();
  }

  void _add(DiagEntry e) {
    entries.add(e);
    if (entries.length > _max) entries.removeRange(0, entries.length - _max);
    final file = _file;
    if (file == null) return;
    final line = '${jsonEncode(e.toJson())}\n';
    _writing = _writing.then((_) => file.writeAsString(line, mode: FileMode.append, flush: false)).catchError((_) => file);
  }

  /// Pulls in what the Android side logged (crashes, Tor, downloads...).
  Future<void> importNative(Future<String?> Function() take) async {
    try {
      final text = await take() ?? '';
      if (text.trim().isEmpty) return;
      final imported = <DiagEntry>[];
      for (final line in const LineSplitter().convert(text)) {
        try {
          final e = DiagEntry.fromJson(jsonDecode(line));
          if (e != null) imported.add(e);
        } catch (_) {}
      }
      if (imported.isEmpty) return;
      for (final e in imported) {
        _add(e);
      }
      entries.sort((a, b) => a.time.compareTo(b.time));
      notifyListeners();
    } catch (_) {}
  }

  Future<void> _rewrite() async {
    final file = _file;
    if (file == null) return;
    final text = entries.map((e) => jsonEncode(e.toJson())).join('\n');
    _writing = _writing.then((_) => file.writeAsString(text.isEmpty ? '' : '$text\n')).catchError((_) => file);
    await _writing;
  }

  Future<void> clear() async {
    entries.clear();
    notifyListeners();
    await _rewrite();
  }

  void setEnabled(bool on) {
    enabled = on;
    _sp?.setBool('diagEnabled', on);
    notifyListeners();
  }

  void setDetailed(bool on) {
    detailed = on;
    _sp?.setBool('diagDetailed', on);
    notifyListeners();
  }

  int get errorCount => entries.where((e) => e.isError).length;

  /// The log as plain text, newest last, ready to paste into a message.
  String exportText({bool errorsOnly = false, Map<String, String> about = const {}}) {
    final b = StringBuffer('secur-ify diagnostic log\n');
    about.forEach((k, v) => b.writeln('$k: $v'));
    b.writeln('Exported: ${DateTime.now()}');
    b.writeln();
    for (final e in entries.where((e) => !errorsOnly || e.isError)) {
      b.writeln(e.asText());
    }
    return b.toString();
  }
}
