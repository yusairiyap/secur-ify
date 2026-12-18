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
    themeMode = ThemeMode.values[(sp.getInt('themeMode') ?? 0).clamp(0, 2)];
    accent = sp.getInt('accent') ?? accent;
    pullToRefresh = sp.getBool('pullToRefresh') ?? pullToRefresh;
    searchEngine = sp.getString('searchEngine') ?? searchEngine;
    homeBackground = sp.getString('homeBackground');
    homeDim = sp.getDouble('homeDim') ?? homeDim;
    restoreTabs = sp.getBool('restoreTabs') ?? restoreTabs;
    tabStrip = sp.getBool('tabStrip') ?? tabStrip;
    liveResize = sp.getBool('liveResize') ?? liveResize;
    fastPages = sp.getBool('fastPages') ?? fastPages;
    highRefresh = sp.getBool('highRefresh') ?? highRefresh;
    bottomBar = sp.getBool('bottomBar') ?? bottomBar;
    swipeTabs = sp.getBool('swipeTabs') ?? swipeTabs;
    homeLayout = sp.getString('homeLayout') ?? homeLayout;
    siteIcons = sp.getBool('siteIcons') ?? siteIcons;
    menuOrder = sp.getStringList('menuOrder') ?? menuOrder;
    menuHidden = (sp.getStringList('menuHidden') ?? const <String>[]).toSet();
    try {
      final raw = sp.getString('menuLabels');
      if (raw != null) menuLabels = Map<String, String>.from(jsonDecode(raw) as Map);
    } catch (_) {}
    menuHintSeen = sp.getBool('menuHintSeen') ?? menuHintSeen;
    downloadSort = sp.getString('downloadSort') ?? downloadSort;
    downloadGrid = sp.getBool('downloadGrid') ?? downloadGrid;
    torPerTab = sp.getBool('torPerTab') ?? torPerTab;
    newTabsSecure = sp.getBool('newTabsSecure') ?? newTabsSecure;
    history = sp.getBool('history') ?? history;
    networkMode = sp.getString('networkMode') ?? networkMode;
    dns = sp.getString('dns') ?? dns;
    dnsCustom = sp.getString('dnsCustom') ?? dnsCustom;
    proxyHost = sp.getString('proxyHost') ?? proxyHost;
    proxyPort = sp.getInt('proxyPort') ?? proxyPort;
    proxyUser = sp.getString('proxyUser') ?? proxyUser;
    proxyPass = sp.getString('proxyPass') ?? proxyPass;
    rotateMinutes = sp.getInt('rotateMinutes') ?? rotateMinutes;
    blockTrackers = sp.getBool('blockTrackers') ?? blockTrackers;
    blocklistUrl = sp.getString('blocklistUrl') ?? blocklistUrl;
    javaScript = sp.getBool('javaScript') ?? javaScript;
    blockThirdPartyCookies =
        sp.getBool('blockThirdPartyCookies') ?? blockThirdPartyCookies;
    stripTrackingParams =
        sp.getBool('stripTrackingParams') ?? stripTrackingParams;
    blockPopups = sp.getBool('blockPopups') ?? blockPopups;
    saveToPhone = sp.getBool('saveToPhone') ?? saveToPhone;
    darkPages = sp.getBool('darkPages') ?? darkPages;
    textZoom = sp.getInt('textZoom') ?? textZoom;
    fingerprintAllTabs = sp.getBool('fingerprintAllTabs') ?? fingerprintAllTabs;
    blockWebRtcSecure = sp.getBool('blockWebRtcSecure') ?? blockWebRtcSecure;
    spoofLocationSecure =
        sp.getBool('spoofLocationSecure') ?? spoofLocationSecure;
    httpsOnlySecure = sp.getBool('httpsOnlySecure') ?? httpsOnlySecure;
    latitude = sp.getDouble('latitude') ?? latitude;
    longitude = sp.getDouble('longitude') ?? longitude;
    locationName = sp.getString('locationName') ?? locationName;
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
    sp.setBool('history', history);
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
