# example-hello

A shared library without JavaFX that says what `MobilePlatform` knows about the phone, for an app with a user interface of its own. The Swift app in `ios/` calls the `hello_*` functions of the generated `Hello.h`, the Android app in `android/` reaches them through the JNI glue in `src/main/resources/META-INF/mobile/native/android`. Each host starts the platform first, as [Building](../../docs/building.md) describes along with the toolchains.

```
mvn package -Pandroid -pl examples/example-hello -am
cd examples/example-hello/android
./gradlew installDebug
```

On a Mac, `mvn -Pios package -pl examples/example-hello -am` writes `target/iphoneos/Hello.framework`, which `ios/Hello.xcodeproj` embeds.
