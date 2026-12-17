import 'dart:async';

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import 'browser/browser.dart';
import 'browser/native.dart';
import 'core/scope.dart';
import 'core/startup_guard.dart';
import 'core/theme.dart';
import 'data/library.dart';
import 'core/display.dart';
import 'data/settings.dart';
import 'ui/browser_screen.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  StartupGuard.install();
  WidgetsBinding.instance.platformDispatcher.onError = (error, stack) {
    StartupGuard.record(error, stack);
    return true;
  };
  SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
  final settings = Settings();
  final library = Library();
  // Never let saved data keep the app from drawing.
  try {
    await Future.wait([settings.load(), library.load()]).timeout(const Duration(seconds: 6));
  } catch (e, st) {
    StartupGuard.record(e, st);
  }
  Display.follow(settings);
  final browser = BrowserModel(
    native: NativeBrowser(),
    settings: settings,
    library: library,
  );
  runApp(
    Scope(
      settings: settings,
      library: library,
      browser: browser,
      child: const SecurifyApp(),
    ),
  );
  try {
    await browser.init();
  } catch (e, st) {
    StartupGuard.record(e, st);
  }
  // A start that ran this long without errors counts as good, so the next
  // start reopens tabs again. A start that failed skips reopening them once.
  Timer(const Duration(seconds: 8), () {
    if (StartupGuard.errors == 0) library.markStarted();
  });
}

class SecurifyApp extends StatelessWidget {
  const SecurifyApp({super.key});

  @override
  Widget build(BuildContext context) {
    final settings = Scope.of(context).settings;
    return ListenableBuilder(
      listenable: settings,
      builder: (context, _) => MaterialApp(
        title: 'secur-ify',
        debugShowCheckedModeBanner: false,
        themeMode: settings.themeMode,
        theme: AppTheme.light(),
        darkTheme: AppTheme.dark(),
        builder: (context, child) {
          final dark = Theme.of(context).brightness == Brightness.dark;
          return AnnotatedRegion<SystemUiOverlayStyle>(
            value: (dark ? SystemUiOverlayStyle.light : SystemUiOverlayStyle.dark)
                .copyWith(
                  statusBarColor: Colors.transparent,
                  systemNavigationBarColor: Colors.transparent,
                  systemNavigationBarContrastEnforced: false,
                ),
            child: child!,
          );
        },
        home: const BrowserScreen(),
      ),
    );
  }
}
