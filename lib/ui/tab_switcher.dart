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
        final columns = (width / 200).floor().clamp(2, 6);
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
          body: GridView.builder(
            padding: const EdgeInsets.fromLTRB(12, 4, 12, 100),
            gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
              crossAxisCount: columns,
              mainAxisSpacing: 12,
              crossAxisSpacing: 12,
              childAspectRatio: 0.72,
            ),
            itemCount: tabs.length,
            itemBuilder: (context, i) => Dismissible(
              key: ValueKey('card-${tabs[i].id}'),
              onDismissed: (_) => browser.closeTab(tabs[i].id),
              child: _TabCard(tab: tabs[i], paneId: paneId),
            ),
          ),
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

class _TabCard extends StatelessWidget {
  const _TabCard({required this.tab, required this.paneId});

  final BrowserTab tab;
  final String paneId;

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
                    onPressed: () => browser.closeTab(tab.id),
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
                browser.closeTab(tab.id);
                Navigator.pop(sheet);
              },
            ),
          ],
        ),
      ),
    );
  }
}
