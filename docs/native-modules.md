# Writing a module with native code

This page explains how a jar brings native code, Android classes, permissions, and `Info.plist` entries into the app that depends on it. The jars of this repository, such as `mobilefx-platform` with its services, are built this way.

## Native code in a module

A jar brings its natives as sources under `META-INF/mobile/native/`. The `common/` directory is for both systems, `android/` and `ios/` are for one system each, and `include/` holds headers that the host and the natives of other jars include. The modules here keep these sources in `src/main/resources/META-INF/mobile/native/`, so Maven packages them like any other resource. A library built outside this repository can do the same, or it can map a directory of its own there with a `<resource>` in its pom.

When an app builds its image, _MobileLinkFeature_ compiles the `.c` and `.m` files in `common/` and in the target's directory of every jar on the class path. It uses the image's own compiler and target, which is the NDK's clang on Android and Xcode's clang with the SDK of the iPhone or the simulator on iOS. So a library needs no toolchain of its own, and it works for whichever target the app builds.

The `include/` directories of all jars are on the include path, and so is each jar's own `common/`. The natives of one jar become an archive that is linked whole. If that archive defines `JNI_OnLoad_<name>`, it becomes a built-in JNI library that Java loads with `System.loadLibrary("<name>")`. On Android, the functions in `mobilefx-platform/src/main/resources/META-INF/mobile/native/include/mobile_platform.h` lead from there to Dalvik and the application Context. The same header has `mobile_platform_thread`, which gives any thread its handle for calls to the image's entry points.

## A native view in the scene

A module can also show one of the platform's views in the JavaFX scene, for example a map or a player. The native side creates the view and hands back its id. On Android, a Dalvik class calls `MobileNativeViews.add` with a Factory that creates the view for an activity and a Closer that tears it down. On iOS, the native code calls `mobile_platform_native_view_add` with one block that creates the UIView and one that closes it. Both return the id at once and create the view on the UI thread. The host then puts the view below the scene and moves it along with its node.

The Java node extends _NativeView_ and passes the id to it with `super(MobileFx.handleOf(NativeViewHandle.of(create0())))`. Here `create0` is the module's downcall that returns the id, which is 0 on the desktop. The node's other downcalls take the id from `getNativeId()`. That id is 0 once the view is closed, or where there is no view, so the downcalls skip those cases.

Some views have content of their own for a screen reader, such as a web page or a map. A node for such a view sets `nativeAccessibility` so that VoiceOver and TalkBack enter it. A node whose view is a single element, such as a video, leaves it off and is read with its accessibleText. On Android, a view with its own accessibility delegate keeps that delegate, and the node's accessibleText is not read.

The node's owner closes it with `close()` when it is done, usually when its page leaves the scene. Nothing else closes it, and a view that is never closed stays alive with everything it runs. The sampler's map, `MapView` in `example-sampler`, is a complete example on both systems.

## What else a module brings

Besides its natives, a module carries what each OS needs in one folder, `META-INF/mobile/<os>/`, so a single Maven dependency delivers all of it. Reflection and resource config stay in the standard `META-INF/native-image/` metadata, which native-image reads by itself. _MobilePackageFeature_ handles the following entries of every jar on the class path:

- `META-INF/mobile/android/java/` with the Java sources of the classes that run in Dalvik, one top-level class per file, at the Java 8 language level. When an app builds its Android image, the sources of all jars go into `src/main/java` of the generated library module, and the app's Gradle build compiles them together. That way a module's classes can see those of the base.

  The module compiles against its `compileSdk`. That is the `compileSdk` property of the app's `gradle.properties`, or otherwise the newest platform in the SDK that the app's profile passes as `-Dmobile.android.sdk`. It also compiles against the libraries that the modules list in `dependencies.txt`.
- `META-INF/mobile/android/manifest.xml`, a `<manifest>` with the module's `<uses-permission>` entries. Where the module has any, it also contains an `<application>` whose children the generated library's manifest takes over, for example a provider that shares files.
- `META-INF/mobile/android/dependencies.txt` with the Android libraries that the module's Dalvik classes use, for example ARCore or Google Maps. It has one `group:artifact:version` per line and `#` for comments. The generated module declares these as `implementation` dependencies, so Gradle resolves them from the app's repositories and the app needs no dependency of its own on them.
- `META-INF/mobile/ios/Partial-Info.plist` with keys for the app's `Info.plist`, which go into `target/mobile/ios/Info.plist.sample`. When several modules set the same key, the value from the jar whose name comes last in alphabetical order is taken.
- `META-INF/mobile/native/include/*.h`, headers for the host that go into the framework and its module, as the base's `mobile_platform.h` does.

Permissions that Android grants at run time, such as location or the camera, are listed in the module's `manifest.xml` like the others. They are requested with the module's own `requestPermission`, which covers iOS as well. A `<uses-permission>` keeps its other `android:` attributes, such as `android:maxSdkVersion` or `android:usesPermissionFlags`. If another module declares the same permission differently, the permission keeps none of them, and the build says so in a line. Attributes of other namespaces, such as `tools:`, are left out. The services build their checks and requests on `MobilePermission`. An app that needs a plain Android runtime permission uses `MobilePermission.android`, which answers granted on iOS and on the desktop, since neither has such a permission.

The base brings one activity for all of these requests, `RequestActivity`, which the manifest of the generated library declares. It has no window, so the system's question shows over whatever activity the app has in front, and the answer completes the future that the call returned. The app's own activities need no code for it. The same activity can also run an intent for a result, for example a document picker. For that, a module's Android class calls `MobileHost.startForResult` with the intent and a listener. On iOS the module's request shows the system's question, with the wording taken from the `Info.plist`.

Every check and request answers with a `PermissionStatus`. It is either granted, denied with a question still to ask, or blocked. A blocked permission can only be changed on the app's page in the system settings, which `openAppSettings` opens. The module's `checkPermission` reports the status. On iOS it reports blocked as soon as the user has said no, since iOS asks only once.

A module that needs more than this in the app's manifest publishes an Android library with a manifest of its own and lists it in `dependencies.txt`.

The base jar brings its own native-image arguments, so an app passes none for _MobileLinkFeature_ or _MobilePackageFeature_. The libraries are plain dependencies without target profiles.

The apps that build an image have one profile per target. The three JavaFX apps (`example-hellofx`, `example-services`, and `example-sampler`) take theirs from their parent `examples/pom.xml`, and `example-hello` has its own in its pom. A profile adds `jdk-mobile-libs` (and for JavaFX also `jfx-static-feature` and `jfx-mobile-libs`) and passes what a jar cannot know. That is the target platform in every profile. On Android it is also the NDK's compiler, its API level as the library's `minSdk`, the SDK, and the builder's FFM calling convention. On iOS it is the lowest version, and for the simulator its target triple. `examples/pom.xml` also has the `desktop` profile, which links JavaFX from `jfx-static-libs` into an executable for the build host, `target/<app.name>`.

An app's own pom sets its main class and one CamelCase name, `app.name`. That name is used for the image on every target, and every file that the host projects use is named after it, so there is nothing to keep in sync by hand. For `Services` these files are:

| Target | Image in `target/` | For the host project |
|---|---|---|
| Android | `Services.so` | `android/`, a Gradle library module with the image as `jniLibs/arm64-v8a/libservices.so` and `services` as the library name in its manifest |
| iOS | `Services.dylib` | `iphoneos/Services.framework`, `iphonesimulator/Services.framework` for the simulator |
| Desktop | `Services` (`.exe` on Windows) | |

Android takes the name in snake_case, which is the convention for its library names. A new word starts at an upper-case letter after a lower-case letter or digit, and at the last capital of a run of capitals. So `HTTPServer` becomes `http_server` and `Mp3Player` becomes `mp3_player`, while a lower-case name stays as it is.

The generated module is the source of a library, not a built one. Its `build.gradle.kts` applies `com.android.library` without a version, so the app's Gradle build needs the Android Gradle Plugin (9.4.1 as in the examples, or newer). The app includes the module as `:mobile` and compiles it along with the app. The module lives in `target/`, so after `mvn clean` the Gradle project fails at sync until the Android image is built again.

## Parts that only a used module adds

A jar can tie parts under `META-INF/mobile/` to the use of its classes with `META-INF/mobile/mobile-metadata.json`. That way an app that does not call those classes gets none of their permissions, usage descriptions, natives, or libraries. `mobilefx-platform` and `mobilefx-host` do this for their services and views, and their files are fuller examples than this one:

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

An entry has a name, a condition, and the parts for each system. It is included when its condition holds after analysis. `typeReached` holds when a method or constructor that the class declares is reachable, and `methodReached` holds when any of its `Class#method` is reachable. An entry without a condition is always included. Under `android` an entry lists `permissions`, the Dalvik `sources`, `natives`, `exports`, `dependencies` in the same form as `dependencies.txt`, and a `manifest` part of its own. Under `ios` it lists `usageDescriptions` with their texts, `natives`, `exports`, and a `plist` fragment of its own. `exports` lists the native symbols that get called from outside of the library, such as `mobile_platform_start`. JNI functions and `@CEntryPoint` methods are always exported.

Paths are relative to `META-INF/mobile/`. A file that no entry names stays included. The same goes for the fixed `android/manifest.xml`, `ios/Partial-Info.plist`, and `android/dependencies.txt`, which an entry must not name. The build fails on a path that the jar does not contain, on a class or method in a condition that does not exist, and on two entries that give one usage key different texts. [Services](services.md#what-a-build-declares) describes the report that every build writes.
