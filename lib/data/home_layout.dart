import 'dart:convert';

import 'package:material_ui/material_ui.dart';

/// One widget on the home screen, placed on a grid [HomeLayout.columns] wide.
class HomeItem {
  HomeItem({
    required this.id,
    required this.type,
    required this.x,
    required this.y,
    required this.w,
    required this.h,
    Map<String, Object?>? config,
  }) : config = config ?? {};

  final String id;
  final String type;
  int x;
  int y;
  int w;
  int h;
  Map<String, Object?> config;

  HomeItem copy() => HomeItem(id: id, type: type, x: x, y: y, w: w, h: h, config: {...config});

  Map<String, Object?> toJson() => {'id': id, 'type': type, 'x': x, 'y': y, 'w': w, 'h': h, 'c': config};

  static HomeItem? fromJson(Map<String, dynamic> j) {
    final type = j['type'] as String?;
    if (type == null || !HomeKinds.all.containsKey(type)) return null;
    int n(String k) => (j[k] as num?)?.toInt() ?? 0;
    return HomeItem(
      id: j['id'] as String? ?? '${DateTime.now().microsecondsSinceEpoch}',
      type: type,
      x: n('x'),
      y: n('y'),
      w: n('w'),
      h: n('h'),
      config: Map<String, Object?>.from((j['c'] as Map?) ?? const {}),
    );
  }

  String? text(String key) => config[key] as String?;
  bool flag(String key, [bool fallback = false]) => config[key] as bool? ?? fallback;
}

/// What each kind of widget is called and how big it starts and may get.
class HomeKind {
  const HomeKind(this.type, this.label, this.icon, this.about, {required this.w, required this.h, this.minW = 2, this.minH = 2});

  final String type;
  final String label;
  final IconData icon;
  final String about;
  final int w;
  final int h;
  final int minW;
  final int minH;
}

class HomeKinds {
  static const List<HomeKind> list = [
    HomeKind('greeting', 'Greeting', Icons.waving_hand_outlined, 'Hello by time of day', w: 8, h: 3, minW: 3),
    HomeKind('clock', 'Clock', Icons.schedule_rounded, 'Time and date, digital or with hands', w: 4, h: 3),
    HomeKind('search', 'Search', Icons.search_rounded, 'Search or type an address', w: 8, h: 2, minW: 3, minH: 1),
    HomeKind('shortcuts', 'Shortcuts', Icons.apps_rounded, 'Your favourite sites', w: 8, h: 5),
    HomeKind('photo', 'Photo', Icons.image_outlined, 'A picture from your phone', w: 4, h: 4),
    HomeKind('note', 'Note', Icons.sticky_note_2_outlined, 'A few lines to remember', w: 4, h: 3),
    HomeKind('bookmarks', 'Bookmarks', Icons.bookmarks_outlined, 'Your latest bookmarks', w: 4, h: 4, minW: 3),
    HomeKind('status', 'Privacy status', Icons.shield_outlined, 'Network and protection at a glance', w: 8, h: 3, minW: 4),
  ];

  static final Map<String, HomeKind> all = {for (final k in list) k.type: k};
}

class HomeLayout {
  static const int columns = 8;

  static List<HomeItem> defaults() => [
    HomeItem(id: 'greeting', type: 'greeting', x: 0, y: 0, w: 8, h: 3),
    HomeItem(id: 'search', type: 'search', x: 0, y: 3, w: 8, h: 2),
    HomeItem(id: 'shortcuts', type: 'shortcuts', x: 0, y: 5, w: 8, h: 5),
  ];

  static List<HomeItem> parse(String raw) {
    if (raw.isEmpty) return defaults();
    try {
      final list = jsonDecode(raw) as List;
      final items = <HomeItem>[
        for (final e in list)
          if (HomeItem.fromJson(Map<String, dynamic>.from(e as Map)) case final item?) clamp(item),
      ];
      return items;
    } catch (_) {
      return defaults();
    }
  }

  static String encode(List<HomeItem> items) => jsonEncode([for (final i in items) i.toJson()]);

  static HomeItem clamp(HomeItem i) {
    final kind = HomeKinds.all[i.type]!;
    i.w = i.w.clamp(kind.minW, columns);
    i.h = i.h.clamp(kind.minH, 24);
    i.x = i.x.clamp(0, columns - i.w);
    i.y = i.y.clamp(0, 400);
    return i;
  }

  static bool overlaps(HomeItem a, HomeItem b) =>
      a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h;

  /// Pushes anything that [fixedId] now covers further down, and so on.
  static List<HomeItem> settle(List<HomeItem> items, String fixedId) {
    final out = [for (final i in items) i.copy()];
    final fixed = out.where((i) => i.id == fixedId).toList();
    final queue = [...fixed];
    var guard = 0;
    while (queue.isNotEmpty && guard++ < 500) {
      final m = queue.removeAt(0);
      for (final o in out) {
        if (identical(o, m) || o.id == fixedId) continue;
        if (overlaps(m, o)) {
          o.y = m.y + m.h;
          queue.add(o);
        }
      }
    }
    return out;
  }

  /// The highest free spot for a widget [w] x [h].
  static (int, int) freeSpot(List<HomeItem> items, int w, int h) {
    for (var y = 0; y < 400; y++) {
      for (var x = 0; x <= columns - w; x++) {
        final probe = HomeItem(id: '_', type: 'note', x: x, y: y, w: w, h: h);
        if (!items.any((i) => overlaps(i, probe))) return (x, y);
      }
    }
    return (0, rows(items));
  }

  static int rows(List<HomeItem> items) =>
      items.fold(0, (m, i) => i.y + i.h > m ? i.y + i.h : m);
}
