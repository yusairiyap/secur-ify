import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../browser/browser.dart';
import '../browser/layout.dart';
import '../browser/tab.dart';
import '../core/scope.dart';
import '../core/theme.dart';
import 'widgets.dart';

/// All tabs as cards. Tap one to show it in the pane you came from, hold one
/// to drag it to a new place or into a group.
class TabSwitcher extends StatefulWidget {
  const TabSwitcher({super.key, required this.paneId});

  final String paneId;

  @override
  State<TabSwitcher> createState() => _TabSwitcherState();
}

class _TabSwitcherState extends State<TabSwitcher> {
  /// The tab being dragged, if any. The bottom of the screen turns into drop
  /// spots while one is.
  final _dragging = ValueNotifier<String?>(null);

  @override
  void dispose() {
    _dragging.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final browser = Scope.of(context).browser;
    return ListenableBuilder(
      listenable: browser,
      builder: (context, _) {
        final width = MediaQuery.sizeOf(context).width;
        final columns = (width / 200).floor().clamp(2, 6).toInt();
        final tabs = browser.tabs;
        return Scaffold(
          appBar: AppBar(
            title: Text('${tabs.length} ${tabs.length == 1 ? 'tab' : 'tabs'}'),
            bottom: PreferredSize(
              preferredSize: const Size.fromHeight(24),
              child: Padding(
                padding: const EdgeInsets.only(bottom: 8),
                child: Text(
                  'Hold a tab to drag it into a group. Swipe sideways to close.',
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(color: context.colors.onSurfaceVariant),
                ),
              ),
            ),
            actions: [
              PopupMenuButton<String>(
                onSelected: (v) async {
                  if (v == 'closeAll') {
                    await browser.closeAllTabs();
                    if (context.mounted) Navigator.pop(context);
                  }
                },
                itemBuilder: (_) => const [
                  PopupMenuItem(value: 'closeAll', child: Text('Close all tabs')),
                ],
              ),
            ],
          ),
          body: Stack(
            children: [
              Positioned.fill(
                child: _TabGrid(
                  browser: browser,
                  columns: columns,
                  paneId: widget.paneId,
                  dragging: _dragging,
                ),
              ),
              Positioned(
                left: 0,
                right: 0,
                bottom: 0,
                child: ValueListenableBuilder<String?>(
                  valueListenable: _dragging,
                  builder: (context, id, _) => AnimatedSwitcher(
                    duration: const Duration(milliseconds: 180),
                    switchInCurve: Curves.easeOutCubic,
                    transitionBuilder: (child, a) => SlideTransition(
                      position: Tween(begin: const Offset(0, 1), end: Offset.zero).animate(a),
                      child: FadeTransition(opacity: a, child: child),
                    ),
                    child: id == null
                        ? _NewTabButtons(key: const ValueKey('new'), browser: browser, paneId: widget.paneId)
                        : _DropBar(key: const ValueKey('drop'), browser: browser, tabId: id),
                  ),
                ),
              ),
            ],
          ),
        );
      },
    );
  }
}

class _NewTabButtons extends StatelessWidget {
  const _NewTabButtons({super.key, required this.browser, required this.paneId});

  final BrowserModel browser;
  final String paneId;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    return DecoratedBox(
      decoration: BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topCenter,
          end: Alignment.bottomCenter,
          colors: [c.surface.withValues(alpha: 0), c.surface.withValues(alpha: 0.95), c.surface],
          stops: const [0, 0.35, 1],
        ),
      ),
      child: SafeArea(
        top: false,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(16, 28, 16, 12),
          child: Center(
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 520),
              child: Row(
                children: [
                  Expanded(
                    child: FilledButton.tonalIcon(
                      style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(52)),
                      onPressed: () {
                        browser.newTab(secure: false, pane: paneId);
                        Navigator.pop(context);
                      },
                      icon: const Icon(Icons.add_rounded),
                      label: const Text('New tab'),
                    ),
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: FilledButton.icon(
                      style: FilledButton.styleFrom(
                        minimumSize: const Size.fromHeight(52),
                        backgroundColor: AppTheme.deep,
                        foregroundColor: Colors.white,
                      ),
                      onPressed: () {
                        browser.newTab(secure: true, pane: paneId);
                        Navigator.pop(context);
                      },
                      icon: const Icon(Icons.shield_rounded),
                      label: const Text('Secure tab'),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

/// A small icon button that fits in a card or group header without taking
/// the room a full-size button needs.
class _MiniButton extends StatelessWidget {
  const _MiniButton({required this.icon, required this.tooltip, required this.onTap, this.size = 18, this.turns = 0});

  final IconData icon;
  final String tooltip;
  final VoidCallback? onTap;
  final double size;
  final double turns;

  @override
  Widget build(BuildContext context) {
    return Tooltip(
      message: tooltip,
      child: InkResponse(
        onTap: onTap,
        radius: 18,
        child: SizedBox(
          width: 32,
          height: 40,
          child: AnimatedRotation(
            turns: turns,
            duration: const Duration(milliseconds: 180),
            child: Icon(icon, size: size, color: context.colors.onSurfaceVariant),
          ),
        ),
      ),
    );
  }
}

/// Drop spots shown while a tab is held: start a group, leave a group, close.
class _DropBar extends StatelessWidget {
  const _DropBar({super.key, required this.browser, required this.tabId});

  final BrowserModel browser;
  final String tabId;

  @override
  Widget build(BuildContext context) {
    final grouped = browser.tabById(tabId)?.groupId != null;
    return SafeArea(
      top: false,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
        child: Row(
          children: [
            Expanded(
              child: _DropSpot(
                icon: Icons.library_add_outlined,
                label: 'New group',
                onDrop: (id) {
                  final g = browser.newGroup(id);
                  HapticFeedback.mediumImpact();
                  context.toast('Added to ${g.name}');
                },
              ),
            ),
            if (grouped) ...[
              const SizedBox(width: 10),
              Expanded(
                child: _DropSpot(
                  icon: Icons.output_rounded,
                  label: 'Leave group',
                  onDrop: browser.removeFromGroup,
                ),
              ),
            ],
            const SizedBox(width: 10),
            Expanded(
              child: _DropSpot(
                icon: Icons.delete_outline_rounded,
                label: 'Close',
                danger: true,
                onDrop: browser.closeTab,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _DropSpot extends StatelessWidget {
  const _DropSpot({required this.icon, required this.label, required this.onDrop, this.danger = false});

  final IconData icon;
  final String label;
  final void Function(String id) onDrop;
  final bool danger;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    return DragTarget<String>(
      onWillAcceptWithDetails: (_) {
        HapticFeedback.selectionClick();
        return true;
      },
      onAcceptWithDetails: (d) => onDrop(d.data),
      builder: (context, candidates, _) {
        final over = candidates.isNotEmpty;
        final tint = danger ? c.error : c.primary;
        final fg = over ? (danger ? c.onError : c.onPrimary) : c.onSurface;
        return AnimatedContainer(
          duration: const Duration(milliseconds: 140),
          curve: Curves.easeOut,
          height: 64,
          decoration: BoxDecoration(
            color: over ? tint : c.surfaceContainerHighest,
            borderRadius: BorderRadius.circular(20),
            boxShadow: const [BoxShadow(color: Colors.black26, blurRadius: 12, offset: Offset(0, 4))],
          ),
          child: Row(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              Icon(icon, color: over ? fg : tint),
              const SizedBox(width: 8),
              Flexible(
                child: Text(
                  label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(fontWeight: FontWeight.w600, color: fg),
                ),
              ),
            ],
          ),
        );
      },
    );
  }
}

/// The cards laid out by hand, so when one closes or moves the others slide
/// into their new places instead of jumping. Groups get a header and a soft
/// band in their colour.
class _TabGrid extends StatefulWidget {
  const _TabGrid({required this.browser, required this.columns, required this.paneId, required this.dragging});

  final BrowserModel browser;
  final int columns;
  final String paneId;
  final ValueNotifier<String?> dragging;

  @override
  State<_TabGrid> createState() => _TabGridState();
}

class _TabGridState extends State<_TabGrid> {
  final Set<String> _closing = {};

  /// Tabs that were there when the switcher opened. Only tabs added later
  /// grow in; the rest are simply there, which keeps opening light.
  late final Set<String> _initial = {for (final t in widget.browser.tabs) t.id};

  static const _gap = 12.0;
  static const _side = 12.0;
  static const _header = 52.0;

  void _close(String id) {
    if (!_closing.add(id)) return;
    setState(() {});
    Future.delayed(const Duration(milliseconds: 160), () {
      if (!mounted) return;
      _closing.remove(id);
      widget.browser.closeTab(id);
    });
  }

  @override
  Widget build(BuildContext context) {
    final browser = widget.browser;
    final names = browser.multiPane ? Layouts.positionNames(browser.root) : const <String, String>{};
    return LayoutBuilder(
      builder: (context, constraints) {
        final cols = widget.columns;
        final fullW = constraints.maxWidth;
        final cellW = (fullW - _side * 2 - _gap * (cols - 1)) / cols;
        final cellH = cellW / 0.72;
        final cacheWidth = (cellW * MediaQuery.devicePixelRatioOf(context)).round();

        // Work out where every card, group header and group band goes.
        final cards = <(BrowserTab, Rect)>[];
        final headers = <(TabGroup, String, Rect)>[];
        final bands = <(TabGroup, String, Rect)>[];
        var y = 4.0;
        var col = 0;
        var seg = 0;
        String? current;
        TabGroup? bandGroup;
        var bandTop = 0.0;

        void newRow() {
          if (col != 0) {
            y += cellH + _gap;
            col = 0;
          }
        }

        void closeBand() {
          final g = bandGroup;
          if (g == null) return;
          newRow();
          bands.add((g, '${g.id}-$seg', Rect.fromLTWH(_side / 2, bandTop, fullW - _side, y - bandTop - _gap / 2)));
          y += _gap / 2;
          bandGroup = null;
        }

        for (final tab in browser.tabs) {
          final group = browser.groupById(tab.groupId);
          if (group?.id != current) {
            closeBand();
            newRow();
            current = group?.id;
            if (group != null) {
              seg++;
              bandTop = y;
              bandGroup = group;
              headers.add((group, '${group.id}-$seg', Rect.fromLTWH(_side, y + 4, fullW - _side * 2, _header - 6)));
              y += _header;
            }
          }
          if (group != null && group.collapsed) continue;
          cards.add((tab, Rect.fromLTWH(_side + col * (cellW + _gap), y, cellW, cellH)));
          col++;
          if (col == cols) {
            col = 0;
            y += cellH + _gap;
          }
        }
        closeBand();
        newRow();
        final height = y + 110;

        return SingleChildScrollView(
          child: SizedBox(
            height: height,
            child: Stack(
              children: [
                for (final (g, key, r) in bands)
                  _place(
                    'band-$key',
                    r,
                    DecoratedBox(
                      decoration: BoxDecoration(
                        color: g.value.withValues(alpha: context.isDark ? 0.14 : 0.09),
                        borderRadius: BorderRadius.circular(24),
                      ),
                    ),
                  ),
                for (final (g, key, r) in headers)
                  _place('head-$key', r, _GroupHeader(group: g, paneId: widget.paneId)),
                for (final (tab, r) in cards)
                  _place(
                    'slot-${tab.id}',
                    r,
                    RepaintBoundary(
                      child: _maybeAppear(
                        tab.id,
                        AnimatedScale(
                          scale: _closing.contains(tab.id) ? 0.85 : 1,
                          duration: const Duration(milliseconds: 160),
                          curve: Curves.easeIn,
                          child: AnimatedOpacity(
                            opacity: _closing.contains(tab.id) ? 0 : 1,
                            duration: const Duration(milliseconds: 160),
                            child: Dismissible(
                              key: ValueKey('card-${tab.id}'),
                              resizeDuration: null,
                              onDismissed: (_) => browser.closeTab(tab.id),
                              child: _DraggableCard(
                                tab: tab,
                                size: Size(cellW, cellH),
                                paneId: widget.paneId,
                                paneName: names[browser.paneOfTab(tab.id)],
                                cacheWidth: cacheWidth,
                                dragging: widget.dragging,
                                onClose: () => _close(tab.id),
                              ),
                            ),
                          ),
                        ),
                      ),
                    ),
                  ),
              ],
            ),
          ),
        );
      },
    );
  }

  Widget _place(String key, Rect rect, Widget child) => AnimatedPositioned(
    key: ValueKey(key),
    duration: const Duration(milliseconds: 260),
    curve: Curves.easeOutCubic,
    left: rect.left,
    top: rect.top,
    width: rect.width,
    height: rect.height,
    child: child,
  );

  Widget _maybeAppear(String id, Widget child) => _initial.contains(id) ? child : _Appear(child: child);
}

/// Grows a new card in, once.
class _Appear extends StatelessWidget {
  const _Appear({required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) {
    return TweenAnimationBuilder<double>(
      tween: Tween(begin: 0.9, end: 1),
      duration: const Duration(milliseconds: 220),
      curve: Curves.easeOutCubic,
      builder: (context, v, child) => Transform.scale(
        scale: v,
        child: Opacity(opacity: ((v - 0.9) * 10).clamp(0.0, 1.0), child: child),
      ),
      child: child,
    );
  }
}

/// A card you can hold and drag. Passing over another card moves this one
/// into its place, and into that card's group.
class _DraggableCard extends StatelessWidget {
  const _DraggableCard({
    required this.tab,
    required this.size,
    required this.paneId,
    required this.paneName,
    required this.cacheWidth,
    required this.dragging,
    required this.onClose,
  });

  final BrowserTab tab;
  final Size size;
  final String paneId;
  final String? paneName;
  final int cacheWidth;
  final ValueNotifier<String?> dragging;
  final VoidCallback onClose;

  @override
  Widget build(BuildContext context) {
    final browser = Scope.of(context).browser;
    Widget card({bool lifted = false}) => _TabCard(
      tab: tab,
      paneId: paneId,
      paneName: paneName,
      cacheWidth: cacheWidth,
      lifted: lifted,
      onClose: onClose,
    );
    return DragTarget<String>(
      onWillAcceptWithDetails: (d) {
        if (d.data == tab.id) return false;
        HapticFeedback.selectionClick();
        browser.moveTabTo(d.data, tab.id);
        return true;
      },
      onAcceptWithDetails: (_) {},
      builder: (context, _, _) => LongPressDraggable<String>(
        data: tab.id,
        hapticFeedbackOnStart: true,
        onDragStarted: () => dragging.value = tab.id,
        onDragEnd: (_) => dragging.value = null,
        onDraggableCanceled: (_, _) => dragging.value = null,
        feedback: SizedBox.fromSize(
          size: size,
          child: Transform.scale(scale: 1.05, child: card(lifted: true)),
        ),
        childWhenDragging: Opacity(opacity: 0.25, child: card()),
        child: card(),
      ),
    );
  }
}

class _TabCard extends StatelessWidget {
  const _TabCard({
    required this.tab,
    required this.paneId,
    required this.paneName,
    required this.cacheWidth,
    required this.onClose,
    this.lifted = false,
  });

  final BrowserTab tab;
  final String paneId;
  final String? paneName;
  final int cacheWidth;
  final VoidCallback onClose;
  final bool lifted;

  @override
  Widget build(BuildContext context) {
    final browser = Scope.of(context).browser;
    // Each card follows its own tab, so a late picture or title fills in
    // without redrawing the whole grid.
    return ListenableBuilder(
      listenable: tab,
      builder: (context, _) {
        final here = browser.paneOfTab(tab.id) == paneId;
        final group = browser.groupById(tab.groupId);
        final thumb = tab.thumbnail;
        final c = context.colors;
        final outline = here ? (tab.secure ? AppTheme.secondary : c.primary) : (group?.value ?? Colors.transparent);
        final label = paneName;

        return Material(
          color: context.bar,
          elevation: lifted ? 12 : (here ? 6 : 1),
          shadowColor: Colors.black26,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(18),
            side: BorderSide(color: outline, width: here ? 2.5 : 1.5),
          ),
          clipBehavior: Clip.antiAlias,
          child: InkWell(
            onTap: lifted
                ? null
                : () {
                    browser.showTab(tab.id, paneId);
                    Navigator.pop(context);
                  },
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                SizedBox(
                  height: 40,
                  child: Row(
                    children: [
                      const SizedBox(width: 10),
                      SiteIcon(url: tab.url, bytes: tab.favicon, title: tab.title, size: 16),
                      if (tab.secure) ...[
                        const SizedBox(width: 6),
                        Icon(Icons.shield_rounded, size: 14, color: AppTheme.secondary),
                      ],
                      const SizedBox(width: 8),
                      Expanded(
                        child: Text(
                          tab.label,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: c.onSurface),
                        ),
                      ),
                      _MiniButton(
                        icon: Icons.more_vert_rounded,
                        tooltip: 'More',
                        onTap: lifted ? null : () => showTabOptions(context, tab, paneId, onClose: onClose),
                      ),
                      _MiniButton(
                        icon: Icons.close_rounded,
                        tooltip: 'Close tab',
                        onTap: lifted ? null : onClose,
                      ),
                      const SizedBox(width: 4),
                    ],
                  ),
                ),
                Expanded(
                  child: Stack(
                    fit: StackFit.expand,
                    children: [
                      if (thumb != null && !tab.showHome)
                        Image.memory(
                          thumb,
                          fit: BoxFit.cover,
                          alignment: Alignment.topCenter,
                          gaplessPlayback: true,
                          cacheWidth: cacheWidth,
                          filterQuality: FilterQuality.low,
                        )
                      else
                        DecoratedBox(
                          decoration: BoxDecoration(
                            gradient: tab.secure
                                ? AppTheme.secureGradient
                                : LinearGradient(
                                    colors: [c.primaryContainer.withValues(alpha: 0.5), c.surface],
                                    begin: Alignment.topLeft,
                                    end: Alignment.bottomRight,
                                  ),
                          ),
                          child: Center(
                            child: tab.showHome || tab.url.isEmpty
                                ? BrandMark(size: 44, secure: tab.secure)
                                : SiteIcon(url: tab.url, bytes: tab.favicon, title: tab.title, size: 44),
                          ),
                        ),
                      if (label != null)
                        Positioned(
                          left: 8,
                          bottom: 8,
                          child: Container(
                            padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                            decoration: BoxDecoration(color: Colors.black54, borderRadius: BorderRadius.circular(10)),
                            child: Text(label, style: const TextStyle(color: Colors.white, fontSize: 11)),
                          ),
                        ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        );
      },
    );
  }
}

/// The three-dot menu on a tab card.
Future<void> showTabOptions(BuildContext context, BrowserTab tab, String paneId, {required VoidCallback onClose}) {
  final browser = Scope.of(context).browser;
  final group = browser.groupById(tab.groupId);
  final others = browser.groups.where((g) => g.id != tab.groupId).toList();
  return showModalBottomSheet<void>(
    context: context,
    isScrollControlled: true,
    builder: (sheet) => SafeArea(
      child: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(20, 0, 20, 8),
              child: Row(
                children: [
                  SiteIcon(url: tab.url, bytes: tab.favicon, title: tab.title, size: 20),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Text(
                      tab.label,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: Theme.of(sheet).textTheme.titleMedium,
                    ),
                  ),
                ],
              ),
            ),
            ListTile(
              leading: const Icon(Icons.view_quilt_outlined),
              title: const Text('Show in pane'),
              subtitle: Text(browser.multiPane ? 'Top, bottom, left or right' : 'Split the screen, right or below'),
              trailing: const Icon(Icons.chevron_right_rounded),
              onTap: () async {
                Navigator.pop(sheet);
                final pick = await pickPane(context, tab);
                if (pick == null) return;
                switch (pick) {
                  case _newRight || _newBelow:
                    browser.moveTabToNewPane(
                      tab.id,
                      browser.paneOfTab(tab.id) ?? paneId,
                      pick == _newRight ? Axis.horizontal : Axis.vertical,
                    );
                  default:
                    browser.showTab(tab.id, pick);
                }
                if (context.mounted) Navigator.pop(context);
              },
            ),
            ListTile(
              leading: const Icon(Icons.content_copy_rounded),
              title: const Text('Duplicate tab'),
              onTap: () {
                browser.duplicateTab(tab.id);
                Navigator.pop(sheet);
              },
            ),
            if (group != null)
              ListTile(
                leading: Icon(Icons.output_rounded, color: group.value),
                title: Text('Remove from ${group.name}'),
                onTap: () {
                  browser.removeFromGroup(tab.id);
                  Navigator.pop(sheet);
                },
              ),
            ListTile(
              leading: const Icon(Icons.library_add_outlined),
              title: const Text('Add to new group'),
              onTap: () {
                Navigator.pop(sheet);
                final g = browser.newGroup(tab.id);
                renameGroup(context, g);
              },
            ),
            for (final g in others)
              ListTile(
                leading: Icon(Icons.circle, size: 16, color: g.value),
                title: Text('Add to ${g.name}'),
                onTap: () {
                  browser.addToGroup(tab.id, g.id);
                  Navigator.pop(sheet);
                },
              ),
            ListTile(
              leading: Icon(tab.secure ? Icons.shield_outlined : Icons.shield_rounded),
              title: Text(tab.secure ? 'Turn off secure mode' : 'Turn on secure mode'),
              onTap: () {
                browser.setSecure(tab, !tab.secure);
                Navigator.pop(sheet);
              },
            ),
            ListTile(
              leading: const Icon(Icons.close_rounded),
              title: const Text('Close tab'),
              onTap: () {
                Navigator.pop(sheet);
                onClose();
              },
            ),
          ],
        ),
      ),
    ),
  );
}

const _newRight = 'new:right';
const _newBelow = 'new:below';

/// Asks which pane to show [tab] in. Panes are named by where they are on
/// screen, with a small map of the layout beside each. Two more rows split
/// the screen to make a new pane on the right or below.
Future<String?> pickPane(BuildContext context, BrowserTab tab) {
  final browser = Scope.of(context).browser;
  final names = Layouts.positionNames(browser.root);
  final rects = Layouts.rects(browser.root);
  final shownIn = browser.paneOfTab(tab.id);
  return showModalBottomSheet<String>(
    context: context,
    isScrollControlled: true,
    builder: (sheet) {
      final c = sheet.colors;
      return SafeArea(
        child: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Padding(
                padding: const EdgeInsets.fromLTRB(20, 0, 20, 8),
                child: Text('Show in which pane?', style: Theme.of(sheet).textTheme.titleMedium),
              ),
              for (final pane in browser.panes)
                ListTile(
                  leading: SizedBox(
                    width: 44,
                    height: 32,
                    child: CustomPaint(painter: _PaneMap(rects, pane, c.primary, c.outline)),
                  ),
                  title: Text(names[pane] ?? 'Pane'),
                  subtitle: Text(
                    pane == shownIn ? 'Showing this tab now' : 'Now showing ${browser.tabInPane(pane).label}',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                  ),
                  trailing: pane == shownIn ? Icon(Icons.check_rounded, color: c.primary) : null,
                  onTap: () => Navigator.pop(sheet, pane),
                ),
              if (browser.canSplit) ...[
                const Divider(indent: 20, endIndent: 20),
                ListTile(
                  leading: const SizedBox(width: 44, child: Icon(Icons.vertical_split_rounded)),
                  title: const Text('New pane on the right'),
                  onTap: () => Navigator.pop(sheet, _newRight),
                ),
                ListTile(
                  leading: const SizedBox(width: 44, child: Icon(Icons.horizontal_split_rounded)),
                  title: const Text('New pane below'),
                  onTap: () => Navigator.pop(sheet, _newBelow),
                ),
              ],
            ],
          ),
        ),
      );
    },
  );
}

/// A tiny drawing of the pane layout with one pane filled in.
class _PaneMap extends CustomPainter {
  _PaneMap(this.rects, this.highlight, this.on, this.off);

  final Map<String, Rect> rects;
  final String highlight;
  final Color on;
  final Color off;

  @override
  void paint(Canvas canvas, Size size) {
    for (final e in rects.entries) {
      final r = Rect.fromLTWH(
        e.value.left * size.width + 1.5,
        e.value.top * size.height + 1.5,
        e.value.width * size.width - 3,
        e.value.height * size.height - 3,
      );
      final rr = RRect.fromRectAndRadius(r, const Radius.circular(3));
      if (e.key == highlight) {
        canvas.drawRRect(rr, Paint()..color = on);
      } else {
        canvas.drawRRect(
          rr,
          Paint()
            ..color = off
            ..style = PaintingStyle.stroke
            ..strokeWidth = 1.5,
        );
      }
    }
  }

  @override
  bool shouldRepaint(_PaneMap old) => old.highlight != highlight || old.on != on || old.off != off;
}

/// A group's title row: colour, name, count, collapse and a menu. Drop a tab
/// on it to add the tab to the group.
class _GroupHeader extends StatelessWidget {
  const _GroupHeader({required this.group, required this.paneId});

  final TabGroup group;
  final String paneId;

  @override
  Widget build(BuildContext context) {
    final browser = Scope.of(context).browser;
    final members = browser.tabsInGroup(group.id);
    final c = context.colors;
    return DragTarget<String>(
      onWillAcceptWithDetails: (d) => browser.tabById(d.data)?.groupId != group.id,
      onAcceptWithDetails: (d) {
        HapticFeedback.mediumImpact();
        browser.addToGroup(d.data, group.id);
      },
      builder: (context, candidates, _) => AnimatedContainer(
        duration: const Duration(milliseconds: 140),
        decoration: BoxDecoration(
          color: candidates.isNotEmpty ? group.value.withValues(alpha: 0.25) : Colors.transparent,
          borderRadius: BorderRadius.circular(14),
        ),
        child: InkWell(
          borderRadius: BorderRadius.circular(14),
          onTap: () => browser.updateGroup(group.id, collapsed: !group.collapsed),
          child: Row(
            children: [
              const SizedBox(width: 8),
              Container(
                width: 14,
                height: 14,
                decoration: BoxDecoration(color: group.value, shape: BoxShape.circle),
              ),
              const SizedBox(width: 10),
              Flexible(
                child: Text(
                  group.name,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(fontWeight: FontWeight.w700, fontSize: 15, color: c.onSurface),
                ),
              ),
              const SizedBox(width: 8),
              Container(
                padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
                decoration: BoxDecoration(
                  color: group.value.withValues(alpha: 0.18),
                  borderRadius: BorderRadius.circular(10),
                ),
                child: Text(
                  '${members.length}',
                  style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: c.onSurface),
                ),
              ),
              if (group.collapsed) ...[
                const SizedBox(width: 8),
                for (final t in members.take(4))
                  Padding(
                    padding: const EdgeInsets.only(right: 4),
                    child: SiteIcon(url: t.url, bytes: t.favicon, title: t.title, size: 16),
                  ),
              ],
              const Spacer(),
              _MiniButton(
                icon: Icons.add_rounded,
                size: 20,
                tooltip: 'New tab in this group',
                onTap: () {
                  browser.newTabInGroup(group.id, paneId);
                  Navigator.pop(context);
                },
              ),
              _MiniButton(
                icon: Icons.expand_more_rounded,
                size: 22,
                turns: group.collapsed ? -0.25 : 0,
                tooltip: group.collapsed ? 'Show tabs' : 'Hide tabs',
                onTap: () => browser.updateGroup(group.id, collapsed: !group.collapsed),
              ),
              PopupMenuButton<String>(
                tooltip: 'Group options',
                padding: EdgeInsets.zero,
                style: IconButton.styleFrom(
                  tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                  minimumSize: const Size(36, 40),
                  fixedSize: const Size(36, 40),
                  padding: EdgeInsets.zero,
                ),
                icon: Icon(Icons.more_vert_rounded, color: c.onSurfaceVariant, size: 20),
                onSelected: (v) async {
                  switch (v) {
                    case 'rename':
                      await renameGroup(context, group);
                    case 'colour':
                      await pickGroupColour(context, group);
                    case 'ungroup':
                      browser.ungroup(group.id);
                    case 'close':
                      await browser.closeGroup(group.id);
                  }
                },
                itemBuilder: (_) => const [
                  PopupMenuItem(value: 'rename', child: Text('Rename')),
                  PopupMenuItem(value: 'colour', child: Text('Change colour')),
                  PopupMenuItem(value: 'ungroup', child: Text('Ungroup')),
                  PopupMenuItem(value: 'close', child: Text('Close group')),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}

Future<void> renameGroup(BuildContext context, TabGroup group) async {
  final browser = Scope.of(context).browser;
  final controller = TextEditingController(text: group.name);
  final name = await showDialog<String>(
    context: context,
    builder: (dialog) => AlertDialog(
      title: const Text('Name this group'),
      content: TextField(
        controller: controller,
        autofocus: true,
        maxLength: 24,
        textCapitalization: TextCapitalization.sentences,
        onSubmitted: (v) => Navigator.pop(dialog, v),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.pop(dialog), child: const Text('Cancel')),
        FilledButton(onPressed: () => Navigator.pop(dialog, controller.text), child: const Text('Save')),
      ],
    ),
  );
  controller.dispose();
  if (name != null) browser.updateGroup(group.id, name: name);
}

Future<void> pickGroupColour(BuildContext context, TabGroup group) {
  final browser = Scope.of(context).browser;
  return showModalBottomSheet<void>(
    context: context,
    builder: (sheet) => SafeArea(
      child: Padding(
        padding: const EdgeInsets.fromLTRB(20, 0, 20, 20),
        child: Wrap(
          spacing: 14,
          runSpacing: 14,
          children: [
            for (final (i, colour) in TabGroup.colors.indexed)
              Tooltip(
                message: TabGroup.colorNames[i],
                child: InkResponse(
                  onTap: () {
                    browser.updateGroup(group.id, color: i);
                    Navigator.pop(sheet);
                  },
                  child: CircleAvatar(
                    radius: 22,
                    backgroundColor: colour,
                    child: group.color == i ? const Icon(Icons.check_rounded, color: Colors.white) : null,
                  ),
                ),
              ),
          ],
        ),
      ),
    ),
  );
}
