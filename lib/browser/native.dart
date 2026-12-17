import 'dart:async';

import 'package:flutter/services.dart';

/// Talks to the native browser (Kotlin, `BrowserHost`) over one channel.
class NativeBrowser {
  NativeBrowser() {
    _channel.setMethodCallHandler((call) async {
      if (call.method == 'event' && call.arguments is Map) {
        _events.add(Map<String, dynamic>.from(call.arguments as Map));
      }
    });
  }

  static const _channel = MethodChannel('securify/browser');
  final _events = StreamController<Map<String, dynamic>>.broadcast();

  /// Page and app events: `{tab, type, ...}`.
  Stream<Map<String, dynamic>> get events => _events.stream;

  Future<T?> call<T>(String method, [Object? args]) async {
    try {
      return await _channel.invokeMethod<T>(method, args);
    } on MissingPluginException {
      return null;
    }
  }

  Future<void> tab(String method, String id, [Map<String, Object?>? args]) =>
      call<void>(method, {'id': id, ...?args});
}
