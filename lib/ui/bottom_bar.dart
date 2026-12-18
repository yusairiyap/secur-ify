import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../core/scope.dart';
import '../core/theme.dart';
import 'actions.dart';
import 'pane_view.dart';

/// Swipes the address bar or bottom bar to the next or previous tab.
void swipeTabs(BuildContext context, String paneId, double velocity) {
  if (velocity.abs() < 250) return;
  final moved = Scope.of(context).browser.swipeTab(paneId, velocity < 0 ? 1 : -1);
  moved ? HapticFeedback.selectionClick() : HapticFeedback.lightImpact();
}

/// The toolbar at the bottom of the screen on phones, when it's turned on:
/// Back, Home, New tab, tabs and the menu, for the pane in focus.
class BottomToolbar extends StatelessWidget {
  const BottomToolbar({super.key});

  static bool shown(BuildContext context) =>
      Scope.of(context).settings.bottomBar && !Breakpoints.isTablet(context);

  @override
  Widget build(BuildContext context) {
    final scope = Scope.of(context);
    final browser = scope.browser;
    final paneId = browser.focusedPane;
    final tab = browser.tabInPane(paneId);
    final fg = context.colors.onSurface;
    final c = context.colors;

    return ListenableBuilder(
      // The browser too, so the tab count follows new and closed tabs.
      listenable: Listenable.merge([browser, tab]),
      builder: (context, _) => GestureDetector(
        onHorizontalDragEnd: scope.settings.swipeTabs
            ? (d) => swipeTabs(context, paneId, d.primaryVelocity ?? 0)
            : null,
        onVerticalDragEnd: (d) {
          if ((d.primaryVelocity ?? 0) < -350) openTabs(context, paneId, fromBottom: true);
        },
        child: Container(
          height: 64,
          decoration: BoxDecoration(
            color: context.bar,
            border: Border(top: BorderSide(color: c.outlineVariant.withValues(alpha: 0.5))),
          ),
          child: Row(
            mainAxisAlignment: MainAxisAlignment.spaceEvenly,
            children: [
              IconButton(
                tooltip: 'Back',
                onPressed: tab.canBack ? () => browser.native.tab('back', tab.id) : null,
                icon: const Icon(Icons.arrow_back_rounded),
              ),
              IconButton(
                tooltip: 'Home',
                onPressed: tab.showHome ? null : () => browser.goHome(tab),
                icon: Icon(tab.showHome ? Icons.home_rounded : Icons.home_outlined),
              ),
              Tooltip(
                message: 'New tab (hold for a secure tab)',
                child: Material(
                  color: c.primaryContainer,
                  borderRadius: BorderRadius.circular(16),
                  child: InkWell(
                    borderRadius: BorderRadius.circular(16),
                    onTap: () => browser.newTab(secure: false, pane: paneId),
                    onLongPress: () {
                      HapticFeedback.mediumImpact();
                      browser.newTab(secure: true, pane: paneId);
                      context.toast('New secure tab');
                    },
                    child: SizedBox(
                      width: 56,
                      height: 40,
                      child: Icon(Icons.add_rounded, color: c.onPrimaryContainer),
                    ),
                  ),
                ),
              ),
              TabsButton(paneId: paneId, fg: fg, fromBottom: true),
              IconButton(
                tooltip: 'Menu',
                onPressed: () => openMenu(context, paneId),
                icon: Icon(Icons.more_vert_rounded, color: fg),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
