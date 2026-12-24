# Feedback

Feedback tells users what the app is doing. This includes progress, placeholders for content that is loading or missing, status tags, tooltips, and the touch ripple.

Each picture shows iOS and Android, light and dark.

## Progress

_ProgressBar_ and _ProgressIndicator_ are the JavaFX controls that show how far a task is, or that it is still running. They get the look of the platform:

| | iOS | Android |
|---|---|---|
| `ProgressBar` | `CupertinoProgressBarSkin`, similar to UIProgressView | `MaterialProgressBarSkin`, the linear indicator of Material 3 |
| `ProgressIndicator` | `CupertinoProgressIndicatorSkin`, the eight spokes of UIActivityIndicatorView | `MaterialProgressIndicatorSkin`, the circular indicator of Material 3 |

![Progress](../images/controls/progress-and-empty-states--progress-bars.png)

![Progress](../images/controls/progress-and-empty-states--progress-indicators.png)

UIKit has no indeterminate bar and no indicator for a known progress. On iOS an indeterminate bar therefore slides a third of the track across, and an indicator with a known progress is a ring that fills clockwise.

On Android the indeterminate indicators use the timing of Compose, or the timing of Material Components if the motion scheme is `MobileTheme.AndroidMotion.VIEWS`. Indeterminate indicators keep running under reduced motion, which is the same as on both systems.

## Skeleton

_Skeleton_ shows placeholders for content that is still loading. While `loading` is true, each line of text and each image or icon in the content shows as a rounded gray shape. Everything else, such as rows, cards, and separators, stays as it is.

The app fills the content with stand-in data while it loads, and with the real data afterwards:

```java
var skeleton = new Skeleton(rows);
skeleton.setLoading(true);
load().thenRun(() -> Platform.runLater(() -> skeleton.setLoading(false)));
```

![Skeleton](../images/controls/progress-and-empty-states--skeletons.png)

On Android a highlight (shimmer) sweeps across the placeholders. On iOS the placeholders don't move. The CSS property `-mobile-shimmer` turns the shimmer on or off. The shimmer stops under reduced motion, and whenever the skeleton is hidden, not in a scene, or done loading.

The skeleton is modeled on redacted(reason: .placeholder) in SwiftUI. Compose has no placeholders, so the shimmer is based on the placeholder of the accompanist library.

## Tag

_Tag_ is a short status label in a tinted box, for example for a temperature warning in a row. The `Tag.Kind` is `OK`, `WARNING`, `ERROR`, or `MUTED`:

```java
row.setTrailing(new Tag(Tag.Kind.ERROR, "ERR"));
```

![Tag](../images/controls/lists--rows-with-tags.png)

Tags look the same on both platforms, except that the text uses the font of the platform in the medium weight.

## EmptyState

_EmptyState_ is a placeholder for a screen that has nothing to show yet, such as an empty list. It shows a centered icon, a title, and a short explanation, and looks the same on both platforms:

```java
var empty = new EmptyState(Icons.REFRESH, "No devices", "Pull down to search again.");
```

![EmptyState](../images/controls/progress-and-empty-states--empty-states.png)

## Tooltips

_Tooltip_ is the JavaFX control to explain another control in a short text. By default it only shows when a pointer hovers over the node. Inside a `MobileRoot`, a long press shows the tooltip as well. The tooltip appears above the node and hides 1.5 s after the finger lifts. A button under the finger does not fire.

![Tooltips](../images/controls/dialogs-and-snackbars--tooltips-and-tips.png)

The tooltip has the inverse colors of the plain tooltip in Material 3. UIKit has no tooltips on an iPhone, so iOS shows the same tooltip with different corners and text sizes.

A long press does not show a tooltip if it already does something else, such as opening a `ContextMenu`, editing a text field, or running a `Gestures` long press. The CSS property `-mobile-tooltips` turns the tooltips for long presses off:

```css
.mobile-root { -mobile-tooltips: false; }
```

Hovering with a pointer on the desktop still shows the tooltip in this case.

The tooltip of a long press is drawn inside the scene instead of in a separate window. The `Tooltip` still calls `onShowing`, `onShown`, `onHiding`, and `onHidden`, but `isShowing()` stays false. Calling `back()` on the root hides the tooltip.

### RichTooltip

_RichTooltip_ is a card with a title, a text, and an optional action. It matches RichTooltip in Compose and the popover tip of TipKit on iOS. It can be set like any other tooltip, so a long press shows it, or it can be shown from code with `showInScene(node)`:

```java
var help = new RichTooltip("Deadman", "The robot stops when the thumb lifts.");
help.setActionText("Learn more");
help.setOnAction(event -> openHelp());
button.setTooltip(help);
```

The card stays open until the user taps outside, taps the node or the action, or presses Escape. `hideInScene()` closes it from code. On iOS the card always has an arrow that points at the node. On Android `setCaretVisible(true)` adds one.

### Tip

_Tip_ shows a hint about a feature in the same kind of card. Similar to TipKit, `show(node)` only shows the tip if all of the following are true:

- The tip was not invalidated.
- `displayEnabled` is set, which is the default.
- The tip was shown fewer times than `maxDisplayCount`. The default of 0 means that there is no limit.

The action of a tip invalidates it, so the tip never shows again:

```java
var tip = new Tip("tips.pin");
tip.setTitle("Pin actions");
tip.setText("Hold an action to pin it to the bar.");
tip.setActionText("Got it");
tip.setMaxDisplayCount(3);
tip.show(button);
```

By default the display count and the invalidation only last as long as the instance. `MobileFx.persistTips()` in `mobilefx-host` keeps them across app starts. It has to be called before the app creates the first tip.

## Ripple

The ripple shows that a touch reached a control. On Android it spreads from the touch point of a pressed button, toggle button, list row, or `TabPane` tab. When a key presses the control, the ripple starts from the center. The ripple is part of the skins of the Android theme, so it does not need any app code.

With animations off, a press only shows a plain highlight. On iOS a press shows a highlight instead of a ripple.
