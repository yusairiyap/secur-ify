import 'package:material_ui/material_ui.dart';

import '../browser/tab.dart';
import '../core/scope.dart';
import '../core/theme.dart';
import 'widgets.dart';

/// All tabs as cards. Tap one to show it in the pane you came from.
class TabSwitcher extends StatelessWidget {
  const TabSwitcher({super.key, required this.paneId});

  final String paneId;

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
                  'Swipe a tab sideways to close it',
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
          body: _TabGrid(tabs: tabs, columns: columns, paneId: paneId),
          floatingActionButtonLocation: FloatingActionButtonLocation.centerFloat,
          floatingActionButton: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              FloatingActionButton.extended(
                heroTag: 'newTab',
                onPressed: () {
                  browser.newTab(secure: false, pane: paneId);
                  Navigator.pop(context);
                },
                icon: const Icon(Icons.add_rounded),
                label: const Text('New tab'),
              ),
              const SizedBox(width: 12),
              FloatingActionButton.extended(
                heroTag: 'newSecure',
                backgroundColor: AppTheme.indigo,
                foregroundColor: Colors.white,
                onPressed: () {
                  browser.newTab(secure: true, pane: paneId);
                  Navigator.pop(context);
                },
                icon: const Icon(Icons.shield_rounded),
                label: const Text('Secure tab'),
              ),
            ],
          ),
        );
      },
    );
  }
}

/// The cards laid out by hand, so when one closes the others slide into
/// their new places instead of jumping.
class _TabGrid extends StatefulWidget {
  const _TabGrid({required this.tabs, required this.columns, required this.paneId});

  final List<BrowserTab> tabs;
  final int columns;
  final String paneId;

  @override
  State<_TabGrid> createState() => _TabGridState();
}

class _TabGridState extends State<_TabGrid> {
  final Set<String> _closing = {};

  void _close(String id) {
    if (!_closing.add(id)) return;
    setState(() {});
    Future.delayed(const Duration(milliseconds: 180), () {
      if (!mounted) return;
      _closing.remove(id);
      Scope.of(context).browser.closeTab(id);
    });
  }

  @override
  Widget build(BuildContext context) {
    const gap = 12.0;
    const side = 12.0;
    final browser = Scope.of(context).browser;
    return LayoutBuilder(
      builder: (context, constraints) {
        final cols = widget.columns;
        final cellW = (constraints.maxWidth - side * 2 - gap * (cols - 1)) / cols;
        final cellH = cellW / 0.72;
        final rows = (widget.tabs.length / cols).ceil();
        final height = 4 + rows * (cellH + gap) + 100;
        return SingleChildScrollView(
          child: SizedBox(
            height: height,
            child: Stack(
              children: [
                for (final (i, tab) in widget.tabs.indexed)
                  AnimatedPositioned(
                    key: ValueKey('slot-${tab.id}'),
                    duration: const Duration(milliseconds: 340),
                    curve: Curves.easeOutCubic,
                    left: side + (i % cols) * (cellW + gap),
                    top: 4 + (i ~/ cols) * (cellH + gap),
                    width: cellW,
                    height: cellH,
                    child: _Appear(
                      child: AnimatedScale(
                        scale: _closing.contains(tab.id) ? 0.85 : 1,
                        duration: const Duration(milliseconds: 180),
                        curve: Curves.easeIn,
                        child: AnimatedOpacity(
                          opacity: _closing.contains(tab.id) ? 0 : 1,
                          duration: const Duration(milliseconds: 180),
                          child: Dismissible(
                            key: ValueKey('card-${tab.id}'),
                            resizeDuration: null,
                            onDismissed: (_) => browser.closeTab(tab.id),
                            child: _TabCard(tab: tab, paneId: widget.paneId, onClose: () => _close(tab.id)),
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
}

/// Grows a new card in, once.
class _Appear extends StatelessWidget {
  const _Appear({required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) {
    return TweenAnimationBuilder<double>(
      tween: Tween(begin: 0.9, end: 1),
      duration: const Duration(milliseconds: 260),
      curve: Curves.easeOutBack,
      builder: (context, v, child) => Transform.scale(
        scale: v,
        child: Opacity(opacity: ((v - 0.9) * 10).clamp(0.0, 1.0), child: child),
      ),
      child: child,
    );
  }
}

class _TabCard extends StatelessWidget {
  const _TabCard({required this.tab, required this.paneId, required this.onClose});

  final BrowserTab tab;
  final String paneId;
  final VoidCallback onClose;

  @override
  Widget build(BuildContext context) {
    final browser = Scope.of(context).browser;
    final shownIn = browser.paneOfTab(tab.id);
    final here = shownIn == paneId;
    final paneNumber = shownIn == null ? null : browser.panes.indexOf(shownIn) + 1;
    final thumb = tab.thumbnail;
    final c = context.colors;

    return Material(
      color: context.bar,
      elevation: here ? 6 : 1,
      shadowColor: Colors.black26,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(18),
        side: BorderSide(
          color: here ? (tab.secure ? AppTheme.teal : c.primary) : Colors.transparent,
          width: 2.5,
        ),
      ),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: () {
          browser.showTab(tab.id, paneId);
          Navigator.pop(context);
        },
        onLongPress: () => _more(context),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Container(
              height: 40,
              padding: const EdgeInsets.only(left: 10),
              child: Row(
                children: [
                  SiteIcon(url: tab.url, bytes: tab.favicon, title: tab.title, size: 16),
                  if (tab.secure) ...[
                    const SizedBox(width: 6),
                    const Icon(Icons.shield_rounded, size: 14, color: AppTheme.teal),
                  ],
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      tab.label,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        fontSize: 13,
                        fontWeight: FontWeight.w600,
                        color: c.onSurface,
                      ),
                    ),
                  ),
                  IconButton(
                    visualDensity: VisualDensity.compact,
                    iconSize: 18,
                    tooltip: 'Close tab',
                    onPressed: onClose,
                    icon: Icon(Icons.close_rounded, color: c.onSurfaceVariant),
                  ),
                ],
              ),
            ),
            Expanded(
              child: Stack(
                fit: StackFit.expand,
                children: [
                  if (thumb != null && !tab.showHome)
                    Image.memory(thumb, fit: BoxFit.cover, alignment: Alignment.topCenter, gaplessPlayback: true)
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
                  if (paneNumber != null && browser.multiPane)
                    Positioned(
                      left: 8,
                      bottom: 8,
                      child: Container(
                        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                        decoration: BoxDecoration(
                          color: Colors.black54,
                          borderRadius: BorderRadius.circular(10),
                        ),
                        child: Text(
                          'Pane $paneNumber',
                          style: const TextStyle(color: Colors.white, fontSize: 11),
                        ),
                      ),
                    ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _more(BuildContext context) {
    final browser = Scope.of(context).browser;
    return showModalBottomSheet<void>(
      context: context,
      builder: (sheet) => SafeArea(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            for (final (i, pane) in browser.panes.indexed)
              ListTile(
                leading: const Icon(Icons.view_quilt_outlined),
                title: Text('Show in pane ${i + 1}'),
                onTap: () {
                  browser.showTab(tab.id, pane);
                  Navigator.pop(sheet);
                  Navigator.pop(context);
                },
              ),
            if (tab.url.startsWith('http'))
              ListTile(
                leading: const Icon(Icons.open_in_new_rounded),
                title: const Text('Open in a new window'),
                onTap: () {
                  browser.native.call<void>('newWindow', {'url': tab.url});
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
    );
  }
}
