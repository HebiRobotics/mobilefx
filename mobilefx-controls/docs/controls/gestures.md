# Gestures

_Gestures_ adds taps, long presses, swipes, pans, and pinches to any node. _Drag_ is for controls that follow a finger from the press on, such as a slider.

Each gesture behaves like the native one:

| Gesture | UIKit | Compose |
|---|---|---|
| `onTap` | UITapGestureRecognizer | onTap of detectTapGestures |
| `onDoubleTap` | UITapGestureRecognizer with numberOfTapsRequired 2 | onDoubleTap of detectTapGestures |
| `onLongPress` | UILongPressGestureRecognizer | onLongPress of detectTapGestures |
| `onSwipe` | UISwipeGestureRecognizer | none, so Android uses the UIKit behavior |
| `onPan` | UIPanGestureRecognizer | detectDragGestures |
| `onPinch` | UIPinchGestureRecognizer | detectTransformGestures |

`Gestures` works on mouse events, which JavaFX also creates from touches. The same code therefore runs on the phones, on the desktop, and in tests. A pinch comes from the touches, or from the zoom of a trackpad.

## Target or area

There are two ways to add gestures to a node:

- `Gestures.install(node)` is for nodes that work like a button, such as a card. It also adds the style class `tappable`, which the themes use for the pressed state of a card.
- `Gestures.installUnstyled(node)` does not add the style class. It is for plain areas, for example the page between its buttons.

Both return an object for adding the handlers:

```java
Gestures.install(card).onTap(() -> shell.push(new ArmPage()));
Gestures.installUnstyled(page).onDoubleTap(at -> zoomTo(at));
```

The node has the pseudo-class `:active` while a finger is down. Targets can be nested, and only the innermost one gets the press. For example, pressing a light bulb button in a row highlights the button, but not the row.

Another gesture can take over the touch, for example a scroll or the swipe back from the edge. The pressed node then gets the event `Gestures.CANCELED`, and the press ends without the fade of a release. Any later drags and the release don't act on the node anymore.

## Tap and double tap

`onTap` runs when the finger lifts on the node. It does not run if the finger moved past the touch slop, if it lifted outside of the node, or if `onLongPress` already ran.

`onDoubleTap` runs for two taps in a row and gets the point of the second tap in the coordinates of the node. The second tap has to lift within `DOUBLE_TAP` of the first one and within 100 px of it, which is the double-tap slop of Android.

A node can have both handlers. A single tap then has to wait for `DOUBLE_TAP` in case a second tap follows, so `onTap` runs with a delay:

![Double tap](../images/gestures/double-tap.svg)

```java
Gestures.installUnstyled(photo)
        .onTap(this::toggleBars)
        .onDoubleTap(at -> zoomAround(at.getX(), at.getY()));
```

## Long press

`onLongPress` runs once the finger has held still for `LONG_PRESS`. It gets the point of the press in the coordinates of the node. On Android it also plays the haptic feedback of a long click.

The press ends at that moment, so the finger can't trigger a tap, a pan, or a swipe afterwards. The tooltip of the node does not show either.

![Long press](../images/gestures/long-press.svg)

The code below opens a menu at the point of the long press:

```java
Gestures.install(card).onLongPress(at -> {
    var p = card.localToScene(at);
    Menus.show(menu, card, p.getX(), p.getY());
});
```

## Swipe

`onSwipe` runs when the finger lifts, and gets the direction as `Swipe.LEFT`, `RIGHT`, `UP`, or `DOWN`. The finger has to move at least 48 px from the press, and more than twice as far in one direction as in the other. A diagonal movement is not a swipe.

![Swipe](../images/gestures/swipe.svg)

For example, a chart can show the next day after a swipe to the left:

```java
Gestures.installUnstyled(chart).onSwipe(swipe -> {
    if (swipe == Gestures.SwipeDirection.LEFT) showNextDay();
});
```

In a scroll pane or a list, a drag in the scroll direction scrolls the content. A drag across the scroll direction is still a swipe.

## Pan

`onPan` follows the drag of one finger step by step. It starts once the finger moves past `TOUCH_SLOP`. A finger that stays within the slop can still tap, double tap, or long press.

![Tap or pan](../images/gestures/tap-vs-pan.svg)

Each `Pan` has the position of the finger in the coordinates of the node, and the distance since the last step. The code below moves a plot with the finger:

```java
Gestures.installUnstyled(plot).onPan(pan -> {
    plot.scrollBy(-pan.getDeltaX(), -pan.getDeltaY());
    if (pan.isEnd()) plot.snap();
});
```

The distance of the first step counts from the press, so no motion gets lost. The last step comes when the finger lifts. There is no pan after a long press has run.

### Second finger

A second finger on the node either starts a pinch or is ignored:

- With `onPinch`: a second finger ends the pan with a last step, and the fingers continue as a pinch. The pan can only start again with the next press.
- Without `onPinch`: the pan continues with the first finger, the same as in Compose. The second finger does not count as a tap or a long press.

### Pan in a list

Inside a `ScrollPane` or a `ListView`, all drags that start on a node with a pan belong to the node, and the list does not scroll. The same applies inside a `Pager`, `Carousel`, or `SwipeRow`, which only move for drags that start outside of the node.

![Pan in a list](../images/gestures/pan-in-scroller.svg)

A press during a fling stops the fling, and the list follows that finger, the same as in UIKit and Compose. This press is not a tap or a pan.

A pager or carousel inside another one is a special case. The inner one passes the drag to the outer one if it can't move any further, for example on the last page.

### Edge swipe on iOS

On iOS the swipe back of the shell has priority over a pan. This applies to drags on a pushed page that start within 20 px of the left edge and move more to the right than up or down. The page then follows the finger, and the press of the pan gets canceled. A drag up or down from the edge is still a pan.

![Edge swipe](../images/gestures/edge-swipe.svg)

On Android the back gesture of the system uses the edge, so the shell has no swipe there.

## Pinch

`onPinch` follows two or more fingers on the node. Each `Pinch` has three values:

- the center of the fingers in the coordinates of the node
- how far the center moved since the last step
- the zoom factor since the last step, which is above 1 when the fingers move apart and below 1 when they move together

![Pinch](../images/gestures/pinch.svg)

The code below zooms a photo:

```java
Gestures.installUnstyled(photo).onPinch(pinch -> {
    scale *= pinch.getZoomFactor();
    photo.setScaleX(scale);
    photo.setScaleY(scale);
});
```

The first step has no movement and a factor of 1. The last step comes once fewer than two fingers are down.

On the desktop, a pinch on a trackpad creates the same steps. The zoom events of the trackpad do not reach the parents of the node.

A node that only has a pinch does not react to a press, so the drags of a node below it still work.

## Drag

_Drag_ is for controls that follow the finger immediately, without a touch slop, such as a slider, a joystick, or a dial. `Drag.install` adds it to a node. Each control follows one specific finger, so two thumbs can use two controls at the same time. In contrast, `Gestures` only reacts to the first finger.

The swipe back from the edge does not interfere with such a control. However, a surrounding list would still scroll, so the control also needs to call `Scrolling.claimDrags`:

```java
Drag.install(knob, new Drag.DragListener() {
    public void onPressed(Point2D local) { setValue(computeValueAt(local)); }
    public void onDragged(Point2D local) { setValue(computeValueAt(local)); }
    public void onReleased() { commit(); }
});
Scrolling.claimDrags(knob);
```

Use `onPan` for content that moves with the finger and still needs taps and long presses, such as a plot or a map. Use `Drag` if the press itself already sets a value.

## Constants

| Constant | Value | |
|---|---|---|
| `Gestures.TOUCH_SLOP` | 8 px | How far a finger has to move before a touch becomes a drag. This matches touchSlop in Compose and the 8 dp of Android. |
| `Gestures.DOUBLE_TAP` | 300 ms | The longest time between the two taps of a double tap |
| `Gestures.LONG_PRESS` | 450 ms | How long a finger has to hold still for a long press |

`DOUBLE_TAP` and `LONG_PRESS` are JavaFX `Duration` objects.
