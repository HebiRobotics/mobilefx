# example-sampler

The sampler is an app that shows every control of mobilefx-controls, together with the stock JavaFX controls that a phone app commonly uses, in both the iOS and the Android theme. It is the same app on the phones and in a phone-sized window on the desktop.

The first tab, Showcase, switches between the iOS and the Material look and opens the demo apps. Live Charts, 3D Viewer, Robot Teleop, Native Maps, and Native Camera appear as cards, followed by App Screens (starting with Onboarding) and Platform & Navigation. The Components tab lists the pages by group (Controls, Lists and content, Navigation and overlays, and Styles) and has a search. The list either sits beside the page that is showing, or it stands alone and the page is pushed above it. The Settings tab is a phone-style settings screen. It sets the look and the motion and turns on the host's frame counter. Its About group shows the app's version, a short description of the sampler, and its open source licenses.

The sampler's main class `us.hebi.mobilefx.sampler.Sampler` is a _MobileApplication_ of `mobilefx-host`. Like the other JavaFX example apps, it takes its build from `examples/pom.xml`. It is not installed into the local Maven repository. The HEBI photos, clip, model, and pictures that it shows are in the `assets` module, under their own [LICENSE](assets/LICENSE).

## On the desktop

The main class runs from the IDE. It also runs from the repository's root with `mvn compile exec:java -pl examples/example-sampler`, once `mvn install -DskipTests -pl examples/example-sampler -am` has installed the libraries it uses. Since the sampler is not an _Application_, JavaFX logs "Unsupported JavaFX configuration: classes were loaded from 'unnamed module'" at launch. This is expected and harmless.

The desktop gets the Android theme unless `-Dmobilefx.style=ios` asks for the iOS one. `-Dmobilefx.sampler.mode=dev` starts the sampler in dev mode. In dev mode, `-Dmobilefx.sampler.fonts` points at a directory with Apple's SF Pro fonts, which gives the iOS look on a desktop that does not have them, as [Modules](../../docs/modules.md) describes.

The `desktop` profile builds the sampler into an executable for the build host, `target/Sampler`, with JavaFX linked in by `jfx-static-feature`:

```
mvn -Pdesktop package -pl examples/example-sampler -am
```

The tests take snapshots of every page in both themes, light and dark, into `target/snapshots/<theme>/`:

```
mvn verify -pl mobilefx-styles,examples/example-sampler -am
```

The stylesheets of the pages are written in Sass in `src/main/scss`. The desktop build compiles them into the CSS files next to their classes in `src/main/resources`, while the phone builds use the CSS as it is committed. So a change to a stylesheet goes into the `.scss` file, and the commit contains both the source and the CSS it compiles to.

## On a phone

The Android image builds on a Linux x86_64 host with the NDK, and the iOS framework builds on an Apple Silicon Mac with Xcode, as [Building](../../docs/building.md) describes. For Android, the library module `examples/example-sampler/target/android` is the only dependency of the Gradle project in `android/`. That project is also the only example with R8 in its release build:

```
mvn package -Pandroid -pl examples/example-sampler -am
cd examples/example-sampler/android
./gradlew installDebug
```

For iOS the build writes `target/iphoneos/Sampler.framework`, or `target/iphonesimulator/Sampler.framework` with `-Pios-simulator`, and `ios/Sampler.xcodeproj` embeds that framework. Open the project, select your team under Signing & Capabilities, and run it:

```
mvn -Pios package -pl examples/example-sampler -am
```

The Maps app shows MapKit's map on iOS. On Android it shows Google's map once the Gradle build has a Maps API key, restricted to the sampler's package and signing certificate. The key comes from `-PmapsApiKey=...`, from `mapsApiKey` in `~/.gradle/gradle.properties`, or from `GMAPS_API_KEY` in the environment. Without a key, or on a phone without Play services, the map is a plain surface. The map's my location button asks for the location the first time, using the usage description in `ios/Sampler/Info.plist` on iOS. It then shows the platform's location dot and moves the map to where the phone is.

`scripts/ci/android-release.sh` and `scripts/ci/ios-release.sh` build the store versions, which are a Play bundle signed with an upload key and an App Store archive. On every `v*` tag, `.github/workflows/publish-sampler.yml` uploads them to Play's internal track and to TestFlight, as [docs/store-publishing.md](../../docs/store-publishing.md) describes.

The sampler declares in `app.languages` every language that the controls' words exist in. So the stock texts of JavaFX and of the controls follow the phone's language, as they would in an app localized into those languages, while the sampler's own texts stay English. The phone image formats dates, times, and numbers for the locales that `sampler.locales` in the pom lists, and that list names those languages as well. The FXML page and the controls' FXML metadata are in the image only when the build passes `-Dmobilefx.sampler.fxml=true`.

The store build is the default. A build with `-Dmobilefx.sampler.mode=dev` is the one for the tests and the device scripts, and it differs in a few ways. A flag in the catalog's bar marks it, the Settings tab has the test pages, and the app logs what the scripts read. `-Dmobilefx.sampler.autoExport` names a zip file that the app exports its pages into at the start. An `ios.css` or `android.css` pushed into the `theme` directory of the app's support directory replaces the theme's stylesheet while the app runs, so a change to the CSS shows up without a new image.
