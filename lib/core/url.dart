/// Turns what you type in the address bar into a URL.
class UrlUtil {
  static final _scheme = RegExp(r'^[a-zA-Z][a-zA-Z0-9+.\-]*://');
  static final _hostLike = RegExp(
    r'^(localhost|[\w\-]+(\.[\w\-]+)+|\[[0-9a-fA-F:]+\])(:\d+)?([/?#].*)?$',
  );

  /// A URL if the text looks like one, otherwise a search with [template]
  /// (`%s` is replaced by the query).
  static String fromInput(String input, String template) {
    final text = input.trim();
    if (text.isEmpty) return '';
    if (_scheme.hasMatch(text) ||
        text.startsWith('about:') ||
        text.startsWith('data:')) {
      return text;
    }
    if (!text.contains(' ') && _hostLike.hasMatch(text)) {
      final isLocal = text.startsWith('localhost') ||
          RegExp(r'^(10|127|192\.168|172\.(1[6-9]|2\d|3[01]))\.').hasMatch(text);
      return '${isLocal ? 'http' : 'https'}://$text';
    }
    return template.replaceAll('%s', Uri.encodeQueryComponent(text));
  }

  /// The host without "www.", for the address bar.
  static String host(String url) {
    final uri = Uri.tryParse(url);
    if (uri == null || uri.host.isEmpty) return url;
    final h = uri.host;
    return h.startsWith('www.') ? h.substring(4) : h;
  }

  static String engineName(String key) => SearchEngines.all[key]?.$1 ?? 'DuckDuckGo';

  static bool isHttps(String url) => url.startsWith('https://');

  /// The first letter to show when a site has no icon yet.
  static String initial(String titleOrUrl) {
    final h = host(titleOrUrl);
    return h.isEmpty ? '?' : h.substring(0, 1).toUpperCase();
  }
}

/// Search engines that don't need an account.
class SearchEngines {
  static const Map<String, (String, String)> all = {
    'duckduckgo': ('DuckDuckGo', 'https://duckduckgo.com/?q=%s'),
    'brave': ('Brave Search', 'https://search.brave.com/search?q=%s'),
    'startpage': ('Startpage', 'https://www.startpage.com/do/search?q=%s'),
    'ecosia': ('Ecosia', 'https://www.ecosia.org/search?q=%s'),
    'google': ('Google', 'https://www.google.com/search?q=%s'),
    'bing': ('Bing', 'https://www.bing.com/search?q=%s'),
  };
}

/// Encrypted DNS (DNS over HTTPS) providers. None need an account.
class DnsProviders {
  static const Map<String, (String, String)> all = {
    'off': ('Phone default (not encrypted)', ''),
    'cloudflare': ('Cloudflare (fast, default)', 'https://cloudflare-dns.com/dns-query'),
    'mullvad': ('Mullvad (no logs)', 'https://dns.mullvad.net/dns-query'),
    'quad9': ('Quad9 (blocked on some networks)', 'https://dns.quad9.net/dns-query'),
    'adguard': ('AdGuard (blocks ads)', 'https://dns.adguard-dns.com/dns-query'),
    'google': ('Google', 'https://dns.google/dns-query'),
    'custom': ('Custom address', ''),
  };
}
