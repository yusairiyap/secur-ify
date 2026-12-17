import 'package:flutter/foundation.dart';
import 'package:flutter/gestures.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

/// Shows a tab's native WebView.
///
/// [fast] draws the page into a texture (texture layer hybrid composition),
/// so resizing and scrolling don't stall Flutter's own drawing. Off uses full
/// hybrid composition, slower but the most faithful for odd pages and video.
class WebTabView extends StatelessWidget {
  const WebTabView({super.key, required this.tabId, this.fast = true});

  final String tabId;
  final bool fast;

  static const _viewType = 'securify/tab';

  static final _gestures = <Factory<OneSequenceGestureRecognizer>>{
    Factory<OneSequenceGestureRecognizer>(EagerGestureRecognizer.new),
  };

  @override
  Widget build(BuildContext context) {
    final params = <String, Object?>{'id': tabId};
    if (fast) {
      return AndroidView(
        viewType: _viewType,
        layoutDirection: TextDirection.ltr,
        creationParams: params,
        creationParamsCodec: const StandardMessageCodec(),
        gestureRecognizers: _gestures,
        hitTestBehavior: PlatformViewHitTestBehavior.opaque,
      );
    }
    return PlatformViewLink(
      viewType: _viewType,
      surfaceFactory: (context, controller) => AndroidViewSurface(
        controller: controller as AndroidViewController,
        gestureRecognizers: _gestures,
        hitTestBehavior: PlatformViewHitTestBehavior.opaque,
      ),
      onCreatePlatformView: (link) {
        final controller = PlatformViewsService.initExpensiveAndroidView(
          id: link.id,
          viewType: _viewType,
          layoutDirection: TextDirection.ltr,
          creationParams: params,
          creationParamsCodec: const StandardMessageCodec(),
          onFocus: () => link.onFocusChanged(true),
        );
        controller
          ..addOnPlatformViewCreatedListener(link.onPlatformViewCreated)
          ..create();
        return controller;
      },
    );
  }
}
