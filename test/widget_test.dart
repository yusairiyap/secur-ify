import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:securify/browser/browser.dart';
import 'package:securify/browser/layout.dart';
import 'package:securify/browser/native.dart';
import 'package:securify/data/library.dart';
import 'package:securify/data/settings.dart';
import 'package:securify/core/url.dart';
import 'package:securify/ui/menu_items.dart';
import 'package:securify/ui/split_view.dart';
import 'package:securify/core/scope.dart';
import 'package:securify/main.dart';
import 'package:securify/ui/pane_view.dart';
import 'package:securify/ui/tab_strip.dart';
import 'package:shared_preferences/shared_preferences.dart';

void main() {
  const search = 'https://duckduckgo.com/?q=%s';

  group('address bar input', () {
    test('keeps full addresses', () {
      expect(UrlUtil.fromInput('https://example.com/a?b=1', search), 'https://example.com/a?b=1');
    });

    test('adds https to bare site names', () {
      expect(UrlUtil.fromInput('example.com', search), 'https://example.com');
      expect(UrlUtil.fromInput('news.ycombinator.com/item?id=1', search),
          'https://news.ycombinator.com/item?id=1');
    });

    test('uses http for local addresses', () {
      expect(UrlUtil.fromInput('192.168.1.1', search), 'http://192.168.1.1');
      expect(UrlUtil.fromInput('localhost:8080', search), 'http://localhost:8080');
    });

    test('searches everything else', () {
      expect(UrlUtil.fromInput('flutter split view', search),
          'https://duckduckgo.com/?q=flutter+split+view');
      expect(UrlUtil.fromInput('hello', search), 'https://duckduckgo.com/?q=hello');
    });

    test('host drops www', () {
      expect(UrlUtil.host('https://www.example.com/x'), 'example.com');
    });
  });

  group('pane layout', () {
    test('2 x 2 has four panes in reading order', () {
      final root = Layouts.build(LayoutPreset.grid2x2, ['a', 'b', 'c', 'd']);
      expect(root.panes, ['a', 'b', 'c', 'd']);
    });

    test('split along the same direction adds a sibling', () {
      var root = Layouts.build(LayoutPreset.columns2, ['a', 'b']);
      root = Layouts.split(root, 'a', 'c', Axis.horizontal);
      expect(root, isA<SplitNode>());
      expect((root as SplitNode).children.length, 3);
      expect(root.panes, ['a', 'c', 'b']);
    });

    test('split across nests a new split', () {
      var root = Layouts.build(LayoutPreset.columns2, ['a', 'b']);
      root = Layouts.split(root, 'b', 'c', Axis.vertical);
      expect(root.panes, ['a', 'b', 'c']);
      expect(((root as SplitNode).children[1] as SplitNode).axis, Axis.vertical);
    });

    test('split on the left or top puts the new pane first', () {
      var root = Layouts.build(LayoutPreset.columns2, ['a', 'b']);
      root = Layouts.split(root, 'a', 'c', Axis.horizontal, before: true);
      expect(root.panes, ['c', 'a', 'b']);
      root = Layouts.split(root, 'b', 'd', Axis.vertical, before: true);
      expect(root.panes, ['c', 'a', 'd', 'b']);
      final single = Layouts.split(PaneNode('x'), 'x', 'y', Axis.vertical, before: true);
      expect(single.panes, ['y', 'x']);
    });

    test('menu order keeps saved items and adds new ones at the end', () {
      final ids = [for (final d in MenuItems.ordered(['exit', 'gone', 'newTab', 'exit'])) d.id];
      expect(ids.first, 'exit');
      expect(ids[1], 'newTab');
      expect(ids.toSet().length, ids.length);
      expect(ids.length, MenuItems.all.length);
      expect(ids.contains('gone'), isFalse);
    });

    test('remove collapses a split with one pane left', () {
      var root = Layouts.build(LayoutPreset.rows2, ['a', 'b']);
      root = Layouts.remove(root, 'b');
      expect(root, isA<PaneNode>());
      expect(root.panes, ['a']);
    });

    test('resize keeps a minimum size', () {
      final node = SplitNode(Axis.horizontal, [PaneNode('a'), PaneNode('b')]);
      Layouts.resize(node, 0, 0.9);
      final total = node.weights[0] + node.weights[1];
      expect(node.weights[1] / total, closeTo(0.12, 0.0001));
    });
  });

  testWidgets('split view shows every pane of a 3 x 2 layout', (tester) async {
    final root = Layouts.build(LayoutPreset.grid3x2, ['1', '2', '3', '4', '5', '6']);
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: SplitView(
            node: root,
            paneBuilder: (id) => ColoredBox(
              key: ValueKey('pane $id'),
              color: Colors.blue,
              child: Center(child: Text('Pane $id')),
            ),
          ),
        ),
      ),
    );
    for (var i = 1; i <= 6; i++) {
      expect(find.text('Pane $i'), findsOneWidget);
    }
  });

  testWidgets('outline resize changes panes only when the finger lifts', (tester) async {
    tester.view.physicalSize = const Size(810, 600);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final root = Layouts.build(LayoutPreset.columns2, ['a', 'b']) as SplitNode;
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: SplitView(
            node: root,
            live: false,
            paneBuilder: (id) => ColoredBox(color: Colors.blue, child: Center(child: Text('Pane $id'))),
          ),
        ),
      ),
    );
    final gesture = await tester.startGesture(const Offset(405, 300));
    await gesture.moveBy(const Offset(30, 0));
    await gesture.moveBy(const Offset(90, 0));
    await tester.pump();
    expect(root.weights[0], root.weights[1]);
    await gesture.up();
    await tester.pump();
    expect(root.weights[0], greaterThan(root.weights[1]));
    // Let the divider's double-tap timer run out.
    await tester.pump(const Duration(milliseconds: 500));
  });

  group('tab strip per pane', () {
    TestWidgetsFlutterBinding.ensureInitialized();
    BrowserModel make() => BrowserModel(native: NativeBrowser(), settings: Settings(), library: Library());

    test('+ adds the new tab to that pane and shows it', () {
      final b = make();
      final tab = b.newTab(pane: 'p1');
      expect(b.tabsIn('p1').map((t) => t.id), contains(tab.id));
      expect(b.paneTabs['p1'], tab.id);
    });

    test('a split pane gets its own strip', () {
      final b = make();
      b.newTab(pane: 'p1');
      b.splitPane('p1', Axis.horizontal);
      final second = b.panes.last;
      expect(b.tabsIn('p1').length, 2);
      expect(b.tabsIn(second).length, 1);
      b.newTab(pane: second);
      expect(b.tabsIn(second).length, 2);
      expect(b.tabsIn('p1').length, 2);
    });

    test('moving a tab to another pane moves it between strips', () {
      final b = make();
      final first = b.tabs.first;
      b.newTab(pane: 'p1');
      b.splitPane('p1', Axis.vertical);
      final second = b.panes.last;
      b.showTab(first.id, second);
      expect(b.ownerOf(first), second);
      expect(b.tabsIn('p1').length, 1);
      expect(b.paneTabs['p1'], isNot(first.id));
    });

    test('duplicate sits right after the original in the same strip', () {
      final b = make();
      final first = b.tabs.first;
      final copy = b.duplicateTab(first.id)!;
      expect(b.tabs.indexOf(copy), b.tabs.indexOf(first) + 1);
      expect(b.ownerOf(copy), 'p1');
    });

    test('reorder moves a tab', () {
      final b = make();
      final a = b.tabs.first;
      final c = b.newTab(pane: 'p1');
      b.moveTab(c.id, 0);
      expect(b.tabs.first, c);
      expect(b.tabs[1], a);
    });

    test('closing a pane hands its tabs to another pane', () {
      final b = make();
      b.splitPane('p1', Axis.horizontal);
      final second = b.panes.last;
      b.newTab(pane: second);
      b.closePane(second);
      expect(b.tabsIn('p1').length, b.tabs.length);
    });

    test('closing the only tab of a split pane closes the pane', () async {
      SharedPreferences.setMockInitialValues({});
      final b = make();
      b.splitPane('p1', Axis.horizontal);
      final second = b.panes.last;
      expect(b.panes.length, 2);
      await b.closeTab(b.paneTabs[second]!);
      expect(b.panes, ['p1']);
      expect(b.paneTabs.containsKey(second), isFalse);
    });

    test('closing the last tab of a single pane keeps the pane', () async {
      SharedPreferences.setMockInitialValues({});
      final b = make();
      await b.closeTab(b.tabs.first.id);
      expect(b.panes, ['p1']);
      expect(b.tabs, isNotEmpty);
    });

    test('move to a new pane on the right or below', () {
      final b = make();
      final first = b.tabs.first;
      final other = b.newTab(pane: 'p1');
      b.moveTabToNewPane(other.id, 'p1', Axis.horizontal);
      expect(b.panes.length, 2);
      final right = b.panes.last;
      expect(b.paneTabs[right], other.id);
      expect(b.ownerOf(other), right);
      expect(b.paneTabs['p1'], first.id);
      b.moveTabToNewPane(first.id, 'p1', Axis.vertical);
      expect(b.panes.length, 3);
      expect(b.paneTabs[b.focusedPane], first.id);
    });
  });

  group('whole app', () {
    for (final (name, size) in [('tablet', Size(1280, 800)), ('phone', Size(400, 860))]) {
      testWidgets('first screen draws on a $name', (tester) async {
        SharedPreferences.setMockInitialValues({});
        tester.view.physicalSize = size;
        tester.view.devicePixelRatio = 1;
        addTearDown(tester.view.reset);
        final settings = Settings();
        final library = Library();
        await tester.runAsync(() => Future.wait([settings.load(), library.load()]));
        final browser = BrowserModel(native: NativeBrowser(), settings: settings, library: library);
        await tester.pumpWidget(
          Scope(settings: settings, library: library, browser: browser, child: const SecurifyApp()),
        );
        await tester.pump(const Duration(milliseconds: 500));
        expect(tester.takeException(), isNull);
        expect(find.byType(PaneToolbar), findsOneWidget);
        expect(find.byType(TabStrip), name == 'tablet' ? findsOneWidget : findsNothing);
        await tester.pumpWidget(const SizedBox());
      });
    }

    for (final (name, size) in [('tablet', Size(1280, 800)), ('phone', Size(400, 860))]) {
      testWidgets('reopening with saved tabs still draws on a $name', (tester) async {
        SharedPreferences.setMockInitialValues({
          'openTabs': ['https://example.com/', 'https://news.example.org/a?b=1&c=%20d', 'https://m.example.net/'],
          'restoreTabs': true,
          'starting': false,
        });
        tester.view.physicalSize = size;
        tester.view.devicePixelRatio = 1;
        addTearDown(tester.view.reset);
        final messenger = tester.binding.defaultBinaryMessenger;
        messenger.setMockMethodCallHandler(const MethodChannel('securify/browser'), (call) async {
          if (call.method == 'init') {
            return <String, Object?>{
              'features': <String, Object?>{'multiProfile': true, 'proxyOverride': true},
              'tor': <String, Object?>{'status': 'off', 'progress': 0, 'ready': false},
              'firstWindow': true,
            };
          }
          return null;
        });
        messenger.setMockMethodCallHandler(SystemChannels.platform_views, (call) async {
          final args = call.arguments;
          switch (call.method) {
            case 'create':
              return 0;
            case 'resize':
              return <String, Object?>{'width': (args as Map)['width'], 'height': args['height']};
          }
          return null;
        });
        addTearDown(() {
          messenger.setMockMethodCallHandler(const MethodChannel('securify/browser'), null);
          messenger.setMockMethodCallHandler(SystemChannels.platform_views, null);
        });
        final settings = Settings();
        final library = Library();
        await tester.runAsync(() => Future.wait([settings.load(), library.load()]));
        expect(library.openTabs.length, 3);
        final browser = BrowserModel(native: NativeBrowser(), settings: settings, library: library);
        await tester.pumpWidget(
          Scope(settings: settings, library: library, browser: browser, child: const SecurifyApp()),
        );
        await tester.pump();
        await tester.runAsync(browser.init);
        for (var i = 0; i < 5; i++) {
          await tester.pump(const Duration(milliseconds: 200));
        }
        expect(tester.takeException(), isNull);
        expect(browser.tabs.length, 3);
        expect(find.byType(PaneToolbar), findsOneWidget);
        await tester.pumpWidget(const SizedBox());
        await tester.pump(const Duration(seconds: 1));
      });
    }
  });
}
