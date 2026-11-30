# Writing a module with native code

How a jar brings native code, Android classes, permissions and `Info.plist` entries into the app that depends on it. The jars of this repository, `mobilefx-platform` with its services for example, are built this way.

## Native code in a module

A jar brings its natives as sources under `META-INF/mobile/native/`: `common/` for both systems, `android/` and `ios/` for one of them, and `include/` for headers that the natives of other jars and the host include. The modules here keep them in `src/main/resources/META-INF/mobile/native/`, so Maven packages them like any resource, and a library built outside this repository does the same, or maps a directory of its own there with a `<resource>` in its pom.

When an app builds its image, MobileLinkFeature compiles the `.c` and `.m` files in `common/` and in the target's directory of every jar on the class path with the image's own compiler and target: the NDK's clang on Android, Xcode's clang with the SDK of the iPhone or the simulator on iOS. So a library needs no toolchain of its own and works for whichever target the app builds.

The `include/` directories of all jars are on the include path, and each jar's own `common/`. The natives of one jar become an archive that is linked whole, and one that defines `JNI_OnLoad_<name>` becomes a built-in JNI library that Java loads with `System.loadLibrary("<name>")`. On Android the functions in `mobilefx-platform/src/main/resources/META-INF/mobile/native/include/mobile_platform.h` lead from there to Dalvik and the application Context. The same header has `mobile_platform_thread`, which gives any thread its handle for calls to the image's entry points.

## A native view in the scene

A module can also show a view of the platform in the JavaFX scene, a map or a player for example. The native side creates the view and hands back its id: on Android a Dalvik class calls `MobileNativeViews.add` with a Factory that makes the view for an activity and a Closer that tears it down, on iOS the native code calls `mobile_platform_native_view_add` with a block that makes the UIView and one that closes it. Both return the id at once and create the view on the UI thread, and the host puts it below the scene and moves it with its node.

The Java node extends NativeView and passes the id to it with `super(MobileFx.handleOf(NativeViewHandle.of(create0())))`, where `create0` is the module's downcall that returns the id, 0 on the desktop. Its own downcalls take the id from `getNativeId()`, which is 0 once the view is closed or where there is none, so they skip those.

A node whose view has content of its own for a screen reader, a web page or a map, sets `nativeAccessibility` so VoiceOver and TalkBack enter it, and one that is a single element, a video for example, leaves it off and is read with its accessibleText. On Android a view with its own accessibility delegate keeps it, and the node's accessibleText is not read.

The node's owner closes it with `close()` when it is done, usually when its page leaves the scene: nothing closes it otherwise, and an unclosed view stays with everything it runs. The sampler's map, `MapView` in `example-sampler`, is a complete example on both systems.

## What else a module brings

Beyond its natives a module carries what each OS needs in one folder, `META-INF/mobile/<os>/`, so one Maven
dependency delivers all of it. Reflection and resource config stays in the standard `META-INF/native-image/` metadata,
which native-image reads itself. MobilePackageFeature handles these entries of every jar on the class path:

- `META-INF/mobile/android/java/` with the Java sources of the classes that run in Dalvik, one top-level class per file, at Java 8 level. When an app builds its Android image, the sources of all jars go into `src/main/java` of the generated library module, and the app's Gradle build compiles them together, so a module's classes see those of the base.

  The module compiles against its `compileSdk`, the `compileSdk` property of the app's `gradle.properties` or else the newest platform in the SDK that the app's profile passes as `-Dmobile.android.sdk`, and against the libraries that the modules list in `dependencies.txt`.
- `META-INF/mobile/android/manifest.xml`, a `<manifest>` with the module's `<uses-permission>` entries and, where it has any, an `<application>` whose children the generated library's manifest takes over, a provider that shares files for example.
- `META-INF/mobile/android/dependencies.txt` with the Android libraries that the module's Dalvik classes use, ARCore or Google Maps for example, one `group:artifact:version` per line, with `#` for comments. The generated module declares them as `implementation` dependencies, so Gradle resolves them from the app's repositories and the app needs no dependency of its own on them.
- `META-INF/mobile/ios/Partial-Info.plist` with keys for the app's `Info.plist`, which go into `target/mobile/ios/Info.plist.sample`. Of a key that several modules set, the one of the last jar name is taken.
- `META-INF/mobile/native/include/*.h`, headers for the host that go into the framework and its module, as `mobile_platform.h` of the base does.

Permissions that Android grants at run time, location or the camera for example, are listed in the module's `manifest.xml` like the others and asked for with the module's own `requestPermission`, which covers iOS as well. The services build their checks and requests on `MobilePermission`, and an app that needs a plain Android runtime permission uses `MobilePermission.android`, which answers granted on iOS and the desktop, as neither has such a permission.

The base brings one activity for all of them, `RequestActivity`, which the manifest of the generated library declares. It has no window, so the system's question shows over whatever activity the app has in front, and the answer completes the future the call returned. The app's own activities need no code for it. The same activity runs an intent for a result, a document picker for example: a module's Android class calls `MobileHost.startForResult` with the intent and a listener. On iOS the module's request shows the system's question, with the wording from the `Info.plist`.

Every check and request answers a `PermissionStatus`: granted, denied with a question still to ask, or blocked, where only the app's page of the system's settings that `openAppSettings` opens can change it. The module's `checkPermission` tells it, on iOS blocked once the user said no since iOS asks only once.

A module that needs more than that in the app's manifest publishes an Android library with a manifest of its own and lists it in `dependencies.txt`.

The base jar brings its own native-image arguments, so an app passes none for MobileLinkFeature or MobilePackageFeature. The libraries are plain dependencies without target profiles.

The apps that build an image have one profile per target. The three JavaFX apps (`example-hellofx`, `example-services` and `example-sampler`) take theirs from their parent `examples/pom.xml`, and `example-hello` has its own in its pom. A profile adds `jdk-mobile-libs` (and for JavaFX `jfx-static-feature` and `jfx-mobile-libs`) and passes what a jar cannot know: the target platform, on Android the NDK's compiler, its API level as the library's `minSdk`, the SDK and the builder's FFM calling convention, on iOS the lowest version, and the simulator's target triple. `examples/pom.xml` also has the `desktop` profile, which links JavaFX from `jfx-static-libs` into an executable for the build host, `target/<app.name>`.

An app's own pom sets its main class and one CamelCase name, `app.name`, which names the image on every target, and every file the host projects use is named after it, so there is nothing to keep in sync by hand. For `Services` these are:

| Target | Image in `target/` | For the host project |
|---|---|---|
| Android | `Services.so` | `android/`, a Gradle library module with the image as `jniLibs/arm64-v8a/libservices.so` and `services` as the library name in its manifest |
| iOS | `Services.dylib` | `iphoneos/Services.framework`, `iphonesimulator/Services.framework` for the simulator |
| Desktop | `Services` (`.exe` on Windows) | |

Android takes the name in snake_case, the convention of its library names: a word starts at an upper-case letter after a lower-case letter or digit, and at the last capital of a run of them, so `HTTPServer` becomes `http_server` and `Mp3Player` `mp3_player`, while a lower-case name stays as it is.

The generated module is the source of a library, not a built one: its `build.gradle.kts` applies `com.android.library` without a version, so the app's Gradle build needs the Android Gradle Plugin, 9.4.1 as in the examples or newer, and compiles the module along with the app, which includes it as `:mobile`. The module lives in `target/`, so after `mvn clean` the Gradle project fails at sync until the Android image is built again.

## Parts that only a used module adds

A jar can tie parts under `META-INF/mobile/` to the use of its classes with `META-INF/mobile/mobile-metadata.json`, so that an app that does not call them gets none of their permissions, usage descriptions, natives or libraries. `mobilefx-platform` and `mobilefx-host` do this for their services and views, and their files are fuller examples than this one:

```json
{
  "mobile": [
    {
      "name": "location",
      "condition": { "typeReached": "us.hebi.mobile.location.MobileLocation" },
      "android": {
        "permissions": [ "android.permission.ACCESS_FINE_LOCATION" ],
        "sources": [ "android/java/us/hebi/mobile/location/android/DalvikLocation.java" ],
        "natives": [ "native/android/mobile_location.c" ]
      },
      "ios": {
        "usageDescriptions": { "NSLocationWhenInUseUsageDescription": "Reads the location while the app is in use." },
        "natives": [ "native/ios/mobile_location.m" ]
      }
    }
  ]
}
```

An entry has a name, a condition and the parts of each system, and is included when its condition holds after analysis. `typeReached` holds when a method or constructor that the class declares is reachable, `methodReached` when any of its `Class#method` is. An entry without a condition is always included. Under `android` an entry lists `permissions`, the Dalvik `sources`, `natives`, `dependencies` as in `dependencies.txt`, and a `manifest` part of its own. Under `ios` it lists `usageDescriptions` with their texts, `natives`, and a `plist` fragment of its own.

Paths are relative to `META-INF/mobile/`. A file that no entry names stays included, and so do the fixed `android/manifest.xml`, `ios/Partial-Info.plist` and `android/dependencies.txt`, which an entry must not name. The build fails on a path the jar does not contain, a class or method in a condition that does not exist, and two entries that give one usage key different texts. [Services](services.md#what-a-build-declares) describes the report that every build writes.
