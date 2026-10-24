# mobilefx-styles

The SCSS of the iOS and Android themes of mobilefx-controls. `src/ios.scss` and `src/android.scss` compile into `ios.css` and `android.css` in `mobilefx-controls/src/main/resources/us/hebi/mobile/ui/controls/theme`, which are committed and must not be edited by hand. Each holds light and dark: the light color tokens on `.root`, the dark ones under `@media (prefers-color-scheme: dark)`, so the scene's color scheme picks one at run time.

`src/atlantafx` is `styles/src` of AtlantaFX (MIT, see `src/atlantafx/LICENSE`) at commit 016bcce88a309058ddd1e334761772fd460a0f04 of github.com/ennerf/atlantafx (branch native-metadata, its styles are those of mkpaz/atlantafx before the modular theme loading of da8ab50), unchanged. Its components are used as they are, `src/mobile` replaces its compile-time palettes and `$darkMode` choices with tokens and adds the touch sizes, fonts and the controls of mobilefx-controls. The style classes an app picks, such as `card`, `outlined` or `fab`, are listed with their controls in [mobilefx-controls/README.md](../mobilefx-controls/README.md).

```
mvn generate-resources -pl mobilefx-styles
```

## Theming

The colors are AtlantaFX's looked-up colors and follow its naming, so a library or an app stylesheet written for AtlantaFX works unchanged: global roles like `-color-fg-default`, `-color-bg-subtle`, `-color-border-default` or `-color-danger-fg`, and component colors like `-color-button-bg`. Both themes define all of them, in light and dark. The [CSS reference](../mobilefx-controls/docs/css-reference.md) lists every token and where the themes declare it, and the library's `-mobile-` properties.

What AtlantaFX has no role for joins the same namespace. `-color-accent` is the seed of the accent, and the accent scale and roles (`-color-accent-fg`, `-color-accent-emphasis`, ...) derive from it on iOS. On Android the containers (`-color-accent-subtle`, `-color-accent-muted`, `-color-fg-on-accent-subtle`) are Material 3's baseline values and do not follow the seed. `-color-bg-pressed` is the overlay of a pressed row or button, `-color-bg-hover`, `-color-bg-hover-raised` and `-color-bg-selected` are what AtlantaFX's components get for hover and a neutral selection, `-color-scrim` is the dim behind sheets and dialogs, `-color-switch-track` the track of a switch that is off and `-color-switch-on` the track of one that is on: systemGreen on iOS, as UISwitch keeps it whatever the tint, the accent on Android. `-color-neutral-muted` is the fill under plain buttons. A new control names its own colors `-color-<control>-<part>`.

Branding is one line in the app's stylesheet:

```css
.root { -color-accent: #E96E38; }
```

The accent has three tokens. `-color-accent` fills: buttons, Android's switches, the slider, a selected tab's pill. `-color-accent-fg` draws text and strokes in the accent: links, flat buttons, a selected tab's label, check marks. It follows `-color-accent` unless the app sets it, which a light accent needs for readable text. `-color-fg-on-accent` is the label, icon or mark on an accent fill: a filled button's text, a selected chip, the mark in a checked box, the selected day. It is AtlantaFX's `-color-fg-emphasis` (its fg-onEmphasis), so an app with a light accent sets it next to `-color-accent`. Text on success and danger fills is `-color-fg-on-success` and `-color-fg-on-danger`. HEBI's Field Orange is about 3:1 on white, short of the 4.5:1 for text, so its text takes a darker orange in the light scheme and the accent itself in the dark one; its fills keep white labels as iOS's own tints do:

```css
.root { -color-accent: #E96E38; -color-accent-fg: #B5501F; }

@media (prefers-color-scheme: dark) {
    .root { -color-accent-fg: #E96E38; }
}
```

`MobileTheme.setAccent(color)` of mobilefx-controls does this from code and goes further on Android: it derives a Material 3 scheme from the seed, the primary palette at the seed's own chroma as Material's fidelity scheme keeps a brand color, the others as the tonal spot scheme of Android's dynamic color, and sets `-color-accent` to its primary, `-color-fg-on-accent` to onPrimary, `-color-accent-subtle` to primaryContainer, `-color-fg-on-accent-subtle` to onPrimaryContainer, `-color-accent-muted` to inversePrimary, `-color-neutral-muted` to secondaryContainer, `-color-fg-on-neutral-muted` to onSecondaryContainer, `-color-neutral-fg` to secondary, and the surfaces, outlines and `-color-base-*` scale to the seed's neutral palettes, so the stock purple tint goes with it. On iOS it sets only `-color-accent` to the seed, `-color-accent-fg` to the seed darkened until it reaches 4.5:1 on the gray page (the seed itself in dark where it reaches that on a cell), and `-color-fg-on-accent` to white as on UIKit's filled buttons, black only on a tint where white falls below 3:1. Its tokens come in a scene stylesheet before the app's own, so an app's rule for a token still wins. The CSS line above keeps the stock neutrals and takes the color exactly as given. On Android it recolors the accent only and the container roles keep the baseline purple tones, so `setAccent` is the way to change the accent there, as it sets every role exactly.

On iOS `-color-bg-default` is the white of a grouped cell and `-color-bg-subtle` the gray page behind it, where AtlantaFX's `-color-bg-default` is the page itself, so a component written for AtlantaFX that paints its background with it stands out white on an iOS page.

Light or dark is the scene's color scheme, which `MobileTheme` sets from the system or from the app's choice, and the dark tokens follow it. The root of each scene carries `:ios` or `:android`, so an app's rule can differ by platform, e.g. `.root:ios .my-header { ... }`.

CSS properties of the library start with `-mobile-`. `-mobile-motion` is `ios` or `android` and picks how the skins and the shell move, UIKit's springs or Material's curves. The themes set it on every node, since JavaFX inherits a property only from the nearest styled ancestor.

Android's motion follows one of Compose Material3's motion schemes, chosen with `MobileTheme.androidMotionProperty()`: `STANDARD` (the default, as Compose's `MaterialTheme`) and `EXPRESSIVE` move with Material's spatial and effects springs, `VIEWS` keeps the easing durations and curves of Material Components (Views). Bottom sheets and progress indicators keep their curves in every scheme, as Compose does. The root of each scene gets `:motion-standard`, `:motion-expressive` or `:motion-views` for the themes' transitions, which can only approximate a spring with a duration and a cubic-bezier, and every node gets `-mobile-motion-scheme` for the skins, so an app's stylesheet can give a part of the scene another scheme, e.g. `.my-pane, .my-pane * { -mobile-motion-scheme: views; }`. That part keeps the root's transitions. iOS ignores the scheme.

Sizes, radii, paddings and border widths are not tokens, as JavaFX looks up colors only. An app overrides the rule itself, or compiles the SCSS with its own values for the `!default` variables that `src/ios.scss` and `src/android.scss` pass to AtlantaFX's `settings/config`, the radius scale in `mobile/_shape.scss` and each component's partial.

## Styling your own screens

An app styles its own screens with the same vocabulary on both platforms: the `-color-*` tokens above, the type roles of `TextRole` and a handful of style classes. Each theme renders them the way its platform does, so a screen written once looks native on both and never needs to ask which platform it runs on.

A page is a region with the style class `page`, which paints `-color-bg-default`: white on iOS, Material's surface on Android. A page that holds `ListGroup`s also takes `grouped`, which turns the iOS page into the gray of a grouped table (`-color-bg-subtle`) so its white groups stand out, as in Settings. Android has no such page and leaves `grouped` alone. Free content such as a form or a detail view is a plain `page`, a page of grouped lists is `page grouped`.

A `card` on a VBox or any region is a rounded surface for related content. On Android it is Material's filled card (`-color-card-bg`, surfaceContainerHighest). On iOS it is the secondary system background on a white page and the white of a grouped cell on a `grouped` page. The variant `outlined` is Material's outlined card, on the page's own color with an outline, and `elevated` lifts the card with a shadow. Inside a card the controls keep their usual look.

```java
var page = new VBox(16, header, card);
page.getStyleClass().add("page");
card.getStyleClass().addAll("card", "elevated");
```

Text takes a role, never a font size. `TextRole.apply(label, TextRole.SECONDARY)` or the style class `type-secondary` gives the size each platform uses for that role and follows the system's text size. The roles an app usually needs are `BODY` for running text, `SECONDARY` for the line under a title, `SECTION` for the header above a group, `CAPTION` for small notes, `TITLE_3` for a heading inside a card, `EMPHASIS` for a line that stands out and `DISPLAY` for the title of an empty state. Only `EMPHASIS` and `TITLE_3` carry a weight, semibold or medium as each platform has it. There is no shared word for other weights yet, so the text page of the sampler sets them per platform. AtlantaFX's size classes `title-1` to `title-4`, `text-caption` and `text-small` are not sized for either platform and will go in a later major release. Its color classes `text-muted`, `text-subtle`, `accent`, `success` and `danger` stay and are the way to tint a text.

Colors come from the tokens. `-color-fg-default`, `-color-fg-muted` and `-color-fg-subtle` are the three levels of text, `-color-border-default` and `-color-border-muted` the lines, `-color-danger-fg` and `-color-success-fg` status text. An app that paints its own surface takes `-color-bg-default` for one that sits on the page and `-color-bg-subtle` for one behind it. The values differ by platform and scheme, the meaning does not.

Spacing is the same on both platforms: 16 px from the page's edges and between unrelated blocks, 8 px between related items. These are plain numbers, as JavaFX looks up colors only.

Corners follow each platform's shape scale. They are not tokens either, so an app writes the number its platform uses, or compiles the SCSS with its own scale:

| Step | iOS | Android |
|---|---|---|
| small | 6 px | 8 px |
| medium | 10 px | 12 px |
| medium increased | 10 px | 20 px |
| large | 18 px | 28 px |
| full | 999 px | 999 px |

The accent has two paths, described under Theming. The CSS line on `.root` takes the color as given, keeps the stock neutrals and on Android the baseline containers, which suits an app that wants its color on the controls and nothing more. `MobileTheme.setAccent(color)` also derives the readable text tone on iOS and the whole Material scheme on Android, neutrals included, which suits an app that wants its color to carry through the surfaces as Android's dynamic color does.

The root carries `:ios` or `:android`, and `:dark` in the dark scheme. An app uses them for idioms only, where the two platforms draw a thing differently rather than in other colors, such as the sampler's catalog tiles: a white glyph on a rounded square of a system color as in iOS's Settings, Material's leading icon in a circle of secondaryContainer on Android. A color or size that differs by platform belongs in the tokens and roles above, which the themes already set per platform.
