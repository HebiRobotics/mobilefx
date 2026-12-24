# Drawing performance

A phone redraws a scrolling page on every frame, at up to 120 frames per second, so slow drawing operations quickly add up. The sections below describe how to find them and what to use instead.

Prism, the renderer of JavaFX, has a fast path for most of what a page draws:

- color fills and strokes on rectangles with one corner radius
- text from the glyph cache
- images

A few things leave the fast path and cost extra work on every frame, for example a path that is rasterized on the CPU, an offscreen pass, or a mask upload. A single such node is cheap, but a list of them inside a scrolling page makes the page stutter.

Every node on a moving page is drawn on every frame. On Android the viewport of a scroll pane is cached, but the cache is rebuilt on every frame while the viewport moves. On iOS the viewport is drawn directly.

## Finding slow paths

Tests can check a scene with `SlowPaths.assertNone(root)` from `us.hebi.mobilefx.testing`. Called after CSS and layout, it fails and lists each node and rule it finds. `SlowPaths.find` returns the list instead of failing.

On a phone, `SlowPathOutlines.install(root)` can outline the slow nodes on the screen. The outlines show once `showingProperty()` is set, for example from a switch in the developer settings. They are redrawn after a tap and when a new page or overlay stops moving, and they cost nothing while the app is at rest.

The sampler runs the same check in `SlowPathsTest`. The test covers every page on iOS and Android, the pressed, selected, focused, and disabled states, and the dialogs, sheets, and menus that the pages open. It fails when a node takes a slow path and is not in the list of accepted nodes, so a style change that adds a slow path shows up in the build.

## What to avoid

The styles of the library follow this list, and the CSS and the controls of an app should follow it too:

| Avoid | Why | Do instead |
|---|---|---|
| A fill or border whose corners have different radii, such as `16 16 0 0` | the fill becomes a path that is rasterized on the CPU and uploaded as a mask on every frame | one radius everywhere, or corners that never show, such as one card behind several rows or the end of a slider track under the thumb. The phones draw an opaque color fill directly if the two top and the two bottom corners, or the two left and the two right corners, each share a radius |
| A border with different widths, colors, or styles per side together with rounded corners | each side is stroked as a path | a uniform border and radius. Use per-side lines only with square corners |
| Dashed or dotted strokes | stroked on the CPU on every frame | solid strokes |
| `-fx-shape` regions with a border, or with a fill other than a color | only a color fill is cached as an image, and only under a uniform scale | a color fill without a border, an icon node, or `setCache(true)` on the shaped node |
| Shape nodes larger than 512 device px a side (about 170 pt at 3x): SVGPath, Path, Polygon, Line, Arc, and curves | rasterized with a mask on every frame. Smaller ones keep the mask while the shape and the scale stay the same | `-fx-shape` regions or the icons of the library, shorter pieces, or `setCache(true)` on a group of shapes that stays still, as the slider does with the tick marks |
| Clips that are not plain rectangles, such as a rounded Rectangle or a Circle | an offscreen pass and a mask per frame | an `ImagePattern` fill with one radius for images, or rounded corners on the background of the content |
| A plain rectangle clip under a mirrored transform, such as `scaleY -1`, or under a rotation that is not a multiple of 90 degrees | the same offscreen pass as a rounded clip. A minimap of 2,500 clipped labels under `scaleY -1` cost 13 ms per frame on the desktop | flip the content inside the clip instead of clipping flipped content, or drop the clip |
| Effects such as DropShadow or GaussianBlur on a node that redraws | an offscreen pass per frame | `setCache(true)` on the node with the effect, and no cached children under an uncached effect |
| Opacity below 1 on any region (also without children), on a group of several nodes, or on a shape with a fill and a stroke. Also blend modes other than the default | the node is drawn offscreen and blended | the alpha in the colors, such as a text fill or a background color. Opacity on an image or on a shape with only a fill is free |
| Gradients with more than 12 stops | a texture paint instead of the shader | at most 12 stops |
| Text larger than 200 device px | drawn as glyph paths on every frame instead of from the glyph cache | text below 66 pt on a 3x iPhone and 72 sp on a 2.75x Android phone. The launcher raises the limit of Prism from 80 to 200 unless the app sets `prism.fontSizeLimit` |
| Animations that keep running at rest | a pulse and a draw on every frame, even if the node is off-screen. On Android also a rebuild of the viewport cache | stop an animation when it has done its job |
| `setCache(true)` on a node whose content or transform changes on every frame | the cache is rebuilt on top of the normal draw | cache only what stays still |

These are not a problem: transparent fills, any number of color fills, background insets of any size and per side, uniform radii of any size, and per-side borders with square corners.

### Exceptions in the library

A few native looks use a slow path, but only in a certain state:

- iOS: some disabled controls fade as a whole like in UIKit, such as a switch, slider, or joystick.
- iOS: the pressed half of a stepper is rounded on one side.
- iOS: an open menu is clipped to the rounded card.
- A bottom sheet clips the content to the round corners.
- A page in a sheet (`MobileRoot.showSheet`) is clipped to the round corners if the sheet is a card in the middle of the window. On an iPhone it is only clipped while the top app bar is hidden or transparent, or while pages slide.

Almost all other disabled and pressed controls use separate colors instead of an opacity.

### Transparent fills

Transparent fills cost nothing on the phones, so `transparent` is the right value for a background that shows what is behind it. Prism would paint a fully transparent fill like any other fill, but `jfx-static-feature` skips such fills in native images (the app compiled ahead of time). JVM runs on the desktop still paint them.

Using `null` instead only makes a difference for a region with `pickOnBounds` set to false. Such a region takes taps where it has a fill, including a transparent one, and takes no taps without a fill. By default a region takes taps on its whole bounds with or without a fill.

## Layout

A node that is moved or resized twice in one layout pass asks for another layout. The next pulse does the same again, so the page keeps rendering forever while it looks still. Place each child once in `layoutChildren`, and do not change any state in there that feeds back into the layout.

New nodes and styles belong in event handlers and animations rather than in the layout. A forced `applyCss()` costs an extra CSS pass.

## Allocation

The phone images use the Serial garbage collector, and a young collection stops the UI and render threads. A frame with a collection takes 30 to 60 ms, which is a visible hitch in the middle of a scroll or a transition.

The more a page allocates, the more often this happens. For example, the heap of the sampler grows by up to 3.5 MB per second while scrolling, which causes a collection every 10 to 30 s. While pushing pages it grows by about 7 MB per second, mostly because each page is built and styled in the tap handler. Code that runs on every frame should therefore not allocate, such as listeners, animations, and `layoutChildren`.

## Opening a page

A page is built and styled in the handler of the tap that opens it, before the first frame. On the phones, this took 30 to 40 ms for the sliders page of the sampler and 66 to 113 ms for the pickers page, on every open. It also allocated 13 to 19 MB, which is enough to cause a collection on every open of the heavier page.

- Build a page once and show it again. A _Page_ that is pushed to the _Shell_ a second time is not built again, so keep the page in a field instead of creating a new one on each tap.
- Build content that is not visible at first only when it is needed. Examples are the content of a sheet, the pages of a pager, and the details of a row.
- Use a `ListView` for a long list. It creates only the visible cells and reuses them. Rows in a `VBox` are all built and styled when the page opens, including the hundreds below the screen. For a few dozen rows, a `VBox` of `ListItem`s in `ListGroup`s is fine and simpler.
- Do slow work such as reading files, network access, and decoding off the FX thread, and come back with `Platform.runLater`. The tap handler should only build nodes.

## Images

- Load a large picture at about the size it is shown at, with `new Image(url, width, height, true, true)`. The last argument loads it in the background. A camera picture has 12 megapixels or more. A page with twelve of them at full size blocks the FX thread of a phone for a second or more and holds hundreds of megabytes.
- `ImageRegion` shows a picture with rounded corners on the fast path. It scales a larger picture down once to the pixels it fills and keeps that copy. Do not animate the size of an `ImageRegion` with a large source, because every new size makes a new copy.
- For a round or rounded picture, use an `ImageRegion` or an `Avatar` instead of an `ImageView` with a clip. A clip that is not a plain rectangle costs an offscreen pass per frame.
- The phones decode PNG, JPEG, GIF, and BMP. There is no built-in cache, so apps that need one have to keep the images in memory or in `MobilePlatform.getCacheDirectory()`.

## At rest

A page that nobody touches should cost nothing, which also keeps the phone cool and saves battery.

- With the frame counter on, a still page shows 0. Any other number means that something keeps asking for frames, such as an animation that never stops, a `Timeline` with an indefinite cycle count, an `AnimationTimer`, or a node that is moved twice in one layout.
- An indeterminate progress indicator or a shimmer should only run while there is something to wait for, and be removed or stopped afterward.
- On Android this matters even more. A change anywhere inside a scroll pane rebuilds the cached picture of the whole viewport on every frame, even if the changing node is scrolled off the screen.
- Listeners that an app registers for the whole life of a page keep running while another page covers it. Listen only while the page shows (`Page.onShow` and `onHide`).

## Memory

The native image has a heap like the JVM, and `-Xmx` works as on the desktop. Without `-Xmx`, the image uses a default share of the memory of the phone. A host can pass it before the start with `MobileHost.addStartParam("-Xmx256m")` on Android and `mobile_platform_add_start_param("-Xmx256m")` on iOS.

If a scroll hitches at regular intervals, first look at what the listeners of the page allocate. The numbers in [Allocation](#allocation) are from the sampler, and they grow with what a page allocates per frame.

## Building for a measurement

Measure with an image that is built at the default optimization level (`-O2`):

- `-Dnative.optimization=b` builds much faster and is the right choice for trying things on a phone, but the frame times are meaningless.
- `-Dnative.optimization=s` optimizes for size. The app sizes in the [README](../README.md#building-native-apps) were measured that way.

Always measure on a real phone. A simulator draws with the GPU of the Mac, and the desktop JVM still has slow paths that the phone images avoid.

## A checklist for a new screen

1. Run `SlowPaths.assertNone(root)` on it in a test, in both themes and in dark mode.
2. Open it on a phone with the frame counter on. The counter should show 0 when the screen is still, and the refresh rate of the display while it scrolls.
3. If the screen has a long list, scroll it fast and watch for hitches. A hitch at regular intervals points to allocation. Constant stutter points to a slow path or too many nodes.
4. Open and close it ten times. If opening is slow, build less in the tap handler.
5. Set the text size of the system to the largest value and look again, since larger text makes rows taller and pages longer.

## Measuring

`SlowPathsTest` counts slow paths on the JVM, but it does not measure frame rates. It counts them the way the phones draw, because the desktop JVM still has some slow paths that the phone images avoid.

Frame rates have to be measured on a phone with the frame counter while a page scrolls. The sampler has a switch for the counter in the developer settings. Other apps can turn it on with the start parameter `-Dmobilefx.frameCounter=true` or with `MobileFx.frameCounterVisibleProperty()`.

A still page should show 0 fps. A 120 Hz screen cannot show a gain on a page that already reaches 118 to 120 frames per second, so compare on a slower page.
