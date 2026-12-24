# Gestures

Taps, long presses, swipes, pans, and pinches on any node, and `Drag` for controls that follow a finger from the press on.

`Gestures` works on mouse events. On the phones JavaFX synthesizes them from touch, and on the desktop the harness robot produces them, so both run the same code. A pinch comes from the touches and from the zoom of a trackpad. While a finger is down, the node has the pseudo class `:active`.

## Target or area

There are two ways to add gestures to a node:

- `Gestures.install(node)` is for nodes that work like a button, such as a card. It also adds the style class `tappable`, which the themes use for the pressed state of a card.
- `Gestures.installUnstyled(node)` does not add the style class. It is for plain areas, for example the page between its buttons.

Both return an object for adding the handlers:

```java
Gestures.install(card).onTap(() -> shell.push(new ArmPage()));
Gestures.installUnstyled(page).onDoubleTap(at -> zoomTo(at));
```

When another gesture takes over the touch, for example a scroll or the swipe back from the edge, the pressed node gets the event `Gestures.CANCELED`. The press ends without the fade of a release, and later drags and the release no longer act on the node.

## Tap and double tap

`onTap` runs when the finger lifts on the node without having moved past the touch slop and without a long press, as UITapGestureRecognizer and the onTap of Compose's detectTapGestures do. A lift outside the node is not a tap.

`onDoubleTap` runs for two taps in a row, as UITapGestureRecognizer with numberOfTapsRequired 2 and the onDoubleTap of detectTapGestures do. It gets the point of the second tap in the node's coordinates. The second tap has to lift within `DOUBLE_TAP` of the first and within 100 px of it, which is Android's double-tap slop. On a node with a double tap, a single tap waits for `DOUBLE_TAP` in case a second one follows, and `onTap` runs only after that.

![Double tap](../images/gestures/double-tap.svg)

```java
Gestures.installUnstyled(photo)
        .onTap(this::toggleBars)
        .onDoubleTap(at -> zoomAround(at.getX(), at.getY()));
```

## Long press

`onLongPress` runs once the finger has held still for `LONG_PRESS`, as UILongPressGestureRecognizer and the onLongPress of detectTapGestures do. It gets the point of the press in the node's coordinates. The press ends at that moment, and on Android it plays the haptic of a long click on a View. When the finger lifts afterwards, that is not a tap, and a move after it is neither a pan nor a swipe. A long press does not show the node's tooltip.

![Long press](../images/gestures/long-press.svg)

A menu opened by a long press shows at that point in the scene:

```java
Gestures.install(card).onLongPress(at -> {
    var p = card.localToScene(at);
    Menus.show(menu, card, p.getX(), p.getY());
});
```

## Swipe

`onSwipe` runs at the release with `Swipe.LEFT`, `RIGHT`, `UP`, or `DOWN`, as UISwipeGestureRecognizer does. The finger has to leave the touch slop, move at least 48 px from the press, and move more than twice as far in one direction as in the other. A slanted path is not a swipe. Compose has no swipe detector, so Android uses the UIKit behavior. In a scroller, a drag along its axis scrolls instead, and a swipe across the axis is still a swipe.

![Swipe](../images/gestures/swipe.svg)

```java
Gestures.installUnstyled(chart).onSwipe(swipe -> {
    if (swipe == Gestures.SwipeDirection.LEFT) showNextDay();
});
```

## Pan

`onPan` follows a one-finger drag step by step, as UIPanGestureRecognizer and Compose's detectDragGestures do. It starts once the finger moves past `TOUCH_SLOP`, so a finger that stays within it is still a tap, a double tap, or a long press. Each `Pan` has the position of the finger in the node's coordinates and how far it moved since the last step. The delta of the start step counts from the press, like the translation in UIKit, so no motion is lost. The end step comes when the finger lifts.

![Tap or pan](../images/gestures/tap-vs-pan.svg)

```java
Gestures.installUnstyled(plot).onPan(pan -> {
    plot.scrollBy(-pan.getDeltaX(), -pan.getDeltaY());
    if (pan.isEnd()) plot.snap();
});
```

After a long press fired, that press gives no pan. On a node with `onPinch`, a second finger ends the pan with its end step. The fingers continue as a pinch, and the pan starts again only at the next press. On a node without `onPinch`, the second finger is neither a tap nor a long press. The pan continues with the first finger, as in Compose's detectDragGestures.

Inside a `ScrollPane` or a `ListView`, a pan keeps the drags that start on it in both directions, and the list does not scroll under it. A `Pager`, `Carousel`, or `SwipeRow` also ignores the drags of a pan, as Compose's HorizontalPager does, and moves only for drags that start outside it. A pager or carousel inside another one passes the drag to the outer one at its last page, or at its first page when dragged back, as Compose's nested scrolling does. A press during a fling stops the fling, and the list follows that finger, as in UIKit and Compose. That press is neither a tap nor a pan, and the next one can be.

![Pan in a list](../images/gestures/pan-in-scroller.svg)

On iOS, the shell's swipe back from the left edge of a pushed page has priority over a pan. A drag that starts within 20 px of the edge and moves more to the right than up or down drags the page back, and the pan gets its press canceled. A drag up or down from there stays a pan. On Android the edge is used by the system's back gesture, so the shell has no swipe of its own there.

![Edge swipe](../images/gestures/edge-swipe.svg)

## Pinch

`onPinch` follows two or more fingers on the node, as UIPinchGestureRecognizer and Compose's detectTransformGestures do. Each `Pinch` has the center of the fingers in the node's coordinates, how far the center moved since the last step, and the zoom factor since the last step. The zoom factor is the spread of the fingers around the center divided by the spread at the step before. It is above 1 when the fingers move apart and below 1 when they move together. The start step has no movement and a factor of 1. The end step comes once fewer than two fingers are down. A pinch on a trackpad on the desktop gives the same steps, and its zoom events do not reach the parents.

![Pinch](../images/gestures/pinch.svg)

```java
Gestures.installUnstyled(photo).onPinch(pinch -> {
    scale *= pinch.getZoomFactor();
    photo.setScaleX(scale);
    photo.setScaleY(scale);
});
```

A node that only has a pinch does not take the press, so the drags of a node under it still work.

## Drag

`Drag.install` is for controls that follow a finger from the press on, without a touch slop, such as a slider, a joystick, or a dial. It tracks its finger by the touch point, so two thumbs can use two controls at once. `Gestures` only sees the first finger. The swipe back from the edge does not interfere with such a control. To keep a scroller around it from scrolling, the control also calls `Scrolling.claimDrags`, as the joystick does.

```java
Drag.install(knob, new Drag.DragListener() {
    public void onPressed(Point2D local) { setValue(computeValueAt(local)); }
    public void onDragged(Point2D local) { setValue(computeValueAt(local)); }
    public void onReleased() { commit(); }
});
Scrolling.claimDrags(knob);
```

Use `onPan` for content that moves with the finger and should still get taps and long presses, such as a plot or a map. Use `Drag` when the press itself already sets a value.

## Constants

| Constant | Value | |
|---|---|---|
| `Gestures.TOUCH_SLOP` | 8 px | How far a finger moves before a touch is a drag, the same as Compose's touchSlop and Android's 8 dp |
| `Gestures.DOUBLE_TAP` | 300 ms | The longest gap between the taps of a double tap |
| `Gestures.LONG_PRESS` | 450 ms | How long a touch holds before it is a long press |

`DOUBLE_TAP` and `LONG_PRESS` are JavaFX `Duration`s.
