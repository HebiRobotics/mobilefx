# mobilefx-styles

This module contains the SCSS sources of the iOS and Android themes of `mobilefx-controls`. The build compiles `src/ios.scss` and `src/android.scss` into `ios.css` and `android.css` in `mobilefx-controls/src/main/resources/us/hebi/mobilefx/controls/theme`. The CSS files are committed, but they must not be edited by hand. This command compiles only the themes:

```
mvn generate-resources -pl mobilefx-styles
```

Each CSS file contains both light and dark. The light color tokens are on `.root`, and the dark ones are under `@media (prefers-color-scheme: dark)`, so the color scheme of the scene selects them at run time.

The style classes that an app can use, such as `card`, `outlined`, or `fab`, are listed with their controls in the [controls reference](../mobilefx-controls/README.md#controls).

## Relation to AtlantaFX

Some partials in `src/mobile` are derived from AtlantaFX (MIT, see `src/mobile/LICENSE-atlantafx`). We only changed what the mobile themes need:

- The colors use the roles below.
- `danger` is called `destructive`.
- The last column header of a table has no divider before the filler.
- The desktop size classes are turned off.

The rest of `src/mobile` replaces the compile-time palettes and the `$darkMode` choices of AtlantaFX with tokens. It also adds the touch sizes, the fonts, and the controls of `mobilefx-controls`.

## Theming

### Color roles

The colors are looked-up colors that are named after the color roles of Material 3, with the same names on both platforms. On Android each one holds the role with the same name from the baseline scheme of Material 3. On iOS it holds the UIKit system color with the same purpose. Both themes define the roles in the table below in light and dark.

The [CSS reference](../mobilefx-controls/docs/css-reference.md) lists the tokens that an app may read or set, where the themes declare them, and the `-mobile-` properties of the library.

| Role | What it is for | On iOS |
|---|---|---|
| `-color-surface` | the page | systemBackground |
| `-color-on-surface` | text and icons on the page and on any container | label |
| `-color-on-surface-variant` | secondary text, the line under a title | secondaryLabel |
| `-color-surface-container-low` | a side sheet, a surface behind the content of the page | secondarySystemBackground |
| `-color-surface-container` | menus, popovers, the bottom bar | systemGray6, #2c2c2e in dark |
| `-color-surface-container-high` | dialogs and the date picker on Android | systemGray5, #2c2c2e in dark |
| `-color-surface-container-highest` | a filled card, the clock dial of the time picker | tertiarySystemGroupedBackground |
| `-color-outline` | tertiary text, the outline of fields and shapes | tertiaryLabel |
| `-color-outline-variant` | dividers and separators | separator |
| `-color-primary` | the accent: filled buttons, flat buttons, links, selection, and the caret | the tint, systemBlue by default |
| `-color-on-primary` | the label or mark on a primary fill | white, black on a light tint |
| `-color-primary-container` | a tinted fill: the floating action button, and on iOS also tonal buttons and a selected icon button | the fill of a tinted button, which is the tint blended with white, or with black in dark |
| `-color-on-primary-container` | text on a tinted fill | the tint |
| `-color-secondary-container` | tonal icon buttons, the track of a progress bar, on iOS also chips and the track of a segmented control, on Android also buttons and selected rows | tertiarySystemFill, translucent |
| `-color-on-secondary-container` | text on this fill | label |
| `-color-inverse-surface` | tooltips, and snackbars on Android | a custom dark gray, light gray in dark. iOS has no such color |
| `-color-inverse-on-surface` | text on tooltips, and on snackbars on Android | white, near black in dark |
| `-color-inverse-primary` | the action of a snackbar on Android | the tint |
| `-color-error` | destructive actions and errors | systemRed |
| `-color-on-error` | the label on an error fill | white |
| `-color-success` | success, a custom role because Material 3 has none | systemGreen |
| `-color-on-success` | the label on a success fill | white |
| `-color-warning` | warnings, a custom role as well | systemOrange |
| `-color-on-warning` | the label on a warning fill | white |
| `-color-scrim` | the dim behind sheets and dialogs | the dim of UIKit under a sheet |
| `-color-shadow` | the color of shadows | a light gray, black in dark |
| `-color-pressed` | the overlay on a control while it is pressed | black at 8 %, white at 10 % in dark |

Android has a few more roles that iOS does not define:

- `-color-secondary` and `-color-on-secondary` are the colors of a selected tonal icon toggle, and `-color-secondary` is also the color of the selected label in the navigation bar. On iOS the toggle uses `-color-on-surface-variant` with an icon in `-color-inverse-on-surface`, and the selected label in the tab bar uses the primary.
- The tertiary roles of Material (`-color-tertiary`, `-color-tertiary-container`, and their `on-` colors) follow the accent like the other roles. The button of a vibrant floating toolbar uses the tertiary container.
- `-color-surface-container-lowest` is the color of the unselected period (AM or PM) in the time picker.

The other roles of Material 3 are not defined on either platform, because no control of the library uses them. Examples are `-color-surface-dim`, `-color-surface-bright`, `-color-surface-tint`, `-color-error-container`, and `-color-on-error-container`. An app that needs one can define it in a custom stylesheet, for both platforms and for dark.

### Containers on iOS

iOS has fewer container colors than Material, so a container inside another container can have the same color:

| Token | Light | Dark |
|---|---|---|
| `-color-surface-container-low` | #f2f2f7 | #1c1c1e |
| `-color-surface-container` | #f2f2f7 | #2c2c2e |
| `-color-surface-container-high` | #e5e5ea | #2c2c2e |
| `-color-surface-container-highest` | #f2f2f7 | #2c2c2e |

A raised card is `-color-card-elevated` on a grouped page and `-color-surface-container-highest` on a plain page, as in UIKit.

`-color-secondary-container` is translucent on iOS, so two of them on top of each other are darker than one. On Android the color is opaque. Use it for a single fill and don't nest it.

### Tokens for single controls

Some iOS controls have a specific color that no role covers. The controls read these colors from a token named `-color-<control>-<part>`, which holds a role on Android. An app may read the following ones for its screens:

| Token | What it is | On iOS | On Android |
|---|---|---|---|
| `-color-list-grouped-background` | the page behind grouped lists | systemGroupedBackground | surface |
| `-color-list-cell` | a cell of a list, a row of a group on a grouped page | secondarySystemGroupedBackground | surface |
| `-color-list-cell-selected` | a selected or highlighted row | systemGray4 | secondaryContainer |
| `-color-card-elevated` | a raised card | tertiarySystemBackground | surfaceContainerLow |
| `-color-hyperlink-text` | a link in text | link, which is not the tint | primary |
| `-color-text-field-border` | the border of a text field | the border of UITextField | outline |
| `-color-text-field-placeholder` | the prompt text of a field | placeholderText | onSurfaceVariant |
| `-color-switch-on` | the track of a switch that is on | systemGreen, whatever the tint | primary |
| `-color-switch-track` | the track of a switch that is off | tertiaryLabel | surfaceContainerHighest |
| `-color-slider-track` | the track of a slider past the thumb | systemFill | secondaryContainer |
| `-color-menu-separator` | the line between groups of a menu | the group line of UIMenu | outlineVariant |

All other tokens belong to the controls that declare them and may change. The CSS reference does not list them.

### Tints

The tints are named hues for content that is colored by category, such as tags, icons, or the series of a chart. They are `-color-tint-red`, `-orange`, `-yellow`, `-green`, `-mint`, `-teal`, `-cyan`, `-blue`, `-indigo`, `-purple`, `-pink`, `-brown`, and `-gray`.

On iOS they are the system tints, such as systemRed. Android has no such set, so the Android theme uses the same hues at tone 40 of Material in light and at tone 80 in dark.

### Accent

A single call sets the color of a brand:

```java
MobileTheme.setAccent(Color.web("#E96E38"));
```

On Android this call derives a Material 3 scheme from the seed color:

- The primary palette keeps the chroma of the seed, like the fidelity scheme of Material, so a brand color stays recognizable.
- The other palettes follow the tonal spot scheme that Android uses for its dynamic color.
- The call sets every role that Material derives, including the neutrals, so the purple tint of the stock colors goes away as well.

On iOS the call only changes the tint, and the grays of the system stay:

- `-color-primary` is the seed exactly as given, for text and for fills, as in UIKit.
- `-color-on-primary` is white, or black if white has a contrast of less than 3:1 on the tint.
- `-color-primary-container` is the seed blended with white, or with black in dark.

A light seed such as yellow is hard to read as text on a white iOS page. HEBI's Field Orange only reaches a contrast of about 3:1. An app with a light brand color should therefore pass a darker seed for light through `setAccent(light, dark)`, or set `-color-primary` in a stylesheet.

The second seed of `setAccent(light, dark)` is for the dark scheme, like an AccentColor asset with a dark variant. `accentDarkProperty()` holds this seed. Passing `null` for both restores the stock colors.

A container with the style class `dark-scheme` or `light-scheme` (see [Light and dark](#light-and-dark)) gets the tones of that scheme. The stylesheet of an app still wins over the accent.

### Custom colors

An app can also set any role in a stylesheet. The dark value goes under the media query. If the app needs a different palette per platform, the values go under `.root:ios` and `.root:android`:

```css
.root { -color-primary: #E96E38; }

@media (prefers-color-scheme: dark) {
    .root { -color-primary: #F08A5D; }
}
```

This uses the color exactly as given, but it does not change the fills that belong to the stock accent. On Android the containers keep the purple tones of the baseline scheme, and on iOS tonal buttons keep the light blue fill. An app that changes the accent should therefore use `setAccent` instead.

### Light and dark

The color scheme of the scene decides between light and dark. _MobileTheme_ sets it from the system or from the choice of the app, and the dark tokens follow. The root of each scene also has the pseudo-class `:ios` or `:android`, so a rule can differ by platform, for example `.root:ios .my-header { ... }`.

A part of a screen can use the other scheme, such as a dark panel over a camera picture on a light page. The style class `dark-scheme` on a container sets the dark tokens inside the container, so the stock controls inside it are dark in any scene. `light-scheme` does the same for light inside a dark scene. The classes only set the tokens, so the app still has to set the background of the container, for example to `-color-surface-container`. This is similar to `overrideUserInterfaceStyle` in UIKit and to a nested `MaterialTheme` with a dark color scheme in Compose.

A rule for a token on `.root` does not reach inside such a container. An app that sets a token should therefore add the classes to the rule, for example `.root, .light-scheme { ... }`, and `.dark-scheme { ... }` next to the media query. `:dark` on the root still follows the scene.

Overlays use the scheme of the container if they are shown from a node inside it. This applies to menus, popovers, sheets, dialogs, snackbars, tooltips, the edit menu, and the handles and the magnifier of a text field. Overlays that are shown from outside the container use the scheme of the scene. Custom overlays on `showOverlay` and full-screen covers are not shown from a node, so they always use the scheme of the scene unless the app adds the class.

### Motion

`-mobile-motion` is `ios` or `android` and selects how the skins and the shell move, either with the springs of UIKit or with the motion of Material. The themes set it on every node.

The motion on Android follows one of the motion schemes of Material 3, which an app can select with `MobileTheme.androidMotionProperty()`. iOS ignores the scheme:

- `STANDARD` is the default and uses the springs of `MaterialTheme` in Compose.
- `EXPRESSIVE` uses the bouncier and slower springs of Material 3 Expressive.
- `VIEWS` uses the durations and easing curves of Material Components (Views).

The progress indicators use easing curves in every scheme, as they do in Compose.

CSS transitions can only approximate a spring with a duration and a cubic-bezier. They follow `:motion-standard`, `:motion-expressive`, or `:motion-views` on the root of each scene. The skins read `-mobile-motion-scheme`, which is set on every node. A stylesheet can therefore give a part of the scene another scheme, for example `.my-pane, .my-pane * { -mobile-motion-scheme: views; }`. The CSS transitions in that part still follow the root.

### Sizes

Sizes, radii, paddings, and border widths are not tokens, because JavaFX only looks up colors. An app can override the rule, or compile the SCSS with other values for the `!default` variables. These variables are in the following places:

- the values that `src/ios.scss` and `src/android.scss` pass to `mobile/_config.scss`
- the radius scale in `mobile/_shape.scss`
- the partial of each component

## Styling your own screens

The screens of an app can use the same roles, tokens, text roles, and style classes on both platforms. Each theme renders them in the way of its platform, so a screen looks native on both without checking which platform it runs on.

### Pages

A page is a region with the style class `page`. The background is `-color-surface`, which is white on iOS and the surface of Material on Android.

A page with `ListGroup`s also gets the style class `grouped`. On iOS this changes the background to the gray of a grouped table (`-color-list-grouped-background`), so the white groups stand out as in the Settings app. Android has no such page, so the grouped background is the same as the surface. Content without groups, such as a form or a detail view, is a plain `page`.

### Cards

The style class `card` on a VBox or any other region creates a rounded surface for related content. The background is `-color-surface-container-highest`, which is the filled card of Material on Android and a light gray on a white iOS page. On a `grouped` page on iOS the card is white like a grouped cell (`-color-list-cell`).

There are two variants:

- `outlined` is the outlined card of Material. It has an outline and the color of a cell.
- `elevated` is a raised card with `-color-card-elevated` and a shadow.

The controls inside a card look the same as anywhere else. The snippet below creates a page with a raised card:

```java
var page = new VBox(16, header, card);
page.getStyleClass().add("page");
card.getStyleClass().addAll("card", "elevated");
```

### Text

Text gets a role instead of a font size, either with `TextRole.SUBHEADLINE.apply(label)` or with the style class `type-subheadline`. Each platform has a size for the role, and the size follows the text size of the system. These are the roles that an app usually needs:

| Role | For |
|---|---|
| `BODY` | running text |
| `SUBHEADLINE` | the line under a title |
| `TITLE_SMALL` | the header above a group |
| `CAPTION_1` | small notes |
| `TITLE_3` | a heading inside a card |
| `HEADLINE` | a line that stands out |
| `TITLE_2` | the title of an empty state |

Some roles also set a weight. `HEADLINE` is semibold on iOS and medium on Android. `TITLE_3` and `TITLE_SMALL` are medium on Android and regular on iOS. There are no style classes for other weights yet, so an app has to set them per platform.

The classes `text-muted`, `text-subtle`, `accent`, `success`, `warning`, and `error` set the color of a text.

### Colors

The color roles have the same meaning on both platforms, but the values differ by platform and scheme:

- `-color-on-surface`, `-color-on-surface-variant`, and `-color-outline` are the three levels of text.
- `-color-outline-variant` is for lines.
- `-color-error`, `-color-success`, and `-color-warning` are for status text and fills.
- `-color-surface-container-highest` is for a card on a plain page, `-color-card-elevated` for a card on a grouped page, and `-color-surface-container-low` for a surface behind the content of the page.

### Spacing and corners

Spacing is the same on both platforms: 16 px from the edges of the page and between unrelated blocks, and 8 px between related items.

The corners follow the shape scale of each platform. Spacing and corners are not tokens, because JavaFX only looks up colors. An app has to write the number for each platform, or compile the SCSS with a different scale:

| Step | iOS | Android |
|---|---|---|
| small | 6 px | 8 px |
| medium | 10 px | 12 px |
| medium increased | 10 px | 20 px |
| large | 18 px | 28 px |
| full | 999 px | 999 px |

### Differences between the platforms

The root has the pseudo-class `:ios` or `:android`, and `:dark` in the dark scheme. An app only needs them where the two platforms draw something differently. A color that only differs in the value belongs in the tokens and roles above, which the themes already set per platform.

The tiles in the catalog of the sampler are an example. On iOS they are a white glyph on a rounded square in a system color, as in the Settings app. On Android they are the leading icon of Material in a circle of secondaryContainer.

## Third-party libraries

The stylesheets for other libraries are in `theme/third-party`, next to the themes. They are optional, and an app adds them to the stylesheets of the scene.

### Modena

Libraries that were written for Modena, the default theme of JavaFX, read colors such as `-fx-base`, `-fx-background`, or `-fx-accent`. The mobilefx themes do not define them. `theme/third-party/modena-compat.css` defines them from the roles, so such a library uses the colors of the platform in light and dark. For example, `-fx-background` is the color of the page, `-fx-accent` and `-fx-focus-color` are the accent, and `-fx-outer-border` is the color of lines.

This does not work perfectly in all cases. Modena derives its shades from these colors with `derive()`, which assumes the gray ramp of Modena and may look off on the black page of iOS.

### ChartFX

`theme/third-party/chart-fx.css` gives chart-fx a look that fits a list or a card. The layout is the same on both platforms, and the colors come from the roles and tints of the theme:

- The chart has no frame, no axis lines, and no tick marks.
- The horizontal grid lines have about the strength of `-color-outline-variant`. There are no vertical ones.
- The y axis is on the right, and the legend is above the plot.
- The tick labels have the size of Caption 1 (iOS) or Body Small (Android) and use `-color-on-surface-variant`. An axis has at most five of them.
- The lines are 2 px wide and have no markers.
- The first series uses `-color-primary`, and the next ones use the tints red, green, orange, purple, teal, pink, and brown in this order.

The titles of the axes and of the chart are hidden, because the list header or row typically already says what the chart shows. These rules win over values that are set from code. An app can show the axis titles again in a custom stylesheet (`.chart .axis-label { visibility: visible; }`).

The colors for the background, text, grid, accent, and panels (`-color-chart-*`) only have an effect with a chart-fx version that reads them.

The snippet below adds the stylesheet to a scene:

```java
scene.getStylesheets().add(MobileTheme.class.getResource("theme/third-party/chart-fx.css").toExternalForm());
```
