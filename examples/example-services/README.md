# example-services

A JavaFX app with a page per service module and one for `mobilefx-host`, each with a button per call and a label for what the call did. Its Host page checks what needs a phone: touches, a permission, the keyboard, the safe area, the dark bars, the landscape lock, keeping the screen on, the battery, haptics and the files other apps open with it. [Services](../../docs/services.md) describes the modules.

It is built and hosted like `example-hellofx`, with `us.hebi.mobilefx.example.services.ServicesApp` as its main class:

```
mvn package -Pandroid -pl examples/example-services -am
cd examples/example-services/android
./gradlew installDebug
```

On a Mac, `mvn -Pios package -pl examples/example-services -am` writes `target/iphoneos/Services.framework`, which `ios/Services.xcodeproj` embeds.
