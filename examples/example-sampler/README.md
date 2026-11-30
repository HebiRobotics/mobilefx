# example-sampler

An app that shows every control of mobilefx-controls and the stock JavaFX controls a phone app commonly uses in the iOS and Android themes. It is the same app on the phones and in a phone-sized window on the desktop. Its Showcase tab, the first one, switches between the iOS and the Material look and opens the demo apps: Live Charts, 3D Viewer, Robot Teleop, Native Maps and Native Camera as cards, followed by App Screens (starting with Onboarding) and Platform & Navigation. Its Components tab lists the pages by group, Controls, Lists and content, Navigation and overlays and Styles, beside the page that shows, or alone with the page pushed above it, and has a search. The Settings tab is a phone's settings screen for the look and the motion, the host's frame counter, and the app's version and what it is.

The sampler is a `MobileApplication` of `mobilefx-host`, `us.hebi.mobilefx.sampler.Sampler`, and takes its build from `examples/pom.xml` like the other JavaFX example apps. It is not installed into the local Maven repository. HEBI's photos, clip, model and pictures that it shows are in the `assets` module, under their own [LICENSE](assets/LICENSE).

## On the desktop

The main class runs from the IDE, or from the repository's root with `mvn compile exec:java -pl examples/example-sampler` once `mvn install -DskipTests -pl examples/example-sampler -am` has installed the libraries it uses. Since it is not an `Application`, JavaFX logs "Unsupported JavaFX configuration: classes were loaded from 'unnamed module'" at launch, which is expected and harmless. The desktop gets the Android theme unless `-Dmobilefx.controls.platform=ios` asks for the iOS one, `-Dmobilefx.sampler.mode=dev` starts it in dev mode, and in dev mode `-Dmobilefx.sampler.fonts` points at a directory with Apple's SF Pro fonts for the iOS look on a desktop without them, as [Modules](../../docs/modules.md) describes.

The `desktop` profile builds it into an executable for the build host, `target/Sampler`, with JavaFX linked in by `jfx-static-feature`:

```
mvn -Pdesktop package -pl examples/example-sampler -am
```

The tests take snapshots of every page in both themes, light and dark, into `target/snapshots/<theme>/`:

```
mvn verify -pl mobilefx-styles,examples/example-sampler -am
```

The pages' stylesheets are written in Sass in `src/main/scss` and compiled into the CSS next to their classes in `src/main/resources` by the desktop build, while the phone builds take the CSS as it is committed. A change to a stylesheet goes into the `.scss` file, and the commit has both the source and the CSS it compiles to.

## On a phone

The Android image builds on a Linux x86_64 host with the NDK, the iOS framework on an Apple Silicon Mac with Xcode, as [Building](../../docs/building.md) describes. For Android, the library module `examples/example-sampler/target/android` is the one dependency of the Gradle project in `android/`, which is also the one example with R8 in its release build:

```
mvn package -Pandroid -pl examples/example-sampler -am
cd examples/example-sampler/android
./gradlew installDebug
```

For iOS the build writes `target/iphoneos/Sampler.framework`, or `target/iphonesimulator/Sampler.framework` with `-Pios-simulator`, which `ios/Sampler.xcodeproj` embeds. Open the project, select your team under Signing & Capabilities and run it:

```
mvn -Pios package -pl examples/example-sampler -am
```

The Maps app shows MapKit's map on iOS, and Google's on Android once the Gradle build has a Maps API key: `-PmapsApiKey=...`, `mapsApiKey` in `~/.gradle/gradle.properties` or `GMAPS_API_KEY` in the environment, restricted to the sampler's package and signing certificate. Without a key, or on a phone without Play services, the map is a plain surface. Its my location button asks for the location the first time, with the usage description in `ios/Sampler/Info.plist` on iOS, then shows the platform's dot and moves the map to where the phone is.

`scripts/ci/android-release.sh` and `scripts/ci/ios-release.sh` build the store versions, a Play bundle signed with an upload key and an App Store archive, and `.github/workflows/publish-sampler.yml` uploads them to Play's internal track and TestFlight on every `v*` tag, as [docs/store-publishing.md](../../docs/store-publishing.md) describes.

The sampler declares every language of the controls' words in `app.languages`, so the stock texts of JavaFX and the controls follow the phone's language as in an app localized into them, while its own texts stay English. The phone image formats dates, times and numbers for the locales that `sampler.locales` in the pom lists, which names those languages too. The FXML page and the controls' FXML metadata are in it only when the build passes `-Dmobilefx.sampler.fxml=true`.

The store build is the default. A build with `-Dmobilefx.sampler.mode=dev` is the one for the tests and the device scripts: a flag in the catalog's bar marks it, the Settings tab has the test pages, the app logs what the scripts read, `-Dmobilefx.sampler.autoExport` names a zip it exports its pages into at the start, and an `ios.css` or `android.css` pushed into the `theme` directory of the app's support directory replaces the theme's stylesheet while the app runs, so a change to the CSS shows without a new image.
