import 'package:material_ui/material_ui.dart';

/// Light, calm themes. Normal tabs use soft neutral surfaces; secure tabs
/// get a deep indigo-to-teal bar so you always know which mode you're in.
/// One accent choice: a main colour, a second colour for gradients and the
/// secure-mode marks, and a deep shade for secure tab bars.
class Accent {
  const Accent(this.name, this.primary, this.secondary, [this._deep]);

  final String name;
  final Color primary;
  final Color secondary;
  final Color? _deep;

  Color get deep => _deep ?? Color.lerp(primary, const Color(0xFF0B0D2A), 0.6)!;
}

/// Light, calm themes in the accent the person picked. Normal tabs use soft
/// neutral surfaces; secure tabs get a deep bar in the same accent.
class AppTheme {
  static const accents = <Accent>[
    Accent('Ocean', Color(0xFF3D7BFF), Color(0xFF19C2A0), Color(0xFF2B2D7C)),
    Accent('Violet', Color(0xFF7C5CFF), Color(0xFFE05CC4)),
    Accent('Sunset', Color(0xFFFF6B3D), Color(0xFFFFB02E)),
    Accent('Forest', Color(0xFF2E9E5B), Color(0xFF9CCB3B)),
    Accent('Rose', Color(0xFFE5537A), Color(0xFFFF8A65)),
    Accent('Lagoon', Color(0xFF0FA3B1), Color(0xFF4ADE80)),
    Accent('Berry', Color(0xFFB4357F), Color(0xFF7C5CFF)),
    Accent('Gold', Color(0xFFC98A12), Color(0xFFE5537A)),
    Accent('Graphite', Color(0xFF5B6472), Color(0xFF8FA3BF)),
  ];

  static Accent _accent = accents.first;

  static Accent get accent => _accent;

  /// Switches the colours every screen reads. The app rebuilds its theme
  /// right after, so everything picks the new accent up.
  static void setAccent(int index) => _accent = accents[index.clamp(0, accents.length - 1)];

  static Color get primary => _accent.primary;
  static Color get secondary => _accent.secondary;
  static Color get deep => _accent.deep;

  /// A colour in the accent's family, turned [step] steps around the colour
  /// wheel, for things that need to look different from each other.
  static Color tone(int step) {
    final hsl = HSLColor.fromColor(primary);
    if (hsl.saturation < 0.2) return Color.lerp(primary, secondary, (step % 4) / 4)!;
    return hsl.withHue((hsl.hue + step * 38) % 360).toColor();
  }

  static LinearGradient get secureGradient => LinearGradient(
    colors: [deep, Color.lerp(deep, secondary, 0.5)!, Color.lerp(secondary, Colors.black, 0.12)!],
    begin: Alignment.centerLeft,
    end: Alignment.centerRight,
  );

  static LinearGradient get brandGradient => LinearGradient(
    colors: [primary, secondary],
    begin: Alignment.topLeft,
    end: Alignment.bottomRight,
  );

  static LinearGradient gradientOf(Accent a) => LinearGradient(
    colors: [a.primary, a.secondary],
    begin: Alignment.topLeft,
    end: Alignment.bottomRight,
  );

  static ThemeData light() => _build(
    ColorScheme.fromSeed(seedColor: primary, brightness: Brightness.light),
  );

  static ThemeData dark() => _build(
    ColorScheme.fromSeed(seedColor: primary, brightness: Brightness.dark),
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
