import 'dart:async';

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../browser/browser.dart';
import '../core/scope.dart';
import '../core/theme.dart';
import '../core/url.dart';
import 'bottom_bar.dart';
import 'pane_view.dart';
import 'split_view.dart';
import 'tab_strip.dart';

/// The browser window: panes in their layout, plus the dialogs pages ask for.
class BrowserScreen extends StatefulWidget {
  const BrowserScreen({super.key});

  @override
  State<BrowserScreen> createState() => _BrowserScreenState();
}

class _BrowserScreenState extends State<BrowserScreen> {
  final _paneKeys = <String, GlobalKey>{};
  StreamSubscription<Map<String, dynamic>>? _sub;
  late BrowserModel _browser;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_sub != null) return;
    _browser = Scope.of(context).browser;
    _sub = _browser.ui.listen(_onUi);
  }

  @override
  void dispose() {
    _sub?.cancel();
    super.dispose();
  }

  void _onUi(Map<String, dynamic> e) {
    if (!mounted) return;
    switch (e['type']) {
      case 'permission':
        _permission(e);
      case 'external':
        _external(e['url'] as String? ?? '');
      case 'contextMenu':
        _contextMenu(e);
      case 'download':
        final status = e['status'];
        final name = e['name'] as String? ?? 'file';
        if (status == 'running' && ((e['received'] as num?) ?? 0) == 0) {
          context.toast('Downloading $name');
        } else if (status == 'done') {
          ScaffoldMessenger.of(context)
            ..hideCurrentSnackBar()
            ..showSnackBar(
              SnackBar(
                content: Text(e['phone'] == true ? 'Downloaded $name to Download/secur-ify' : 'Downloaded $name'),
                action: SnackBarAction(
                  label: 'Open',
                  onPressed: () => _browser.native.call<void>('downloadOpen', {'id': e['id']}),
                ),
              ),
            );
        } else if (status == 'failed') {
          context.toast('Download failed: $name');
        }
      case 'downloadFailed':
        context.toast('This file is made by the page itself and can\'t be saved yet');
      case 'crashed':
        context.toast('The page stopped working, so it was reloaded');
      case 'toast':
        context.toast(e['text'] as String? ?? '');
      case 'drop':
        _drop(e);
    }
  }

  Future<void> _permission(Map<String, dynamic> e) async {
    final kinds = (e['kinds'] as List?)?.cast<String>() ?? const [];
    final host = UrlUtil.host(e['origin'] as String? ?? '');
    final allow = await showDialog<bool>(
      context: context,
      builder: (d) => AlertDialog(
        icon: const Icon(Icons.privacy_tip_outlined),
        title: Text('$host wants your ${kinds.join(' and ')}'),
        content: const Text('Only this time, for this page. Secure tabs always say no.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(d, false), child: const Text('Block')),
          FilledButton(onPressed: () => Navigator.pop(d, true), child: const Text('Allow')),
        ],
      ),
    );
    final method = e['location'] == true ? 'respondLocation' : 'respondPermission';
    await _browser.native.call<void>(method, {'request': e['request'], 'allow': allow == true});
  }

  Future<void> _external(String url) async {
    final scheme = Uri.tryParse(url)?.scheme ?? 'app';
    final ok = await showDialog<bool>(
      context: context,
      builder: (d) => AlertDialog(
        title: const Text('Open in another app?'),
        content: Text('This page wants to open a $scheme link outside secur-ify.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(d, false), child: const Text('Stay here')),
          FilledButton(onPressed: () => Navigator.pop(d, true), child: const Text('Open')),
        ],
      ),
    );
    if (ok != true) return;
    final opened = await _browser.native.call<bool>('openExternal', {'url': url});
    if (opened != true && mounted) context.toast('No app can open this link');
  }

  Future<void> _contextMenu(Map<String, dynamic> e) {
    final link = e['link'] as String?;
    final image = e['image'] as String?;
    final tab = _browser.tabById(e['tab'] as String?) ?? _browser.focusedTab;
    final pane = _browser.paneOfTab(tab.id) ?? _browser.focusedPane;
    return showModalBottomSheet<void>(
      context: context,
      builder: (sheet) {
        void run(void Function() f) {
          Navigator.pop(sheet);
          f();
        }

        return SafeArea(
          child: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                ListTile(
                  title: Text(
                    link ?? image ?? '',
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(sheet).textTheme.bodySmall,
                  ),
                ),
                if (link != null) ...[
                  ListTile(
                    leading: const Icon(Icons.tab_rounded),
                    title: const Text('Open in new tab'),
                    onTap: () => run(() => _browser.newTab(url: link, secure: tab.secure, pane: pane)),
                  ),
                  ListTile(
                    leading: const Icon(Icons.shield_rounded),
                    title: const Text('Open in secure tab'),
                    onTap: () => run(() => _browser.newTab(url: link, secure: true, pane: pane)),
                  ),
                  if (_browser.canSplit) ...[
                    ListTile(
                      leading: const Icon(Icons.vertical_split_outlined),
                      title: const Text('Open in new pane on the right'),
                      onTap: () => run(() => _browser.splitPane(pane, Axis.horizontal, url: link, secure: tab.secure)),
                    ),
                    ListTile(
                      leading: const Icon(Icons.horizontal_split_outlined),
                      title: const Text('Open in new pane below'),
                      onTap: () => run(() => _browser.splitPane(pane, Axis.vertical, url: link, secure: tab.secure)),
                    ),
                  ],
                  ListTile(
                    leading: const Icon(Icons.open_in_new_rounded),
                    title: const Text('Open in new window'),
                    onTap: () => run(() => _browser.native.call<void>('newWindow', {'url': link})),
                  ),
                  ListTile(
                    leading: const Icon(Icons.copy_rounded),
                    title: const Text('Copy link'),
                    onTap: () => run(() {
                      Clipboard.setData(ClipboardData(text: link));
                      context.toast('Link copied');
                    }),
                  ),
                  ListTile(
                    leading: const Icon(Icons.share_outlined),
                    title: const Text('Share link'),
                    onTap: () => run(() => _browser.native.call<void>('share', {'text': link})),
                  ),
                  if (image == null)
                    ListTile(
                      leading: const Icon(Icons.download_rounded),
                      title: const Text('Download link'),
                      onTap: () => run(() => _browser.native.tab('download', tab.id, {'url': link})),
                    ),
                ],
                if (image != null) ...[
                  ListTile(
                    leading: const Icon(Icons.image_outlined),
                    title: const Text('Open image in new tab'),
                    onTap: () => run(() => _browser.newTab(url: image, secure: tab.secure, pane: pane)),
                  ),
                  ListTile(
                    leading: const Icon(Icons.download_rounded),
                    title: const Text('Download image'),
                    onTap: () => run(() => _browser.native.tab('download', tab.id, {'url': image})),
                  ),
                ],
              ],
            ),
          ),
        );
      },
    );
  }

  /// Something was dropped on the window: open links in the pane under the finger.
  void _drop(Map<String, dynamic> e) {
    final x = (e['x'] as num?)?.toDouble() ?? 0;
    final y = (e['y'] as num?)?.toDouble() ?? 0;
    final texts = (e['texts'] as List?)?.cast<String>() ?? const [];
    final files = (e['files'] as List?)?.cast<String>() ?? const [];
    var pane = _browser.focusedPane;
    for (final entry in _paneKeys.entries) {
      final box = entry.value.currentContext?.findRenderObject() as RenderBox?;
      if (box == null || !box.hasSize) continue;
      final rect = box.localToGlobal(Offset.zero) & box.size;
      if (rect.contains(Offset(x, y))) {
        pane = entry.key;
        break;
      }
    }
    if (texts.isNotEmpty) {
      final tab = _browser.tabInPane(pane);
      _browser.newTab(url: texts.first.trim(), secure: tab.secure, pane: pane);
    }
    if (files.isNotEmpty) {
      context.toast(files.length == 1 ? 'Saved ${files.first} to Downloads' : 'Saved ${files.length} files to Downloads');
    }
  }

  @override
  Widget build(BuildContext context) {
    final browser = Scope.of(context).browser;
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (didPop) return;
        if (!browser.handleBack()) SystemNavigator.pop();
      },
      child: Scaffold(
        // The keyboard is handled by _KeyboardInset: resizing pages on every
        // frame of the keyboard's slide is what made typing feel slow.
        resizeToAvoidBottomInset: false,
        body: _KeyboardInset(child: ListenableBuilder(
          listenable: Listenable.merge([browser, Scope.of(context).settings]),
          builder: (context, _) {
            _paneKeys.removeWhere((id, _) => !browser.paneTabs.containsKey(id));
            // Each pane draws its own tab strip on tablets (see PaneView).
            final strip = TabStrip.shown(context);
            return AnnotatedRegion<SystemUiOverlayStyle>(
              value: context.isDark ? SystemUiOverlayStyle.light : SystemUiOverlayStyle.dark,
              child: Container(
                color: strip ? TabStrip.background(context) : context.bar,
                child: SafeArea(
                  child: Container(
                    color: Theme.of(context).scaffoldBackgroundColor,
                    child: Column(
                      children: [
                        Expanded(
                          child: SplitView(
                            node: browser.root,
                            paneKeys: _paneKeys,
                            live: Scope.of(context).settings.liveResize,
                            paneBuilder: (id) => PaneView(paneId: id),
                          ),
                        ),
                        if (BottomToolbar.shown(context)) const BottomToolbar(),
                      ],
                    ),
                  ),
                ),
              ),
            );
          },
        )),
      ),
    );
  }
}

/// Makes room for the keyboard once, after it has finished sliding, instead
/// of on every frame. Each resize makes every open page lay itself out again,
/// so this keeps typing smooth. Does nothing while another screen (like the
/// address bar) is on top.
class _KeyboardInset extends StatefulWidget {
  const _KeyboardInset({required this.child});

  final Widget child;

  @override
  State<_KeyboardInset> createState() => _KeyboardInsetState();
}

class _KeyboardInsetState extends State<_KeyboardInset> {
  double _applied = 0;
  double _pending = 0;
  Timer? _settle;

  @override
  void dispose() {
    _settle?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final current = ModalRoute.of(context)?.isCurrent ?? true;
    final target = current ? MediaQuery.viewInsetsOf(context).bottom : _applied;
    if (target != _pending) {
      _pending = target;
      _settle?.cancel();
      _settle = Timer(const Duration(milliseconds: 140), () {
        if (mounted && _applied != _pending) setState(() => _applied = _pending);
      });
    }
    return Padding(
      padding: EdgeInsets.only(bottom: _applied),
      child: MediaQuery.removeViewInsets(context: context, removeBottom: true, child: widget.child),
    );
  }
}
