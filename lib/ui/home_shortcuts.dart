import 'dart:io';

import 'package:flutter/services.dart';
import 'package:image_picker/image_picker.dart';
import 'package:material_ui/material_ui.dart';
import 'package:path_provider/path_provider.dart';

import '../browser/tab.dart';
import '../core/scope.dart';
import '../core/theme.dart';
import '../core/url.dart';
import '../data/library.dart';
import '../data/site_icons.dart';
import 'widgets.dart';

/// A shortcut's picture: the site's own icon, its letter, or a photo.
class ShortcutIcon extends StatelessWidget {
  const ShortcutIcon({super.key, required this.link, this.size = 30});

  final SiteLink link;
  final double size;

  @override
  Widget build(BuildContext context) {
    final icon = link.icon;
    if (icon != null && icon != 'letter' && File(icon).existsSync()) {
      return ClipRRect(
        borderRadius: BorderRadius.circular(size * 0.25),
        child: Image.file(File(icon), width: size, height: size, fit: BoxFit.cover, cacheWidth: (size * 3).round()),
      );
    }
    final settings = Scope.of(context).settings;
    if (icon == 'letter' || !settings.siteIcons) {
      return SiteIcon(url: link.url, title: link.title, size: size);
    }
    return ListenableBuilder(
      listenable: SiteIcons.instance,
      builder: (context, _) => AnimatedSwitcher(
        duration: const Duration(milliseconds: 250),
        child: SiteIcon(
          key: ValueKey(SiteIcons.instance.iconFor(link.url) != null),
          url: link.url,
          title: link.title,
          bytes: SiteIcons.instance.iconFor(link.url),
          size: size,
        ),
      ),
    );
  }
}

/// The shortcuts widget. Hold an icon to drag it: drop it on another icon to
/// swap places, or on Edit or Remove at the top. Hold without moving for options.
class ShortcutsGrid extends StatelessWidget {
  const ShortcutsGrid({
    super.key,
    required this.tab,
    required this.onBg,
    required this.shadow,
    required this.editing,
    required this.onDrag,
  });

  final BrowserTab tab;
  final Color onBg;
  final bool shadow;
  final bool editing;

  /// Told when a shortcut is lifted (the link) and put down (null).
  final ValueChanged<SiteLink?> onDrag;

  @override
  Widget build(BuildContext context) {
    final scope = Scope.of(context);
    final library = scope.library;
    return ListenableBuilder(
      listenable: Listenable.merge([library, scope.settings]),
      builder: (context, _) {
        final links = library.shortcuts;
        return SingleChildScrollView(
          physics: editing ? const NeverScrollableScrollPhysics() : null,
          child: Wrap(
            alignment: WrapAlignment.center,
            runSpacing: 4,
            children: [
              for (final link in links)
                _DraggableShortcut(
                  key: ValueKey('${link.url}|${link.time.millisecondsSinceEpoch}'),
                  link: link,
                  onBg: onBg,
                  shadow: shadow,
                  enabled: !editing,
                  onTap: () => scope.browser.navigate(tab, link.url),
                  onDrag: onDrag,
                ),
              _ShortcutTile(
                onBg: onBg,
                shadow: shadow,
                label: 'Add',
                icon: Icon(Icons.add_rounded, color: context.colors.primary, size: 28),
                onTap: editing ? null : () => editShortcutDialog(context, null),
              ),
            ],
          ),
        );
      },
    );
  }
}

class _DraggableShortcut extends StatefulWidget {
  const _DraggableShortcut({
    super.key,
    required this.link,
    required this.onBg,
    required this.shadow,
    required this.enabled,
    required this.onTap,
    required this.onDrag,
  });

  final SiteLink link;
  final Color onBg;
  final bool shadow;
  final bool enabled;
  final VoidCallback onTap;
  final ValueChanged<SiteLink?> onDrag;

  @override
  State<_DraggableShortcut> createState() => _DraggableShortcutState();
}

class _DraggableShortcutState extends State<_DraggableShortcut> {
  Offset _start = Offset.zero;
  bool _hover = false;

  @override
  Widget build(BuildContext context) {
    final link = widget.link;
    final tile = _ShortcutTile(
      onBg: widget.onBg,
      shadow: widget.shadow,
      label: link.title,
      icon: ShortcutIcon(link: link),
      highlight: _hover,
      onTap: widget.enabled ? widget.onTap : null,
    );
    if (!widget.enabled) return tile;
    final library = Scope.of(context).library;
    return DragTarget<SiteLink>(
      onWillAcceptWithDetails: (d) {
        if (d.data == link) return false;
        setState(() => _hover = true);
        return true;
      },
      onLeave: (_) => setState(() => _hover = false),
      onAcceptWithDetails: (d) {
        setState(() => _hover = false);
        HapticFeedback.lightImpact();
        library.moveShortcut(d.data, link);
      },
      builder: (context, _, _) => LongPressDraggable<SiteLink>(
        data: link,
        hapticFeedbackOnStart: true,
        onDragStarted: () {
          final box = context.findRenderObject() as RenderBox?;
          _start = box?.localToGlobal(Offset.zero) ?? Offset.zero;
          widget.onDrag(link);
        },
        onDragEnd: (d) {
          widget.onDrag(null);
          if (!d.wasAccepted && (d.offset - _start).distance < 14) {
            showShortcutOptions(this.context, link);
          }
        },
        feedback: Material(
          color: Colors.transparent,
          child: Transform.scale(scale: 1.12, child: _ShortcutTile(onBg: widget.onBg, shadow: true, label: link.title, icon: ShortcutIcon(link: link), lifted: true)),
        ),
        childWhenDragging: Opacity(opacity: 0.2, child: tile),
        child: tile,
      ),
    );
  }
}

class _ShortcutTile extends StatelessWidget {
  const _ShortcutTile({
    required this.onBg,
    required this.shadow,
    required this.label,
    required this.icon,
    this.onTap,
    this.highlight = false,
    this.lifted = false,
  });

  final Color onBg;
  final bool shadow;
  final String label;
  final Widget icon;
  final VoidCallback? onTap;
  final bool highlight;
  final bool lifted;

  @override
  Widget build(BuildContext context) {
    final dark = context.isDark;
    final c = context.colors;
    return InkWell(
      borderRadius: BorderRadius.circular(18),
      onTap: onTap,
      child: SizedBox(
        width: 76,
        child: Padding(
          padding: const EdgeInsets.symmetric(vertical: 6),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              AnimatedContainer(
                duration: const Duration(milliseconds: 160),
                width: 54,
                height: 54,
                alignment: Alignment.center,
                decoration: BoxDecoration(
                  color: highlight ? c.primaryContainer : (dark ? const Color(0xFF232733) : Colors.white),
                  borderRadius: BorderRadius.circular(18),
                  border: highlight ? Border.all(color: c.primary, width: 2) : null,
                  boxShadow: [
                    BoxShadow(
                      color: lifted ? Colors.black38 : Colors.black12,
                      blurRadius: lifted ? 18 : 10,
                      offset: const Offset(0, 3),
                    ),
                  ],
                ),
                child: icon,
              ),
              const SizedBox(height: 6),
              Text(
                label,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(
                  color: onBg,
                  fontSize: 12,
                  shadows: shadow ? const [Shadow(blurRadius: 8, color: Colors.black54)] : null,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// Open, edit or remove one shortcut.
Future<void> showShortcutOptions(BuildContext context, SiteLink link) {
  final scope = Scope.of(context);
  return showModalBottomSheet<void>(
    context: context,
    builder: (sheet) => SafeArea(
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          ListTile(
            leading: SizedBox(width: 32, child: Center(child: ShortcutIcon(link: link, size: 28))),
            title: Text(link.title),
            subtitle: Text(UrlUtil.host(link.url)),
          ),
          const Divider(height: 1),
          ListTile(
            leading: const Icon(Icons.open_in_new_rounded),
            title: const Text('Open in new tab'),
            onTap: () {
              Navigator.pop(sheet);
              scope.browser.newTab(url: link.url);
            },
          ),
          ListTile(
            leading: const Icon(Icons.edit_outlined),
            title: const Text('Edit'),
            onTap: () {
              Navigator.pop(sheet);
              editShortcutDialog(context, link);
            },
          ),
          ListTile(
            leading: const Icon(Icons.delete_outline_rounded),
            title: const Text('Remove'),
            onTap: () {
              Navigator.pop(sheet);
              removeShortcutWithUndo(context, link);
            },
          ),
          const SizedBox(height: 8),
        ],
      ),
    ),
  );
}

void removeShortcutWithUndo(BuildContext context, SiteLink link) {
  final library = Scope.of(context).library;
  final index = library.shortcuts.indexOf(link);
  library.removeShortcut(link);
  ScaffoldMessenger.maybeOf(context)
    ?..hideCurrentSnackBar()
    ..showSnackBar(
      SnackBar(
        content: Text('Removed ${link.title}'),
        action: SnackBarAction(label: 'Undo', onPressed: () => library.insertShortcut(index, link)),
      ),
    );
}

/// Add a shortcut ([link] null) or change its name, address and picture.
Future<void> editShortcutDialog(BuildContext context, SiteLink? link) async {
  final library = Scope.of(context).library;
  final result = await showDialog<(String, String, String?)>(
    context: context,
    builder: (dialog) => _ShortcutDialog(link: link),
  );
  if (result == null) return;
  final (title, url, icon) = result;
  if (link == null) {
    library.addShortcut(title, url);
    if (icon != null) {
      final added = library.shortcuts.lastOrNull;
      if (added != null) library.editShortcut(added, title: title, url: url, icon: icon);
    }
  } else {
    if (link.icon != null && link.icon != icon && link.icon != 'letter') File(link.icon!).delete().ignore();
    library.editShortcut(link, title: title, url: url, icon: icon);
  }
}

class _ShortcutDialog extends StatefulWidget {
  const _ShortcutDialog({required this.link});

  final SiteLink? link;

  @override
  State<_ShortcutDialog> createState() => _ShortcutDialogState();
}

class _ShortcutDialogState extends State<_ShortcutDialog> {
  late final _name = TextEditingController(text: widget.link?.title ?? '');
  late final _url = TextEditingController(text: widget.link?.url ?? '');
  late String _mode = switch (widget.link?.icon) {
    null => 'site',
    'letter' => 'letter',
    _ => 'photo',
  };
  late String? _photo = _mode == 'photo' ? widget.link?.icon : null;

  @override
  void dispose() {
    _name.dispose();
    _url.dispose();
    super.dispose();
  }

  String get _cleanUrl {
    final u = _url.text.trim();
    if (u.isEmpty) return '';
    return u.contains('://') ? u : 'https://$u';
  }

  Future<void> _pickPhoto() async {
    final picked = await ImagePicker().pickImage(source: ImageSource.gallery, maxWidth: 256, imageQuality: 90);
    if (picked == null) return;
    final dir = await getApplicationSupportDirectory();
    final target = '${dir.path}/shortcut_${DateTime.now().millisecondsSinceEpoch}.png';
    await File(picked.path).copy(target);
    if (mounted) setState(() => _photo = target);
  }

  @override
  Widget build(BuildContext context) {
    final preview = SiteLink(
      _name.text.isEmpty ? UrlUtil.host(_cleanUrl) : _name.text,
      _cleanUrl,
      null,
      switch (_mode) {
        'letter' => 'letter',
        'photo' => _photo,
        _ => null,
      },
    );
    return AlertDialog(
      title: Text(widget.link == null ? 'Add shortcut' : 'Edit shortcut'),
      content: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Container(
              width: 64,
              height: 64,
              alignment: Alignment.center,
              decoration: BoxDecoration(
                color: context.colors.surfaceContainerHighest,
                borderRadius: BorderRadius.circular(20),
              ),
              child: _cleanUrl.isEmpty ? const Icon(Icons.public_rounded) : ShortcutIcon(link: preview, size: 36),
            ),
            const SizedBox(height: 16),
            TextField(
              controller: _name,
              decoration: const InputDecoration(labelText: 'Name'),
              textCapitalization: TextCapitalization.sentences,
              onChanged: (_) => setState(() {}),
            ),
            const SizedBox(height: 8),
            TextField(
              controller: _url,
              decoration: const InputDecoration(labelText: 'Address'),
              keyboardType: TextInputType.url,
              autocorrect: false,
              onChanged: (_) => setState(() {}),
            ),
            const SizedBox(height: 16),
            SegmentedButton<String>(
              segments: const [
                ButtonSegment(value: 'site', label: Text('Site icon')),
                ButtonSegment(value: 'letter', label: Text('Letter')),
                ButtonSegment(value: 'photo', label: Text('Photo')),
              ],
              selected: {_mode},
              showSelectedIcon: false,
              onSelectionChanged: (v) {
                setState(() => _mode = v.first);
                if (_mode == 'photo' && _photo == null) _pickPhoto();
              },
            ),
            if (_mode == 'site' && _cleanUrl.isNotEmpty)
              TextButton.icon(
                onPressed: () => SiteIcons.instance.refresh(_cleanUrl),
                icon: const Icon(Icons.refresh_rounded),
                label: const Text('Load the icon again'),
              ),
            if (_mode == 'photo')
              TextButton.icon(
                onPressed: _pickPhoto,
                icon: const Icon(Icons.photo_library_outlined),
                label: Text(_photo == null ? 'Choose a photo' : 'Choose another photo'),
              ),
          ],
        ),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.pop(context), child: const Text('Cancel')),
        FilledButton(
          onPressed: _cleanUrl.isEmpty
              ? null
              : () => Navigator.pop(context, (preview.title, _cleanUrl, preview.icon)),
          child: const Text('Save'),
        ),
      ],
    );
  }
}
