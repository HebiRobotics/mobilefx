# Documentation

Start with the [README](../README.md) to learn what MobileFX is. The pages below go into more detail.

## Using it

| Page | For |
|---|---|
| [App guidelines](app-guidelines.md) | the rules for app code, building, and tests that are easy to get wrong |
| [Getting started](getting-started.md) | from a checkout of this repository to a separate app on the desktop, an Android phone, and an iPhone |
| [Components](components.md) | every control, its counterpart in UIKit, SwiftUI, Compose, and Flutter, and what is not covered |
| [Controls reference](../mobilefx-controls/README.md) | which control to use, and a page for each family of controls with examples |
| [Theming and styling](theming.md) | the accent color, light and dark mode, text roles, color roles, and custom stylesheets |
| [Services](services.md) | settings, secure storage, sensors, camera, location, files, and network |
| [Testing an app](testing.md) | headless JUnit tests that tap, swipe, and step time |
| [Performance](performance.md) | what makes a page slow on a phone and how to find it |
| [Coming from desktop JavaFX](from-desktop-javafx.md) | what differs on a phone |
| [Troubleshooting](troubleshooting.md) | messages and symptoms, grouped by where they show |
| [Limitations](limitations.md) | what is not supported, and where the screen readers differ from native |

## Building and shipping

| Page | For |
|---|---|
| [Your own project](your-own-project.md) | the pom of an app, the versions that belong together, and the build commands |
| [Building for Android and iOS](building.md) | the toolchains and the host projects |
| [The JavaFX host](host.md) | what the host does at runtime: launch, system bars, back action, files and links, software keyboard, start parameters, and locales |
| [Store publishing](store-publishing.md) | Google Play and TestFlight |
| [Kiosk mode](kiosk.md) | running an app on the whole screen of a touch panel, such as on a Raspberry Pi 5, with a software keyboard drawn by JavaFX |

## How it works

| Page | For |
|---|---|
| [Architecture](architecture.md) | the theme, the layers of the scene, the phases of a frame, touch, text input, the hosts, and rendering |
| [Modules](modules.md) | what each module of the repository is for, and which packages are API |
| [Writing a module with native code](native-modules.md) | how a jar brings native code, Android classes, permissions, and `Info.plist` entries |
| [CSS reference](../mobilefx-controls/docs/css-reference.md) | the color tokens and the CSS properties of the controls |
| [Styles README](../mobilefx-styles/README.md) | all color roles, and how to build the themes from SCSS |
| [Pulse notes](../mobilefx-controls/docs/architecture.md), [decisions and measurements](../mobilefx-controls/docs/README.md) | notes for people who change the controls |
