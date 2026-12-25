# What secure mode protects, and what it can't

Android's WebView is not Chromium with full control, so some things Brave or Tor
Browser can do are not possible here. This table is honest about both sides.

| Protection | What it does | What it can't do |
| --- | --- | --- |
| **Separate storage per secure tab** | Each secure tab gets its own WebView profile: cookies, local storage, IndexedDB, cache, service workers. Sites can't link two secure tabs, or a secure tab and a normal tab, through storage. | Needs a WebView that supports profiles (recent Android System WebView or Chrome). On older ones the app tells you, and secure tabs share one storage. A closed tab's profile folder is fully deleted at the next app start, because Android only deletes profiles that aren't in use. |
| **Profiles** | Every profile has its own cookies, site data, history and bookmarks, so being signed in to a site in one doesn't show in another, unless you choose to share them. While history is shared, clearing it clears it for every profile. | Sign-ins are only kept apart with a WebView that supports profiles; on older ones all profiles share them. Profiles aren't a lock: anyone holding the phone can switch, unless you turn on Settings > Security > Lock in that profile. Sites still see the same phone and address. |
| **Sync and backup** | Off until you turn them on. What they save goes from your phone straight to a private folder in your own Google Drive that only secur-ify can open, and to nobody else. secur-ify never sees your Google password. Open tabs, site sign-ins and secure tabs are never in it. | It isn't encrypted with a key of your own, so Google could read it, like anything in your Drive. Settings go too, including a proxy password or a translation key you typed in. It doesn't go over Tor. |
| **Reset (broom)** | Secure tab: throws away the whole WebView and its profile and starts a fresh one. Normal tab: deletes that site's data (cookies, storage, cache) only. | It can't remove what the site already sent to its servers, such as your IP or account logins. |
| **Changing IP** | With Tor on, every site gets its own Tor circuit, so two sites see two different exit IPs. Reset and "New IPs" ask Tor for new circuits. Rotation can do it every few minutes. | Android lets an app set **one proxy for all its WebViews**, so two tabs on the same site share an IP. A real VPN (WireGuard and so on) needs a separate VPN app; secur-ify can point at its SOCKS5 or HTTP proxy instead. Some sites show captchas or block Tor. |
| **Encrypted DNS** | All page traffic goes through a small local proxy that looks names up over DNS over HTTPS, so your network provider can't see which sites you visit by DNS. | The DoH server's own name is looked up once with normal DNS. If a VPN or ad blocker blocks the DoH server, pages fall back to the phone's DNS and a message says so. With Tor on, Tor does the lookups instead. |
| **Fake location** | Secure tabs answer the location API with the place you pick (city list or your own coordinates), with a little random jitter. | It doesn't change your IP's country; use Tor or a proxy for that. The time zone is not changed, so a careful site can still compare the two. |
| **Fingerprint shield** | Runs before any page script: adds tiny random noise to canvas, WebGL and audio reads, hides the real GPU name, reports common memory and CPU numbers, and sends a common user agent and client hints. The noise seed changes on every reset, like Brave's "farbling". | Scripts in web workers and OffscreenCanvas aren't covered, and screen size and installed fonts aren't changed. Very advanced fingerprinting can still narrow you down. It can be turned on for all tabs in settings. |
| **WebRTC** | Secure tabs block WebRTC so your real IP can't leak around the proxy. | Video calls won't work in secure tabs. Turn this off in settings if you need them. |
| **HTTPS only** | Secure tabs upgrade http links to https. | A site with no https version won't load in a secure tab. |
| **Ad and tracker blocking** | Blocks requests the filter lists name (EasyList, EasyPrivacy, uBlock Origin, AdGuard and more), hides what's left, and runs the lists' small script fixes before each page's own scripts. | Header and HTML rewriting rules are skipped, and general script fixes meant for every site are left out to keep pages fast. Downloading the lists goes direct, not through Tor. |
| **No traces** | Secure tabs leave no history, no suggestions and no saved open tabs. Permission prompts are denied. | Downloads, and pages you choose to save, are kept until you delete them. Screenshots are blocked while a secure tab shows, unless you change that in Settings > Security > Lock. |

Other limits: `blob:` downloads aren't supported yet, and dropping files straight
into a page depends on the WebView version (dropping links always works).

**All files access** is only for Files in the Downloads panel, and stays off until
you allow it in the phone's settings. Web pages, extensions and scripts can't
use it: a page only gets a file you pick or drop on it.

[Back to the README](../README.md)
