import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../browser/browser.dart';
import '../browser/tab.dart';
import '../core/scope.dart';
import '../core/theme.dart';
import 'actions.dart';
import 'widgets.dart';

/// Chrome-style row of tabs across the top of the window on tablets.
///
/// - Tap a tab to show it (or jump to the pane that already shows it).
/// - Tap the open tab again, right-click, or long-press without moving for its menu.
/// - Long-press and drag along the strip to reorder, or onto a pane to show it there.
class TabStrip extends StatefulWidget {
  const TabStrip({super.key});

  static const double height = 44;

  static Color background(BuildContext context) =>
      context.isDark ? const Color(0xFF0D0F13) : const Color(0xFFE6E9F0);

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
    final active = browser.focusedTab.id;
    final shown = browser.paneTabs.values.toSet();
    final paneNumbers = {
      for (final (i, pane) in browser.panes.indexed) browser.paneTabs[pane]: i + 1,
    };
    _keys.removeWhere((id, _) => browser.tabById(id) == null);
    _revealActive(active);
    final fg = context.colors.onSurfaceVariant;
    return Container(
      height: TabStrip.height,
      color: TabStrip.background(context),
      padding: const EdgeInsets.only(left: 6, top: 6),
      child: LayoutBuilder(
        builder: (context, box) {
          const trailing = 96.0;
          final count = browser.tabs.length;
          final width = ((box.maxWidth - trailing) / count).clamp(112.0, 220.0);
          return Row(
            children: [
              Expanded(
                child: ListView.builder(
                  controller: _scroll,
                  scrollDirection: Axis.horizontal,
                  itemCount: count,
                  itemBuilder: (context, i) {
                    final tab = browser.tabs[i];
                    return _StripTab(
                      key: _keys.putIfAbsent(tab.id, GlobalKey.new),
                      browser: browser,
                      tab: tab,
                      index: i,
                      width: width,
                      active: tab.id == active,
                      paneNumber: browser.multiPane && shown.contains(tab.id) ? paneNumbers[tab.id] : null,
                    );
                  },
                ),
              ),
              IconButton(
                tooltip: 'New tab',
                onPressed: () => browser.newTab(),
                icon: Icon(Icons.add_rounded, color: fg),
              ),
              IconButton(
                tooltip: 'All tabs',
                onPressed: () => openTabs(context, browser.focusedPane),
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
    required this.tab,
    required this.index,
    required this.width,
    required this.active,
    this.paneNumber,
  });

  final BrowserModel browser;
  final BrowserTab tab;
  final int index;
  final double width;
  final bool active;
  final int? paneNumber;

  @override
  Widget build(BuildContext context) {
    return DragTarget<String>(
      // Live reorder: as a dragged tab passes over this one, it takes this slot.
      onWillAcceptWithDetails: (d) {
        if (d.data == tab.id || browser.tabById(d.data) == null) return false;
        browser.moveTab(d.data, index);
        return true;
      },
      onAcceptWithDetails: (_) => HapticFeedback.selectionClick(),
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
            child: _TabFace(tab: tab, active: true, paneNumber: null, onClose: null, floating: true),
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
            onTap: () => active ? _menu(context) : browser.selectTab(tab.id),
            onSecondaryTap: () => _menu(context),
            child: _TabFace(
              tab: tab,
              active: active,
              paneNumber: paneNumber,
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
        if (browser.multiPane)
          for (final (i, pane) in browser.panes.indexed)
            if (browser.paneTabs[pane] != tab.id)
              PopupMenuItem(value: 'pane:$pane', child: _MenuRow(Icons.view_quilt_outlined, 'Show in pane ${i + 1}')),
        PopupMenuItem(
          value: 'secure',
          child: _MenuRow(
            tab.secure ? Icons.shield_outlined : Icons.shield_rounded,
            tab.secure ? 'Turn off secure mode' : 'Turn on secure mode',
          ),
        ),
        const PopupMenuDivider(),
        const PopupMenuItem(value: 'close', child: _MenuRow(Icons.close_rounded, 'Close')),
        if (browser.tabs.length > 1)
          const PopupMenuItem(value: 'others', child: _MenuRow(Icons.clear_all_rounded, 'Close other tabs')),
      ],
    );
    if (choice == null || !context.mounted) return;
    switch (choice) {
      case 'new':
        final fresh = browser.newTab(secure: tab.secure, show: false);
        browser.moveTab(fresh.id, browser.tabs.indexOf(tab) + 1);
        browser.selectTab(fresh.id);
      case 'duplicate':
        browser.duplicateTab(tab.id);
      case 'secure':
        await toggleSecure(context, tab);
      case 'close':
        await browser.closeTab(tab.id);
      case 'others':
        await browser.closeOtherTabs(tab.id);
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

/// How one tab looks in the strip. Secure tabs keep the indigo-teal look.
class _TabFace extends StatelessWidget {
  const _TabFace({
    required this.tab,
    required this.active,
    required this.paneNumber,
    required this.onClose,
    this.floating = false,
  });

  final BrowserTab tab;
  final bool active;
  final int? paneNumber;
  final VoidCallback? onClose;
  final bool floating;

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: tab,
      builder: (context, _) {
        final secure = tab.secure;
        final onDark = secure;
        final text = onDark ? Colors.white : (active ? context.colors.onSurface : context.colors.onSurfaceVariant);
        final Color? fill = secure ? null : (active || floating ? context.bar : Colors.transparent);
        return AnimatedContainer(
          duration: const Duration(milliseconds: 160),
          margin: const EdgeInsets.only(right: 4),
          padding: const EdgeInsets.only(left: 10, right: 2),
          decoration: BoxDecoration(
            color: fill,
            gradient: secure ? AppTheme.secureGradient : null,
            borderRadius: floating
                ? BorderRadius.circular(12)
                : const BorderRadius.vertical(top: Radius.circular(12)),
            border: !active && !floating
                ? Border(right: BorderSide(color: context.colors.outlineVariant.withValues(alpha: 0.4)))
                : null,
          ),
          foregroundDecoration: secure && !active && !floating
              ? BoxDecoration(
                  color: Colors.black.withValues(alpha: 0.28),
                  borderRadius: const BorderRadius.vertical(top: Radius.circular(12)),
                )
              : null,
          child: Row(
            children: [
              SizedBox(
                width: 16,
                height: 16,
                child: tab.loading && !tab.showHome
                    ? CircularProgressIndicator(strokeWidth: 2, color: onDark ? Colors.white : context.colors.primary)
                    : secure && (tab.showHome || tab.url.isEmpty)
                        ? const Icon(Icons.shield_rounded, size: 16, color: Colors.white)
                        : tab.showHome || tab.url.isEmpty
                            ? Icon(Icons.home_rounded, size: 16, color: text)
                            : SiteIcon(url: tab.url, bytes: tab.favicon, title: tab.title, size: 16),
              ),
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
              if (paneNumber != null)
                Container(
                  margin: const EdgeInsets.only(left: 4),
                  padding: const EdgeInsets.symmetric(horizontal: 5, vertical: 1),
                  decoration: BoxDecoration(
                    color: (onDark ? Colors.white : context.colors.primary).withValues(alpha: 0.18),
                    borderRadius: BorderRadius.circular(6),
                  ),
                  child: Text('$paneNumber', style: TextStyle(fontSize: 10.5, fontWeight: FontWeight.w700, color: text)),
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
