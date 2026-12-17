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
