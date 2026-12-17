import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import 'browser/browser.dart';
import 'browser/native.dart';
import 'core/scope.dart';
import 'core/theme.dart';
import 'data/library.dart';
import 'data/settings.dart';
import 'ui/browser_screen.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
  final settings = Settings();
  final library = Library();
  await Future.wait([settings.load(), library.load()]);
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
  await browser.init();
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
