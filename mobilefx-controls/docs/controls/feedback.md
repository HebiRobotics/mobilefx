# Feedback

Progress, placeholders, tags, empty states, tooltips and the touch ripple.

Each picture shows iOS and Android, light and dark.

## Progress

A plain `ProgressBar` and `ProgressIndicator`. On iOS they get `CupertinoProgressBarSkin`, a UIProgressView whose indeterminate state slides a third of the track across, and `CupertinoProgressIndicatorSkin`, UIActivityIndicatorView's eight spokes, with a ring that fills clockwise for a known progress. On Android they get `MaterialProgressBarSkin` and `MaterialProgressIndicatorSkin`, Material 3's linear and circular indicators with a gap, a track and a stop dot, indeterminate with the timing of Material Components. The indeterminate ones keep running under reduced motion, as on both systems.

![Progress](../images/controls/progress-and-empty-states--progress-bars.png)

![Progress](../images/controls/progress-and-empty-states--progress-indicators.png)

## Skeleton

Placeholders for content that is still loading, after SwiftUI's `redacted(reason: .placeholder)`. While `loading` is true, each line of text and each image or icon of its content shows as a rounded gray fill in its place, and the rest, such as the rows, cards and separators, stays as it is. An app fills the content with stand-in data while it loads and with the real data after. On iOS the fills stay still, as SwiftUI's do. Compose has no placeholder of its own, so Android adds the shimmer of accompanist's placeholder, a highlight that sweeps across the fills, which `-mobile-shimmer` switches on or off. The shimmer stops under reduced motion and whenever the skeleton is hidden, out of the scene or loaded.

```java
var skeleton = new Skeleton(rows);
skeleton.setLoading(true);
load().thenRun(() -> Platform.runLater(() -> skeleton.setLoading(false)));
```

![Skeleton](../images/controls/progress-and-empty-states--skeletons.png)

## Tag

A short status label in a tinted box, e.g. a temperature warning in a row. `Tag.Kind` is `OK`, `WARNING`, `ERROR` or `MUTED`. It looks the same on both platforms, in the medium weight of each one's text font.

```java
row.setTrailing(new Tag(Tag.Kind.ERROR, "ERR"));
```

![Tag](../images/controls/lists--rows-with-tags.png)

## EmptyState

A centered icon, title and line of explanation for a screen with nothing to show yet, the same on both platforms.

```java
var empty = new EmptyState(Icons.REFRESH, "No devices", "Pull down to search again.");
```

![EmptyState](../images/controls/progress-and-empty-states--empty-states.png)

## Tooltips

A plain `Tooltip`. JavaFX shows tooltips only on a hover, so the theme adds the touch trigger below a `MobileRoot`: a long press shows Material 3's plain tooltip in inverse colors above the node until 1.5 s after the finger lifts, and a button under the finger does not fire. UIKit has no tooltips on an iPhone, so iOS gets the same one with its own corners and type. A long press that opens a `ContextMenu`, edits a text field or runs a `Gestures` long press shows no tooltip.

![Tooltips](../images/controls/dialogs-and-snackbars--tooltips-and-tips.png)

It is drawn in the scene on the root's tooltip layer, inside the root, and `back()` hides it. The `Tooltip` then hears `onShowing`, `onShown`, `onHiding` and `onHidden` as from its window, and its `isShowing()` stays false. `-mobile-tooltips` of the root is true by default, and with `.mobile-root { -mobile-tooltips: false; }` in a stylesheet a long press below that root shows none. A pointer's hover on the desktop shows the tooltip as before in either case.

A `RichTooltip` adds a title and an optional action to the text, in a card at its node: Compose's RichTooltip on Android and TipKit's popover tip on iOS. It is set as any tooltip, so a long press shows it, or `showInScene(node)` shows it from code. It stays until a tap outside or on its node, its action, Escape or `hideInScene()`. `setCaretVisible(true)` adds Compose's caret at the node, and iOS always has its arrow.

A `Tip` shows such a card the way TipKit does. `show(node)` shows it only while it is not invalidated, `displayEnabled` is set and it showed fewer times than `maxDisplayCount`, and its action invalidates it for good. `MobileFx.persistTips()` of `mobilefx-host` keeps the count and the invalidation across starts, without it they last as long as the instance.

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

Android's touch ripple spreads from the touch point of a pressed button, toggle button, list row or tab of a `TabPane`, and from the middle on a key. It comes with the Android theme's skins and needs no app code. With the animations off it is a plain press layer. On iOS a press shows as a highlight instead.
