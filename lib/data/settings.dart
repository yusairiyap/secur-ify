import 'dart:convert';

import 'package:material_ui/material_ui.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../core/theme.dart';
import '../core/url.dart';

/// Every setting, saved with shared_preferences. Values that the native
/// browser needs are sent to it through [prefsMap] and [networkMap].
class Settings extends ChangeNotifier {
  SharedPreferences? _sp;

  // Look
  ThemeMode themeMode = ThemeMode.system;
  int accent = 0; // index into AppTheme.accents
  bool pullToRefresh = true;
  String searchEngine = 'duckduckgo';
  String? homeBackground;
  double homeDim = 0.25;
  bool restoreTabs = true;
  bool tabStrip = true; // tablets: a tab strip above every pane
  bool liveResize = true; // false: dragging a divider shows an outline, resizes on release
  bool fastPages = true; // true: texture layer drawing; false: hybrid composition
  bool highRefresh = true; // ask the screen for its fastest refresh rate (90/120 Hz)
  bool newTabsSecure = false;
  bool history = true;
  bool bottomBar = false; // phones: Back, Home, New tab, tabs and Menu in a bar at the bottom
  bool swipeTabs = true; // swipe the address bar sideways to change tab
  String homeLayout = ''; // JSON list of home screen widgets; empty means the default
  bool siteIcons = true; // load home shortcut icons from the sites

  // Menu
  List<String> menuOrder = const []; // ids in the user's order; empty means the default
  Set<String> menuHidden = const {};
  Map<String, String> menuLabels = const {};
  bool menuHintSeen = false;

  // Downloads
  String downloadSort = 'newest'; // newest, oldest, name, largest, smallest
  bool downloadGrid = true;

  // Network (whole app)
  String networkMode = 'direct'; // direct, tor, socks, http
  String dns = 'cloudflare';
  String dnsCustom = '';
  String proxyHost = '';
  int proxyPort = 0;
  String proxyUser = '';
  String proxyPass = '';
  int rotateMinutes = 10;
  bool torPerTab = true; // Tor: each secure tab gets its own circuits

  // Content
  bool blockTrackers = true;
  String blocklistUrl =
      'https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts';
  bool javaScript = true;
  bool blockThirdPartyCookies = true;
  bool stripTrackingParams = true;
  bool blockPopups = true;
  bool saveToPhone = true; // also copy finished downloads to the phone's Download/secur-ify folder
  bool darkPages = false;
  int textZoom = 100;

  // Secure mode
  bool fingerprintAllTabs = true;
  bool blockWebRtcSecure = true;
  bool spoofLocationSecure = true;
  bool httpsOnlySecure = true;
  double latitude = 51.5072;
  double longitude = -0.1276;
  String locationName = 'London';

  String get searchTemplate =>
      SearchEngines.all[searchEngine]?.$2 ?? SearchEngines.all['duckduckgo']!.$2;

  String get dohUrl {
    if (dns == 'custom') return dnsCustom.trim();
    return DnsProviders.all[dns]?.$2 ?? '';
  }

  Map<String, Object?> get prefsMap => {
    'javaScript': javaScript,
    'pullToRefresh': pullToRefresh,
    'accentColor': AppTheme.accents[accent.clamp(0, AppTheme.accents.length - 1)].primary.toARGB32(),
    'fingerprintAllTabs': fingerprintAllTabs,
    'blockWebRtcSecure': blockWebRtcSecure,
    'spoofLocationSecure': spoofLocationSecure,
    'latitude': latitude,
    'longitude': longitude,
    'blockThirdPartyCookies': blockThirdPartyCookies,
    'stripTrackingParams': stripTrackingParams,
    'httpsOnlySecure': httpsOnlySecure,
    'textZoom': textZoom,
    'darkPages': darkPages,
    'blockPopups': blockPopups,
    'saveToPhone': saveToPhone,
  };

  Map<String, Object?> get networkMap => {
    'mode': networkMode,
    'doh': dohUrl,
    'host': proxyHost,
    'port': proxyPort,
    'user': proxyUser,
    'pass': proxyPass,
    'blocklist': blockTrackers,
    'perTab': torPerTab,
  };

  Future<void> load() async {
    final sp = _sp = await SharedPreferences.getInstance();
    themeMode = ThemeMode.values[(_getInt(sp, 'themeMode') ?? 0).clamp(0, 2)];
    accent = _getInt(sp, 'accent') ?? accent;
    pullToRefresh = _getBool(sp, 'pullToRefresh') ?? pullToRefresh;
    searchEngine = _getString(sp, 'searchEngine') ?? searchEngine;
    homeBackground = _getString(sp, 'homeBackground');
    homeDim = _getDouble(sp, 'homeDim') ?? homeDim;
    restoreTabs = _getBool(sp, 'restoreTabs') ?? restoreTabs;
    tabStrip = _getBool(sp, 'tabStrip') ?? tabStrip;
    liveResize = _getBool(sp, 'liveResize') ?? liveResize;
    fastPages = _getBool(sp, 'fastPages') ?? fastPages;
    highRefresh = _getBool(sp, 'highRefresh') ?? highRefresh;
    bottomBar = _getBool(sp, 'bottomBar') ?? bottomBar;
    swipeTabs = _getBool(sp, 'swipeTabs') ?? swipeTabs;
    homeLayout = _getString(sp, 'homeLayout') ?? homeLayout;
    siteIcons = _getBool(sp, 'siteIcons') ?? siteIcons;
    menuOrder = _getStringList(sp, 'menuOrder') ?? menuOrder;
    menuHidden = (_getStringList(sp, 'menuHidden') ?? const <String>[]).toSet();
    try {
      final raw = _getString(sp, 'menuLabels');
      if (raw != null) menuLabels = Map<String, String>.from(jsonDecode(raw) as Map);
    } catch (_) {}
    menuHintSeen = _getBool(sp, 'menuHintSeen') ?? menuHintSeen;
    downloadSort = _getString(sp, 'downloadSort') ?? downloadSort;
    downloadGrid = _getBool(sp, 'downloadGrid') ?? downloadGrid;
    torPerTab = _getBool(sp, 'torPerTab') ?? torPerTab;
    newTabsSecure = _getBool(sp, 'newTabsSecure') ?? newTabsSecure;
    // 'history' was also the key of the history list, so this setting moved.
    history = _getBool(sp, 'keepHistory') ?? _getBool(sp, 'history') ?? history;
    networkMode = _getString(sp, 'networkMode') ?? networkMode;
    dns = _getString(sp, 'dns') ?? dns;
    dnsCustom = _getString(sp, 'dnsCustom') ?? dnsCustom;
    proxyHost = _getString(sp, 'proxyHost') ?? proxyHost;
    proxyPort = _getInt(sp, 'proxyPort') ?? proxyPort;
    proxyUser = _getString(sp, 'proxyUser') ?? proxyUser;
    proxyPass = _getString(sp, 'proxyPass') ?? proxyPass;
    rotateMinutes = _getInt(sp, 'rotateMinutes') ?? rotateMinutes;
    blockTrackers = _getBool(sp, 'blockTrackers') ?? blockTrackers;
    blocklistUrl = _getString(sp, 'blocklistUrl') ?? blocklistUrl;
    javaScript = _getBool(sp, 'javaScript') ?? javaScript;
    blockThirdPartyCookies =
        _getBool(sp, 'blockThirdPartyCookies') ?? blockThirdPartyCookies;
    stripTrackingParams =
        _getBool(sp, 'stripTrackingParams') ?? stripTrackingParams;
    blockPopups = _getBool(sp, 'blockPopups') ?? blockPopups;
    saveToPhone = _getBool(sp, 'saveToPhone') ?? saveToPhone;
    darkPages = _getBool(sp, 'darkPages') ?? darkPages;
    textZoom = _getInt(sp, 'textZoom') ?? textZoom;
    fingerprintAllTabs = _getBool(sp, 'fingerprintAllTabs') ?? fingerprintAllTabs;
    blockWebRtcSecure = _getBool(sp, 'blockWebRtcSecure') ?? blockWebRtcSecure;
    spoofLocationSecure =
        _getBool(sp, 'spoofLocationSecure') ?? spoofLocationSecure;
    httpsOnlySecure = _getBool(sp, 'httpsOnlySecure') ?? httpsOnlySecure;
    latitude = _getDouble(sp, 'latitude') ?? latitude;
    longitude = _getDouble(sp, 'longitude') ?? longitude;
    locationName = _getString(sp, 'locationName') ?? locationName;
    notifyListeners();
  }

  /// Changes settings and saves them: `settings.update((s) => s.javaScript = false)`.
  void update(void Function(Settings s) change) {
    change(this);
    _save();
    notifyListeners();
  }

  void _save() {
    final sp = _sp;
    if (sp == null) return;
    sp.setInt('themeMode', themeMode.index);
    sp.setInt('accent', accent);
    sp.setBool('pullToRefresh', pullToRefresh);
    sp.setString('searchEngine', searchEngine);
    final bg = homeBackground;
    if (bg == null) {
      sp.remove('homeBackground');
    } else {
      sp.setString('homeBackground', bg);
    }
    sp.setDouble('homeDim', homeDim);
    sp.setBool('restoreTabs', restoreTabs);
    sp.setBool('tabStrip', tabStrip);
    sp.setBool('liveResize', liveResize);
    sp.setBool('fastPages', fastPages);
    sp.setBool('highRefresh', highRefresh);
    sp.setBool('bottomBar', bottomBar);
    sp.setBool('swipeTabs', swipeTabs);
    sp.setString('homeLayout', homeLayout);
    sp.setBool('siteIcons', siteIcons);
    sp.setStringList('menuOrder', menuOrder);
    sp.setStringList('menuHidden', menuHidden.toList());
    sp.setString('menuLabels', jsonEncode(menuLabels));
    sp.setBool('menuHintSeen', menuHintSeen);
    sp.setString('downloadSort', downloadSort);
    sp.setBool('downloadGrid', downloadGrid);
    sp.setBool('torPerTab', torPerTab);
    sp.setBool('newTabsSecure', newTabsSecure);
    sp.setBool('keepHistory', history);
    sp.setString('networkMode', networkMode);
    sp.setString('dns', dns);
    sp.setString('dnsCustom', dnsCustom);
    sp.setString('proxyHost', proxyHost);
    sp.setInt('proxyPort', proxyPort);
    sp.setString('proxyUser', proxyUser);
    sp.setString('proxyPass', proxyPass);
    sp.setInt('rotateMinutes', rotateMinutes);
    sp.setBool('blockTrackers', blockTrackers);
    sp.setString('blocklistUrl', blocklistUrl);
    sp.setBool('javaScript', javaScript);
    sp.setBool('blockThirdPartyCookies', blockThirdPartyCookies);
    sp.setBool('stripTrackingParams', stripTrackingParams);
    sp.setBool('blockPopups', blockPopups);
    sp.setBool('saveToPhone', saveToPhone);
    sp.setBool('darkPages', darkPages);
    sp.setInt('textZoom', textZoom);
    sp.setBool('fingerprintAllTabs', fingerprintAllTabs);
    sp.setBool('blockWebRtcSecure', blockWebRtcSecure);
    sp.setBool('spoofLocationSecure', spoofLocationSecure);
    sp.setBool('httpsOnlySecure', httpsOnlySecure);
    sp.setDouble('latitude', latitude);
    sp.setDouble('longitude', longitude);
    sp.setString('locationName', locationName);
  }
}

/// Cities you can pretend to be in when a secure tab's site asks for your location.
class Places {
  static const List<(String, double, double)> all = [
    ('London', 51.5072, -0.1276),
    ('New York', 40.7128, -74.0060),
    ('Frankfurt', 50.1109, 8.6821),
    ('Amsterdam', 52.3676, 4.9041),
    ('Tokyo', 35.6762, 139.6503),
    ('Singapore', 1.3521, 103.8198),
    ('Sydney', -33.8688, 151.2093),
    ('Sao Paulo', -23.5558, -46.6396),
    ('Toronto', 43.6532, -79.3832),
  ];
}

// Readers that never throw: a value saved under the same key with another
// type (by an older version, say) is skipped and the default kept.
bool? _getBool(SharedPreferences sp, String key) => switch (sp.get(key)) { final bool v => v, _ => null };

String? _getString(SharedPreferences sp, String key) => switch (sp.get(key)) { final String v => v, _ => null };

int? _getInt(SharedPreferences sp, String key) => switch (sp.get(key)) { final int v => v, _ => null };

double? _getDouble(SharedPreferences sp, String key) => switch (sp.get(key)) {
  final double v => v,
  final int v => v.toDouble(),
  _ => null,
};

List<String>? _getStringList(SharedPreferences sp, String key) {
  try {
    return sp.getStringList(key);
  } catch (_) {
    return null;
  }
}
