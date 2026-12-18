import 'dart:convert';

import 'package:material_ui/material_ui.dart';
import 'package:shared_preferences/shared_preferences.dart';

class SiteLink {
  SiteLink(this.title, this.url, [DateTime? time, this.icon]) : time = time ?? DateTime.now();
  final String title;
  final String url;
  final DateTime time;

  /// Shortcuts only: null shows the site's own icon, 'letter' its first
  /// letter, and a file path a photo the user picked.
  final String? icon;

  Map<String, Object> toJson() => {
    't': title,
    'u': url,
    'd': time.millisecondsSinceEpoch,
    if (icon != null) 'i': icon!,
  };

  static SiteLink fromJson(Map<String, dynamic> j) => SiteLink(
    j['t'] as String? ?? '',
    j['u'] as String? ?? '',
    DateTime.fromMillisecondsSinceEpoch((j['d'] as num?)?.toInt() ?? 0),
    j['i'] as String?,
  );
}

/// Bookmarks, history (normal tabs only) and the home screen shortcuts.
class Library extends ChangeNotifier {
  SharedPreferences? _sp;
  List<SiteLink> bookmarks = [];
  List<SiteLink> history = [];
  List<SiteLink> shortcuts = [];
  List<String> openTabs = [];

  static final _defaults = [
    SiteLink('DuckDuckGo', 'https://duckduckgo.com'),
    SiteLink('Wikipedia', 'https://en.wikipedia.org'),
    SiteLink('GitHub', 'https://github.com'),
    SiteLink('YouTube', 'https://m.youtube.com'),
    SiteLink('Reddit', 'https://www.reddit.com'),
    SiteLink('Hacker News', 'https://news.ycombinator.com'),
  ];

  Future<void> load() async {
    final sp = _sp = await SharedPreferences.getInstance();
    bookmarks = _read(sp, 'bookmarks');
    history = _read(sp, 'history');
    shortcuts = sp.containsKey('shortcuts') ? _read(sp, 'shortcuts') : [..._defaults];
    openTabs = sp.getStringList('openTabs') ?? [];
    lastStartUnfinished = sp.getBool('starting') ?? false;
    await sp.setBool('starting', true);
    notifyListeners();
  }

  /// True when the last start never reached [markStarted] (it failed or hung).
  bool lastStartUnfinished = false;

  void markStarted() => _sp?.setBool('starting', false);

  List<SiteLink> _read(SharedPreferences sp, String key) {
    // Older versions saved a switch under 'history' too; skip anything that isn't text.
    final raw = sp.get(key);
    if (raw is! String) return [];
    try {
      return (jsonDecode(raw) as List)
          .map((e) => SiteLink.fromJson(Map<String, dynamic>.from(e as Map)))
          .toList();
    } catch (_) {
      return [];
    }
  }

  void _write(String key, List<SiteLink> list) {
    _sp?.setString(key, jsonEncode(list.map((e) => e.toJson()).toList()));
  }

  bool isBookmarked(String url) => bookmarks.any((b) => b.url == url);

  /// Adds or removes a bookmark. Returns true when it was added.
  bool toggleBookmark(String title, String url) {
    final adding = !isBookmarked(url);
    if (!adding) {
      bookmarks.removeWhere((b) => b.url == url);
    } else {
      bookmarks.insert(0, SiteLink(title.isEmpty ? url : title, url));
    }
    _write('bookmarks', bookmarks);
    notifyListeners();
    return adding;
  }

  void removeBookmark(SiteLink link) {
    bookmarks.remove(link);
    _write('bookmarks', bookmarks);
    notifyListeners();
  }

  void addHistory(String title, String url) {
    if (url.isEmpty || !url.startsWith('http')) return;
    history.removeWhere((h) => h.url == url);
    history.insert(0, SiteLink(title.isEmpty ? url : title, url));
    if (history.length > 500) history = history.sublist(0, 500);
    _write('history', history);
    notifyListeners();
  }

  void clearHistory() {
    history = [];
    _write('history', history);
    notifyListeners();
  }

  void addShortcut(String title, String url) {
    shortcuts.removeWhere((s) => s.url == url);
    shortcuts.add(SiteLink(title, url));
    _write('shortcuts', shortcuts);
    notifyListeners();
  }

  void removeShortcut(SiteLink link) {
    shortcuts.remove(link);
    _write('shortcuts', shortcuts);
    notifyListeners();
  }

  /// Puts [link] back at [index], for Undo after a remove.
  void insertShortcut(int index, SiteLink link) {
    shortcuts.insert(index.clamp(0, shortcuts.length), link);
    _write('shortcuts', shortcuts);
    notifyListeners();
  }

  /// Moves [link] into [target]'s place.
  void moveShortcut(SiteLink link, SiteLink target) {
    final from = shortcuts.indexOf(link);
    final to = shortcuts.indexOf(target);
    if (from < 0 || to < 0 || from == to) return;
    shortcuts.removeAt(from);
    shortcuts.insert(to, link);
    _write('shortcuts', shortcuts);
    notifyListeners();
  }

  void editShortcut(SiteLink link, {required String title, required String url, String? icon}) {
    final i = shortcuts.indexOf(link);
    if (i < 0) return;
    shortcuts[i] = SiteLink(title, url, link.time, icon);
    _write('shortcuts', shortcuts);
    notifyListeners();
  }

  void saveOpenTabs(List<String> urls) {
    openTabs = urls;
    _sp?.setStringList('openTabs', urls);
  }

  /// Bookmarks first, then history, that match what you typed. Secure tabs
  /// get bookmarks only: they never read history.
  List<SiteLink> suggest(String text, {int max = 8, bool bookmarksOnly = false}) {
    final q = text.trim().toLowerCase();
    if (q.isEmpty) return bookmarks.take(max).toList();
    final seen = <String>{};
    final out = <SiteLink>[];
    for (final link in [...bookmarks, if (!bookmarksOnly) ...history]) {
      if (out.length >= max) break;
      if (seen.contains(link.url)) continue;
      if (link.url.toLowerCase().contains(q) ||
          link.title.toLowerCase().contains(q)) {
        seen.add(link.url);
        out.add(link);
      }
    }
    return out;
  }
}
