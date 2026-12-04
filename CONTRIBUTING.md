# Contributing

Bug reports, fixes and improvements are welcome.

## Building and testing

The libraries build and test on the desktop JVM, on any OS, with a JDK and Maven. A phone build is only needed to check something on a device. [docs/building.md](docs/building.md) describes those builds.

```
mvn verify -pl mobilefx-styles,examples/example-sampler -am
```

builds the stylesheets and runs the tests, including a snapshot of every sampler page in `examples/example-sampler/target/snapshots/`. To run the sampler in a phone-sized window:

```
mvn install -DskipTests -pl examples/example-sampler -am
mvn compile exec:java -pl examples/example-sampler
```

`ios.css` and `android.css` in `mobilefx-controls` are generated from the SCSS in `mobilefx-styles`, so change the SCSS, regenerate, and commit both. `mobilefx-controls` must not import `mobilefx-host` or `mobilefx-platform`, and `mobilefx-platform` must not import JavaFX. [mobilefx-controls/docs/architecture.md](mobilefx-controls/docs/architecture.md) explains what runs in which phase of a frame. Tests step time and never sleep. [docs/testing.md](docs/testing.md) has the tools.

## What is in scope

The libraries and the examples in this repository. Changes to the JavaFX controls, the host, the services, and the build steps are all in scope. A feature that needs a new operating system API starts with an issue, and so does any larger change. Small fixes can go straight to a pull request. One issue per pull request keeps the review short.

A good bug report mentions the device (an Android phone, an iPhone, or the desktop JVM) and its OS version, and includes the smallest sampler page or app that shows the bug.

## License

By submitting a contribution you agree that it is licensed under the Apache License 2.0, as section 5 of the [license](LICENSE) says. There is no contributor license agreement to sign.
