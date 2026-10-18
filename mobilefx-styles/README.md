# mobilefx-styles

The SCSS of the iOS and Android themes of mobilefx-controls. `src/ios.scss` and `src/android.scss` compile into `ios.css` and `android.css` in `mobilefx-controls/src/main/resources/us/hebi/mobile/ui/controls/theme`, which are committed and must not be edited by hand. Each holds light and dark: the light colour tokens on `.root`, the dark ones under `@media (prefers-color-scheme: dark)`, so the scene's colour scheme picks one at run time.

`src/atlantafx` is `styles/src` of AtlantaFX (MIT, see `src/atlantafx/LICENSE`) at commit 016bcce88a309058ddd1e334761772fd460a0f04 of github.com/ennerf/atlantafx (branch native-metadata, its styles are those of mkpaz/atlantafx before the modular theme loading of da8ab50), unchanged. Its components are used as they are, `src/mobile` replaces its compile-time palettes and `$darkMode` choices with tokens and adds the touch sizes, fonts and the controls of mobilefx-controls. The style classes an app picks, such as `card`, `outlined` or `fab`, are listed with their controls in [mobilefx-controls/README.md](../mobilefx-controls/README.md).

```
mvn generate-resources -pl mobilefx-styles
```

## Theming

The colours are AtlantaFX's looked-up colours and follow its naming, so a library or an app stylesheet written for AtlantaFX works unchanged: global roles like `-color-fg-default`, `-color-bg-subtle`, `-color-border-default` or `-color-danger-fg`, and component colours like `-color-button-bg`. Both themes define all of them, in light and dark. The [CSS reference](../mobilefx-controls/docs/css-reference.md) lists every token and where the themes declare it, and the library's `-mobile-` properties.

What AtlantaFX has no role for joins the same namespace. `-color-accent` is the seed of the accent, and the accent scale and roles (`-color-accent-fg`, `-color-accent-emphasis`, `-color-accent-subtle`, ...) derive from it. `-color-bg-pressed` is the overlay of a pressed row or button, `-color-bg-hover`, `-color-bg-hover-raised` and `-color-bg-selected` are what AtlantaFX's components get for hover and a neutral selection, `-color-scrim` is the dim behind sheets and dialogs, `-color-switch-track` the track of a switch that is off. `-color-neutral-muted` is the fill under plain buttons. A new control names its own colours `-color-<control>-<part>`.

Branding is one line in the app's stylesheet:

```css
.root { -color-accent: #E96E38; }
```

The accent has three tokens. `-color-accent` fills: buttons, switches, the slider, a selected tab's pill. `-color-accent-fg` draws text and strokes in the accent: links, flat buttons, a selected tab's label, check marks. It follows `-color-accent` unless the app sets it, which a light accent needs for readable text. `-color-fg-on-accent` is the label, icon or mark on an accent fill: a filled button's text, a selected chip, the mark in a checked box, the selected day. It is AtlantaFX's `-color-fg-emphasis` (its fg-onEmphasis, which success and danger fills keep), so an app with a light accent sets it next to `-color-accent`. HEBI's Field Orange is about 3:1 on white, short of the 4.5:1 for text, so its text takes a darker orange in the light scheme and the accent itself in the dark one; its fills keep white labels as iOS's own tints do:

```css
.root { -color-accent: #E96E38; -color-accent-fg: #B5501F; }

@media (prefers-color-scheme: dark) {
    .root { -color-accent-fg: #E96E38; }
}
```

`MobileTheme.setAccent(color)` of mobilefx-controls does this from code and goes further on Android: it derives a Material 3 scheme from the seed, the primary palette at the seed's own chroma as Material's fidelity scheme keeps a brand colour, the others as the tonal spot scheme of Android's dynamic colour, and sets `-color-accent` to its primary, `-color-fg-on-accent` to onPrimary, `-color-accent-subtle` to primaryContainer, `-color-accent-muted` to inversePrimary, `-color-neutral-muted` to secondaryContainer, and the surfaces, outlines and `-color-base-*` scale to the seed's neutral palettes, so the stock purple tint goes with it. On iOS it sets only `-color-accent` to the seed, `-color-accent-fg` to the seed darkened until it reaches 4.5:1 on the grey page (the seed itself in dark where it reaches that on a cell), and `-color-fg-on-accent` to white as on UIKit's filled buttons, black only on a tint where white falls below 3:1. Its tokens come in a scene stylesheet before the app's own, so an app's rule for a token still wins. The CSS line above keeps the stock neutrals and takes the colour exactly as given.

On iOS `-color-bg-default` is the white of a grouped cell and `-color-bg-subtle` the grey page behind it, where AtlantaFX's `-color-bg-default` is the page itself, so a component written for AtlantaFX that paints its background with it stands out white on an iOS page.

Light or dark is the scene's colour scheme, which `MobileTheme` sets from the system or from the app's choice, and the dark tokens follow it. The root of each scene carries `:ios` or `:android`, so an app's rule can differ by platform, e.g. `.root:ios .my-header { ... }`.

CSS properties of the library start with `-mobile-`. `-mobile-motion` is `ios` or `android` and picks how the skins and the shell move, UIKit's springs or Material's curves. The themes set it on every node, since JavaFX inherits a property only from the nearest styled ancestor.

Android's motion follows one of Compose Material3's motion schemes, chosen with `MobileTheme.androidMotionProperty()`: `STANDARD` (the default, as Compose's `MaterialTheme`) and `EXPRESSIVE` move with Material's spatial and effects springs, `VIEWS` keeps the easing durations and curves of Material Components (Views). Bottom sheets and progress indicators keep their curves in every scheme, as Compose does. The root of each scene gets `:motion-standard`, `:motion-expressive` or `:motion-views` for the themes' transitions, which can only approximate a spring with a duration and a cubic-bezier, and every node gets `-mobile-motion-scheme` for the skins, so an app's stylesheet can give a part of the scene another scheme, e.g. `.my-pane, .my-pane * { -mobile-motion-scheme: views; }`. That part keeps the root's transitions. iOS ignores the scheme.

Sizes, radii, paddings and border widths are not tokens, as JavaFX looks up colours only. An app overrides the rule itself, or compiles the SCSS with its own values for the `!default` variables that `src/ios.scss` and `src/android.scss` pass to AtlantaFX's `settings/config`, the radius scale in `mobile/_shape.scss` and each component's partial.
