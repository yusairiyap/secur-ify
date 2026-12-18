import 'package:material_ui/material_ui.dart';

import '../browser/layout.dart';
import '../core/scope.dart';
import '../core/theme.dart';
import 'menu_edit_grid.dart';
import 'menu_items.dart';
import 'widgets.dart';

/// The page menu for one pane: quick buttons on top, then the user's own
/// items in pages you swipe between.
class MenuSheet extends StatefulWidget {
  const MenuSheet({super.key, required this.paneId, required this.parent});

  final String paneId;

  /// The screen's context, for actions that open pages after the sheet closes.
  final BuildContext parent;

  @override
  State<MenuSheet> createState() => _MenuSheetState();
}

class _MenuSheetState extends State<MenuSheet> with SingleTickerProviderStateMixin {
  final _pages = PageController();
  late final AnimationController _nudge = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 900),
  );
  int _page = 0;
  bool _hinted = false;
  bool _editing = false;

  @override
  void dispose() {
    _pages.dispose();
    _nudge.dispose();
    super.dispose();
  }

  /// The first time the menu has more than one page, peek at the next one.
  void _maybeHint(int pageCount) {
    if (_hinted || pageCount < 2) return;
    _hinted = true;
    final settings = Scope.of(context).settings;
    if (settings.menuHintSeen) return;
    _nudge.repeat(reverse: true);
    WidgetsBinding.instance.addPostFrameCallback((_) async {
      await Future<void>.delayed(const Duration(milliseconds: 450));
      if (!mounted || !_pages.hasClients) return;
      await _pages.animateTo(72, duration: const Duration(milliseconds: 320), curve: Curves.easeOut);
      if (!mounted || !_pages.hasClients) return;
      await _pages.animateTo(0, duration: const Duration(milliseconds: 380), curve: Curves.easeOutBack);
    });
  }

  void _seen() {
    _nudge.stop();
    final settings = Scope.of(context).settings;
    if (!settings.menuHintSeen) settings.update((s) => s.menuHintSeen = true);
  }

  @override
  Widget build(BuildContext context) {
    final scope = Scope.of(context);
    final browser = scope.browser;
    final library = scope.library;
    final paneId = widget.paneId;
    final parent = widget.parent;
    final tab = browser.tabInPane(paneId);
    final hasPage = tab.created && !tab.showHome && tab.url.startsWith('http');
    final canBookmark = !tab.showHome && tab.url.startsWith('http');
    final c = context.colors;

    void run(VoidCallback action) {
      Navigator.pop(context);
      action();
    }

    final entries = MenuItems.forTab(context, paneId: paneId, tab: tab, parent: parent, run: run);

    return SafeArea(
      child: Padding(
        padding: const EdgeInsets.fromLTRB(12, 0, 12, 8),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Container(
              padding: const EdgeInsets.symmetric(vertical: 4),
              decoration: BoxDecoration(
                color: c.surfaceContainerHigh,
                borderRadius: BorderRadius.circular(28),
              ),
              child: Row(
                mainAxisAlignment: MainAxisAlignment.spaceEvenly,
                children: [
                  IconButton(
                    tooltip: 'Back',
                    onPressed: tab.canBack ? () => run(() => browser.native.tab('back', tab.id)) : null,
                    icon: const Icon(Icons.arrow_back_rounded),
                  ),
                  IconButton(
                    tooltip: 'Forward',
                    onPressed: tab.canForward ? () => run(() => browser.native.tab('forward', tab.id)) : null,
                    icon: const Icon(Icons.arrow_forward_rounded),
                  ),
                  IconButton(
                    tooltip: 'Reload',
                    onPressed: hasPage ? () => run(() => browser.native.tab('reload', tab.id)) : null,
                    icon: const Icon(Icons.refresh_rounded),
                  ),
                  IconButton(
                    tooltip: 'Bookmark',
                    isSelected: library.isBookmarked(tab.url),
                    onPressed: canBookmark
                        ? () => run(() {
                              final added = library.toggleBookmark(tab.title, tab.url);
                              parent.toast(added ? 'Added to bookmarks' : 'Removed from bookmarks');
                            })
                        : null,
                    icon: const Icon(Icons.star_outline_rounded),
                    selectedIcon: Icon(Icons.star_rounded, color: c.primary),
                  ),
                  IconButton(
                    tooltip: 'Home',
                    onPressed: tab.showHome ? null : () => run(() => browser.goHome(tab)),
                    icon: const Icon(Icons.home_outlined),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 8),
            AnimatedSize(
              duration: const Duration(milliseconds: 260),
              curve: Curves.easeOutCubic,
              alignment: Alignment.topCenter,
              child: AnimatedSwitcher(
                duration: const Duration(milliseconds: 200),
                child: _editing
                    ? MenuEditGrid(key: const ValueKey('edit'), onDone: () => setState(() => _editing = false))
                    : KeyedSubtree(key: const ValueKey('menu'), child: LayoutBuilder(
              builder: (context, box) {
                final cols = (box.maxWidth / 88).floor().clamp(4, 6);
                final perPage = cols * 2;
                final pageCount = entries.isEmpty ? 1 : (entries.length / perPage).ceil();
                _maybeHint(pageCount);
                final tileWidth = box.maxWidth / cols;
                return Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    SizedBox(
                      height: 212,
                      child: entries.isEmpty
                          ? Center(
                              child: Text(
                                'Every item is hidden. Tap the pencil to bring some back.',
                                textAlign: TextAlign.center,
                                style: Theme.of(context).textTheme.bodyMedium?.copyWith(color: c.onSurfaceVariant),
                              ),
                            )
                          : PageView.builder(
                              controller: _pages,
                              itemCount: pageCount,
                              onPageChanged: (i) {
                                setState(() => _page = i);
                                _seen();
                              },
                              itemBuilder: (context, p) {
                                final slice = entries.skip(p * perPage).take(perPage).toList();
                                return Wrap(
                                  children: [
                                    for (final e in slice)
                                      SizedBox(
                                        width: tileWidth,
                                        child: Center(
                                          child: ActionTile(icon: e.icon, label: e.label, active: e.active, onTap: e.onTap),
                                        ),
                                      ),
                                  ],
                                );
                              },
                            ),
                    ),
                    SizedBox(
                      height: 44,
                      child: Row(
                        children: [
                          const SizedBox(width: 48),
                          Expanded(
                            child: Row(
                              mainAxisAlignment: MainAxisAlignment.center,
                              children: [
                                for (var i = 0; i < pageCount && pageCount > 1; i++)
                                  GestureDetector(
                                    onTap: () => _pages.animateToPage(i,
                                        duration: const Duration(milliseconds: 300), curve: Curves.easeOutCubic),
                                    child: AnimatedContainer(
                                      duration: const Duration(milliseconds: 220),
                                      margin: const EdgeInsets.symmetric(horizontal: 3, vertical: 12),
                                      width: i == _page ? 22 : 8,
                                      height: 8,
                                      decoration: BoxDecoration(
                                        color: i == _page ? c.primary : c.outlineVariant,
                                        borderRadius: BorderRadius.circular(4),
                                      ),
                                    ),
                                  ),
                                if (pageCount > 1 && !scope.settings.menuHintSeen)
                                  AnimatedBuilder(
                                    animation: _nudge,
                                    builder: (context, child) => Transform.translate(
                                      offset: Offset(-6 * _nudge.value, 0),
                                      child: child,
                                    ),
                                    child: Padding(
                                      padding: const EdgeInsets.only(left: 10),
                                      child: Row(
                                        mainAxisSize: MainAxisSize.min,
                                        children: [
                                          Icon(Icons.swipe_left_rounded, size: 18, color: c.primary),
                                          const SizedBox(width: 4),
                                          Text(
                                            'Swipe for more',
                                            style: Theme.of(context).textTheme.labelMedium?.copyWith(color: c.primary),
                                          ),
                                        ],
                                      ),
                                    ),
                                  ),
                              ],
                            ),
                          ),
                          IconButton(
                            tooltip: 'Edit menu',
                            onPressed: () => setState(() => _editing = true),
                            icon: const Icon(Icons.edit_outlined),
                          ),
                        ],
                      ),
                    ),
                  ],
                );
              },
            )),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

/// Pick a pane layout: one, two, three, 2 x 2, 3 x 2 and more.
Future<void> showLayoutSheet(BuildContext context) {
  final browser = Scope.of(context).browser;
  return showModalBottomSheet<void>(
    context: context,
    builder: (sheet) => SafeArea(
      child: Padding(
        padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Pane layout', style: Theme.of(sheet).textTheme.titleMedium),
            const SizedBox(height: 4),
            Text(
              'Each pane has its own tab and address bar. Drag the dividers to resize, double-tap one to even out. '
              'Long-press a tab\'s icon and drop it on another pane to move it.',
              style: Theme.of(sheet).textTheme.bodySmall,
            ),
            const SizedBox(height: 16),
            Wrap(
              spacing: 12,
              runSpacing: 12,
              children: [
                for (final preset in LayoutPreset.values)
                  InkWell(
                    borderRadius: BorderRadius.circular(14),
                    onTap: () {
                      browser.applyPreset(preset);
                      Navigator.pop(sheet);
                    },
                    child: Padding(
                      padding: const EdgeInsets.all(6),
                      child: Column(
                        children: [
                          _LayoutIcon(preset: preset),
                          const SizedBox(height: 6),
                          Text(preset.label, style: Theme.of(sheet).textTheme.labelSmall),
                        ],
                      ),
                    ),
                  ),
              ],
            ),
            const SizedBox(height: 12),
            Align(
              alignment: Alignment.centerRight,
              child: TextButton.icon(
                onPressed: () {
                  browser.evenOutPanes();
                  Navigator.pop(sheet);
                },
                icon: const Icon(Icons.auto_awesome_mosaic_outlined),
                label: const Text('Even out sizes'),
              ),
            ),
          ],
        ),
      ),
    ),
  );
}

class _LayoutIcon extends StatelessWidget {
  const _LayoutIcon({required this.preset});

  final LayoutPreset preset;

  @override
  Widget build(BuildContext context) {
    final ids = [for (var i = 0; i < preset.count; i++) '$i'];
    final color = context.colors.primary;
    Widget draw(LayoutNode node) => switch (node) {
      PaneNode() => Container(
        margin: const EdgeInsets.all(1.5),
        decoration: BoxDecoration(
          color: color.withValues(alpha: 0.18),
          border: Border.all(color: color, width: 1.5),
          borderRadius: BorderRadius.circular(4),
        ),
      ),
      SplitNode() => Flex(
        direction: node.axis,
        children: [
          for (var i = 0; i < node.children.length; i++)
            Expanded(flex: (node.weights[i] * 10).round(), child: draw(node.children[i])),
        ],
      ),
    };
    return SizedBox(width: 72, height: 50, child: draw(Layouts.build(preset, ids)));
  }
}
