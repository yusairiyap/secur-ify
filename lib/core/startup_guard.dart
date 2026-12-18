import 'package:material_ui/material_ui.dart';

import 'diagnostics.dart';

/// Makes a failed start visible and recoverable.
///
/// In a release build Flutter draws a widget that fails to build as a plain
/// grey box, which looks like an app that never started. This shows the error
/// text instead, so a screenshot tells us what went wrong, and counts errors
/// so the next start can skip reopening tabs if this one went wrong.
class StartupGuard {
  StartupGuard._();

  static int errors = 0;
  static String? lastError;

  static void install() {
    final previous = FlutterError.onError;
    FlutterError.onError = (details) {
      record(details.exceptionAsString(), details.stack);
      previous?.call(details);
    };
    ErrorWidget.builder = (details) => _ErrorPanel(details: details);
  }

  static void record(Object error, StackTrace? stack, [String source = 'app']) {
    errors++;
    Diagnostics.instance.error(source, error, stack);
    final lines = (stack?.toString() ?? '').split('\n').where((l) => l.trim().isNotEmpty).take(6);
    lastError = '$error\n${lines.join('\n')}';
  }
}

class _ErrorPanel extends StatelessWidget {
  const _ErrorPanel({required this.details});

  final FlutterErrorDetails details;

  @override
  Widget build(BuildContext context) {
    final stack = (details.stack?.toString() ?? '').split('\n').where((l) => l.trim().isNotEmpty).take(6).join('\n');
    return Directionality(
      textDirection: TextDirection.ltr,
      child: ColoredBox(
        color: const Color(0xFF3B1217),
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Text(
            'secur-ify hit a problem drawing this part.\n\n${details.exceptionAsString()}\n\n$stack',
            style: const TextStyle(color: Color(0xFFFFDAD6), fontSize: 12, height: 1.35),
            overflow: TextOverflow.fade,
          ),
        ),
      ),
    );
  }
}
