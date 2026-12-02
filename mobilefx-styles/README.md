# mobilefx-styles

This module holds the SCSS sources of the iOS and Android themes of mobilefx-controls. `src/ios.scss` and `src/android.scss` compile into `ios.css` and `android.css` in `mobilefx-controls/src/main/resources/us/hebi/mobilefx/controls/theme`. Those CSS files are committed and must not be edited by hand. Each of them holds both light and dark. The light color tokens are on `.root`, and the dark ones are under `@media (prefers-color-scheme: dark)`, so the scene's color scheme picks one at run time.

Some partials of `src/mobile` derive from `styles/src` of AtlantaFX (MIT, see `src/mobile/LICENSE-atlantafx`). They come from commit 016bcce88a309058ddd1e334761772fd460a0f04 of github.com/ennerf/atlantafx on the branch native-metadata, whose styles are those of mkpaz/atlantafx before the modular theme loading of da8ab50. From its components they are `_accordion`, `_button`, `_checkbox`, `_combo-box`, `_data`, `_date-picker`, `_dialog`, `_hyperlink`, `_label`, `_menu-base`, `_menu-button`, `_progress-base`, `_radio`, `_scrolling`, `_segmented-control-base`, `_separator`, `_slider`, `_spinner`, `_tab-pane-base`, `_text-input`, `_titled-pane-base`, and `_toggle-button`. From its settings they are `_config`, `_effects`, `_icons`, and `_utils`, and from its general styles `_text` and `_root`.

We changed these partials only where the mobile themes need it. Their color names read the roles below, `danger` is called `destructive`, a table's last column header has no divider before the filler, their desktop size classes are left out, and the values that `_atlantafx.scss` used to configure are set in place. The rest of `src/mobile` replaces AtlantaFX's compile-time palettes and `$darkMode` choices with tokens. It also adds the touch sizes, the fonts, and the controls of mobilefx-controls. The style classes that an app picks, such as `card`, `outlined`, or `fab`, are listed with their controls in the [controls reference](../mobilefx-controls/README.md#controls).

```
mvn generate-resources -pl mobilefx-styles
```

## Theming

The colors are looked-up colors named after Material 3's color roles, with the same names on both platforms. On Android each one holds the role of the same name from Material 3's baseline scheme. On iOS it holds the UIKit system color that plays that part. So a screen written against the roles looks like a UIKit screen there, without asking which platform it runs on. Both themes define every token in light and dark. The [CSS reference](../mobilefx-controls/docs/css-reference.md) lists the tokens that an app may read or set and where the themes declare them, as well as the library's `-mobile-` properties.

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

Android also defines `-color-secondary` and `-color-on-secondary`, which are used under a selected tonal icon toggle and for the navigation bar's selected label. It also defines Material's tertiary roles (`-color-tertiary`, `-color-tertiary-container`, and their `on-` colors), which follow the accent like the other roles. The floating toolbar's button uses the tertiary container. Android also defines `-color-surface-container-lowest`, which the unselected period of the time picker uses. iOS defines none of these. There, a selected tonal icon toggle has a fill in `-color-on-surface-variant` and an icon in `-color-inverse-on-surface`, and the tab bar's selected label is the primary.

Material 3's other roles are not defined on either platform. These are `-color-surface-dim`, `-color-surface-bright`, `-color-surface-tint`, `-color-error-container`, and `-color-on-error-container`. No control of the library uses them. An app that needs one defines it in its own stylesheet, for both platforms and for dark.

iOS has two neutral tones for containers where Material has five, so its ladder is flat. In light, low and highest are the gray #f2f2f7, and container and high are white. In dark, low is #1c1c1e and the others are #2c2c2e. So on iOS a container on a container does not always step to another tone. A raised card is `-color-card-elevated` on a grouped page and `-color-surface-container-highest` on a plain page, both as UIKit draws them. `-color-secondary-container` is translucent on iOS, as tertiarySystemFill is. So two of them stacked are darker there, but not on Android. Use it for one fill on a surface, not for nesting.

Sometimes iOS has a color of its own for a control, and no role carries that color. In that case the controls read a token named `-color-<control>-<part>`, which holds a role on Android. The table lists the ones that an app may read for screens of its own:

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

The other tokens of the themes belong to the controls that declare them and may change. The CSS reference does not list them.

The tints are a set of named hues for content that is colored by category, such as tags, icons, or the series of a chart. They are `-color-tint-red`, `-orange`, `-yellow`, `-green`, `-mint`, `-teal`, `-cyan`, `-blue`, `-indigo`, `-purple`, `-pink`, `-brown`, and `-gray`. On iOS they are the system tints, systemRed and so on. Android has no such set, so the Android theme takes the same hues at Material's tone 40 in light and tone 80 in dark.

Branding takes one call:

```java
MobileTheme.setAccent(Color.web("#E96E38"));
```

On Android, this call derives a Material 3 scheme from the seed. The primary palette keeps the seed's own chroma, the way Material's fidelity scheme keeps a brand color. The other palettes follow the tonal spot scheme of Android's dynamic color. The call then sets every role in the table that Material derives, including the neutrals, so the stock purple tint goes away as well. On iOS it sets `-color-primary` to the seed, as UIKit's tint, and `-color-on-primary` to white, as on UIKit's filled buttons. It uses black only on a tint where white falls below 3:1. The system's grays stay. `setAccent(light, dark)` takes a second seed for the dark scheme, like an AccentColor asset with a dark variant, and `accentDarkProperty()` is that seed alone. Passing `null` brings the stock colors back. A container with the style class `dark-scheme` or `light-scheme` (see below) gets the tones of its own scheme. The accent's tokens come in a scene stylesheet before the app's own, so an app's rule for a token still wins.

On iOS the seed is used as given, for text as well as for fills, just as UIKit uses the tint. A light seed such as a yellow is hard to read as text on the white page, and HEBI's Field Orange reaches only about 3:1 on white. So an app with a light brand color passes a darker seed for light through `setAccent(light, dark)`, or it sets `-color-primary` itself.

Any role can also be set in the app's stylesheet. The dark value goes under the media query, and where the app truly has two palettes, the per-platform values go under `.root:ios` or `.root:android`:

```css
.root { -color-primary: #E96E38; }

@media (prefers-color-scheme: dark) {
    .root { -color-primary: #F08A5D; }
}
```

This takes the color exactly as given and sets nothing else. So on Android the containers keep the baseline purple tones, and `setAccent` is the way to change the accent there.

Light or dark is the scene's color scheme. _MobileTheme_ sets it from the system or from the app's choice, and the dark tokens follow it. The root of each scene carries `:ios` or `:android`, so an app's rule can differ by platform, for example `.root:ios .my-header { ... }`.

A part of a screen can take the other scheme, such as a dark panel over a camera picture on a light page. This works like UIKit's `overrideUserInterfaceStyle` or a nested `MaterialTheme` with a dark color scheme. The style class `dark-scheme` on a container sets the dark tokens there, and the stock controls inside it draw dark, whatever the scene's scheme. `light-scheme` does the same for light inside a dark scene. The class sets only the tokens. The container's own background is up to the app, for example `-color-surface-container`.

An app's own rule for a token on `.root` does not reach inside such a container. So when the app sets a token, its rule names the classes as well, for example `.root, .light-scheme { ... }` and `.dark-scheme { ... }` beside the media query. The root's `:dark` stays that of the scene. Everything that a node inside such a container shows on the _MobileRoot_ takes the container's class. That covers a menu, popover, sheet, dialog, snackbar, or tooltip, the edit menu, and a text field's handles and lens. It matches a sheet presented from a view with `overrideUserInterfaceStyle`. When the same thing is shown again from outside the container, it is in the scene's scheme. An app's own overlay on `showOverlay` and a full-screen cover are shown from no node, so they keep the scene's scheme, and an app gives them the class itself.

The CSS properties of the library start with `-mobile-`. `-mobile-motion` is `ios` or `android` and picks how the skins and the shell move, with UIKit's springs or Material's curves. The themes set it on every node, since JavaFX inherits a property only from the nearest styled ancestor.

Android's motion follows one of Compose Material3's motion schemes, which is chosen with `MobileTheme.androidMotionProperty()`. `STANDARD` (the default, as in Compose's `MaterialTheme`) and `EXPRESSIVE` move with Material's spatial and effects springs. `VIEWS` keeps the easing durations and curves of Material Components (Views). Bottom sheets and progress indicators keep their curves in every scheme, as they do in Compose. The root of each scene gets `:motion-standard`, `:motion-expressive`, or `:motion-views` for the themes' transitions, which can only approximate a spring with a duration and a cubic-bezier. Every node also gets `-mobile-motion-scheme` for the skins. So an app's stylesheet can give one part of the scene another scheme, for example `.my-pane, .my-pane * { -mobile-motion-scheme: views; }`. That part keeps the root's transitions. iOS ignores the scheme.

Sizes, radii, paddings, and border widths are not tokens, because JavaFX looks up only colors. To change them, an app overrides the rule itself, or it compiles the SCSS with its own values for the `!default` variables. These are the variables that `src/ios.scss` and `src/android.scss` pass to AtlantaFX's `settings/config`, those of the radius scale in `mobile/_shape.scss`, and those of each component's partial.

## Styling your own screens

An app styles its own screens with the same vocabulary on both platforms. That vocabulary consists of the roles and tokens above, the type roles of `TextRole`, and a handful of style classes. Each theme renders them the way its platform does, so a screen written once looks native on both and never needs to ask which platform it runs on.

A page is a region with the style class `page`, which paints `-color-surface`. That is white on iOS and Material's surface on Android. A page that holds `ListGroup`s also takes `grouped`. On iOS this turns the page into the gray of a grouped table (`-color-list-grouped-background`), so that its white groups stand out, as in Settings. Android has no such page, and its grouped background is the surface. Free content such as a form or a detail view is a plain `page`, and a page of grouped lists is `page grouped`.

The style class `card` on a VBox or any other region makes a rounded surface for related content. It paints `-color-surface-container-highest`, which is Material's filled card on Android and the gray of tertiarySystemGroupedBackground on a white iOS page. On a `grouped` page on iOS, it takes the white of a grouped cell (`-color-list-cell`). The variant `outlined` is Material's outlined card, drawn on the cell color with an outline. The variant `elevated` lifts the card onto `-color-card-elevated` with a shadow. Inside a card, the controls keep their usual look.

```java
var page = new VBox(16, header, card);
page.getStyleClass().add("page");
card.getStyleClass().addAll("card", "elevated");
```

Text takes a role, never a font size. `TextRole.SUBHEADLINE.apply(label)` or the style class `type-subheadline` gives the text the size that each platform uses for that role, and the size follows the system's text size. The roles an app usually needs are `BODY` for running text, `SUBHEADLINE` for the line under a title, `TITLE_SMALL` for the header above a group, `CAPTION_1` for small notes, `TITLE_3` for a heading inside a card, `HEADLINE` for a line that stands out, and `TITLE_2` for the title of an empty state. Only `HEADLINE` and `TITLE_3` carry a weight, which is semibold or medium depending on the platform. There is no shared word for other weights yet, so the text page of the sampler sets them per platform. The color classes `text-muted`, `text-subtle`, `accent`, `success`, `warning`, and `error` tint a text.

Colors come from the roles. `-color-on-surface`, `-color-on-surface-variant`, and `-color-outline` are the three levels of text, and `-color-outline-variant` is for lines. `-color-error`, `-color-success`, and `-color-warning` are for status text and fills. An app that paints its own surface uses `-color-surface-container-highest` for a card on a plain page, `-color-card-elevated` for a card on a grouped page, and `-color-surface-container-low` for one behind the page's content. The values differ by platform and scheme, but the meaning does not.

Spacing is the same on both platforms. Content keeps 16 px from the page's edges and between unrelated blocks, and 8 px between related items. These are plain numbers, because JavaFX looks up only colors.

Corners follow each platform's shape scale. They are not tokens either, so an app writes the number that its platform uses, or it compiles the SCSS with its own scale:

| Step | iOS | Android |
|---|---|---|
| small | 6 px | 8 px |
| medium | 10 px | 12 px |
| medium increased | 10 px | 20 px |
| large | 18 px | 28 px |
| full | 999 px | 999 px |

The accent takes one call to `MobileTheme.setAccent(color)`, as described under Theming. It sets the tint on iOS and the whole Material scheme on Android, neutrals included, as Android's dynamic color does.

The root carries `:ios` or `:android`, and `:dark` in the dark scheme. An app uses them only for idioms, where the two platforms draw a thing differently rather than just in other colors. The sampler's catalog tiles are an example. On iOS they are a white glyph on a rounded square of a system color, as in iOS's Settings, and on Android they are Material's leading icon in a circle of secondaryContainer. A color or size that differs by platform belongs in the tokens and roles above, which the themes already set per platform.

## Third-party libraries

A library written for JavaFX's own Modena theme reads Modena's looked-up colors, such as `-fx-base`, `-fx-background`, or `-fx-accent`, which the mobilefx themes do not define. `theme/third-party/modena-compat.css`, next to the themes, defines them from the roles. It maps the page to `-fx-background`, the accent to `-fx-accent` and `-fx-focus-color`, and the lines to `-fx-outer-border`, so such a library takes the platform's colors in light and dark. The file is best effort and opt-in. Modena derives its shades from these colors with `derive()`, which assumes Modena's gray ramp and may look off on the black page of iOS.

`theme/third-party/chart-fx.css` gives chart-fx the look of Swift Charts on iOS. On Android it gives it the look of Vico, the Compose chart library that takes its colors from Material 3. The chart sits on its row or card without a frame. It has horizontal grid lines in `-color-outline-variant`, and tick labels without tick marks in Caption 1 (iOS) or Body Small (Android) and `-color-on-surface-variant`. The y axis is on the trailing side on iOS and on the leading side on Android, and Android has a baseline under the plot. The legend is below the chart in Footnote or Body Small, and lines are 2 px wide without markers. The series take `-color-primary` first, then `-color-tint-2` to `-color-tint-8`.

Axis titles and the chart's own title are hidden, since on both platforms the list header or row names a chart. These rules win over values set from code, so an app shows the titles again in its own stylesheet (`.chart .axis-label { visibility: visible; }`). ChartFX fits as many tick labels as an axis has room for, and the stylesheet limits them to five. So a small chart gets fewer, and a large chart gets no more than five. The chart's background, text, grid, accent, and panel colors (`-color-chart-*`) take effect with a chart-fx version that reads them. The file is opt-in too, and like the Modena file, an app adds it to the scene's stylesheets:

```java
scene.getStylesheets().add(MobileTheme.class.getResource("theme/third-party/chart-fx.css").toExternalForm());
```
