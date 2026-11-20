# example-hellofx

The smallest MobileFX app: one `MobileApplication`, `HelloFx`, with a label and a button that counts its taps, in the theme of the phone it runs on, and the Android and iOS projects that host it. `android/` is the project that the first Android build writes when it is missing, unchanged. Neither has code of its own beyond the two lines of `main.swift` on iOS.

On the desktop `us.hebi.mobilefx.example.hello.HelloFx` runs from the IDE in a phone-sized window. For a phone, the toolchains are in [Building](../../docs/building.md):

```
mvn package -Pandroid -pl examples/example-hellofx -am
cd examples/example-hellofx/android
./gradlew installDebug
```

On a Mac, `mvn -Pios package -pl examples/example-hellofx -am` writes `target/iphoneos/HelloFx.framework`, which `ios/HelloFx.xcodeproj` embeds.
