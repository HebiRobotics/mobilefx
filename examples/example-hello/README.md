# example-hello

This example is a shared library without JavaFX. It shows how apps with a native user interface can use _MobilePlatform_, and returns a text with information about the phone. It has no window, so there is nothing to run on the desktop.

- The Swift app in `ios/` calls the `hello_*` functions of the generated `Hello.h`.
- The Android app in `android/` calls the same functions through the JNI code in `src/main/resources/META-INF/mobile/native/android`.

Both apps start the platform first. [Building](../../docs/building.md) describes how this works and which toolchains are needed. The following commands build the Android app and install it on a connected phone:

```
mvn package -Pandroid -pl examples/example-hello -am
cd examples/example-hello/android
./gradlew installDebug
```

On a Mac, `mvn -Pios package -pl examples/example-hello -am` writes `target/iphoneos/Hello.framework`, which is embedded by `ios/Hello.xcodeproj`.
