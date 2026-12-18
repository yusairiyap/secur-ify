import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

/// One tab as Flutter sees it. The page itself lives in a native WebView,
/// created the first time the tab opens a page.
class BrowserTab extends ChangeNotifier {
  BrowserTab({required this.id, this.secure = false});

  final String id;
  bool secure;
  bool desktop = false;
  bool created = false;
  bool showHome = true;

  String url = '';
  String title = '';
  int progress = 100;
  bool canBack = false;
  bool canForward = false;
  Uint8List? favicon;
  Uint8List? thumbnail;
  int blocked = 0;

  /// The tab group this tab is in, if any.
  String? groupId;

  bool findOpen = false;
  int findActive = 0;
  int findCount = 0;

  bool get loading => progress < 100;

  String get label {
    if (showHome || url.isEmpty) return secure ? 'Secure tab' : 'New tab';
    return title.isNotEmpty ? title : url;
  }

  void changed() => notifyListeners();
}

/// A named, coloured set of tabs in the tab overview.
class TabGroup {
  TabGroup({required this.id, required this.name, required this.color});

  final String id;
  String name;
  int color;
  bool collapsed = false;

  static const colors = <Color>[
    Color(0xFF3D7BFF),
    Color(0xFF19C2A0),
    Color(0xFFF2A33A),
    Color(0xFFE5537A),
    Color(0xFF8B5CF6),
    Color(0xFF22A6D6),
    Color(0xFF6BBF4E),
    Color(0xFF8A8F99),
  ];

  static const colorNames = ['Blue', 'Teal', 'Orange', 'Pink', 'Purple', 'Sky', 'Green', 'Grey'];

  Color get value => colors[color % colors.length];
}
