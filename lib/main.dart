import 'dart:async';
import 'dart:typed_data';

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import 'browser/browser.dart';
import 'browser/native.dart';
import 'core/scope.dart';
import 'core/startup_guard.dart';
import 'core/theme.dart';
import 'data/library.dart';
import 'core/diagnostics.dart';
import 'core/display.dart';
import 'data/settings.dart';
import 'data/site_icons.dart';
import 'ui/browser_screen.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  StartupGuard.install();
  WidgetsBinding.instance.platformDispatcher.onError = (error, stack) {
    StartupGuard.record(error, stack);
    return true;
  };
  SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
  final diag = Diagnostics.instance;
  final settings = Settings();
  final library = Library();
  // Never let saved data keep the app from drawing.
  try {
    await Future.wait([settings.load(), library.load(), diag.load()]).timeout(const Duration(seconds: 6));
  } catch (e, st) {
    StartupGuard.record(e, st, 'startup');
  }
  diag.step('startup', 'Saved data loaded after ${diag.sinceStart} ms');
  if (library.lastStartUnfinished) {
    diag.warning(
      'startup',
      "The last start didn't finish",
      'The app was closed, or got stuck, before it was ready. The entries just above this one are from that start.',
    );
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
  SiteIcons.instance.init((url) => browser.native.call<Uint8List>('siteIcon', {'url': url}));
    diag.step('startup', 'Browser ready after ${diag.sinceStart} ms');
  } catch (e, st) {
    StartupGuard.record(e, st, 'startup');
  }
  // Ready means: the browser answered and a frame is on screen. Errors after
  // that are logged, but they no longer stop tabs from reopening next time.
  await WidgetsBinding.instance.endOfFrame;
  library.markStarted();
  diag.step('startup', 'First screen drawn after ${diag.sinceStart} ms');
  var nativeLogging = diag.enabled;
  unawaited(browser.native.call<void>('diagnosticsEnabled', nativeLogging));
  diag.addListener(() {
    if (diag.enabled == nativeLogging) return;
    nativeLogging = diag.enabled;
    browser.native.call<void>('diagnosticsEnabled', nativeLogging);
  });
  await diag.importNative(() => browser.native.call<String>('diagnosticsTake'));
}

class SecurifyApp extends StatelessWidget {
  const SecurifyApp({super.key});

  @override
  Widget build(BuildContext context) {
    final settings = Scope.of(context).settings;
    return ListenableBuilder(
      listenable: settings,
      builder: (context, _) {
        AppTheme.setAccent(settings.accent);
        return MaterialApp(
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
      );
      },
    );
  }
}
