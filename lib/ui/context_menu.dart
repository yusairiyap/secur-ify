import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../browser/tab.dart';
import '../core/scope.dart';
import '../core/theme.dart';
import '../core/url.dart';
import 'split_picker.dart';
import 'widgets.dart';

/// The long-press menu for a link or picture on a page: what was pressed at
/// the top, the four most used actions as big buttons, the rest in groups.
/// Nothing here loads the picture again, so a press never leaks past Tor.
Future<void> showPageMenu(
  BuildContext context, {
  required String? link,
  required String? image,
  required BrowserTab tab,
  required String pane,
}) {
  final browser = Scope.of(context).browser;
  final target = link ?? image ?? '';
  if (target.isEmpty) return Future.value();

  return showModalBottomSheet<void>(
    context: context,
    showDragHandle: true,
    isScrollControlled: true,
    builder: (sheet) {
      void run(VoidCallback f) {
        Navigator.pop(sheet);
        f();
      }

      void copy(String text, String what) => run(() {
        Clipboard.setData(ClipboardData(text: text));
        context.toast('$what copied');
      });

      final c = sheet.colors;
      final text = Theme.of(sheet).textTheme;
      final host = UrlUtil.host(target);

      final quick = <_Quick>[
        if (link != null) ...[
          _Quick(Icons.tab_rounded, 'New tab', () => run(() => browser.newTab(url: link, secure: tab.secure, pane: pane))),
          _Quick(Icons.shield_rounded, 'Secure tab', () => run(() => browser.newTab(url: link, secure: true, pane: pane)),
              tint: AppTheme.secondary),
          _Quick(Icons.copy_rounded, 'Copy', () => copy(link, 'Link')),
          _Quick(Icons.share_outlined, 'Share', () => run(() => browser.native.call<void>('share', {'text': link}))),
        ] else ...[
          _Quick(Icons.image_outlined, 'Open', () => run(() => browser.newTab(url: image, secure: tab.secure, pane: pane))),
          _Quick(Icons.download_rounded, 'Download',
              () => run(() => browser.native.tab('download', tab.id, {'url': image}))),
          _Quick(Icons.copy_rounded, 'Copy address', () => copy(image!, 'Address')),
          _Quick(Icons.share_outlined, 'Share', () => run(() => browser.native.call<void>('share', {'text': image}))),
        ],
      ];

      return SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              // What was pressed.
              Container(
                padding: const EdgeInsets.all(14),
                decoration: BoxDecoration(
                  color: c.surfaceContainerHigh,
                  borderRadius: BorderRadius.circular(24),
                ),
                child: Row(
                  children: [
                    Container(
                      width: 48,
                      height: 48,
                      decoration: BoxDecoration(
                        color: c.secondaryContainer,
                        borderRadius: BorderRadius.circular(16),
                      ),
                      alignment: Alignment.center,
                      child: image != null && link == null
                          ? Icon(Icons.image_rounded, color: c.onSecondaryContainer)
                          : SiteIcon(url: target, size: 28),
                    ),
                    const SizedBox(width: 14),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            host.isEmpty ? (link != null ? 'Link' : 'Picture') : host,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: text.titleMedium,
                          ),
                          const SizedBox(height: 2),
                          Text(
                            target,
                            maxLines: 2,
                            overflow: TextOverflow.ellipsis,
                            style: text.bodySmall?.copyWith(color: c.onSurfaceVariant),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 14),
              Row(
                children: [
                  for (final (i, q) in quick.indexed) ...[
                    if (i > 0) const SizedBox(width: 8),
                    Expanded(child: _QuickButton(q: q)),
                  ],
                ],
              ),
              const SizedBox(height: 14),
              _Group(
                children: [
                  if (link != null) ...[
                    if (browser.canSplit)
                      _Row(
                        Icons.splitscreen_rounded,
                        'Open beside this page',
                        'Pick a side for a new pane',
                        () => run(() => showSplitPicker(context, pane, url: link, secure: tab.secure)),
                      ),
                    _Row(
                      Icons.open_in_new_rounded,
                      'Open in new window',
                      null,
                      () => run(() => browser.native.call<void>('newWindow', {'url': link})),
                    ),
                    if (image == null)
                      _Row(
                        Icons.download_rounded,
                        'Download link',
                        'Save what the link points to',
                        () => run(() => browser.native.tab('download', tab.id, {'url': link})),
                      ),
                  ],
                  if (link != null && image != null) ...[
                    _Row(
                      Icons.image_outlined,
                      'Open picture in new tab',
                      null,
                      () => run(() => browser.newTab(url: image, secure: tab.secure, pane: pane)),
                    ),
                    _Row(
                      Icons.download_rounded,
                      'Download picture',
                      null,
                      () => run(() => browser.native.tab('download', tab.id, {'url': image})),
                    ),
                  ],
                  if (link == null && browser.canSplit)
                    _Row(
                      Icons.splitscreen_rounded,
                      'Open picture beside this page',
                      'Pick a side for a new pane',
                      () => run(() => showSplitPicker(context, pane, url: image, secure: tab.secure)),
                    ),
                ],
              ),
            ],
          ),
        ),
      );
    },
  );
}

class _Quick {
  const _Quick(this.icon, this.label, this.onTap, {this.tint});

  final IconData icon;
  final String label;
  final VoidCallback onTap;
  final Color? tint;
}

class _QuickButton extends StatelessWidget {
  const _QuickButton({required this.q});

  final _Quick q;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    return Material(
      color: q.tint?.withValues(alpha: 0.16) ?? c.primaryContainer,
      borderRadius: BorderRadius.circular(20),
      child: InkWell(
        borderRadius: BorderRadius.circular(20),
        onTap: q.onTap,
        child: Padding(
          padding: const EdgeInsets.symmetric(vertical: 14, horizontal: 4),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(q.icon, color: q.tint ?? c.onPrimaryContainer),
              const SizedBox(height: 6),
              Text(
                q.label,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: Theme.of(context).textTheme.labelMedium?.copyWith(color: c.onSurface),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _Group extends StatelessWidget {
  const _Group({required this.children});

  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    if (children.isEmpty) return const SizedBox.shrink();
    return Material(
      color: context.colors.surfaceContainerLow,
      borderRadius: BorderRadius.circular(24),
      clipBehavior: Clip.antiAlias,
      child: Column(children: children),
    );
  }
}

class _Row extends StatelessWidget {
  const _Row(this.icon, this.title, this.subtitle, this.onTap);

  final IconData icon;
  final String title;
  final String? subtitle;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) => ListTile(
    leading: Icon(icon),
    title: Text(title),
    subtitle: subtitle == null ? null : Text(subtitle!),
    onTap: onTap,
  );
}
