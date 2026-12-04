# Feedback

Progress, placeholders, tags, empty states, tooltips, and the touch ripple.

Each picture shows iOS and Android, light and dark.

## Progress

A plain `ProgressBar` and `ProgressIndicator`. On iOS they get `CupertinoProgressBarSkin` and `CupertinoProgressIndicatorSkin`. The bar looks like a UIProgressView, and its indeterminate state slides a third of the track across. The indicator shows UIActivityIndicatorView's eight spokes, or a ring that fills clockwise for a known progress. On Android they get `MaterialProgressBarSkin` and `MaterialProgressIndicatorSkin`, Material 3's linear and circular indicators with a gap, a track and a stop dot. The indeterminate ones use Material Components' timing. Indeterminate indicators keep running under reduced motion, as on both systems.

![Progress](../images/controls/progress-and-empty-states--progress-bars.png)

![Progress](../images/controls/progress-and-empty-states--progress-indicators.png)

## Skeleton

Placeholders for content that is still loading, modeled on SwiftUI's `redacted(reason: .placeholder)`. While `loading` is true, each line of text and each image or icon in its content shows as a rounded gray fill. Everything else, such as rows, cards, and separators, stays as it is. An app fills the content with stand-in data while it loads, and with the real data afterwards. On iOS the fills stay still, as SwiftUI's do. Compose has no placeholder of its own, so Android adds the shimmer from accompanist's placeholder, a highlight that sweeps across the fills. `-mobile-shimmer` switches it on or off. The shimmer stops under reduced motion and whenever the skeleton is hidden, out of the scene or done loading.

```java
var skeleton = new Skeleton(rows);
skeleton.setLoading(true);
load().thenRun(() -> Platform.runLater(() -> skeleton.setLoading(false)));
```

![Skeleton](../images/controls/progress-and-empty-states--skeletons.png)

## Tag

A short status label in a tinted box, for example a temperature warning in a row. `Tag.Kind` is `OK`, `WARNING`, `ERROR` or `MUTED`. It looks the same on both platforms and uses the medium weight of each platform's text font.

```java
row.setTrailing(new Tag(Tag.Kind.ERROR, "ERR"));
```

![Tag](../images/controls/lists--rows-with-tags.png)

## EmptyState

A centered icon, title, and line of explanation for a screen with nothing to show yet, the same on both platforms.

```java
var empty = new EmptyState(Icons.REFRESH, "No devices", "Pull down to search again.");
```

![EmptyState](../images/controls/progress-and-empty-states--empty-states.png)

## Tooltips

A plain `Tooltip`. JavaFX shows tooltips only on hover, so inside a `MobileRoot` the theme adds a long press. It shows Material 3's plain tooltip in inverse colors above the node until 1.5 s after the finger lifts, and a button under the finger does not fire. UIKit has no tooltips on an iPhone, so iOS gets the same tooltip with its own corners and type. No tooltip shows when the long press opens a `ContextMenu`, edits a text field or runs a `Gestures` long press.

![Tooltips](../images/controls/dialogs-and-snackbars--tooltips-and-tips.png)

The tooltip is drawn in the scene on the root's tooltip layer, and `back()` hides it. The `Tooltip` still gets `onShowing`, `onShown`, `onHiding` and `onHidden` as it would for its window, but its `isShowing()` stays false. The root's `-mobile-tooltips` is true by default. With `.mobile-root { -mobile-tooltips: false; }` in a stylesheet, a long press inside that root shows no tooltip. Hovering with a pointer on the desktop shows the tooltip as before in either case.

A `RichTooltip` adds a title and an optional action to the text, in a card next to its node. On Android it is Compose's RichTooltip. On iOS it is TipKit's popover tip. It is set like any tooltip, so a long press shows it, and `showInScene(node)` shows it from code. It stays until a tap outside or on its node, its action, Escape or `hideInScene()`. `setCaretVisible(true)` adds Compose's caret pointing at the node. On iOS the arrow always shows.

A `Tip` shows such a card the way TipKit does. `show(node)` shows it only if:

- it is not invalidated,
- `displayEnabled` is set,
- it was shown fewer times than `maxDisplayCount`.

Its action invalidates it for good. `MobileFx.persistTips()` in `mobilefx-host` keeps the count and the invalidation across app starts. Without it they last as long as the instance.

```java
var help = new RichTooltip("Deadman", "The robot stops when the thumb lifts.");
help.setActionText("Learn more");
help.setOnAction(event -> openHelp());
button.setTooltip(help);

var tip = new Tip("tips.pin");
tip.setTitle("Pin actions");
tip.setText("Hold an action to pin it to the bar.");
tip.setActionText("Got it");
tip.setMaxDisplayCount(3);
tip.show(button);
```

## Ripple

Android's touch ripple spreads from the touch point of a pressed button, toggle button, list row or `TabPane` tab, and from the center of a key. It comes with the Android theme's skins and needs no app code. With animations off it is a plain press highlight. On iOS a press shows a highlight instead.
