import 'package:material_ui/material_ui.dart';

import '../core/scope.dart';
import '../core/url.dart';
import '../data/library.dart';
import 'widgets.dart';

/// Bookmarks and history. Tapping one returns its address.
class LibraryScreen extends StatelessWidget {
  const LibraryScreen({super.key, this.initialPage = 0});

  final int initialPage;

  @override
  Widget build(BuildContext context) {
    final library = Scope.of(context).library;
    return DefaultTabController(
      length: 2,
      initialIndex: initialPage,
      child: Scaffold(
        appBar: AppBar(
          title: const Text('Library'),
          bottom: const TabBar(tabs: [Tab(text: 'Bookmarks'), Tab(text: 'History')]),
          actions: [
            IconButton(
              tooltip: 'Clear history',
              icon: const Icon(Icons.delete_sweep_outlined),
              onPressed: () async {
                final ok = await showDialog<bool>(
                  context: context,
                  builder: (d) => AlertDialog(
                    title: const Text('Clear all history?'),
                    content: const Text('Bookmarks stay.'),
                    actions: [
                      TextButton(onPressed: () => Navigator.pop(d, false), child: const Text('Cancel')),
                      FilledButton(onPressed: () => Navigator.pop(d, true), child: const Text('Clear')),
                    ],
                  ),
                );
                if (ok == true) library.clearHistory();
              },
            ),
          ],
        ),
        body: ListenableBuilder(
          listenable: library,
          builder: (context, _) => TabBarView(
            children: [
              _List(links: library.bookmarks, empty: 'No bookmarks yet', onRemove: library.removeBookmark),
              _List(links: library.history, empty: 'No history', showTime: true),
            ],
          ),
        ),
      ),
    );
  }
}

class _List extends StatelessWidget {
  const _List({required this.links, required this.empty, this.onRemove, this.showTime = false});

  final List<SiteLink> links;
  final String empty;
  final void Function(SiteLink)? onRemove;
  final bool showTime;

  String _when(DateTime t) {
    final d = DateTime.now().difference(t);
    if (d.inMinutes < 1) return 'just now';
    if (d.inHours < 1) return '${d.inMinutes} min ago';
    if (d.inDays < 1) return '${d.inHours} h ago';
    return '${d.inDays} d ago';
  }

  @override
  Widget build(BuildContext context) {
    if (links.isEmpty) return Center(child: Text(empty));
    final remove = onRemove;
    return ListView.builder(
      itemCount: links.length,
      itemBuilder: (context, i) {
        final link = links[i];
        final tile = ListTile(
          leading: SiteIcon(url: link.url, title: link.title, size: 28),
          title: Text(link.title, maxLines: 1, overflow: TextOverflow.ellipsis),
          subtitle: Text(
            showTime ? '${UrlUtil.host(link.url)} · ${_when(link.time)}' : UrlUtil.host(link.url),
            maxLines: 1,
          ),
          onTap: () => Navigator.pop(context, link.url),
        );
        if (remove == null) return tile;
        return Dismissible(
          key: ValueKey(link.url),
          direction: DismissDirection.endToStart,
          background: Container(
            color: Colors.red,
            alignment: Alignment.centerRight,
            padding: const EdgeInsets.only(right: 24),
            child: const Icon(Icons.delete_outline, color: Colors.white),
          ),
          onDismissed: (_) => remove(link),
          child: tile,
        );
      },
    );
  }
}
