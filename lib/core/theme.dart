import 'package:material_ui/material_ui.dart';

/// Light, calm themes. Normal tabs use soft neutral surfaces; secure tabs
/// get a deep indigo-to-teal bar so you always know which mode you're in.
class AppTheme {
  static const Color blue = Color(0xFF3D7BFF);
  static const Color teal = Color(0xFF19C2A0);
  static const Color indigo = Color(0xFF2B2D7C);

  static const LinearGradient secureGradient = LinearGradient(
    colors: [Color(0xFF2B2D7C), Color(0xFF1F6F8B), Color(0xFF169C86)],
    begin: Alignment.centerLeft,
    end: Alignment.centerRight,
  );

  static const LinearGradient brandGradient = LinearGradient(
    colors: [blue, teal],
    begin: Alignment.topLeft,
    end: Alignment.bottomRight,
  );

  static ThemeData light() => _build(
    ColorScheme.fromSeed(seedColor: blue, brightness: Brightness.light),
  );

  static ThemeData dark() => _build(
    ColorScheme.fromSeed(seedColor: blue, brightness: Brightness.dark),
  );

  static ThemeData _build(ColorScheme scheme) {
    final isDark = scheme.brightness == Brightness.dark;
    final surface = isDark ? const Color(0xFF111318) : const Color(0xFFF6F7FB);
    return ThemeData(
      useMaterial3: true,
      colorScheme: scheme.copyWith(surface: surface),
      scaffoldBackgroundColor: surface,
      splashFactory: InkSparkle.splashFactory,
      visualDensity: VisualDensity.standard,
      pageTransitionsTheme: const PageTransitionsTheme(
        builders: {
          TargetPlatform.android: PredictiveBackPageTransitionsBuilder(),
        },
      ),
      bottomSheetTheme: BottomSheetThemeData(
        backgroundColor: isDark ? const Color(0xFF1A1D24) : Colors.white,
        showDragHandle: true,
        shape: const RoundedRectangleBorder(
          borderRadius: BorderRadius.vertical(top: Radius.circular(24)),
        ),
      ),
      snackBarTheme: const SnackBarThemeData(
        behavior: SnackBarBehavior.floating,
      ),
      listTileTheme: const ListTileThemeData(
        contentPadding: EdgeInsets.symmetric(horizontal: 20),
      ),
    );
  }
}

extension ThemeBits on BuildContext {
  bool get isDark => Theme.of(this).brightness == Brightness.dark;
  ColorScheme get colors => Theme.of(this).colorScheme;

  /// The pill behind the address text in a normal tab.
  Color get pill => isDark ? const Color(0xFF242833) : const Color(0xFFECEEF4);

  /// The bar above each pane in a normal tab.
  Color get bar => isDark ? const Color(0xFF181B22) : Colors.white;

  void toast(String text) {
    ScaffoldMessenger.of(this)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(content: Text(text)));
  }
}

/// Screen-size breakpoints.
class Breakpoints {
  static bool isTablet(BuildContext context) =>
      MediaQuery.sizeOf(context).shortestSide >= 600;
}
