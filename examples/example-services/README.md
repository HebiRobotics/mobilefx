# example-services

This JavaFX app has a page for each service and one for `mobilefx-host`. Each page has a button for each call and a label that shows what the call did. The Host page checks what needs a phone: touches, a permission, the keyboard, the safe area, the dark bars, the landscape lock, keeping the screen on, the battery, haptics, and files opened from other apps. [Services](../../docs/services.md) describes the services themselves.

It is built and hosted like `example-hellofx`, and its main class is `us.hebi.mobilefx.example.services.ServicesApp`:

```
mvn package -Pandroid -pl examples/example-services -am
cd examples/example-services/android
./gradlew installDebug
```

On a Mac, `mvn -Pios package -pl examples/example-services -am` writes `target/iphoneos/Services.framework`, embedded by `ios/Services.xcodeproj`.
