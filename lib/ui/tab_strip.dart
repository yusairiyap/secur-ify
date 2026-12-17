import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../browser/browser.dart';
import '../browser/tab.dart';
import '../core/scope.dart';
import '../core/theme.dart';
import 'actions.dart';
import 'widgets.dart';

/// Chrome-style row of tabs above a pane, on tablets. Every pane has its own.
///
/// - Tap a tab to show it in this pane.
/// - Tap the open tab again, right-click, or long-press without moving for its menu.
/// - Long-press and drag along the strip to reorder, or onto another pane or
///   another pane's strip to move it there.
class TabStrip extends StatefulWidget {
  const TabStrip({super.key, required this.paneId});

  final String paneId;

  static const double height = 44;

  static Color background(BuildContext context) =>
      context.isDark ? const Color(0xFF0D0F13) : const Color(0xFFE6E9F0);

  /// Whether panes show a tab strip (tablets, unless turned off in settings).
  static bool shown(BuildContext context) =>
      Breakpoints.isTablet(context) && Scope.of(context).settings.tabStrip;

  @override
  State<TabStrip> createState() => _TabStripState();
}

class _TabStripState extends State<TabStrip> {
  final _scroll = ScrollController();
  final _keys = <String, GlobalKey>{};
  String? _lastActive;

  @override
  void dispose() {
    _scroll.dispose();
    super.dispose();
  }

  /// Keeps the open tab in view when it changes.
  void _revealActive(String id) {
    if (_lastActive == id) return;
    _lastActive = id;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      final ctx = _keys[id]?.currentContext;
      if (ctx != null && ctx.mounted) {
        Scrollable.ensureVisible(ctx, duration: const Duration(milliseconds: 200), alignmentPolicy: ScrollPositionAlignmentPolicy.explicit, alignment: 0.5);
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    final browser = Scope.of(context).browser;
    // Rebuild whenever tabs change (a const widget isn't rebuilt by its parent).
    return ListenableBuilder(listenable: browser, builder: (context, _) => _build(context, browser));
  }

  Widget _build(BuildContext context, BrowserModel browser) {
    final pane = widget.paneId;
    final list = browser.tabsIn(pane);
    final active = browser.paneTabs[pane];
    _keys.removeWhere((id, _) => browser.tabById(id) == null);
    if (active != null) _revealActive(active);
    final fg = context.colors.onSurfaceVariant;
    return Container(
      height: TabStrip.height,
      color: TabStrip.background(context),
      padding: const EdgeInsets.only(left: 6, top: 6),
      child: LayoutBuilder(
        builder: (context, box) {
          const trailing = 96.0;
          final count = list.length;
          final width = ((box.maxWidth - trailing) / count).clamp(112.0, 220.0);
          return Row(
            children: [
              Expanded(
                child: ListView.builder(
                  controller: _scroll,
                  scrollDirection: Axis.horizontal,
                  itemCount: count,
                  itemBuilder: (context, i) {
                    final tab = list[i];
                    return _StripTab(
                      key: _keys.putIfAbsent(tab.id, GlobalKey.new),
                      browser: browser,
                      paneId: pane,
                      tab: tab,
                      width: width,
                      active: tab.id == active,
                    );
                  },
                ),
              ),
              IconButton(
                tooltip: 'New tab',
                onPressed: () => browser.newTab(pane: pane),
                icon: Icon(Icons.add_rounded, color: fg),
              ),
              IconButton(
                tooltip: 'All tabs',
                onPressed: () => openTabs(context, pane),
                icon: Icon(Icons.grid_view_rounded, size: 20, color: fg),
              ),
            ],
          );
        },
      ),
    );
  }
}

class _StripTab extends StatelessWidget {
  const _StripTab({
    super.key,
    required this.browser,
    required this.paneId,
    required this.tab,
    required this.width,
    required this.active,
  });

  final BrowserModel browser;
  final String paneId;
  final BrowserTab tab;
  final double width;
  final bool active;

  @override
  Widget build(BuildContext context) {
    return DragTarget<String>(
      // Live reorder: as a dragged tab passes over this one, it takes this slot.
      onWillAcceptWithDetails: (d) {
        final dragged = browser.tabById(d.data);
        if (dragged == null || dragged.id == tab.id) return false;
        // Same strip: reorder live. Another pane's tab: it moves here on drop.
        if (browser.ownerOf(dragged) == paneId) browser.moveTab(dragged.id, browser.tabs.indexOf(tab));
        return true;
      },
      onAcceptWithDetails: (d) {
        HapticFeedback.selectionClick();
        final dragged = browser.tabById(d.data);
        if (dragged == null || browser.ownerOf(dragged) == paneId) return;
        browser.moveTab(dragged.id, browser.tabs.indexOf(tab));
        browser.showTab(dragged.id, paneId);
      },
      builder: (context, _, _) => LongPressDraggable<String>(
        data: tab.id,
        hapticFeedbackOnStart: true,
        feedback: Material(
          color: Colors.transparent,
          elevation: 8,
          borderRadius: BorderRadius.circular(12),
          child: SizedBox(
            width: width,
            height: TabStrip.height - 6,
            child: _TabFace(tab: tab, active: true, onClose: null, floating: true),
          ),
        ),
        childWhenDragging: SizedBox(width: width),
        onDragEnd: (details) {
          // Held without moving: that's a long-press, so open the menu.
          final box = context.findRenderObject() as RenderBox?;
          if (box == null || !box.attached) return;
          final start = box.localToGlobal(Offset.zero);
          if ((details.offset - start).distance < 12) _menu(context);
        },
        child: SizedBox(
          width: width,
          child: GestureDetector(
            behavior: HitTestBehavior.opaque,
            onTap: () => active ? _menu(context) : browser.selectTab(tab.id, paneId),
            onSecondaryTap: () => _menu(context),
            child: _TabFace(
              tab: tab,
              active: active,
              onClose: active || width >= 140 ? () => browser.closeTab(tab.id) : null,
            ),
          ),
        ),
      ),
    );
  }

  Future<void> _menu(BuildContext context) async {
    HapticFeedback.selectionClick();
    final box = context.findRenderObject() as RenderBox?;
    final overlay = Overlay.of(context).context.findRenderObject() as RenderBox?;
    if (box == null || overlay == null) return;
    final topLeft = box.localToGlobal(Offset(0, box.size.height), ancestor: overlay);
    final position = RelativeRect.fromRect(topLeft & Size(box.size.width, 0), Offset.zero & overlay.size);
    final choice = await showMenu<String>(
      context: context,
      position: position,
      items: [
        const PopupMenuItem(value: 'new', child: _MenuRow(Icons.add_rounded, 'New tab to the right')),
        const PopupMenuItem(value: 'duplicate', child: _MenuRow(Icons.copy_all_rounded, 'Duplicate')),
        if (browser.canSplit) ...[
          const PopupMenuItem(value: 'right', child: _MenuRow(Icons.vertical_split_outlined, 'Move to new pane on the right')),
          const PopupMenuItem(value: 'down', child: _MenuRow(Icons.horizontal_split_outlined, 'Move to new pane below')),
        ],
        if (browser.multiPane)
          for (final (i, pane) in browser.panes.indexed)
            if (pane != paneId)
              PopupMenuItem(value: 'pane:$pane', child: _MenuRow(Icons.view_quilt_outlined, 'Move to pane ${i + 1}')),
        PopupMenuItem(
          value: 'secure',
          child: _MenuRow(
            tab.secure ? Icons.shield_outlined : Icons.shield_rounded,
            tab.secure ? 'Turn off secure mode' : 'Turn on secure mode',
          ),
        ),
        const PopupMenuDivider(),
        const PopupMenuItem(value: 'close', child: _MenuRow(Icons.close_rounded, 'Close')),
        if (browser.tabsIn(paneId).length > 1)
          const PopupMenuItem(value: 'others', child: _MenuRow(Icons.clear_all_rounded, 'Close other tabs here')),
      ],
    );
    if (choice == null || !context.mounted) return;
    switch (choice) {
      case 'new':
        final fresh = browser.newTab(secure: tab.secure, pane: paneId, show: false);
        browser.moveTab(fresh.id, browser.tabs.indexOf(tab) + 1);
        browser.showTab(fresh.id, paneId);
      case 'duplicate':
        browser.duplicateTab(tab.id);
      case 'right':
        browser.moveTabToNewPane(tab.id, paneId, Axis.horizontal);
      case 'down':
        browser.moveTabToNewPane(tab.id, paneId, Axis.vertical);
      case 'secure':
        await toggleSecure(context, tab);
      case 'close':
        await browser.closeTab(tab.id);
      case 'others':
        await browser.closeOtherTabs(tab.id, paneId);
      default:
        if (choice.startsWith('pane:')) browser.showTab(tab.id, choice.substring(5));
    }
  }
}

class _MenuRow extends StatelessWidget {
  const _MenuRow(this.icon, this.text);

  final IconData icon;
  final String text;

  @override
  Widget build(BuildContext context) => Row(
        children: [
          Icon(icon, size: 20),
          const SizedBox(width: 12),
          Text(text),
        ],
      );
}

/// How one tab looks in the strip. Secure tabs only add a small shield.
class _TabFace extends StatelessWidget {
  const _TabFace({
    required this.tab,
    required this.active,
    required this.onClose,
    this.floating = false,
  });

  final BrowserTab tab;
  final bool active;
  final VoidCallback? onClose;
  final bool floating;

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: tab,
      builder: (context, _) {
        final text = active ? context.colors.onSurface : context.colors.onSurfaceVariant;
        final home = tab.showHome || tab.url.isEmpty;
        return AnimatedContainer(
          duration: const Duration(milliseconds: 160),
          margin: const EdgeInsets.only(right: 4),
          padding: const EdgeInsets.only(left: 10, right: 2),
          decoration: BoxDecoration(
            color: active || floating ? context.bar : Colors.transparent,
            borderRadius: floating
                ? BorderRadius.circular(12)
                : const BorderRadius.vertical(top: Radius.circular(12)),
            border: !active && !floating
                ? Border(right: BorderSide(color: context.colors.outlineVariant.withValues(alpha: 0.4)))
                : null,
          ),
          child: Row(
            children: [
              SizedBox(
                width: 16,
                height: 16,
                child: tab.loading && !home
                    ? CircularProgressIndicator(strokeWidth: 2, color: context.colors.primary)
                    : home
                        ? Icon(Icons.home_rounded, size: 16, color: text)
                        : SiteIcon(url: tab.url, bytes: tab.favicon, title: tab.title, size: 16),
              ),
              if (tab.secure) ...[
                const SizedBox(width: 6),
                const Icon(Icons.shield_rounded, size: 14, color: AppTheme.teal),
              ],
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  tab.label,
                  maxLines: 1,
                  overflow: TextOverflow.fade,
                  softWrap: false,
                  style: TextStyle(
                    fontSize: 12.5,
                    fontWeight: active ? FontWeight.w600 : FontWeight.w500,
                    color: text,
                  ),
                ),
              ),
              if (onClose != null)
                SizedBox(
                  width: 30,
                  height: 30,
                  child: IconButton(
                    padding: EdgeInsets.zero,
                    iconSize: 16,
                    tooltip: 'Close tab',
                    onPressed: onClose,
                    icon: Icon(Icons.close_rounded, color: text),
                  ),
                )
              else
                const SizedBox(width: 8),
            ],
          ),
        );
      },
    );
  }
}
