# example-hellofx

This is the smallest MobileFX app. `HelloFx` shows a counter on a page of a _Shell_ and has a reset action in the menu of the app bar. The test `HelloFxTest` taps through the app and writes the screenshot in [Getting started](../../docs/getting-started.md) to `target/snapshots`.

A new app starts as a copy of this directory, as described in [Getting started](../../docs/getting-started.md#1-create-the-project). The `android/` and `ios/` directories are the projects created by the first Android and iOS builds. They are checked in unchanged, and the only code in them is the `main.swift` on iOS. The workflow in `.github/workflows/build.yml` only runs from the root of a repository, so it has no effect here.

## On the desktop

The main class `us.hebi.mobilefx.example.hello.HelloFx` can be run from the IDE and opens a phone-sized window. It can also be run with Maven from the root of this repository:

```
mvn install -DskipTests -pl examples/example-hellofx -am
mvn compile exec:java -pl examples/example-hellofx
```

## On a phone

[Building](../../docs/building.md) describes the toolchains for a phone build. The following commands build the Android app and install it on a connected phone:

```
mvn package -Pandroid -pl examples/example-hellofx -am
cd examples/example-hellofx/android
./gradlew installDebug
```

On a Mac, `mvn -Pios package -pl examples/example-hellofx -am` writes `target/iphoneos/HelloFx.framework`, which is embedded by `ios/App.xcodeproj`.
