# example-hello

This example is a shared library without JavaFX. It reports what _MobilePlatform_ knows about the phone, and it is meant for an app that has a user interface of its own. The Swift app in `ios/` calls the `hello_*` functions of the generated `Hello.h`. The Android app in `android/` reaches them through the JNI glue in `src/main/resources/META-INF/mobile/native/android`. Each host starts the platform first, as [Building](../../docs/building.md) describes together with the toolchains.

```
mvn package -Pandroid -pl examples/example-hello -am
cd examples/example-hello/android
./gradlew installDebug
```

On a Mac, `mvn -Pios package -pl examples/example-hello -am` writes `target/iphoneos/Hello.framework`, which `ios/Hello.xcodeproj` embeds.
