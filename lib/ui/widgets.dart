import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../core/theme.dart';
import '../core/url.dart';

/// A site's icon, or its first letter on a soft colour when it has none.
class SiteIcon extends StatelessWidget {
  const SiteIcon({super.key, required this.url, this.bytes, this.size = 20, this.title = ''});

  final String url;
  final String title;
  final Uint8List? bytes;
  final double size;

  static const _palette = [
    Color(0xFF3D7BFF),
    Color(0xFF19C2A0),
    Color(0xFFFF8A3D),
    Color(0xFFB45CFF),
    Color(0xFFFF4F79),
    Color(0xFF2EA8E6),
    Color(0xFF6E7BFF),
  ];

  @override
  Widget build(BuildContext context) {
    final icon = bytes;
    if (icon != null) {
      return ClipRRect(
        borderRadius: BorderRadius.circular(size * 0.25),
        child: Image.memory(icon, width: size, height: size, gaplessPlayback: true),
      );
    }
    final host = UrlUtil.host(url);
    final color = _palette[host.hashCode.abs() % _palette.length];
    return Container(
      width: size,
      height: size,
      alignment: Alignment.center,
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.16),
        borderRadius: BorderRadius.circular(size * 0.3),
      ),
      child: Text(
        UrlUtil.initial(host.isEmpty ? title : url),
        style: TextStyle(
          color: color,
          fontWeight: FontWeight.w700,
          fontSize: size * 0.55,
          height: 1,
        ),
      ),
    );
  }
}

/// The secur-ify mark: a shield in the brand gradient.
class BrandMark extends StatelessWidget {
  const BrandMark({super.key, this.size = 40, this.secure = false});

  final double size;
  final bool secure;

  @override
  Widget build(BuildContext context) {
    // Reading the theme ties this mark to it, so it repaints in a new accent.
    Theme.of(context);
    return Container(
      width: size,
      height: size,
      decoration: BoxDecoration(
        gradient: secure ? AppTheme.secureGradient : AppTheme.brandGradient,
        borderRadius: BorderRadius.circular(size * 0.3),
        boxShadow: [
          BoxShadow(
            color: AppTheme.primary.withValues(alpha: 0.25),
            blurRadius: size * 0.4,
            offset: Offset(0, size * 0.1),
          ),
        ],
      ),
      child: Icon(
        secure ? Icons.shield_rounded : Icons.shield_outlined,
        color: Colors.white,
        size: size * 0.58,
      ),
    );
  }
}

/// A rounded tile used in the menu sheet.
class ActionTile extends StatelessWidget {
  const ActionTile({
    super.key,
    required this.icon,
    required this.label,
    required this.onTap,
    this.active = false,
  });

  final IconData icon;
  final String label;
  final VoidCallback onTap;
  final bool active;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    return SizedBox(
      width: 84,
      child: InkWell(
        borderRadius: BorderRadius.circular(16),
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.symmetric(vertical: 8),
          child: Column(
            children: [
              AnimatedContainer(
                duration: const Duration(milliseconds: 200),
                width: 48,
                height: 48,
                decoration: BoxDecoration(
                  color: active ? c.primary : c.surfaceContainerHighest,
                  borderRadius: BorderRadius.circular(16),
                ),
                child: Icon(icon, color: active ? c.onPrimary : c.onSurfaceVariant),
              ),
              const SizedBox(height: 6),
              Text(
                label,
                textAlign: TextAlign.center,
                maxLines: 2,
                style: Theme.of(context).textTheme.labelSmall,
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// A section heading in settings.
class SectionTitle extends StatelessWidget {
  const SectionTitle(this.text, {super.key});

  final String text;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.fromLTRB(20, 24, 20, 6),
    child: Text(
      text.toUpperCase(),
      style: Theme.of(context).textTheme.labelMedium?.copyWith(
        color: context.colors.primary,
        letterSpacing: 1.1,
        fontWeight: FontWeight.w700,
      ),
    ),
  );
}
