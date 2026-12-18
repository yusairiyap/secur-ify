import 'package:material_ui/material_ui.dart';

import '../browser/tab.dart';
import '../core/scope.dart';
import '../core/theme.dart';
import 'actions.dart';
import 'menu_sheet.dart';
import 'split_picker.dart';

/// One entry the page menu can show. [id] is what the saved order uses.
class MenuDef {
  const MenuDef(this.id, this.icon, this.label, {this.note});

  final String id;
  final IconData icon;
  final String label;

  /// When the item only shows some of the time, a short note saying when.
  final String? note;
}

/// A menu entry ready to draw for the current tab.
class MenuEntry {
  const MenuEntry({required this.def, required this.icon, required this.label, required this.onTap, this.active = false});

  final MenuDef def;
  final IconData icon;
  final String label;
  final VoidCallback onTap;
  final bool active;
}

class MenuItems {
  static const List<MenuDef> all = [
    MenuDef('newTab', Icons.add_rounded, 'New tab'),
    MenuDef('secureTab', Icons.shield_rounded, 'Secure tab'),
    MenuDef('split', Icons.splitscreen_rounded, 'Split'),
    MenuDef('bookmarks', Icons.bookmarks_outlined, 'Bookmarks'),
    MenuDef('history', Icons.history_rounded, 'History', note: 'Hidden in secure tabs'),
    MenuDef('downloads', Icons.download_rounded, 'Downloads'),
    MenuDef('find', Icons.find_in_page_outlined, 'Find in page', note: 'When a page is open'),
    MenuDef('share', Icons.share_outlined, 'Share', note: 'When a page is open'),
    MenuDef('desktop', Icons.desktop_windows_outlined, 'Desktop site'),
    MenuDef('identity', Icons.cleaning_services_rounded, 'Clear site data', note: 'New identity in secure tabs'),
    MenuDef('addHome', Icons.add_to_home_screen_rounded, 'Add to home', note: 'When a page is open'),
    MenuDef('print', Icons.print_outlined, 'Print or PDF', note: 'When a page is open'),
    MenuDef('newWindow', Icons.open_in_new_rounded, 'New window'),
    MenuDef('layouts', Icons.dashboard_customize_outlined, 'Pane layouts'),
    MenuDef('closePane', Icons.close_fullscreen_rounded, 'Close pane', note: 'With more than one pane'),
    MenuDef('torCircuits', Icons.alt_route_rounded, 'New Tor circuits', note: 'When Tor is on'),
    MenuDef('settings', Icons.settings_outlined, 'Settings'),
    MenuDef('exit', Icons.power_settings_new_rounded, 'Exit'),
  ];

  static MenuDef? byId(String id) {
    for (final d in all) {
      if (d.id == id) return d;
    }
    return null;
  }

  /// The saved order, with items added in later versions at the end.
  static List<MenuDef> ordered(List<String> saved) {
    final out = <MenuDef>[];
    for (final id in saved) {
      final d = byId(id);
      if (d != null && !out.contains(d)) out.add(d);
    }
    for (final d in all) {
      if (!out.contains(d)) out.add(d);
    }
    return out;
  }

  /// The items to show right now for [tab] in [paneId], in the user's order.
  /// [run] shuts the menu before an action runs; [parent] is the screen.
  static List<MenuEntry> forTab(
    BuildContext context, {
    required String paneId,
    required BrowserTab tab,
    required BuildContext parent,
    required void Function(VoidCallback action) run,
  }) {
    final scope = Scope.of(context);
    final browser = scope.browser;
    final settings = scope.settings;
    final library = scope.library;
    final hasPage = tab.created && !tab.showHome && tab.url.startsWith('http');

    MenuEntry? build(MenuDef d) {
      MenuEntry e(VoidCallback action, {IconData? icon, String? label, bool active = false}) => MenuEntry(
        def: d,
        icon: icon ?? d.icon,
        label: settings.menuLabels[d.id] ?? label ?? d.label,
        active: active,
        onTap: () => run(action),
      );
      switch (d.id) {
        case 'newTab':
          return e(() => browser.newTab(secure: false, pane: paneId));
        case 'secureTab':
          return e(() => browser.newTab(secure: true, pane: paneId));
        case 'newWindow':
          return e(() => browser.native.call<void>('newWindow', {if (hasPage) 'url': tab.url}));
        case 'split':
          return e(() => showSplitPicker(parent, paneId));
        case 'layouts':
          return e(() => showLayoutSheet(parent));
        case 'closePane':
          return browser.multiPane ? e(() => browser.closePane(paneId)) : null;
        case 'find':
          return hasPage ? e(() => browser.openFind(tab)) : null;
        case 'desktop':
          return e(() => browser.setDesktop(tab, !tab.desktop), active: tab.desktop);
        case 'addHome':
          return hasPage
              ? e(() {
                  library.addShortcut(tab.title.isEmpty ? tab.url : tab.title, tab.url);
                  parent.toast('Added to your home screen');
                })
              : null;
        case 'share':
          return hasPage ? e(() => browser.native.call<void>('share', {'text': tab.url})) : null;
        case 'print':
          return hasPage ? e(() => browser.native.tab('print', tab.id)) : null;
        case 'identity':
          if (!hasPage) return null;
          return tab.secure
              ? e(() => resetTab(parent, tab), label: 'New identity')
              : e(() => clearSite(parent, tab), icon: Icons.delete_sweep_outlined);
        case 'torCircuits':
          return settings.networkMode == 'tor'
              ? e(() {
                  browser.newIdentity();
                  parent.toast('New Tor circuits for new connections');
                })
              : null;
        case 'bookmarks':
          return e(() => openLibrary(parent, tab, 0));
        case 'history':
          return tab.secure ? null : e(() => openLibrary(parent, tab, 1));
        case 'downloads':
          return e(() => openDownloads(parent));
        case 'settings':
          return e(() => openSettings(parent));
        case 'exit':
          return e(browser.exitApp);
      }
      return null;
    }

    return [
      for (final d in ordered(settings.menuOrder))
        if (!settings.menuHidden.contains(d.id)) build(d),
    ].whereType<MenuEntry>().toList();
  }
}
