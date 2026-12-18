import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../browser/tab.dart';
import '../core/scope.dart';
import '../core/theme.dart';
import '../core/url.dart';
import 'actions.dart';
import 'bottom_bar.dart';
import 'home_page.dart';
import 'tab_strip.dart';
import 'web_tab_view.dart';
import 'widgets.dart';

/// One pane: its own address bar, the page (or the home screen), find bar.
/// Drop a tab's icon here to show that tab in this pane.
class PaneView extends StatelessWidget {
  const PaneView({super.key, required this.paneId});

  final String paneId;

  @override
  Widget build(BuildContext context) {
    final browser = Scope.of(context).browser;
    final tab = browser.tabInPane(paneId);
    return DragTarget<String>(
      onWillAcceptWithDetails: (d) => d.data != tab.id && browser.tabById(d.data) != null,
      onAcceptWithDetails: (d) {
        HapticFeedback.mediumImpact();
        browser.showTab(d.data, paneId);
      },
      builder: (context, candidates, _) => Listener(
        onPointerDown: (_) => browser.focusPane(paneId),
        child: ListenableBuilder(
          listenable: tab,
          builder: (context, _) => Stack(
            children: [
              Column(
                children: [
                  ListenableBuilder(
                    listenable: Scope.of(context).settings,
                    builder: (context, _) =>
                        TabStrip.shown(context) ? TabStrip(paneId: paneId) : const SizedBox.shrink(),
                  ),
                  PaneToolbar(paneId: paneId, tab: tab),
                  _ProgressLine(tab: tab),
                  if (tab.findOpen) FindBar(tab: tab),
                  Expanded(child: _content(context, tab)),
                ],
              ),
              if (candidates.isNotEmpty)
                Positioned.fill(
                  child: IgnorePointer(
                    child: Container(
                      decoration: BoxDecoration(
                        color: context.colors.primary.withValues(alpha: 0.12),
                        border: Border.all(color: context.colors.primary, width: 3),
                      ),
                      alignment: Alignment.center,
                      child: Chip(
                        avatar: const Icon(Icons.open_in_browser_rounded, size: 18),
                        label: const Text('Show tab here'),
                      ),
                    ),
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _content(BuildContext context, BrowserTab tab) {
    if (tab.showHome) return HomePage(tab: tab, paneId: paneId);
    if (!tab.created) {
      Scope.of(context).browser.ensureCreated(tab);
      return const SizedBox.expand();
    }
    final fast = Scope.of(context).settings.fastPages;
    return ColoredBox(
      color: Colors.white,
      child: WebTabView(key: ValueKey('web-${tab.id}-$fast'), tabId: tab.id, fast: fast),
    );
  }
}

class _ProgressLine extends StatelessWidget {
  const _ProgressLine({required this.tab});

  final BrowserTab tab;

  @override
  Widget build(BuildContext context) {
    final show = tab.loading && !tab.showHome;
    return SizedBox(
      height: 2,
      child: AnimatedOpacity(
        opacity: show ? 1 : 0,
        duration: const Duration(milliseconds: 250),
        child: LinearProgressIndicator(
          value: tab.progress / 100,
          minHeight: 2,
          backgroundColor: Colors.transparent,
          color: tab.secure ? AppTheme.secondary : AppTheme.primary,
        ),
      ),
    );
  }
}

/// The bar above each pane.
class PaneToolbar extends StatelessWidget {
  const PaneToolbar({super.key, required this.paneId, required this.tab});

  final String paneId;
  final BrowserTab tab;

  @override
  Widget build(BuildContext context) {
    final scope = Scope.of(context);
    final browser = scope.browser;
    final secure = tab.secure;
    final focused = browser.focusedPane == paneId && browser.multiPane;
    final fg = context.colors.onSurface;

    final bottomBar = BottomToolbar.shown(context);
    final swipe = scope.settings.swipeTabs;
    return ListenableBuilder(
      listenable: browser,
      builder: (context, _) => LayoutBuilder(
        builder: (context, constraints) {
          final narrow = constraints.maxWidth < 360;
          return GestureDetector(
            onHorizontalDragEnd: swipe ? (d) => swipeTabs(context, paneId, d.primaryVelocity ?? 0) : null,
            onVerticalDragEnd: swipe
                ? (d) {
                    if ((d.primaryVelocity ?? 0) > 350) openTabs(context, paneId);
                  }
                : null,
            child: AnimatedContainer(
            duration: const Duration(milliseconds: 300),
            height: 56,
            padding: const EdgeInsets.symmetric(horizontal: 6),
            decoration: BoxDecoration(
              color: context.bar,
              border: Border(
                bottom: BorderSide(
                  color: focused
                      ? context.colors.primary
                      : context.colors.outlineVariant.withValues(alpha: 0.5),
                  width: focused ? 3 : 1,
                ),
              ),
            ),
            child: Row(
              children: [
                LongPressDraggable<String>(
                  data: tab.id,
                  hapticFeedbackOnStart: true,
                  feedback: Material(
                    color: Colors.transparent,
                    child: Chip(
                      avatar: SiteIcon(url: tab.url, bytes: tab.favicon, title: tab.label),
                      label: ConstrainedBox(
                        constraints: const BoxConstraints(maxWidth: 180),
                        child: Text(tab.label, overflow: TextOverflow.ellipsis),
                      ),
                    ),
                  ),
                  child: IconButton(
                    tooltip: 'Site info (long-press to drag this tab to another pane)',
                    onPressed: () => openSiteSheet(context, tab),
                    icon: tab.showHome
                        ? Icon(secure ? Icons.shield_rounded : Icons.home_rounded, color: fg)
                        : SiteIcon(url: tab.url, bytes: tab.favicon, title: tab.title),
                  ),
                ),
                Expanded(
                  child: AnimatedSwitcher(
                    duration: const Duration(milliseconds: 220),
                    transitionBuilder: (child, anim) => FadeTransition(
                      opacity: anim,
                      child: ScaleTransition(scale: Tween(begin: 0.96, end: 1.0).animate(anim), child: child),
                    ),
                    child: _AddressPill(key: ValueKey(tab.id), tab: tab, fg: fg),
                  ),
                ),
                if (!narrow)
                  IconButton(
                    tooltip: secure ? 'Turn off secure mode' : 'Turn on secure mode',
                    onPressed: () => toggleSecure(context, tab),
                    icon: Icon(
                      secure ? Icons.shield_rounded : Icons.shield_outlined,
                      color: secure ? AppTheme.secondary : context.colors.primary,
                    ),
                  ),
                if (secure && tab.created && !tab.showHome)
                  _ResetButton(tab: tab)
                else if (!narrow && !tab.showHome)
                  IconButton(
                    tooltip: tab.loading ? 'Stop' : 'Reload',
                    onPressed: () => browser.native.tab(tab.loading ? 'stop' : 'reload', tab.id),
                    icon: Icon(tab.loading ? Icons.close_rounded : Icons.refresh_rounded, color: fg),
                  ),
                // With the tab strip on screen, the tab count button isn't needed.
                if (!TabStrip.shown(context) && !bottomBar) TabsButton(paneId: paneId, fg: fg),
                if (!bottomBar)
                  IconButton(
                    tooltip: 'Menu',
                    onPressed: () => openMenu(context, paneId),
                    icon: Icon(Icons.more_vert_rounded, color: fg),
                  ),
              ],
            ),
          ),
          );
        },
      ),
    );
  }
}

class _AddressPill extends StatelessWidget {
  const _AddressPill({super.key, required this.tab, required this.fg});

  final BrowserTab tab;
  final Color fg;

  @override
  Widget build(BuildContext context) {
    final secure = tab.secure;
    final home = tab.showHome || tab.url.isEmpty;
    final https = UrlUtil.isHttps(tab.url);
    final text = home
        ? (secure ? 'Search privately' : 'Search or type address')
        : UrlUtil.host(tab.url);
    return Material(
      color: context.pill,
      borderRadius: BorderRadius.circular(20),
      child: InkWell(
        borderRadius: BorderRadius.circular(20),
        onTap: () => openOmnibox(context, tab),
        child: SizedBox(
          height: 40,
          child: Row(
            children: [
              const SizedBox(width: 12),
              // A teal shield is the only sign of secure mode, so the bar keeps its normal look.
              Icon(
                secure
                    ? Icons.shield_rounded
                    : home
                        ? Icons.search_rounded
                        : (https ? Icons.lock_rounded : Icons.lock_open_rounded),
                size: 16,
                color: secure ? AppTheme.secondary : (home || https ? fg.withValues(alpha: 0.7) : Colors.orange),
              ),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  text,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(
                    color: home ? fg.withValues(alpha: 0.6) : fg,
                    fontSize: 15,
                    fontWeight: home ? FontWeight.w400 : FontWeight.w500,
                  ),
                ),
              ),
              if (tab.blocked > 0 && !home)
                Tooltip(
                  message: '${tab.blocked} trackers blocked on this page',
                  child: Container(
                    margin: const EdgeInsets.only(right: 8),
                    padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 2),
                    decoration: BoxDecoration(
                      color: AppTheme.secondary.withValues(alpha: 0.18),
                      borderRadius: BorderRadius.circular(10),
                    ),
                    child: Text(
                      '${tab.blocked}',
                      style: TextStyle(
                        fontSize: 12,
                        fontWeight: FontWeight.w700,
                        color: AppTheme.secondary,
                      ),
                    ),
                  ),
                )
              else
                const SizedBox(width: 8),
            ],
          ),
        ),
      ),
    );
  }
}

/// The broom: wipes the secure tab's identity and reloads.
class _ResetButton extends StatefulWidget {
  const _ResetButton({required this.tab});

  final BrowserTab tab;

  @override
  State<_ResetButton> createState() => _ResetButtonState();
}

class _ResetButtonState extends State<_ResetButton> with SingleTickerProviderStateMixin {
  late final _spin = AnimationController(vsync: this, duration: const Duration(milliseconds: 700));

  @override
  void dispose() {
    _spin.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return IconButton(
      tooltip: 'New identity: wipe this tab and reload',
      onPressed: () async {
        HapticFeedback.mediumImpact();
        _spin.forward(from: 0);
        await resetTab(context, widget.tab);
      },
      icon: RotationTransition(
        turns: CurvedAnimation(parent: _spin, curve: Curves.easeOutBack),
        child: Icon(Icons.cleaning_services_rounded, color: AppTheme.secondary),
      ),
    );
  }
}

/// The tab count; opens the tab overview.
class TabsButton extends StatelessWidget {
  const TabsButton({super.key, required this.paneId, required this.fg, this.fromBottom = false});

  final String paneId;
  final Color fg;
  final bool fromBottom;

  @override
  Widget build(BuildContext context) {
    final browser = Scope.of(context).browser;
    return ListenableBuilder(listenable: browser, builder: (context, _) => _button(context, browser.tabs.length));
  }

  Widget _button(BuildContext context, int count) {
    return IconButton(
      tooltip: 'Tabs',
      onPressed: () => openTabs(context, paneId, fromBottom: fromBottom),
      icon: AnimatedSwitcher(
        duration: const Duration(milliseconds: 220),
        transitionBuilder: (child, a) => ScaleTransition(scale: a, child: FadeTransition(opacity: a, child: child)),
        child: Container(
        key: ValueKey(count),
        width: 24,
        height: 24,
        alignment: Alignment.center,
        decoration: BoxDecoration(
          border: Border.all(color: fg, width: 2),
          borderRadius: BorderRadius.circular(7),
        ),
        child: Text(
          count > 99 ? ':)' : '$count',
          style: TextStyle(color: fg, fontSize: 12, fontWeight: FontWeight.w700, height: 1),
        ),
      ),
      ),
    );
  }
}

class FindBar extends StatefulWidget {
  const FindBar({super.key, required this.tab});

  final BrowserTab tab;

  @override
  State<FindBar> createState() => _FindBarState();
}

class _FindBarState extends State<FindBar> {
  final _text = TextEditingController();

  @override
  void dispose() {
    _text.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final browser = Scope.of(context).browser;
    final tab = widget.tab;
    return Container(
      color: context.bar,
      padding: const EdgeInsets.fromLTRB(16, 4, 4, 4),
      child: Row(
        children: [
          Expanded(
            child: TextField(
              controller: _text,
              autofocus: true,
              textInputAction: TextInputAction.search,
              decoration: const InputDecoration(hintText: 'Find in page', border: InputBorder.none),
              onChanged: (v) => browser.native.tab('find', tab.id, {'text': v}),
              onSubmitted: (_) => browser.native.tab('findNext', tab.id, {'forward': true}),
            ),
          ),
          Text(
            tab.findCount == 0 ? '0/0' : '${tab.findActive + 1}/${tab.findCount}',
            style: Theme.of(context).textTheme.labelMedium,
          ),
          IconButton(
            onPressed: () => browser.native.tab('findNext', tab.id, {'forward': false}),
            icon: const Icon(Icons.keyboard_arrow_up_rounded),
          ),
          IconButton(
            onPressed: () => browser.native.tab('findNext', tab.id, {'forward': true}),
            icon: const Icon(Icons.keyboard_arrow_down_rounded),
          ),
          IconButton(
            onPressed: () {
              FocusScope.of(context).unfocus();
              SystemChannels.textInput.invokeMethod<void>('TextInput.hide');
              browser.closeFind(tab);
            },
            icon: const Icon(Icons.close_rounded),
          ),
        ],
      ),
    );
  }
}
