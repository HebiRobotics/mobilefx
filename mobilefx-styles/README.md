# mobilefx-styles

The SCSS of the iOS and Android themes of mobilefx-controls. `src/ios.scss` and `src/android.scss` compile into `ios.css` and `android.css` in `mobilefx-controls/src/main/resources/us/hebi/mobilefx/controls/theme`, which are committed and must not be edited by hand. Each holds light and dark: the light color tokens on `.root`, the dark ones under `@media (prefers-color-scheme: dark)`, so the scene's color scheme picks one at run time.

These partials of `src/mobile` derive from `styles/src` of AtlantaFX (MIT, see `src/mobile/LICENSE-atlantafx`) at commit 016bcce88a309058ddd1e334761772fd460a0f04 of github.com/ennerf/atlantafx (branch native-metadata, its styles are those of mkpaz/atlantafx before the modular theme loading of da8ab50): `_accordion`, `_button`, `_checkbox`, `_combo-box`, `_data`, `_date-picker`, `_dialog`, `_hyperlink`, `_label`, `_menu-base`, `_menu-button`, `_progress-base`, `_radio`, `_scrolling`, `_segmented-control-base`, `_separator`, `_slider`, `_spinner`, `_tab-pane-base`, `_text-input`, `_titled-pane-base` and `_toggle-button` from its components, `_config`, `_effects`, `_icons` and `_utils` from its settings, `_text` and `_root` from its general styles. They are changed only where the mobile themes need it: their color names read the roles below, `danger` is `destructive`, a table's last column header has no divider before the filler, their desktop size classes are left out, and the values `_atlantafx.scss` used to configure are set in place. The rest of `src/mobile` replaces AtlantaFX's compile-time palettes and `$darkMode` choices with tokens and adds the touch sizes, fonts and the controls of mobilefx-controls. The style classes an app picks, such as `card`, `outlined` or `fab`, are listed with their controls in the [controls reference](../mobilefx-controls/README.md#controls).

```
mvn generate-resources -pl mobilefx-styles
```

## Theming

The colors are looked-up colors named after Material 3's color roles, the same names on both platforms. On Android each holds the role of the same name from Material 3's baseline scheme. On iOS it holds the UIKit system color that plays that part, so a screen written against the roles looks like a UIKit screen there without asking which platform it runs on. Both themes define every token in light and dark. The [CSS reference](../mobilefx-controls/docs/css-reference.md) lists the tokens an app may read or set and where the themes declare them, and the library's `-mobile-` properties.

| Role | What it is for | On iOS |
|---|---|---|
| `-color-surface` | the page | systemBackground |
| `-color-on-surface` | text and icons on the page and on any container | label |
| `-color-on-surface-variant` | secondary text, the line under a title | secondaryLabel |
| `-color-surface-container-low` | a side sheet, a surface behind the page's content | secondarySystemBackground |
| `-color-surface-container` | menus, popovers, the bottom bar | tertiarySystemBackground |
| `-color-surface-container-high` | dialogs and the date picker on Android | tertiarySystemBackground |
| `-color-surface-container-highest` | a filled card, the clock dial of the time picker | tertiarySystemGroupedBackground |
| `-color-outline` | tertiary text, the outline of fields and shapes | tertiaryLabel |
| `-color-outline-variant` | dividers and separators | separator |
| `-color-primary` | the accent: filled buttons, flat buttons and links, selection, the caret | the tint, systemBlue by default |
| `-color-on-primary` | the label or mark on a primary fill | white, black on a light tint |
| `-color-primary-container` | a tinted fill: the floating action button, a selected tab's pill, the selected item of a side sheet | the tint, lightened (not measured) |
| `-color-on-primary-container` | text on a tinted fill | the tint |
| `-color-secondary-container` | gray buttons, chips, the track of a segmented control, selected rows | tertiarySystemFill, translucent |
| `-color-on-secondary-container` | text on it | label |
| `-color-inverse-surface` | snackbars and tooltips | a dark gray, ours, as iOS has neither |
| `-color-inverse-on-surface` | text on them | white, near black in dark |
| `-color-inverse-primary` | the action of a snackbar | the tint |
| `-color-error` | destructive actions and errors | systemRed |
| `-color-on-error` | the label on an error fill | white |
| `-color-success` | success, ours as Material 3 has no such role | systemGreen |
| `-color-on-success` | the label on a success fill | white |
| `-color-warning` | warnings, ours as well | systemOrange |
| `-color-on-warning` | the label on a warning fill | white |
| `-color-scrim` | the dim behind sheets and dialogs | UIKit's dim under a sheet |
| `-color-shadow` | the color of shadows | a light gray, black in dark |
| `-color-pressed` | the overlay on a control while it is pressed | black at 8 %, white at 10 % in dark, the same on Android |

Android also defines `-color-secondary` and `-color-on-secondary`, under a selected tonal icon toggle and for the navigation bar's selected label, and Material's tertiary roles (`-color-tertiary`, `-color-tertiary-container` and their `on-` colors), which follow the accent as the others do. iOS does not define them: its selected tonal toggle is on-surface-variant under inverse-on-surface and its tab bar's selected label is the primary.

Material 3's other roles are not defined: `-color-surface-dim`, `-color-surface-bright`, `-color-surface-container-lowest`, `-color-surface-tint`, the tertiary roles, `-color-error-container` and `-color-on-error-container`. No control of the library uses them. An app that needs one defines it in its own stylesheet, for both platforms and in dark.

iOS has two neutral tones for containers where Material has five, so its ladder is flat: low and highest are the gray #f2f2f7 and container and high the white in light, and in dark low is #1c1c1e and the others #2c2c2e. A container on a container therefore does not always step on iOS. A raised card on a grouped page is `-color-card-elevated`, on a plain page `-color-surface-container-highest`, both as UIKit draws them. `-color-secondary-container` is translucent on iOS, as tertiarySystemFill is, so two of them stacked are darker there and not on Android. Use it for one fill on a surface, not for nesting.

Where iOS has a color of its own for a control that no role carries, the controls read a token named `-color-<control>-<part>`, which holds a role on Android. These are the ones an app may read for screens of its own:

| Token | What it is | On iOS | On Android |
|---|---|---|---|
| `-color-list-grouped-background` | the page behind grouped lists | systemGroupedBackground | surface |
| `-color-list-cell` | a cell of a list, a group's row on a grouped page | secondarySystemGroupedBackground | surface |
| `-color-list-cell-selected` | a selected or highlighted row | systemGray4 | secondaryContainer |
| `-color-card-elevated` | a raised card | tertiarySystemBackground | surfaceContainerLow |
| `-color-hyperlink-text` | a link in text | link, which is not the tint | primary |
| `-color-text-field-border` | the border of a text field | UITextField's border | outline |
| `-color-text-field-placeholder` | a field's prompt text | placeholderText | onSurfaceVariant |
| `-color-switch-on` | the track of a switch that is on | systemGreen, whatever the tint | primary |
| `-color-switch-track` | the track of a switch that is off | tertiaryLabel | surfaceContainerHighest |
| `-color-slider-track` | the track of a slider past the thumb | systemFill | secondaryContainer |
| `-color-menu-separator` | the line between groups of a menu | UIMenu's group line | outlineVariant |

The themes' other tokens belong to the controls that declare them and may change; the CSS reference does not list them.

The tints are a set of named hues for content that needs color by category, such as tags, icons or the series of a chart: `-color-tint-red`, `-orange`, `-yellow`, `-green`, `-mint`, `-teal`, `-cyan`, `-blue`, `-indigo`, `-purple`, `-pink`, `-brown` and `-gray`. On iOS they are the system tints, systemRed and so on. Android has no such set, so the Android theme takes the same hues at Material's tones 40 in light and 80 in dark.

Branding is one call:

```java
MobileTheme.setAccent(Color.web("#E96E38"));
```

On Android it derives a Material 3 scheme from the seed, the primary palette at the seed's own chroma as Material's fidelity scheme keeps a brand color, the others as the tonal spot scheme of Android's dynamic color, and sets every role of the table that Material derives, the neutrals included, so the stock purple tint goes with it. On iOS it sets `-color-primary` to the seed, as UIKit's tint, and `-color-on-primary` to white as on UIKit's filled buttons, black only on a tint where white falls below 3:1. The system's grays stay. `setAccent(light, dark)` takes a second seed for the dark scheme, as an AccentColor asset with a dark variant, and `accentDarkProperty()` is that seed alone. `null` brings the stock colors back. A container with the style class `dark-scheme` or `light-scheme` (below) gets the tones of its own scheme. Its tokens come in a scene stylesheet before the app's own, so an app's rule for a token still wins.

On iOS the seed is used as given, for text as well as for fills, as UIKit uses the tint. A light seed such as a yellow is hard to read as text on the white page, and HEBI's Field Orange reaches only about 3:1 on white. An app with a light brand color passes a darker seed for light through `setAccent(light, dark)` or sets `-color-primary` itself.

Any role can also be set in the app's stylesheet, dark under the media query and per platform under `.root:ios` or `.root:android` where the app truly has two palettes:

```css
.root { -color-primary: #E96E38; }

@media (prefers-color-scheme: dark) {
    .root { -color-primary: #F08A5D; }
}
```

This takes the color exactly as given and sets nothing else, so on Android the containers keep the baseline purple tones and `setAccent` is the way to change the accent there.

Light or dark is the scene's color scheme, which `MobileTheme` sets from the system or from the app's choice, and the dark tokens follow it. The root of each scene carries `:ios` or `:android`, so an app's rule can differ by platform, e.g. `.root:ios .my-header { ... }`.

A part of a screen can take the other scheme, such as a dark panel over a camera picture on a light page, as UIKit's `overrideUserInterfaceStyle` or a nested `MaterialTheme` with a dark color scheme does. The style class `dark-scheme` on a container sets the dark tokens there, and the stock controls inside it draw dark, whatever the scene's scheme. `light-scheme` does the same for light inside a dark scene. The class sets the tokens only, the container's own background is the app's, e.g. `-color-surface-container`. An app's own rule for a token on `.root` does not reach inside such a container, so a token the app sets names the classes as well, e.g. `.root, .light-scheme { ... }` and `.dark-scheme { ... }` beside the media query. The root's `:dark` stays the scene's. What shows on the `MobileRoot` from a node inside such a container, a menu, popover, sheet, dialog, snackbar, tooltip, the edit menu or a text field's handles and lens, takes the container's class, as a sheet presented from a view with `overrideUserInterfaceStyle` does, and shown again from outside it is in the scene's scheme. An app's own overlay on `showOverlay` and a full-screen cover show from no node and keep the scene's, so an app gives them the class itself.
CSS properties of the library start with `-mobile-`. `-mobile-motion` is `ios` or `android` and picks how the skins and the shell move, UIKit's springs or Material's curves. The themes set it on every node, since JavaFX inherits a property only from the nearest styled ancestor.

Android's motion follows one of Compose Material3's motion schemes, chosen with `MobileTheme.androidMotionProperty()`: `STANDARD` (the default, as Compose's `MaterialTheme`) and `EXPRESSIVE` move with Material's spatial and effects springs, `VIEWS` keeps the easing durations and curves of Material Components (Views). Bottom sheets and progress indicators keep their curves in every scheme, as Compose does. The root of each scene gets `:motion-standard`, `:motion-expressive` or `:motion-views` for the themes' transitions, which can only approximate a spring with a duration and a cubic-bezier, and every node gets `-mobile-motion-scheme` for the skins, so an app's stylesheet can give a part of the scene another scheme, e.g. `.my-pane, .my-pane * { -mobile-motion-scheme: views; }`. That part keeps the root's transitions. iOS ignores the scheme.

Sizes, radii, paddings and border widths are not tokens, as JavaFX looks up colors only. An app overrides the rule itself, or compiles the SCSS with its own values for the `!default` variables that `src/ios.scss` and `src/android.scss` pass to AtlantaFX's `settings/config`, the radius scale in `mobile/_shape.scss` and each component's partial.

## Styling your own screens

An app styles its own screens with the same vocabulary on both platforms: the roles and tokens above, the type roles of `TextRole` and a handful of style classes. Each theme renders them the way its platform does, so a screen written once looks native on both and never needs to ask which platform it runs on.

A page is a region with the style class `page`, which paints `-color-surface`: white on iOS, Material's surface on Android. A page that holds `ListGroup`s also takes `grouped`, which turns the iOS page into the gray of a grouped table (`-color-list-grouped-background`) so its white groups stand out, as in Settings. Android has no such page, its grouped background is the surface. Free content such as a form or a detail view is a plain `page`, a page of grouped lists is `page grouped`.

A `card` on a VBox or any region is a rounded surface for related content. It paints `-color-surface-container-highest`: Material's filled card on Android, the gray of tertiarySystemGroupedBackground on a white iOS page. On a `grouped` page it takes a grouped cell's white (`-color-list-cell`) on iOS. The variant `outlined` is Material's outlined card, on the cell color with an outline, and `elevated` lifts the card on `-color-card-elevated` with a shadow. Inside a card the controls keep their usual look.

```java
var page = new VBox(16, header, card);
page.getStyleClass().add("page");
card.getStyleClass().addAll("card", "elevated");
```

Text takes a role, never a font size. `TextRole.SUBHEADLINE.apply(label)` or the style class `type-subheadline` gives the size each platform uses for that role and follows the system's text size. The roles an app usually needs are `BODY` for running text, `SUBHEADLINE` for the line under a title, `TITLE_SMALL` for the header above a group, `CAPTION_1` for small notes, `TITLE_3` for a heading inside a card, `HEADLINE` for a line that stands out and `TITLE_2` for the title of an empty state. Only `HEADLINE` and `TITLE_3` carry a weight, semibold or medium as each platform has it. There is no shared word for other weights yet, so the text page of the sampler sets them per platform. The color classes `text-muted`, `text-subtle`, `accent`, `success`, `warning` and `error` tint a text.

Colors come from the roles. `-color-on-surface`, `-color-on-surface-variant` and `-color-outline` are the three levels of text, `-color-outline-variant` the lines, `-color-error`, `-color-success` and `-color-warning` status text and fills. An app that paints its own surface takes `-color-surface-container-highest` for a card on a plain page, `-color-card-elevated` for one on a grouped page and `-color-surface-container-low` for one behind the page's content. The values differ by platform and scheme, the meaning does not.

Spacing is the same on both platforms: 16 px from the page's edges and between unrelated blocks, 8 px between related items. These are plain numbers, as JavaFX looks up colors only.

Corners follow each platform's shape scale. They are not tokens either, so an app writes the number its platform uses, or compiles the SCSS with its own scale:

| Step | iOS | Android |
|---|---|---|
| small | 6 px | 8 px |
| medium | 10 px | 12 px |
| medium increased | 10 px | 20 px |
| large | 18 px | 28 px |
| full | 999 px | 999 px |

The accent is one call to `MobileTheme.setAccent(color)`, described under Theming, which sets the tint on iOS and the whole Material scheme on Android, neutrals included, as Android's dynamic color does.

The root carries `:ios` or `:android`, and `:dark` in the dark scheme. An app uses them for idioms only, where the two platforms draw a thing differently rather than in other colors, such as the sampler's catalog tiles: a white glyph on a rounded square of a system color as in iOS's Settings, Material's leading icon in a circle of secondaryContainer on Android. A color or size that differs by platform belongs in the tokens and roles above, which the themes already set per platform.

## Third-party libraries

A library written for JavaFX's own Modena theme reads Modena's looked-up colors, such as `-fx-base`, `-fx-background` or `-fx-accent`, which the mobilefx themes do not define. `theme/third-party/modena-compat.css` next to the themes defines them from the roles, the page as `-fx-background`, the accent as `-fx-accent` and `-fx-focus-color`, the lines as `-fx-outer-border`, so such a library takes the platform's colors in light and dark. It is best effort and opt-in: Modena derives its shades from these with `derive()`, which assumes Modena's gray ramp and may look off on the black page of iOS.

`theme/third-party/chart-fx.css` gives chart-fx the look of Swift Charts on iOS and of Vico, the Compose chart library that takes its colors from Material 3, on Android. The chart sits on its row or card without a frame, with horizontal grid lines in `-color-outline-variant`, tick labels without tick marks in Caption 1 (iOS) or Body Small (Android) and `-color-on-surface-variant`, the y axis on the trailing side on iOS and the leading side on Android, a baseline under the plot on Android, the legend below in Footnote or Body Small, and lines 2 px wide without markers. The series take `-color-primary` first, then `-color-tint-2` to `-color-tint-8`. Axis titles and the chart's own title are hidden, since the list header or row names a chart on both platforms; the rules win over values set from code, so an app shows them again in its own stylesheet (`.chart .axis-label { visibility: visible; }`). ChartFX fits as many ticks as an axis is long, so a small chart gets fewer, up to six. The chart's background, text, grid, accent and panel colors (`-color-chart-*`) take effect with a chart-fx that reads them. It is opt-in too, and like the Modena file an app adds it to the scene's stylesheets:

```java
scene.getStylesheets().add(MobileTheme.class.getResource("theme/third-party/chart-fx.css").toExternalForm());
```
