# mobile-styles

The SCSS of the iOS and Android themes of mobile-controls. `src/ios.scss` and `src/android.scss` compile into `ios.css` and `android.css` in `mobile-controls/src/main/resources/us/hebi/graalvm/mobile/controls/theme`, which are committed and must not be edited by hand. Each holds light and dark: the light colour tokens on `.root`, the dark ones under `@media (prefers-color-scheme: dark)`, so the scene's colour scheme picks one at run time.

`src/atlantafx` is `styles/src` of AtlantaFX (MIT, see `src/atlantafx/LICENSE`) at commit 016bcce88a309058ddd1e334761772fd460a0f04 of github.com/ennerf/atlantafx (branch native-metadata, its styles are those of mkpaz/atlantafx before the modular theme loading of da8ab50), unchanged. Its components are used as they are, `src/mobile` replaces its compile-time palettes and `$darkMode` choices with tokens and adds the touch sizes, fonts and the controls of mobile-controls. The style classes an app picks, such as `card`, `outlined` or `fab`, are listed with their controls in [mobile-controls/README.md](../mobile-controls/README.md).

```
mvn generate-resources -pl mobile-styles
```

## Theming

The colours are AtlantaFX's looked-up colours and follow its naming, so a library or an app stylesheet written for AtlantaFX works unchanged: global roles like `-color-fg-default`, `-color-bg-subtle`, `-color-border-default` or `-color-danger-fg`, and component colours like `-color-button-bg`. Both themes define all of them, in light and dark.

What AtlantaFX has no role for joins the same namespace. `-color-accent` is the seed of the accent, and the accent scale and roles (`-color-accent-fg`, `-color-accent-emphasis`, `-color-accent-subtle`, ...) derive from it. `-color-bg-pressed` is the overlay of a pressed row or button, `-color-bg-hover`, `-color-bg-hover-raised` and `-color-bg-selected` are what AtlantaFX's components get for hover and a neutral selection, `-color-scrim` is the dim behind sheets and dialogs, `-color-switch-track` the track of a switch that is off. `-color-neutral-muted` is the fill under plain buttons. A new control names its own colours `-color-<control>-<part>`.

Branding is one line in the app's stylesheet:

```css
.root { -color-accent: #E96E38; }
```

Light or dark is the scene's colour scheme, which `MobileTheme` sets from the system or from the app's choice, and the dark tokens follow it. The root of each scene carries `:ios` or `:android`, so an app's rule can differ by platform, e.g. `.root:ios .my-header { ... }`.

CSS properties of the library start with `-mobile-`. `-mobile-motion` is `ios` or `android` and picks how the skins and the shell move, UIKit's springs or Material's curves. The themes set it on every node, since JavaFX inherits a property only from the nearest styled ancestor.

Sizes, radii, paddings and border widths are not tokens, as JavaFX looks up colours only. An app overrides the rule itself, or compiles the SCSS with its own values for the `!default` variables that `src/ios.scss` and `src/android.scss` pass to AtlantaFX's `settings/config`, the radius scale in `mobile/_shape.scss` and each component's partial.
