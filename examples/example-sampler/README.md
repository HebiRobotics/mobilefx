# example-sampler

The sampler is an app that shows every control of `mobilefx-controls` and the stock JavaFX controls that are common in phone apps. It supports the iOS and the Android theme, and it runs on the phones and in a phone-sized window on the desktop.

The app has three tabs:

- **Showcase** switches between the iOS and the Material look and opens the demos. Live Charts, 3D Viewer, Robot Teleop, Native Maps, and Native Camera are shown as cards. Below them are the lists App Screens (starting with Onboarding) and Platform & Navigation.
- **Components** lists the pages by group (Controls, Lists and content, Navigation and overlays, and Styles) and has a search. On a wide screen the list is next to the open page. On a narrow screen the page is pushed over the list.
- **Settings** changes the look and the motion, and turns on the frame counter. The About group shows the version, a short description, and the open source licenses.

The main class `us.hebi.mobilefx.sampler.Sampler` is a _MobileApplication_ of `mobilefx-host`. The build is configured in `examples/pom.xml`, and the sampler is not installed into the local Maven repository. The photos, clip, model, and pictures of HEBI are in the `assets` module, which has a separate [LICENSE](assets/LICENSE).

## On the desktop

The main class can be run from the IDE. It can also be run with Maven from the root of the repository. The first command installs the libraries, and the second one starts the sampler:

```
mvn install -DskipTests -pl examples/example-sampler -am
mvn compile exec:java -pl examples/example-sampler
```

JavaFX logs the harmless warning "Unsupported JavaFX configuration" at launch (see [Troubleshooting](../../docs/troubleshooting.md#on-the-desktop)).

The following system properties change how the sampler starts. PowerShell needs quotes around them, such as `"-Dmobilefx.style=ios"`:

- `-Dmobilefx.style=ios` selects the iOS theme. The default on the desktop is the Android theme.
- `-Dmobilefx.sampler.mode=dev` starts the sampler in dev mode, which is described below.
- `-Dmobilefx.sampler.fonts` sets a directory with the SF Pro fonts from Apple. They give the iOS look on a desktop without these fonts, as described in [Modules](../../docs/modules.md#the-sampler-on-the-desktop). This requires dev mode.

The `desktop` profile builds the sampler into an executable for the build host, `target/Sampler`, with JavaFX linked in by `jfx-static-feature`:

```
mvn -Pdesktop package -pl examples/example-sampler -am
```

The tests take snapshots of every page in both themes, light and dark, into `target/snapshots/<theme>/`:

```
mvn verify -pl mobilefx-styles,examples/example-sampler -am
```

The stylesheets of the pages are written in Sass in `src/main/scss`. The desktop build compiles them into CSS files next to the classes in `src/main/resources`, while the phone builds use the committed CSS. After changing a `.scss` file, commit it together with the generated CSS.

## On a phone

The Android image can only be built on a Linux x86_64 host with the NDK, and the iOS framework on an Apple Silicon Mac with Xcode, as described in [Building](../../docs/building.md).

For Android, the Gradle project in `android/` only depends on the library module in `examples/example-sampler/target/android`. It is the only example that uses R8 in the release build:

```
mvn package -Pandroid -pl examples/example-sampler -am
cd examples/example-sampler/android
./gradlew installDebug
```

For iOS the build writes `target/iphoneos/Sampler.framework`, or `target/iphonesimulator/Sampler.framework` with `-Pios-simulator`. The project `ios/Sampler.xcodeproj` embeds the framework. Open the project, select your team under Signing & Capabilities, and run it:

```
mvn -Pios package -pl examples/example-sampler -am
```

### Maps

The Native Maps demo shows the map of MapKit on iOS and of Google on Android. Android needs a Maps API key that is restricted to the package and signing certificate of the sampler. The Gradle build reads it from one of the following places:

- `-PmapsApiKey=...`
- `mapsApiKey` in `~/.gradle/gradle.properties`
- `GMAPS_API_KEY` in the environment

Without a key, or on a phone without Play services, the map is a plain surface. The location button asks for the permission the first time it is used. On iOS the question shows the usage description in `ios/Sampler/Info.plist`. The map then shows the location dot of the platform and moves to the location of the phone.

### Languages

The sampler declares every language of the controls in `app.languages`. The texts of JavaFX and of the controls therefore follow the language of the phone, while the texts of the sampler are always English. The phone image formats dates, times, and numbers for the locales in `sampler.locales` in the pom, which also include those languages.

### Store builds

`scripts/ci/android-release.sh` builds a Play bundle that is signed with an upload key, and `scripts/ci/ios-release.sh` builds an App Store archive. The workflow `.github/workflows/publish-sampler.yml` is started by hand. By default it uploads the builds to the internal track of Play and to TestFlight, as described in [docs/store-publishing.md](../../docs/store-publishing.md).

## Build options

The default is the store build. The following properties change it:

- `-Dmobilefx.sampler.mode=dev` enables dev mode, which is meant for the tests and the device scripts. The Settings tab then has the test pages, and the app logs its state.
- `-Dmobilefx.sampler.autoExport` sets the name of a zip file. In dev mode the app exports the pages into this file at the start, unless the file already exists.
- `-Dmobilefx.sampler.fxml=true` adds the FXML page and the FXML metadata of the controls to a phone image. The page is one of the test pages, so it only shows in dev mode.

In dev mode the stylesheet can be changed without a new image. An `ios.css` or `android.css` in the `theme` directory inside the support directory of the app replaces the stylesheet of the theme while the app runs.
