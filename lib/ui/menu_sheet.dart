import 'package:material_ui/material_ui.dart';

import '../browser/layout.dart';
import '../core/scope.dart';
import '../core/theme.dart';
import 'actions.dart';
import 'widgets.dart';

/// The page menu for one pane.
class MenuSheet extends StatelessWidget {
  const MenuSheet({super.key, required this.paneId, required this.parent});

  final String paneId;

  /// The screen's context, for actions that open pages after the sheet closes.
  final BuildContext parent;

  @override
  Widget build(BuildContext context) {
    final scope = Scope.of(context);
    final browser = scope.browser;
    final library = scope.library;
    final tab = browser.tabInPane(paneId);
    final hasPage = tab.created && !tab.showHome && tab.url.startsWith('http');
    final canBookmark = !tab.showHome && tab.url.startsWith('http');
    final tablet = Breakpoints.isTablet(context);

    void run(void Function() action) {
      Navigator.pop(context);
      action();
    }

    return SafeArea(
      child: SingleChildScrollView(
        padding: const EdgeInsets.fromLTRB(12, 0, 12, 12),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Row(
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
                  onPressed: canBookmark
                      ? () => run(() {
                            final added = library.toggleBookmark(tab.title, tab.url);
                            parent.toast(added ? 'Added to bookmarks' : 'Removed from bookmarks');
                          })
                      : null,
                  icon: Icon(library.isBookmarked(tab.url) ? Icons.star_rounded : Icons.star_outline_rounded),
                ),
                IconButton(
                  tooltip: 'Home',
                  onPressed: tab.showHome ? null : () => run(() => browser.goHome(tab)),
                  icon: const Icon(Icons.home_outlined),
                ),
              ],
            ),
            const Divider(height: 16),
            Wrap(
              alignment: WrapAlignment.start,
              children: [
                ActionTile(
                  icon: Icons.add_rounded,
                  label: 'New tab',
                  onTap: () => run(() => browser.newTab(secure: false, pane: paneId)),
                ),
                ActionTile(
                  icon: Icons.shield_rounded,
                  label: 'Secure tab',
                  onTap: () => run(() => browser.newTab(secure: true, pane: paneId)),
                ),
                ActionTile(
                  icon: Icons.open_in_new_rounded,
                  label: 'New window',
                  onTap: () => run(() => browser.native.call<void>('newWindow', {
                    if (hasPage) 'url': tab.url,
                  })),
                ),
                ActionTile(
                  icon: Icons.vertical_split_outlined,
                  label: 'Split right',
                  onTap: () => run(() => browser.splitPane(paneId, Axis.horizontal)),
                ),
                ActionTile(
                  icon: Icons.horizontal_split_outlined,
                  label: 'Split below',
                  onTap: () => run(() => browser.splitPane(paneId, Axis.vertical)),
                ),
                ActionTile(
                  icon: Icons.dashboard_customize_outlined,
                  label: tablet ? 'Layouts' : 'Pane layouts',
                  onTap: () => run(() => showLayoutSheet(parent)),
                ),
                if (browser.multiPane)
                  ActionTile(
                    icon: Icons.close_fullscreen_rounded,
                    label: 'Close pane',
                    onTap: () => run(() => browser.closePane(paneId)),
                  ),
                if (hasPage)
                  ActionTile(
                    icon: Icons.find_in_page_outlined,
                    label: 'Find in page',
                    onTap: () => run(() => browser.openFind(tab)),
                  ),
                ActionTile(
                  icon: Icons.desktop_windows_outlined,
                  label: 'Desktop site',
                  active: tab.desktop,
                  onTap: () => run(() => browser.setDesktop(tab, !tab.desktop)),
                ),
                if (hasPage)
                  ActionTile(
                    icon: Icons.add_to_home_screen_rounded,
                    label: 'Add to home',
                    onTap: () => run(() {
                      library.addShortcut(tab.title.isEmpty ? tab.url : tab.title, tab.url);
                      parent.toast('Added to your home screen');
                    }),
                  ),
                if (hasPage)
                  ActionTile(
                    icon: Icons.share_outlined,
                    label: 'Share',
                    onTap: () => run(() => browser.native.call<void>('share', {'text': tab.url})),
                  ),
                if (hasPage)
                  ActionTile(
                    icon: Icons.print_outlined,
                    label: 'Print or PDF',
                    onTap: () => run(() => browser.native.tab('print', tab.id)),
                  ),
                if (hasPage)
                  ActionTile(
                    icon: tab.secure ? Icons.cleaning_services_rounded : Icons.delete_sweep_outlined,
                    label: tab.secure ? 'New identity' : 'Clear site data',
                    onTap: () => run(() => tab.secure ? resetTab(parent, tab) : clearSite(parent, tab)),
                  ),
                if (scope.settings.networkMode == 'tor')
                  ActionTile(
                    icon: Icons.alt_route_rounded,
                    label: 'New Tor circuits',
                    onTap: () => run(() {
                      browser.newIdentity();
                      parent.toast('New Tor circuits for new connections');
                    }),
                  ),
                ActionTile(
                  icon: Icons.bookmarks_outlined,
                  label: 'Bookmarks',
                  onTap: () => run(() => openLibrary(parent, tab, 0)),
                ),
                if (!tab.secure)
                  ActionTile(
                    icon: Icons.history_rounded,
                    label: 'History',
                    onTap: () => run(() => openLibrary(parent, tab, 1)),
                  ),
                ActionTile(
                  icon: Icons.download_rounded,
                  label: 'Files',
                  onTap: () => run(() => openDownloads(parent)),
                ),
                ActionTile(
                  icon: Icons.settings_outlined,
                  label: 'Settings',
                  onTap: () => run(() => openSettings(parent)),
                ),
                ActionTile(
                  icon: Icons.power_settings_new_rounded,
                  label: 'Exit',
                  onTap: () => run(browser.exitApp),
                ),
              ],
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
