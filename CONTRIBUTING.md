# Contributing

Bug reports, fixes, and improvements are welcome.

## Building and testing

The libraries can be built and tested on the desktop JVM of any OS. This requires Maven and a JDK 25 or later without JavaFX, such as Temurin or a regular Zulu. A phone build is only needed to check something on a device, as described in [docs/building.md](docs/building.md).

The following command builds the stylesheets and runs the tests. It takes a few minutes and does not need a display:

```
mvn verify -pl mobilefx-styles,examples/example-sampler -am
```

The tests also write a snapshot of every sampler page to `examples/example-sampler/target/snapshots/`. To run the sampler in a phone-sized window:

```
mvn install -DskipTests -pl examples/example-sampler -am
mvn compile exec:java -pl examples/example-sampler
```

The log of the tests contains some messages that are expected:

- Up to 2000 warnings that the system can't support `ConditionalFeature.SCENE3D`. They come from the software renderer of JavaFX, which has no 3D. The tests always use it on macOS, and some Linux machines have the warnings as well. On Windows there are none.
- On Linux a few `IndexOutOfBoundsException` traces from `HeadlessWindow.blit`, a class of the headless platform in JavaFX. The tests still pass.
- About 250 CSS warnings with a `ClassCastException` for `-fx-border-color`. They are known and harmless for the tests.
- A few `SEVERE` stack traces from tests that check how the libraries handle errors:
  - "a listener threw" and "a sample listener threw"
  - "a push message could not be read"
  - "the onHide of page "Throwing" threw"
  - "Failed to load skin" for `TouchMenuButtonSkin`

If most tests fail with an `InaccessibleObjectException` for `javafx.graphics`, the JDK contains JavaFX. Use one without it (see [Troubleshooting](docs/troubleshooting.md#on-the-desktop)).

## Rules for changes

- `ios.css` and `android.css` in `mobilefx-controls` are generated from the SCSS in `mobilefx-styles`. Change the SCSS, regenerate the CSS, and commit both.
- `mobilefx-controls` must not import `mobilefx-host` or `mobilefx-platform`, and `mobilefx-platform` must not import JavaFX.
- [mobilefx-controls/docs/architecture.md](mobilefx-controls/docs/architecture.md) explains what runs in which phase of a frame.
- Tests step the time and never sleep. [docs/testing.md](docs/testing.md) describes the tools.

## What is in scope

The libraries and the examples in this repository are in scope. This includes changes to the JavaFX controls, the host, the services, and the build steps.

Small fixes can go straight to a pull request. Larger changes start with an issue, and so does any feature that needs a new API of the operating system. One issue per pull request keeps the review short.

A good bug report includes the device (an Android phone, an iPhone, or the desktop JVM), the version of the OS, and the smallest sampler page or app that shows the bug.

## License

By submitting a contribution you agree that it is licensed under the Apache License 2.0, as described in section 5 of the [license](LICENSE). There is no contributor license agreement to sign.
