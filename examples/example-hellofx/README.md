# example-hellofx

The smallest MobileFX app: one `MobileApplication`, `HelloFx`, with a counter on a page of a `Shell` and a reset in the menu of its app bar, in the theme of the phone it runs on, its test `HelloFxTest`, which also writes the picture of Getting started to `target/snapshots`, and the Android and iOS projects that host it. `android/` and `ios/` are the projects that the first Android and iOS builds write when they are missing, unchanged. Neither has code of its own beyond the two lines of `main.swift` on iOS. A new app starts as a copy of this directory, see [Getting started](../../docs/getting-started.md#1-create-the-project); `.github/workflows/build.yml` runs only from the root of the app's own repository.

On the desktop `us.hebi.mobilefx.example.hello.HelloFx` runs from the IDE in a phone-sized window. For a phone, the toolchains are in [Building](../../docs/building.md):

```
mvn package -Pandroid -pl examples/example-hellofx -am
cd examples/example-hellofx/android
./gradlew installDebug
```

On a Mac, `mvn -Pios package -pl examples/example-hellofx -am` writes `target/iphoneos/HelloFx.framework`, which `ios/App.xcodeproj` embeds.
