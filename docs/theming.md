# Theming and styling

How an app changes its look, from one call to a stylesheet of its own. The steps build on each other, and most apps stop after the second. The full tables are in the [mobilefx-styles README](../mobilefx-styles/README.md) and the [CSS reference](../mobilefx-controls/docs/css-reference.md).

```mermaid
flowchart LR
    a["1 The platform's stock look<br/>nothing to do"] --> b["2 Settings of the theme<br/>accent, light and dark, motion"]
    b --> c["3 The shared vocabulary<br/>text roles, color roles, style classes"]
    c --> d["4 The app's own stylesheet<br/>rules on top of the theme"]
    d --> e["5 The theme's SCSS<br/>built with other values"]
```

## 1. The stock look

A `MobileApplication` installs the theme by itself: the iOS stylesheet on an iPhone, the Android one on an Android phone, light or dark as the system is set, with the stock colors (systemBlue, Material 3's baseline purple), the system's text size and its reduced motion setting. On the desktop it is the Android theme unless `-Dmobilefx.controls.platform=ios` is set.

## 2. Settings of the theme

All of them are static properties of `MobileTheme` and can change while the app runs.

```java
MobileTheme.setAccent(Color.web("#E96E38"));                 // one brand color
MobileTheme.setAccent(Color.web("#C4501B"), Color.web("#F08A5D")); // another seed for dark
MobileTheme.setAppearance(MobileTheme.Appearance.DARK);     // SYSTEM, LIGHT or DARK
MobileTheme.setAnimations(MobileTheme.Animations.REDUCED);  // SYSTEM, FULL, REDUCED, CROSS_FADE or OFF
MobileTheme.setPlatform(MobileOs.IOS);                      // the other platform's look, e.g. for a preview
```

The accent does different things on the two platforms, as the platforms do. On Android the seed becomes a whole Material 3 color scheme, neutrals included, the way Android's dynamic color derives one. On iOS it is the tint as given, for text and fills, and the system's grays stay. A light brand color is hard to read as text on a white iOS page, so pass a darker seed for the light scheme. `setAccent(null)` brings the stock colors back.

`MobileTheme.darkProperty()` tells the app's code whether the theme draws dark now.

## 3. The shared vocabulary

An app's own screens use the same words on both platforms, and each theme renders them its way. A screen written with them looks native on both and follows light and dark, the accent and the text size without any code.

**Text takes a role, not a font size.** `TextRole.BODY.apply(label)` or the style class `type-body`. The roles an app usually needs: `BODY` for running text, `SUBHEADLINE` for the line under a title, `TITLE_SMALL` for the header above a group, `CAPTION_1` for small notes, `TITLE_3` for a heading inside a card, `HEADLINE` for a line that stands out. A text with a role follows the system's text size. A font size in px or `setFont` does not.

**Colors come from roles**, named after Material 3's on both platforms. On iOS each holds the UIKit system color that plays the same part.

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

**Style classes** name the variants. `Styles` has them as constants.

| Class | On | Effect |
|---|---|---|
| `page`, `page grouped` | a region | the page's background, the gray of a grouped iOS table with `grouped` |
| `card`, plus `outlined` or `elevated` | a region | a rounded surface for related content |
| `accent`, `tonal`, `elevated`, `flat`, `destructive`, `success` | a `Button` | the button's variant |
| `small`, `large` | a `Button` | one size step down or up |
| `filled` | a `TextField` | Material's filled field on Android |
| `text-muted` | a `Label` | secondary text color |
| `dark-scheme`, `light-scheme` | a container | the other scheme for this part of the screen |

Spacing is the same on both: 16 px from the page's edges and between unrelated blocks, 8 px between related items.

## 4. The app's own stylesheet

Rules of the app go on top of the theme, in a stylesheet added to the root (`root.getStylesheets().add(...)`). Three things make them fit both platforms:

- The root of the scene carries `:ios` or `:android`, and `:dark` while the theme draws dark, so a rule can differ where the app truly needs it:

  ```css
  .my-header { -fx-background-color: -color-surface-container-highest; }
  .root:ios .my-header { -fx-background-radius: 10; }
  .root:android .my-header { -fx-background-radius: 12; }
  ```

- A role can be set like any looked-up color, the dark value inside the media query:

  ```css
  .root { -color-primary: #E96E38; }
  @media (prefers-color-scheme: dark) {
      .root { -color-primary: #F08A5D; }
  }
  ```

  This sets exactly that role. On Android the containers keep their stock tones, so `MobileTheme.setAccent` is the way to change the accent there.

- The controls' own CSS properties start with `-mobile-` and are listed in the CSS reference with the tokens an app may rely on. Other tokens of the themes belong to their controls and may change.

Before adding a rule, check it against [Performance](performance.md): corners with different radii, borders that differ per side on rounded corners, effects and opacity below 1 are what make a scrolling page slow.

A part of a screen can take the other scheme, such as a dark panel over a camera picture on a light page: the style class `dark-scheme` on a container sets the dark colors inside it, whatever the scene's scheme, and overlays shown from inside follow. The class sets the colors only. The container's background is the app's to set.

## 5. The theme's SCSS

Sizes, radii and paddings are not tokens, since JavaFX looks up colors only. An app that wants another shape scale or density for a whole platform compiles the SCSS of `mobilefx-styles` with its own values for the variables that `src/ios.scss` and `src/android.scss` pass on, and sets the result as its stylesheet. That is a fork of the theme to keep up with releases, so most brands are better served by steps 2 to 4.

## What does not follow by itself

- A color written as a number (`#333`, `Color.GRAY`) stays that color in dark. Use a role.
- A node that draws in code, e.g. on a `Canvas` or with the materials of a `SubScene`, gets its colors as styleable properties of its own (a `StyleableObjectProperty<Color>` in its `getCssMetaData()`), set to roles in the app's stylesheet (`.my-chart { -my-line-color: -color-primary; }`), and binds or redraws from them. CSS then updates them with the theme.
- A font size in px stays that size at the system's largest text. Use a `TextRole`.
- A fixed height around text clips it at larger text sizes. Let the text set the height.
- An icon of the app's own draws in the theme's color and size when it is an `Icon` (`Icon.ofPath(name, text, svgPath)` for a path in a 24 by 24 box), not when it is an image.
