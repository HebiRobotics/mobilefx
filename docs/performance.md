# Drawing performance

A phone redraws a scrolling page every frame, at up to 120 frames a second. JavaFX's renderer, Prism, has a fast path for most of what a page draws. It includes color fills and strokes on rectangles with one corner radius, text from its glyph cache, and images. A few things leave that path and cost extra work on every frame in which they are drawn, for example a path built and rasterized on the CPU, an offscreen pass, or a mask upload. One such node is cheap, but a list of them inside a scrolling page makes the page stutter. On Android the scroll pane's viewport is cached and rebuilt every frame while it moves, and on iOS the viewport is drawn directly. So on both phones, every node on a moving page is drawn every frame.

The library's own styles follow the list below, and an app's own CSS and controls should too. The few exceptions are native looks that only show in a certain state. On iOS a disabled switch, slider, or joystick fades as a whole, just like UIKit's do. A held half of an iOS stepper is rounded on one side, an open iOS menu is clipped to its rounded card, and so is a page in a sheet in the middle of an iPad's window. A bottom sheet clips its content along its round corners. On an iPhone a page in a sheet is only clipped while its top app bar is hidden or transparent, or while pages slide. Apart from these, disabled and pressed controls use their own colors rather than an opacity.

The sampler's `SlowPathsTest` walks every sampler page on iOS and Android. It also covers the pressed, selected, focused, and disabled states and the dialogs, sheets, and menus opened by the pages. The test fails when a node takes one of these paths and is not in its list of accepted nodes, so a style change that adds a slow path shows up in the build.

An app's own test can do the same on its scene with `SlowPaths.assertNone(root)` from `us.hebi.mobilefx.testing`. Called after CSS and layout, it fails and lists each node and rule it finds. `SlowPaths.find` lists them instead of failing. On a phone, `SlowPathOutlines.install(root)` outlines them on the screen once its `showingProperty()` is set, for example from a switch in the developer settings. The outlines are redrawn after a tap and when a new page or overlay stops moving. They cost nothing while the app is at rest.

## What to avoid

| Avoid | Why | Do instead |
|---|---|---|
| A fill or border whose corners have different radii, such as `16 16 0 0` | the fill becomes a path rasterized on the CPU with a mask upload, every frame | one radius everywhere, or corners that never show: one card behind several rows, a slider track end under the thumb. An opaque color fill whose two top and two bottom corners, or two left and two right ones, each share a radius is drawn directly on the phones |
| A border with different widths, colors or styles per side together with rounded corners | each side is stroked as a path | a uniform border and radius. Use per-side lines only with square corners |
| Dashed or dotted strokes | stroked on the CPU every frame | solid strokes |
| `-fx-shape` regions with a border, or with a fill other than a color | only a color fill is cached as an image, and only under a uniform scale | a color fill without a border, an icon node, or `setCache(true)` on the shaped node |
| Shape nodes larger than 512 device px a side (about 170 pt at 3x): SVGPath, Path, Polygon, Line, Arc, curves | rasterized with a mask every frame. Smaller ones keep their mask while their shape and scale stay the same | `-fx-shape` regions or the library's icons, shorter pieces, or `setCache(true)` on a group of them that stays still, as the slider does with its tick marks |
| Clips that are not plain rectangles, such as a rounded Rectangle or a Circle | an offscreen pass plus a mask per frame | an `ImagePattern` fill with one radius for images, rounded corners on the content's own background |
| A plain rectangle clip under a mirrored transform, such as `scaleY -1`, or under a rotation that is not a multiple of 90 degrees | the same offscreen pass as a rounded clip. A minimap of 2,500 clipped labels under `scaleY -1` cost 13 ms a frame on the desktop | flip the content inside the clip instead of clipping flipped content, or drop the clip |
| Effects such as DropShadow or GaussianBlur on a node that redraws | an offscreen pass per frame | `setCache(true)` on the node that carries the effect, and no cached children under an uncached effect |
| Opacity below 1 on any region, also one without children, on a group of several nodes or on a filled and stroked shape, or a blend mode other than the default | the node is drawn offscreen and blended | the alpha in the colors, such as a text fill or a background color. Opacity on an image or a shape with only a fill is free |
| Gradients with more than 12 stops | a texture paint instead of the shader | at most 12 stops |
| Text larger than 200 device px | drawn as glyph paths every frame instead of from the glyph cache | keep text below 66 pt on a 3x iPhone and 72 sp on a 2.75x Android phone. The launcher raises Prism's limit from 80 to 200 unless the app sets `prism.fontSizeLimit` itself |
| Animations that keep running at rest | a pulse and a draw every frame, on Android also a rebuild of the viewport cache, even when the node is off-screen | stop an animation when it has done its job |
| `setCache(true)` on a node whose content or transform changes every frame | the cache is rebuilt on top of the normal draw | cache only what stays still |

These are not a problem: transparent fills, any number of color fills, background insets of any size and per side, uniform radii of any size, and per-side borders with square corners.

Transparent fills cost nothing on the phones. Prism paints a fully transparent color fill like any other fill, but in native images `jfx-static-feature` replaces its fill loop and skips such fills. So `transparent` is the way to write a background that shows what is behind it. Only desktop and JVM runs still paint transparent fills. Using `null` instead only makes a difference for a region with `pickOnBounds` set to false. Such a region takes taps where its fills are, including transparent ones, and takes no taps where it has no fill. By default a region picks on its bounds, whether it has a fill or not.

## Layout

A node moved or resized twice in one layout pass asks for another layout. The next pulse does the same again, so the page keeps rendering forever while it looks still. Place each child once in `layoutChildren`, and do not change any state from inside it that feeds back into the layout. New nodes and styles belong in event handlers and animations rather than in the layout, and a forced `applyCss()` costs an extra CSS pass.

## Allocation

The phone images use the Serial garbage collector, and a young collection stops the UI and render threads. When a collection happens in the middle of a scroll or a transition, that frame takes 30 to 60 ms, which is a visible hitch. The more a page allocates, the sooner the collections come. The sampler grows the heap by up to 3.5 MB a second while scrolling, but by about 7 MB a second while pushing pages. Most of that comes from opening a page, which builds and styles it in the tap handler. Keep code that runs every frame, such as listeners, animations, and `layoutChildren`, free of allocation.

## Opening a page

A page is built and styled in the handler of the tap that opens it, before its first frame. On the phones, this took 30 to 40 ms for the sampler's sliders page and 66 to 113 ms for its pickers page, on every open. It also allocated 13 to 19 MB, which is enough to cause a collection on every open of the heavier page.

- Build a page once and show it again. A _Page_ pushed by the _Shell_ a second time is not built again, so keep the page in a field instead of creating a new one on each tap.
- Build what is not visible at first only when it is needed. For example, build the content of a sheet when it shows, the pages of a pager as they come up, and the detail of a row when it is tapped.
- A long list belongs in a `ListView`. It creates only the visible cells and reuses them. Rows in a `VBox` are all built and styled when the page opens, including the hundreds below the screen. For a few dozen rows, a `VBox` of `ListItem`s in `ListGroup`s is fine and simpler.
- Do slow work such as reading files, network access, and decoding off the FX thread, and come back with `Platform.runLater`. The tap handler should only build nodes.

## Images

- Load a large picture at about the size it is shown at, with `new Image(url, width, height, true, true)`. The last argument loads it in the background. A camera picture has 12 megapixels or more, and a page with twelve of them at full size spends a second or more on the FX thread of a phone and holds hundreds of megabytes.
- `ImageRegion` shows a picture with rounded corners on the fast path. It scales a larger picture down once to the pixels it fills, and it keeps that copy. So do not animate the size of an `ImageRegion` with a large source, because every new size makes a new copy.
- A round or rounded picture is an `ImageRegion` or an `Avatar`, not an `ImageView` with a clip. A clip that is not a plain rectangle costs an offscreen pass per frame.
- The phones decode PNG, JPEG, GIF, and BMP. There is no cache, so a cache in memory or in `MobilePlatform.getCacheDirectory()` is up to the app.

## At rest

A page that nobody touches should cost nothing, which also keeps the phone cool and its battery full.

- With the frame counter on, a still page shows 0. Any other number means that something keeps asking for frames. Examples are an animation that never stops, a `Timeline` with an indefinite cycle count, an `AnimationTimer`, or a node moved twice in one layout.
- An indeterminate progress indicator or a shimmer should run only while there is something to wait for, and be removed or stopped afterward.
- On Android this matters even more. A change anywhere inside a scroll pane rebuilds the cached picture of its whole viewport each frame, even when the node that changes is scrolled off the screen.
- Listeners registered by an app on a page for the page's whole life keep running while the page is covered by another one. Listen only while the page shows (`Page.onShow` and `onHide`).

## Memory

The image has a heap like the JVM's, and `-Xmx` works as on the desktop. A host passes it as a start parameter before the start, with `MobileHost.addStartParam("-Xmx256m")` on Android and `mobile_platform_add_start_param("-Xmx256m")` on iOS. Without one, the image uses its default share of the phone's memory. The numbers above (megabytes per second while scrolling, a collection every 10 to 30 s) are from the sampler, and they scale with what a page allocates per frame. So when a scroll hitches at regular intervals, the first thing to look at is what the page's listeners allocate.

## Building for a measurement

Measure an image built at the default optimization level (`-O2`). `-Dnative.optimization=b` builds much faster and is the right choice while trying things on a phone, but its frame times are meaningless. `-Dnative.optimization=s` optimizes for size instead, and the app sizes in the [README](../README.md#building-native-apps) were measured that way. Measure on a real phone, because a simulator draws with the Mac's GPU, and the desktop JVM keeps slow paths that the phone images avoid.

## A checklist for a new screen

1. Run `SlowPaths.assertNone(root)` on it in a test, in both themes and in dark mode.
2. Open it on a phone with the frame counter on. The counter should show 0 when the screen is still, and the display's rate while it scrolls.
3. If the screen has a long list, scroll it fast and watch for a hitch at regular intervals (allocation) or all the time (a slow path or too many nodes).
4. Open and close it ten times. If opening is slow, build less in the tap.
5. Set the system's text size to its largest and look again, since larger text makes rows taller and pages longer.

## Measuring

`SlowPathsTest` counts slow paths on the JVM, but it does not measure frame rates. It counts them the way the phones draw, because the desktop JVM still has some slow paths that the phone images avoid.

Frame rates have to be measured on a phone with the frame counter while a page scrolls. The sampler has a switch for the counter in the developer settings. Other apps can turn it on with the start parameter `-Dmobilefx.frameCounter=true` or with `MobileFx.frameCounterVisibleProperty()`.

A still page should show 0 fps. A 120 Hz screen cannot show a gain on a page that already reaches 118 to 120 frames per second, so compare on a slower page.
