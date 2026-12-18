import 'package:material_ui/material_ui.dart';

import '../browser/browser.dart';
import '../data/library.dart';
import '../data/settings.dart';

/// Hands the app's three shared objects to every screen.
class Scope extends InheritedWidget {
  const Scope({
    super.key,
    required this.settings,
    required this.library,
    required this.browser,
    required super.child,
  });

  final Settings settings;
  final Library library;
  final BrowserModel browser;

  static Scope of(BuildContext context) {
    final scope = context.getInheritedWidgetOfExactType<Scope>();
    assert(scope != null, 'No Scope above this widget');
    return scope!;
  }

  @override
  bool updateShouldNotify(Scope oldWidget) =>
      settings != oldWidget.settings ||
      library != oldWidget.library ||
      browser != oldWidget.browser;
}
