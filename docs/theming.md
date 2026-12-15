# Theming and styling

This page shows how an app changes its look, from a single call to a stylesheet of its own. The steps build on each other, and most apps stop after the second one. The full tables are in the [mobilefx-styles README](../mobilefx-styles/README.md) and the [CSS reference](../mobilefx-controls/docs/css-reference.md).

```mermaid
flowchart LR
    a["1 The platform's stock look<br/>nothing to do"] --> b["2 Settings of the theme<br/>accent, light and dark, motion"]
    b --> c["3 The shared vocabulary<br/>text roles, color roles, style classes"]
    c --> d["4 The app's own stylesheet<br/>rules on top of the theme"]
    d --> e["5 The theme's SCSS<br/>built with other values"]
```

## 1. The stock look

A _MobileApplication_ installs the theme by itself. It uses the iOS stylesheet on an iPhone and the Android one on an Android phone, in light or dark depending on the system setting. The theme starts with the stock colors (systemBlue and Material 3's baseline purple), the system's text size, and its reduced motion setting. On the desktop the default is the Android theme unless `-Dmobilefx.style=ios` is set.

## 2. Settings of the theme

All theme settings are static properties of `MobileTheme`, and they can change while the app runs.

```java
MobileTheme.setAccent(Color.web("#E96E38"));                 // one brand color
MobileTheme.setAccent(Color.web("#C4501B"), Color.web("#F08A5D")); // another seed for dark
MobileTheme.setAppearance(MobileTheme.Appearance.DARK);     // SYSTEM, LIGHT or DARK
MobileTheme.setAnimations(MobileTheme.Animations.REDUCED);  // SYSTEM, FULL, REDUCED, CROSS_FADE or OFF
MobileTheme.setPlatform(MobileOs.IOS);                      // the other platform's look, e.g. for a preview
```

The accent does different things on the two platforms, because the platforms themselves treat it differently. On Android the seed becomes a whole Material 3 color scheme, including the neutrals, in the same way as Android's dynamic color derives one. On iOS the accent is used as the tint for text and fills exactly as given, and the system's grays stay. A light brand color is hard to read as text on a white iOS page, so pass a darker seed for the light scheme. `setAccent(null)` brings the stock colors back.

An appearance set with `setAppearance` lasts until the app ends. Call `MobileFx.persistAppearance()` once at startup to restore the appearance the user chose last and to save every later change.

A font set by the app replaces the theme fonts in every control. Load its faces first, because JavaFX draws an unknown family in the system font.

```java
Font.loadFont(App.class.getResourceAsStream("Inter-Regular.ttf"), 12);
Font.loadFont(App.class.getResourceAsStream("Inter-Medium.ttf"), 12);
Font.loadFont(App.class.getResourceAsStream("Inter-Bold.ttf"), 12);
MobileTheme.setFontFamily("Inter", "Inter Medium");
```

The second name is the family of the medium face. Android uses the medium face for buttons, tabs, and titles. With `setFontFamily("Inter")` this text draws in the regular face. On iOS medium text always draws in the regular face. Bold text uses the bold face of the first family. `setFontFamily(null, null)` brings the theme's fonts back.

`MobileTheme.darkProperty()` tells the app's code whether the theme currently draws dark.

## 3. The shared vocabulary

An app's own screens use the same vocabulary on both platforms, and each theme renders it in its own way. A screen written with this vocabulary looks native on both platforms, and it follows light and dark, the accent, and the text size without any extra code.

**Text takes a role, not a font size.** A role is set with `TextRole.BODY.apply(label)` or with the style class `type-body`. These are the roles an app usually needs: `BODY` for running text, `SUBHEADLINE` for the line under a title, `TITLE_SMALL` for the header above a group, `CAPTION_1` for small notes, `TITLE_3` for a heading inside a card, and `HEADLINE` for a line that stands out. Text with a role follows the system's text size, while a font size in px or a `setFont` call does not.

**Colors come from roles**, which are named after Material 3's roles on both platforms. On iOS each role holds the UIKit system color with the same purpose.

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
| `-color-tint-red` to `-color-tint-gray` | thirteen named hues for tags, icons, chart series |

**Style classes** name the variants, and `Styles` has them as constants.

| Class | On | Effect |
|---|---|---|
| `page`, `page grouped` | a region | the page's background, the gray of a grouped iOS table with `grouped` |
| `card`, plus `outlined` or `elevated` | a region | a rounded surface for related content |
| `accent`, `tonal`, `elevated`, `flat`, `destructive`, `success` | a `Button` | the button's variant |
| `small`, `large` | a `Button` | one size step down or up |
| `filled` | a `TextField` | Material's filled field on Android |
| `text-muted` | a `Label` | secondary text color |
| `dark-scheme`, `light-scheme` | a container | the other scheme for this part of the screen |

Spacing is the same on both platforms. We use 16 px from the page's edges and between unrelated blocks, and 8 px between related items.

## 4. The app's own stylesheet

The app's own rules go on top of the theme, in a stylesheet added to the root (`root.getStylesheets().add(...)`). Three things help them fit both platforms:

- The root of the scene carries the pseudo-class `:ios` or `:android`, and also `:dark` while the theme draws dark. A rule can use them where the app needs the platforms to differ:

  ```css
  .my-header { -fx-background-color: -color-surface-container-highest; }
  .root:ios .my-header { -fx-background-radius: 10; }
  .root:android .my-header { -fx-background-radius: 12; }
  ```

- A role can be set like any looked-up color, with the dark value inside the media query:

  ```css
  .root { -color-primary: #E96E38; }
  @media (prefers-color-scheme: dark) {
      .root { -color-primary: #F08A5D; }
  }
  ```

  This sets exactly that one role. On Android the containers keep their stock tones, so an Android app changes the accent with `MobileTheme.setAccent`.

- There is no neutral seed. `setAccent` tints Android's neutrals only slightly and leaves iOS's grays as they are. An app with custom surface colors sets the surface roles for light and dark:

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

- The controls' own CSS properties start with `-mobile-`. The CSS reference lists them, together with the tokens that an app may rely on. All other tokens of the themes belong to their controls and may change.

Before adding a rule, check it against [Performance](performance.md). Corners with different radii, borders that differ per side on rounded corners, effects, and opacity below 1 are what make a scrolling page slow.

A part of a screen can use the other scheme, for example a dark panel over a camera picture on a light page. The style class `dark-scheme` on a container sets the dark colors inside it, whatever the scene's scheme is, and overlays shown from inside the container follow it. The class sets only the colors, so the app still sets the container's background itself.

## 5. The theme's SCSS

Sizes, radii, and paddings are not tokens, because JavaFX looks up only colors. An app that wants another shape scale or density for a whole platform can compile the SCSS of `mobilefx-styles` with its own values for the variables passed on by `src/ios.scss` and `src/android.scss`. It then sets the result as its stylesheet. That is a fork of the theme, and it has to keep up with releases. So most brands are better served by steps 2 to 4.

## What does not follow by itself

- A color written as a number (`#333`, `Color.GRAY`) stays that color in dark mode. Use a role instead.
- A node that draws in code, for example on a `Canvas` or with the materials of a `SubScene`, needs its colors as styleable properties of its own (a `StyleableObjectProperty<Color>` in its `getCssMetaData()`). The app's stylesheet sets them to roles (`.my-chart { -my-line-color: -color-primary; }`), and the node binds to them or redraws from them. CSS then updates them with the theme.
- A font size in px stays that size at the system's largest text size. Use a `TextRole` instead.
- A fixed height around text clips the text at larger text sizes. Let the text set the height.
- The app's own icons draw in the theme's color and size when they are an `Icon` (`Icon.ofPath(name, text, svgPath)` for a path in a 24 by 24 box), but not when they are images.
