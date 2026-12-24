# Theming and styling

An app can change its look with a single call, for example to set the accent color, or with a custom stylesheet. The steps below build on each other, and most apps only need the first two. The full tables are in the [mobilefx-styles README](../mobilefx-styles/README.md) and the [CSS reference](../mobilefx-controls/docs/css-reference.md).

```mermaid
flowchart LR
    a["1 The platform's stock look<br/>nothing to do"] --> b["2 Settings of the theme<br/>accent, light and dark, motion"]
    b --> c["3 The shared vocabulary<br/>text roles, color roles, style classes"]
    c --> d["4 The app's own stylesheet<br/>rules on top of the theme"]
    d --> e["5 The theme's SCSS<br/>built with other values"]
```

## 1. The stock look

The theme is installed automatically for a _MobileApplication_. An iPhone uses the iOS stylesheet and an Android phone uses the Android one, in light or dark depending on the system setting. On the desktop the default is the Android theme unless `-Dmobilefx.style=ios` is set.

The stock colors are systemBlue on iOS and the baseline purple of Material 3 on Android. The theme also follows the text size and the reduced motion setting of the system.

## 2. Settings of the theme

All settings of the theme are static methods of `MobileTheme`, and they can change while the app is running:

```java
MobileTheme.setAccent(Color.web("#E96E38"));                 // one brand color
MobileTheme.setAccent(Color.web("#C4501B"), Color.web("#F08A5D")); // a separate color for dark mode
MobileTheme.setAppearance(MobileTheme.Appearance.DARK);     // SYSTEM, LIGHT, or DARK
MobileTheme.setAnimations(MobileTheme.Animations.REDUCED);  // SYSTEM, FULL, REDUCED, CROSS_FADE, or OFF
MobileTheme.setPlatform(MobileOs.IOS);                      // the look of the other platform, e.g., for a preview
```

### Accent

The accent works differently on the two platforms:

- Android: the color becomes the seed of a whole Material 3 color scheme, including the neutrals. This is similar to the dynamic color of Android.
- iOS: the color is used exactly as given as the tint of text and fills. The grays of the system stay.

A light brand color is hard to read as text on a white iOS page, so pass a darker color for the light scheme. `clearAccent()` restores the stock colors.

### Appearance

An appearance that was set with `setAppearance` only lasts until the app ends. Call `MobileFx.persistAppearance()` once at startup to restore the last choice of the user and to save every later change.

The app can check `MobileTheme.darkProperty()` to find out whether the theme is currently dark.

### Fonts

`setFontFamily` replaces the fonts of the theme in every control. Load the font files first, because JavaFX draws an unknown family in the system font:

```java
Font.loadFont(App.class.getResourceAsStream("Inter-Regular.ttf"), 12);
Font.loadFont(App.class.getResourceAsStream("Inter-Medium.ttf"), 12);
Font.loadFont(App.class.getResourceAsStream("Inter-Bold.ttf"), 12);
MobileTheme.setFontFamily("Inter", "Inter Medium");
```

The second name is the family of the medium weight, which Android uses for buttons, tabs, and titles. With `setFontFamily("Inter")` this text is regular instead. On iOS medium text is always regular. Bold text uses the bold font of the first family.

`setFontFamily(null, null)` restores the fonts of the theme.

## 3. The shared vocabulary

The theme has text roles, color roles, and style classes that are the same on both platforms. A screen that uses them looks native on both platforms, and it follows light and dark, the accent, and the text size without any extra code.

### Text roles

Text gets a role instead of a font size, either with `TextRole.BODY.apply(label)` or with the style class `type-body`. Text with a role follows the text size of the system. Text with a font size in px or a `setFont` call does not.

These are the roles that an app usually needs:

| Role | For |
|---|---|
| `BODY` | running text |
| `SUBHEADLINE` | the line under a title |
| `TITLE_SMALL` | the header above a group |
| `CAPTION_1` | small notes |
| `TITLE_3` | a heading inside a card |
| `HEADLINE` | a line that stands out |

### Color roles

The color roles are named after the roles of Material 3 on both platforms. On iOS each role holds the UIKit system color with the same purpose.

| Role | For |
|---|---|
| `-color-surface` | the page |
| `-color-on-surface` | text and icons |
| `-color-on-surface-variant` | secondary text |
| `-color-outline` | tertiary text, outlines |
| `-color-outline-variant` | dividers |
| `-color-primary`, `-color-on-primary` | the accent and what is drawn on it |
| `-color-surface-container-highest` | a card on a plain page |
| `-color-error`, `-color-success`, `-color-warning` | status text and fills |
| `-color-tint-red` to `-color-tint-gray` | thirteen named hues for tags, icons, and chart series |

### Style classes

The style classes select a variant of a control or a region. `Styles` has most of them as constants.

| Class | On | Effect |
|---|---|---|
| `page`, `page grouped` | a region | the background of the page, or the gray of a grouped iOS table with `grouped` |
| `card`, plus `outlined` or `elevated` | a region | a rounded surface for related content |
| `accent`, `tonal`, `elevated`, `flat`, `destructive`, `success` | a `Button` | the variant of the button |
| `small`, `large` | a `Button` | one size step down or up |
| `filled` | a `TextField` | the filled field of Material, only on Android |
| `text-muted` | a `Label` | secondary text color |
| `dark-scheme`, `light-scheme` | a container | the other scheme for this part of the screen |

### Spacing

Spacing is the same on both platforms: 16 px from the edges of the page and between unrelated blocks, and 8 px between related items.

## 4. The app's own stylesheet

Custom rules go on top of the theme, in a stylesheet that is added to the root (`root.getStylesheets().add(...)`). A few things help to make them fit both platforms:

- The root of the scene has the pseudo-class `:ios` or `:android`, and also `:dark` while the theme is dark. Rules can use them where the platforms should differ:

  ```css
  .my-header { -fx-background-color: -color-surface-container-highest; }
  .root:ios .my-header { -fx-background-radius: 10; }
  .root:android .my-header { -fx-background-radius: 12; }
  ```

- A role can be set like any looked-up color. The dark value goes inside the media query:

  ```css
  .root { -color-primary: #E96E38; }
  @media (prefers-color-scheme: dark) {
      .root { -color-primary: #F08A5D; }
  }
  ```

  This sets exactly this one role. On Android the containers keep their stock tones, so an Android app should change the accent with `MobileTheme.setAccent` instead.

- There is no setting for the neutral colors. `setAccent` tints the neutrals of Android only slightly and leaves the grays of iOS as they are. An app with custom surface colors sets the surface roles for light and dark:

  ```css
  .root {
      -color-surface: #F4F4F2;
      -color-surface-container-low: #FFFFFF;
      -color-surface-container: #FFFFFF;
      -color-surface-container-high: #FFFFFF;
      -color-surface-container-highest: #E6E6E3;
      -color-on-surface: #1C1C1A;
      -color-on-surface-variant: #5C5C58;
      -color-outline: #8E8E89;
      -color-outline-variant: #D2D2CE;
      -color-list-grouped-background: #F4F4F2;
      -color-list-cell: #FFFFFF;
      -color-inverse-surface: #30302E;
      -color-inverse-on-surface: #F4F4F2;
  }
  @media (prefers-color-scheme: dark) {
      .root {
          -color-surface: #121211;
          -color-surface-container-low: #1E1E1C;
          -color-surface-container: #1E1E1C;
          -color-surface-container-high: #1E1E1C;
          -color-surface-container-highest: #33332F;
          -color-on-surface: #F4F4F2;
          -color-on-surface-variant: #B4B4AE;
          -color-outline: #85857F;
          -color-outline-variant: #3E3E3A;
          -color-list-grouped-background: #121211;
          -color-list-cell: #1E1E1C;
          -color-inverse-surface: #E6E6E3;
          -color-inverse-on-surface: #30302E;
      }
  }
  ```

- The CSS properties of the library start with `-mobile-`. The CSS reference lists them, together with the tokens that an app may rely on. All other tokens belong to a specific control and may change.

Check new rules against [Performance](performance.md). A scrolling page gets slow with corners that have different radii, borders that differ per side on rounded corners, effects, and opacity below 1.

### A dark part of a light screen

A part of a screen can use the other scheme, for example a dark panel over a camera picture on a light page. The style class `dark-scheme` on a container sets the dark colors for everything inside, and for overlays that are shown from inside the container. `light-scheme` does the same for light colors.

The class only sets the colors, so the app still has to set the background of the container.

## 5. The theme's SCSS

Sizes, radii, and paddings are not tokens, because JavaFX only looks up colors. An app that needs different shapes or a different density for a whole platform can compile the SCSS of `mobilefx-styles` with other values for the variables in `src/ios.scss` and `src/android.scss`. It then sets the result as the stylesheet.

This is a fork of the theme, and it has to keep up with releases. Most brands are therefore better served by steps 2 to 4.

## What does not follow by itself

- A color written as a value (`#333`, `Color.GRAY`) stays the same in dark mode. Use a role instead.
- A node that draws in code, for example on a `Canvas` or with the materials of a `SubScene`, needs styleable properties for its colors (a `StyleableObjectProperty<Color>` in `getCssMetaData()`). The stylesheet of the app sets them to roles (`.my-chart { -my-line-color: -color-primary; }`), and the node binds to them or redraws when they change. CSS then updates them with the theme.
- A font size in px ignores the text size of the system. Use a `TextRole` instead.
- A fixed height around text cuts the text off at larger text sizes. Let the text set the height.
- Custom icons use the color and the size of the theme if they are an `Icon`, but not if they are images. `Icon.ofPath(name, text, svgPath)` creates an icon from a path in a 24 by 24 box.
