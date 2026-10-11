# mobile-styles

The SCSS of the iOS and Android themes of mobile-controls. `src/ios.scss` and `src/android.scss` compile into `ios.css` and `android.css` in `mobile-controls/src/main/resources/us/hebi/graalvm/mobile/controls/theme`, which are committed and must not be edited by hand. Each holds light and dark: the light colour tokens on `.root`, the dark ones under `@media (prefers-color-scheme: dark)`, so the scene's colour scheme picks one at run time.

`src/atlantafx` is `styles/src` of AtlantaFX (MIT, see `src/atlantafx/LICENSE`) at commit 016bcce88a309058ddd1e334761772fd460a0f04 of github.com/ennerf/atlantafx (branch native-metadata, its styles are those of mkpaz/atlantafx before the modular theme loading of da8ab50), unchanged. Its components are used as they are, `src/mobile` replaces its compile-time palettes and `$darkMode` choices with tokens and adds the touch sizes, fonts and the controls of mobile-controls.

```
mvn generate-resources -pl mobile-styles
```
