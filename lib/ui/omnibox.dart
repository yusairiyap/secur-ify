import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../core/scope.dart';
import '../core/theme.dart';
import '../core/url.dart';
import '../data/library.dart';
import 'widgets.dart';

/// Full-screen address entry with suggestions from bookmarks and history.
/// Returns what to open, or null.
class OmniboxPage extends StatefulWidget {
  const OmniboxPage({super.key, required this.initial, required this.secure});

  final String initial;
  final bool secure;

  @override
  State<OmniboxPage> createState() => _OmniboxPageState();
}

class _OmniboxPageState extends State<OmniboxPage> {
  late final _text = TextEditingController(text: widget.initial)
    ..selection = TextSelection(baseOffset: 0, extentOffset: widget.initial.length);
  String? _clipboard;

  @override
  void initState() {
    super.initState();
    _text.addListener(() => setState(() {}));
    Clipboard.getData(Clipboard.kTextPlain).then((data) {
      final text = data?.text?.trim();
      if (mounted && text != null && text.isNotEmpty && text.length < 2000) {
        setState(() => _clipboard = text);
      }
    });
  }

  @override
  void dispose() {
    _text.dispose();
    super.dispose();
  }

  void _go(String value) {
    if (value.trim().isEmpty) return;
    _close(value.trim());
  }

  /// Leaves the address page with the keyboard closed. Without this the
  /// keyboard can stay up over the page underneath.
  void _close([String? value]) {
    FocusScope.of(context).unfocus();
    SystemChannels.textInput.invokeMethod<void>('TextInput.hide');
    Navigator.pop(context, value);
  }

  @override
  Widget build(BuildContext context) {
    final scope = Scope.of(context);
    final input = _text.text.trim();
    final suggestions = scope.library.suggest(input, bookmarksOnly: widget.secure);
    final isSearch = input.isNotEmpty && UrlUtil.fromInput(input, '\u0000%s').startsWith('\u0000');
    final engineName = UrlUtil.engineName(scope.settings.searchEngine);

    return Scaffold(
      body: SafeArea(
        child: Column(
          children: [
            Container(
              height: 64,
              padding: const EdgeInsets.symmetric(horizontal: 6),
              decoration: BoxDecoration(color: context.bar),
              child: Row(
                children: [
                  IconButton(
                    tooltip: 'Back',
                    onPressed: _close,
                    icon: const Icon(Icons.arrow_back_rounded),
                  ),
                  Expanded(
                    child: Container(
                      height: 44,
                      padding: const EdgeInsets.symmetric(horizontal: 14),
                      decoration: BoxDecoration(
                        color: context.pill,
                        borderRadius: BorderRadius.circular(22),
                      ),
                      child: Row(
                        children: [
                          if (widget.secure) ...[
                            const Icon(Icons.shield_rounded, size: 18, color: AppTheme.teal),
                            const SizedBox(width: 10),
                          ],
                          Expanded(
                            child: TextField(
                        controller: _text,
                        autofocus: true,
                        keyboardType: TextInputType.url,
                        textInputAction: TextInputAction.go,
                        autocorrect: false,
                        enableSuggestions: false,
                        style: TextStyle(fontSize: 16, color: context.colors.onSurface),
                        decoration: InputDecoration(
                          border: InputBorder.none,
                          hintText: widget.secure ? 'Search privately' : 'Search or type address',
                          isCollapsed: true,
                          contentPadding: const EdgeInsets.symmetric(vertical: 12),
                        ),
                        onSubmitted: _go,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                  if (input.isNotEmpty)
                    IconButton(
                      onPressed: _text.clear,
                      icon: const Icon(Icons.close_rounded),
                    ),
                ],
              ),
            ),
            Expanded(
              child: ListView(
                children: [
                  if (input.isNotEmpty)
                    ListTile(
                      leading: Icon(isSearch ? Icons.search_rounded : Icons.public_rounded),
                      title: Text(input, maxLines: 1, overflow: TextOverflow.ellipsis),
                      subtitle: Text(isSearch ? 'Search with $engineName' : 'Go to site'),
                      onTap: () => _go(input),
                    ),
                  if (input.isEmpty && _clipboard != null)
                    ListTile(
                      leading: const Icon(Icons.content_paste_go_rounded),
                      title: Text(_clipboard!, maxLines: 1, overflow: TextOverflow.ellipsis),
                      subtitle: const Text('Open what you copied'),
                      onTap: () => _go(_clipboard!),
                    ),
                  for (final link in suggestions)
                    ListTile(
                      leading: SiteIcon(url: link.url, title: link.title, size: 28),
                      title: Text(link.title, maxLines: 1, overflow: TextOverflow.ellipsis),
                      subtitle: Text(UrlUtil.host(link.url), maxLines: 1),
                      trailing: IconButton(
                        tooltip: 'Edit',
                        icon: const Icon(Icons.north_west_rounded, size: 18),
                        onPressed: () {
                          _text.text = link.url;
                          _text.selection = TextSelection.collapsed(offset: link.url.length);
                        },
                      ),
                      onTap: () => _go(link.url),
                    ),
                  if (widget.secure && input.isEmpty)
                    const Padding(
                      padding: EdgeInsets.all(24),
                      child: Text(
                        'Secure tabs don\'t show or save history.',
                        textAlign: TextAlign.center,
                      ),
                    ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
