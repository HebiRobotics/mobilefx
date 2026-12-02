# example-hellofx

This is the smallest MobileFX app. It consists of one _MobileApplication_, `HelloFx`, its test `HelloFxTest`, and the Android and iOS projects that host it. `HelloFx` shows a counter on a page of a _Shell_ and has a reset in the menu of its app bar, all in the theme of the phone it runs on. `HelloFxTest` also writes the picture shown in Getting started to `target/snapshots`.

The `android/` and `ios/` directories are the projects that the first Android and iOS builds write when they are missing, left unchanged. Neither has code of its own beyond the two lines of `main.swift` on iOS. A new app starts as a copy of this directory, as described in [Getting started](../../docs/getting-started.md#1-create-the-project). The `.github/workflows/build.yml` workflow runs only from the root of the app's own repository.

On the desktop, `us.hebi.mobilefx.example.hello.HelloFx` runs from the IDE in a phone-sized window. The toolchains for a phone build are described in [Building](../../docs/building.md):

```
mvn package -Pandroid -pl examples/example-hellofx -am
cd examples/example-hellofx/android
./gradlew installDebug
```

On a Mac, `mvn -Pios package -pl examples/example-hellofx -am` writes `target/iphoneos/HelloFx.framework`, which `ios/App.xcodeproj` embeds.
