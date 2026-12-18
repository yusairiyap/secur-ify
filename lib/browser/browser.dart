import 'dart:async';
import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../core/url.dart';
import '../data/library.dart';
import '../data/settings.dart';
import 'layout.dart';
import 'native.dart';
import 'tab.dart';

/// The whole browser window: tabs, which tab each pane shows, the pane
/// layout, Tor status. Pages themselves live natively; this keeps the plan.
class BrowserModel extends ChangeNotifier {
  BrowserModel({
    required this.native,
    required this.settings,
    required this.library,
  }) {
    final first = BrowserTab(id: _newTabId(), secure: settings.newTabsSecure);
    tabs.add(first);
    paneTabs['p1'] = first.id;
  }

  final NativeBrowser native;
  final Settings settings;
  final Library library;

  final List<BrowserTab> tabs = [];

  /// Tab groups in the tab overview. Their tabs sit next to each other in [tabs].
  final List<TabGroup> groups = [];
  int _groupSeq = 0;

  /// Which tab each pane shows (pane id -> tab id).
  final Map<String, String> paneTabs = {};

  /// Which pane's tab strip each tab belongs to (tab id -> pane id).
  /// A tab on screen always belongs to the pane showing it.
  final Map<String, String> _owner = {};
  LayoutNode root = PaneNode('p1');
  String focusedPane = 'p1';

  Map<String, dynamic> features = {};
  String torStatus = 'off';
  int torProgress = 0;
  bool torReady = false;

  final _ui = StreamController<Map<String, dynamic>>.broadcast();

  /// Things the screen shows as dialogs, sheets or messages.
  Stream<Map<String, dynamic>> get ui => _ui.stream;

  int _paneSeq = 1;
  int _tabSeq = 0;
  Timer? _rotate;
  StreamSubscription<Map<String, dynamic>>? _sub;

  String _newTabId() =>
      '${DateTime.now().microsecondsSinceEpoch.toRadixString(36)}${_tabSeq++}';

  String _newPaneId() => 'p${++_paneSeq}';

  // ---- Lookups --------------------------------------------------------------

  BrowserTab? tabById(String? id) {
    if (id == null) return null;
    for (final t in tabs) {
      if (t.id == id) return t;
    }
    return null;
  }

  BrowserTab tabInPane(String paneId) =>
      tabById(paneTabs[paneId]) ?? tabs.first;

  BrowserTab get focusedTab => tabInPane(focusedPane);

  List<String> get panes => root.panes;

  String? paneOfTab(String tabId) {
    for (final e in paneTabs.entries) {
      if (e.value == tabId) return e.key;
    }
    return null;
  }

  bool get multiPane => panes.length > 1;

  /// The pane whose tab strip lists [tab].
  String ownerOf(BrowserTab tab) {
    final shown = paneOfTab(tab.id);
    if (shown != null) return shown;
    final owner = _owner[tab.id];
    if (owner != null && paneTabs.containsKey(owner)) return owner;
    return panes.first;
  }

  /// The tabs in [paneId]'s tab strip, in tab order.
  List<BrowserTab> tabsIn(String paneId) =>
      tabs.where((t) => ownerOf(t) == paneId).toList();

  bool get hasSecureTabs => tabs.any((t) => t.secure);

  // ---- Start ----------------------------------------------------------------

  Future<void> init() async {
    _sub = native.events.listen(_onEvent);
    final res = await native.call<Map<Object?, Object?>>('init', {
      'prefs': settings.prefsMap,
      'network': settings.networkMap,
    });
    if (res == null) return;
    features = Map<String, dynamic>.from((res['features'] as Map?) ?? {});
    _applyTor(res['tor']);
    final initial = res['initialUrl'] as String?;
    final firstWindow = res['firstWindow'] == true;
    if (firstWindow && settings.restoreTabs && library.openTabs.isNotEmpty) {
      if (library.lastStartUnfinished) {
        _ui.add({
          'type': 'toast',
          'text': "secur-ify didn't finish starting last time, so your tabs weren't reopened. They're in History, "
              'and Settings > Diagnostics shows what happened.',
        });
      } else {
        _restore(library.openTabs);
      }
    }
    if (initial != null && initial.isNotEmpty) {
      openUrl(initial);
    }
    _setupRotation();
    notifyListeners();
  }

  void _restore(List<String> urls) {
    final first = tabs.first;
    for (var i = 0; i < urls.length; i++) {
      final tab = i == 0 ? first : BrowserTab(id: _newTabId());
      tab
        ..url = urls[i]
        ..title = UrlUtil.host(urls[i])
        ..showHome = false;
      if (tab.secure) tab.secure = false;
      if (i > 0) tabs.add(tab);
    }
  }

  // ---- Tabs -----------------------------------------------------------------

  /// Creates the native WebView for [tab] if it doesn't have one yet.
  Future<void> ensureCreated(BrowserTab tab) async {
    if (tab.created) return;
    tab.created = true;
    await native.call<void>('createTab', {
      'id': tab.id,
      'secure': tab.secure,
      'desktop': tab.desktop,
      'url': tab.url,
    });
    tab.changed();
  }

  Future<void> navigate(BrowserTab tab, String input) async {
    final url = UrlUtil.fromInput(input, settings.searchTemplate);
    if (url.isEmpty) return;
    tab
      ..showHome = false
      ..url = url
      ..progress = 5;
    if (!tab.created) {
      await ensureCreated(tab);
    } else {
      tab.changed();
      await native.tab('load', tab.id, {'url': url});
    }
  }

  BrowserTab newTab({bool? secure, String? url, String? pane, bool show = true}) {
    final tab = BrowserTab(id: _newTabId(), secure: secure ?? settings.newTabsSecure);
    final target = pane ?? focusedPane;
    final at = tabs.indexOf(tabInPane(target));
    tabs.insert(at < 0 ? tabs.length : at + 1, tab);
    _owner[tab.id] = target;
    if (show) showTab(tab.id, target);
    if (url != null && url.isNotEmpty) navigate(tab, url);
    notifyListeners();
    return tab;
  }

  /// Opens a link that came from outside (another app, a drop, a new window).
  void openUrl(String url) {
    final tab = focusedTab;
    if (tab.showHome && !tab.created) {
      navigate(tab, url);
    } else {
      newTab(url: url);
    }
  }

  /// Shows [tabId] in [paneId] and moves it into that pane's tab strip.
  /// If another pane was showing it, that pane shows its next tab instead.
  void showTab(String tabId, String paneId) {
    final tab = tabById(tabId);
    if (tab == null) return;
    final other = paneOfTab(tabId);
    final previous = paneTabs[paneId];
    if (other != null && other != paneId) {
      paneTabs[other] = (_unshownTab(near: tabs.indexOf(tab), pane: other) ??
              _addHiddenTab(tab.secure, pane: other))
          .id;
    }
    if (previous != null && previous != tabId) _owner[previous] = paneId;
    paneTabs[paneId] = tabId;
    _owner[tabId] = paneId;
    focusedPane = paneId;
    notifyListeners();
  }

  void focusPane(String paneId) {
    if (focusedPane == paneId) return;
    focusedPane = paneId;
    notifyListeners();
  }

  Future<void> closeTab(String tabId) async {
    final tab = tabById(tabId);
    if (tab == null) return;
    // Closing the last tab of a split pane closes the pane too.
    final ownerPane = ownerOf(tab);
    final lastInPane = multiPane && tabsIn(ownerPane).length == 1;
    // The list changes first so a swiped-away card leaves at once; the page
    // itself closes after.
    if (tab.created) unawaited(native.call<void>('closeTab', {'id': tabId}));
    final index = tabs.indexOf(tab);
    tabs.remove(tab);
    tab.dispose();
    _pruneGroups();
    if (tabs.isEmpty) {
      tabs.add(BrowserTab(id: _newTabId(), secure: settings.newTabsSecure));
    }
    _owner.remove(tabId);
    if (lastInPane && panes.contains(ownerPane)) {
      closePane(ownerPane);
      _saveOpenTabs();
      return;
    }
    for (final pane in paneTabs.keys.toList()) {
      if (paneTabs[pane] == tabId) {
        paneTabs[pane] = (_unshownTab(near: index, pane: pane) ?? _addHiddenTab(tab.secure, pane: pane)).id;
      }
    }
    _saveOpenTabs();
    notifyListeners();
  }

  Future<void> closeAllTabs() async {
    for (final t in tabs.toList()) {
      if (t.created) await native.call<void>('closeTab', {'id': t.id});
      t.dispose();
    }
    tabs.clear();
    groups.clear();
    paneTabs.clear();
    _owner.clear();
    root = PaneNode('p1');
    focusedPane = 'p1';
    final fresh = BrowserTab(id: _newTabId(), secure: settings.newTabsSecure);
    tabs.add(fresh);
    paneTabs['p1'] = fresh.id;
    _saveOpenTabs();
    notifyListeners();
  }

  /// Moves [tabId] to [toIndex] in the tab order (the tablet tab strip's drag).
  void moveTab(String tabId, int toIndex) {
    final tab = tabById(tabId);
    if (tab == null) return;
    final from = tabs.indexOf(tab);
    final to = toIndex.clamp(0, tabs.length - 1);
    if (from == to) return;
    tabs
      ..removeAt(from)
      ..insert(to, tab);
    _saveOpenTabs();
    notifyListeners();
  }

  /// Live reorder from the tab overview: [tabId] takes [targetId]'s place and
  /// joins (or leaves) the group that [targetId] is in.
  void moveTabTo(String tabId, String targetId) {
    final tab = tabById(tabId);
    final target = tabById(targetId);
    if (tab == null || target == null || tab == target) return;
    final from = tabs.indexOf(tab);
    final to = tabs.indexOf(target);
    final sameGroup = tab.groupId == target.groupId;
    tabs
      ..removeAt(from)
      ..insert(to, tab);
    tab.groupId = target.groupId;
    if (!sameGroup) _pruneGroups();
    _saveOpenTabs();
    notifyListeners();
  }

  TabGroup? groupById(String? id) {
    if (id == null) return null;
    for (final g in groups) {
      if (g.id == id) return g;
    }
    return null;
  }

  List<BrowserTab> tabsInGroup(String groupId) => [for (final t in tabs) if (t.groupId == groupId) t];

  /// Starts a new group holding [tabId].
  TabGroup newGroup(String tabId, {String? name}) {
    final used = {for (final g in groups) g.color};
    var color = 0;
    while (used.contains(color) && color < TabGroup.colors.length - 1) {
      color++;
    }
    final group = TabGroup(id: 'g${++_groupSeq}', name: name ?? 'Group ${groups.length + 1}', color: color);
    groups.add(group);
    addToGroup(tabId, group.id);
    return group;
  }

  /// Puts [tabId] at the end of [groupId], next to the group's other tabs.
  void addToGroup(String tabId, String groupId) {
    final tab = tabById(tabId);
    if (tab == null || groupById(groupId) == null) return;
    tab.groupId = groupId;
    tabs.remove(tab);
    final last = tabs.lastIndexWhere((t) => t.groupId == groupId);
    tabs.insert(last < 0 ? tabs.length : last + 1, tab);
    _pruneGroups();
    _saveOpenTabs();
    notifyListeners();
  }

  /// Takes [tabId] out of its group; it moves just after the group.
  void removeFromGroup(String tabId) {
    final tab = tabById(tabId);
    final groupId = tab?.groupId;
    if (tab == null || groupId == null) return;
    tab.groupId = null;
    tabs.remove(tab);
    final last = tabs.lastIndexWhere((t) => t.groupId == groupId);
    tabs.insert(last < 0 ? tabs.length : last + 1, tab);
    _pruneGroups();
    _saveOpenTabs();
    notifyListeners();
  }

  void updateGroup(String groupId, {String? name, int? color, bool? collapsed}) {
    final g = groupById(groupId);
    if (g == null) return;
    if (name != null && name.trim().isNotEmpty) g.name = name.trim();
    if (color != null) g.color = color;
    if (collapsed != null) g.collapsed = collapsed;
    notifyListeners();
  }

  /// Keeps the tabs, drops the group.
  void ungroup(String groupId) {
    for (final t in tabs) {
      if (t.groupId == groupId) t.groupId = null;
    }
    groups.removeWhere((g) => g.id == groupId);
    notifyListeners();
  }

  Future<void> closeGroup(String groupId) async {
    for (final t in tabsInGroup(groupId)) {
      await closeTab(t.id);
    }
    groups.removeWhere((g) => g.id == groupId);
    notifyListeners();
  }

  /// Opens a new tab at the end of [groupId] and shows it in [pane].
  BrowserTab newTabInGroup(String groupId, String pane) {
    final tab = newTab(pane: pane);
    addToGroup(tab.id, groupId);
    return tab;
  }

  /// Drops groups with no tabs left.
  void _pruneGroups() {
    groups.removeWhere((g) => !tabs.any((t) => t.groupId == g.id));
  }

  /// Opens a copy of [tabId] right after it, in the same mode, and shows it.
  BrowserTab? duplicateTab(String tabId) {
    final source = tabById(tabId);
    if (source == null) return null;
    final tab = BrowserTab(id: _newTabId(), secure: source.secure)
      ..desktop = source.desktop
      ..groupId = source.groupId;
    tabs.insert(tabs.indexOf(source) + 1, tab);
    showTab(tab.id, ownerOf(source));
    if (!source.showHome && source.url.isNotEmpty) navigate(tab, source.url);
    _saveOpenTabs();
    notifyListeners();
    return tab;
  }

  /// Closes every tab in [paneId]'s strip except [tabId].
  Future<void> closeOtherTabs(String tabId, String paneId) async {
    for (final t in tabsIn(paneId).where((t) => t.id != tabId).toList()) {
      await closeTab(t.id);
    }
  }

  /// Shows the next ([dir] 1) or previous ([dir] -1) tab of [paneId]'s strip,
  /// skipping tabs other panes show. Returns false at either end.
  bool swipeTab(String paneId, int dir) {
    final list = tabsIn(paneId);
    final i = list.indexWhere((t) => t.id == paneTabs[paneId]);
    if (i < 0) return false;
    final shown = paneTabs.values.toSet();
    for (var j = i + dir; j >= 0 && j < list.length; j += dir) {
      if (!shown.contains(list[j].id)) {
        showTab(list[j].id, paneId);
        return true;
      }
    }
    return false;
  }

  /// Tapping a tab in [paneId]'s strip shows it there.
  void selectTab(String tabId, String paneId) {
    if (paneTabs[paneId] == tabId) {
      focusPane(paneId);
    } else {
      showTab(tabId, paneId);
    }
  }

  /// A tab that no pane shows, closest to [near]; only from [pane]'s strip when given.
  BrowserTab? _unshownTab({int near = 0, String? pane}) {
    final shown = paneTabs.values.toSet();
    final free = tabs
        .where((t) => !shown.contains(t.id) && (pane == null || ownerOf(t) == pane))
        .toList();
    if (free.isEmpty) return null;
    free.sort((a, b) => (tabs.indexOf(a) - near).abs().compareTo((tabs.indexOf(b) - near).abs()));
    return free.first;
  }

  BrowserTab _addHiddenTab(bool secure, {String? pane}) {
    final tab = BrowserTab(id: _newTabId(), secure: secure);
    tabs.add(tab);
    if (pane != null) _owner[tab.id] = pane;
    return tab;
  }

  void goHome(BrowserTab tab) {
    tab.showHome = true;
    tab.changed();
  }

  Future<void> setSecure(BrowserTab tab, bool secure) async {
    if (tab.secure == secure) return;
    tab
      ..secure = secure
      ..favicon = null
      ..blocked = 0;
    if (tab.created) await native.tab('setSecure', tab.id, {'secure': secure});
    tab.changed();
    _saveOpenTabs();
    notifyListeners();
  }

  /// Secure tab: new identity (all its data gone, new fingerprint, new Tor
  /// circuit). Normal tab: this site's data gone. Then the page reloads.
  Future<void> reset(BrowserTab tab) async {
    if (!tab.created) return;
    await native.tab('reset', tab.id, {'reload': true});
    tab
      ..blocked = 0
      ..changed();
  }

  Future<void> clearSite(BrowserTab tab) async {
    if (!tab.created) return;
    await native.tab('clearSite', tab.id);
  }

  Future<void> setDesktop(BrowserTab tab, bool desktop) async {
    tab.desktop = desktop;
    if (tab.created) await native.tab('setDesktop', tab.id, {'desktop': desktop});
    tab.changed();
  }

  /// Back button: page history first, then the home screen. False when there's nothing to go back to.
  /// Whether Back has something to do inside the browser (close find, go
  /// back a page, leave the home screen). When it doesn't, Back leaves the
  /// app with Android's own predictive animation.
  /// A page's video is filling the screen.
  bool fullscreen = false;

  bool get canHandleBack {
    if (fullscreen) return true;
    final tab = focusedTab;
    if (tab.findOpen) return true;
    if (tab.showHome) return tab.created && tab.url.isNotEmpty;
    return true;
  }

  bool handleBack() {
    if (fullscreen) {
      native.call<void>('exitFullscreen');
      return true;
    }
    final tab = focusedTab;
    if (tab.findOpen) {
      closeFind(tab);
      return true;
    }
    if (tab.showHome) {
      if (tab.created && tab.url.isNotEmpty) {
        tab.showHome = false;
        tab.changed();
        return true;
      }
      return false;
    }
    if (tab.canBack) {
      native.tab('back', tab.id);
      return true;
    }
    goHome(tab);
    return true;
  }

  void openFind(BrowserTab tab) {
    tab
      ..findOpen = true
      ..findActive = 0
      ..findCount = 0
      ..changed();
  }

  void closeFind(BrowserTab tab) {
    tab
      ..findOpen = false
      ..changed();
    native.tab('clearFind', tab.id);
  }

  /// Small pictures of the open pages for the tab switcher. They're taken
  /// side by side and each card updates when its picture arrives, so the
  /// switcher never waits on a slow page.
  Future<void> captureThumbnails() async {
    await Future.wait([
      for (final pane in panes)
        if (tabInPane(pane) case final tab when tab.created && !tab.showHome)
          native
              .call<Uint8List>('capture', {'id': tab.id})
              .timeout(const Duration(milliseconds: 600), onTimeout: () => null)
              .then((bytes) {
                if (bytes != null) {
                  tab
                    ..thumbnail = bytes
                    ..changed();
                }
              })
              .catchError((Object _) {}),
    ]);
  }

  // ---- Panes ----------------------------------------------------------------

  /// Splits [paneId] in two along [axis]; the new pane shows a tab that isn't on screen.
  void splitPane(String paneId, Axis axis, {String? url, bool? secure, bool before = false}) {
    if (panes.length >= maxPanes) return;
    final newPane = _newPaneId();
    final source = tabInPane(paneId);
    // The new pane starts with its own tab strip holding one new tab.
    final tab = _addHiddenTab(secure ?? source.secure, pane: newPane);
    root = Layouts.split(root, paneId, newPane, axis, before: before);
    paneTabs[newPane] = tab.id;
    focusedPane = newPane;
    if (url != null) navigate(tab, url);
    notifyListeners();
  }

  /// Moves [tabId] into a new pane beside [fromPane] (right for horizontal,
  /// below for vertical). [fromPane] shows its next tab instead.
  void moveTabToNewPane(String tabId, String fromPane, Axis axis) {
    if (panes.length >= maxPanes || tabById(tabId) == null || !panes.contains(fromPane)) return;
    final newPane = _newPaneId();
    root = Layouts.split(root, fromPane, newPane, axis);
    showTab(tabId, newPane);
  }

  static const int maxPanes = 8;

  bool get canSplit => panes.length < maxPanes;

  void closePane(String paneId) {
    if (!multiPane) return;
    root = Layouts.remove(root, paneId);
    paneTabs.remove(paneId);
    if (focusedPane == paneId) focusedPane = panes.first;
    // Its tabs join the strip of the pane that's now focused.
    for (final e in _owner.entries.toList()) {
      if (e.value == paneId) _owner[e.key] = focusedPane;
    }
    notifyListeners();
  }

  void applyPreset(LayoutPreset preset) {
    final ids = [...panes];
    while (ids.length < preset.count) {
      ids.add(_newPaneId());
    }
    final keep = ids.take(preset.count).toList();
    for (final id in ids.skip(preset.count)) {
      paneTabs.remove(id);
    }
    for (final id in keep) {
      if (!paneTabs.containsKey(id)) {
        final tab = _addHiddenTab(settings.newTabsSecure, pane: id);
        paneTabs[id] = tab.id;
      }
    }
    root = Layouts.build(preset, keep);
    if (!keep.contains(focusedPane)) focusedPane = keep.first;
    for (final e in _owner.entries.toList()) {
      if (!keep.contains(e.value)) _owner[e.key] = focusedPane;
    }
    notifyListeners();
  }

  void evenOutPanes() {
    Layouts.even(root);
    notifyListeners();
  }

  // ---- Settings and network -------------------------------------------------

  Future<void> applyPrefs() => native.call<void>('setPrefs', settings.prefsMap);

  Future<void> applyNetwork() async {
    final res = await native.call<Object?>('setNetwork', settings.networkMap);
    _applyTor(res);
    _setupRotation();
    notifyListeners();
  }

  Future<void> newIdentity() => native.call<void>('newIdentity');

  void _setupRotation() {
    _rotate?.cancel();
    _rotate = null;
    final minutes = settings.rotateMinutes;
    if (settings.networkMode == 'tor' && minutes > 0) {
      _rotate = Timer.periodic(Duration(minutes: minutes), (_) => newIdentity());
    }
  }

  void _applyTor(Object? state) {
    if (state is! Map) return;
    torStatus = state['status'] as String? ?? torStatus;
    torProgress = (state['progress'] as num?)?.toInt() ?? torProgress;
    torReady = state['ready'] == true;
  }

  void _saveOpenTabs() {
    library.saveOpenTabs([
      for (final t in tabs)
        if (!t.secure && t.url.startsWith('http')) t.url,
    ]);
  }

  // ---- Events from the native side ------------------------------------------

  void _onEvent(Map<String, dynamic> e) {
    final type = e['type'] as String? ?? '';
    final tab = tabById(e['tab'] as String?);
    switch (type) {
      case 'fullscreen':
        fullscreen = e['on'] == true;
        notifyListeners();
      case 'pageStarted':
        if (tab == null) return;
        tab
          ..url = e['url'] as String? ?? tab.url
          ..progress = 10
          ..blocked = 0
          ..favicon = null
          ..changed();
      case 'progress':
        if (tab == null) return;
        tab
          ..progress = (e['value'] as num?)?.toInt() ?? 100
          ..changed();
      case 'title':
        if (tab == null) return;
        tab
          ..title = e['title'] as String? ?? ''
          ..changed();
      case 'favicon':
        if (tab == null) return;
        tab
          ..favicon = e['bytes'] as Uint8List?
          ..changed();
      case 'nav':
      case 'pageFinished':
        if (tab == null) return;
        tab
          ..url = e['url'] as String? ?? tab.url
          ..title = (e['title'] as String?) ?? tab.title
          ..canBack = e['canBack'] == true
          ..canForward = e['canForward'] == true;
        if (type == 'pageFinished') {
          tab.progress = 100;
          if (!tab.secure && settings.history) library.addHistory(tab.title, tab.url);
          _saveOpenTabs();
        }
        tab.changed();
      case 'blocked':
        if (tab == null) return;
        tab
          ..blocked = (e['count'] as num?)?.toInt() ?? tab.blocked
          ..changed();
      case 'find':
        if (tab == null) return;
        tab
          ..findActive = (e['active'] as num?)?.toInt() ?? 0
          ..findCount = (e['count'] as num?)?.toInt() ?? 0
          ..changed();
      case 'newTab':
        final pane = tab == null ? null : paneOfTab(tab.id);
        newTab(
          url: e['url'] as String?,
          secure: e['secure'] == true,
          pane: pane ?? focusedPane,
        );
      case 'openUrl':
        final url = e['url'] as String?;
        if (url != null) openUrl(url);
      case 'tor':
        _applyTor(e);
        notifyListeners();
      default:
        _ui.add(e);
    }
  }

  /// Closes every window, ends Tor and the app's process. Secure tabs are
  /// wiped as they close.
  Future<void> exitApp() async {
    _saveOpenTabs();
    await native.call<void>('exit');
  }

  @override
  void dispose() {
    _sub?.cancel();
    _rotate?.cancel();
    _ui.close();
    super.dispose();
  }
}
