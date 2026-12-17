import 'package:flutter/services.dart';

import '../data/settings.dart';

/// Asks Android for the screen's fastest refresh rate. Many phones keep apps
/// at 60 Hz unless the app asks for more.
class Display {
  static const _channel = MethodChannel('securify/display');
  static bool? _applied;

  /// Applies the setting now and again whenever it changes.
  static void follow(Settings settings) {
    apply(settings.highRefresh);
    settings.addListener(() => apply(settings.highRefresh));
  }

  static Future<void> apply(bool high) async {
    if (_applied == high) return;
    _applied = high;
    try {
      await _channel.invokeMethod('highRefresh', high);
    } catch (_) {
      // Not on Android, or in tests: nothing to change.
    }
  }
}
