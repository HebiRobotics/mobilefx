# Drawing performance

A phone draws a scrolled page every frame, at up to 120 frames a second. JavaFX's renderer, Prism, has a fast path for most of what a page draws: color fills and strokes on rectangles with one corner radius, text from its glyph cache, and images. A few things leave that path and cost work on every frame they are drawn, such as a path built and rasterized on the CPU, an offscreen pass or a mask upload. One such node is cheap; a list of them inside a scrolling page makes the page stutter. On Android the scroll pane's viewport is cached and rebuilt every frame while it moves, and on iOS the viewport is drawn directly, so on both phones every node on a moving page is drawn every frame.

The library's own styles keep to the list below, and an app's own CSS and controls should too. The sampler's `SlowPathsTest` walks every sampler page on iOS and Android and fails when a node takes one of these paths and is not in its accepted list, so a style change that adds one shows up in the build.

## What to avoid

| Avoid | Why | Do instead |
|---|---|---|
| A fill or border whose corners have different radii, such as `16 16 0 0` | the fill becomes a path rasterized on the CPU with a mask upload, every frame | one radius everywhere, or corners that never show: one card behind several rows, a slider track end under the thumb |
| A border with different widths, colors or styles per side together with rounded corners | each side is stroked as a path | a uniform border and radius; per-side lines only with square corners |
| Dashed or dotted strokes | stroked on the CPU every frame | solid strokes |
| `-fx-shape` regions with a border, or with a fill that is not a color | only a color fill is cached as an image, and only under a uniform scale | a color fill without a border, an icon node, or `setCache(true)` on the shaped node |
| Shape nodes: SVGPath, Path, Polygon, Arc, curves | rasterized with a mask every frame unless cached | `-fx-shape` regions or the library's icons |
| Clips that are not plain rectangles, such as a rounded Rectangle or a Circle | an offscreen pass plus a mask per frame | an `ImagePattern` fill with one radius for images, rounded corners on the content's own background |
| Effects such as DropShadow or GaussianBlur on a node that redraws | an offscreen pass per frame | `setCache(true)` on the node that carries the effect, and no cached children under an uncached effect |
| Opacity below 1 on a parent, or a blend mode other than the default | the group is drawn offscreen and blended | opacity on the leaves, such as a text fill or a background color |
| Gradients with more than 12 stops | a texture paint instead of the shader | at most 12 stops |
| Text larger than 200 device px | drawn as glyph paths every frame instead of from the glyph cache | keep text below 66 pt on a 3x iPhone and 72 sp on a 2.75x Android phone. The launcher raises Prism's limit from 80 to 200 unless the app sets `prism.fontSizeLimit` itself |
| Animations that keep running at rest | a pulse and a draw every frame, on Android also a rebuild of the viewport cache, even when the node is off-screen | stop an animation when it has done its job |
| `setCache(true)` on a node whose content or transform changes every frame | the cache is rebuilt on top of the normal draw | cache only what stays still |

Not a problem: transparent fills, color fills of any count, background insets of any size and per side, uniform radii of any size, and per-side borders with square corners.

Transparent fills cost nothing on the phones: Prism paints a fully transparent color fill like any other, but `mobilefx-host` replaces its fill loop in native images and skips them, so `transparent` is the way to write a background that shows what is behind it. Only desktop and JVM runs still paint them. `null` is not the same: a region takes taps where its fills are, transparent ones included, and none where it has no fill.

## Layout

A node that is moved or resized twice in one layout pass asks for another layout, and the next pulse does the same again, so the page renders forever while it looks still. Place each child once in `layoutChildren`, and change no state that feeds back into layout from inside it. New nodes and styles belong in event handlers and animations rather than in layout, and a forced `applyCss()` costs an extra CSS pass.

## Measuring

`SlowPathsTest` counts slow paths on the JVM; it does not measure frame rates. The desktop JVM keeps some slow paths that the phone images avoid, so its counts are an upper bound. Frame rates are measured on the phones with the sampler's frame counter (Settings, Developer) while a page scrolls: a page that is still should show 0 fps.
