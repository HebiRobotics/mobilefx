# Writing a module with native code

This page explains how a jar brings native code, Android classes, permissions, and `Info.plist` entries into the app depending on it. The jars of this repository, such as `mobilefx-platform` with its services, are built this way.

## Native code in a module

A jar ships its native code as sources under `META-INF/mobile/native/`. The `common/` directory is for both systems, `android/` and `ios/` are for one system each, and `include/` holds headers included by the host and by the native code of other jars. The modules here keep these sources in `src/main/resources/META-INF/mobile/native/`, so Maven packages them like any other resource. A library built outside this repository can do the same, or map one of its own directories to `META-INF/mobile/native/` with a `<resource>` in its pom.

When an app builds its image, _MobileLinkFeature_ compiles the `.c` and `.m` files in `common/` and in the target's directory of every jar on the class path. It uses the image's own compiler and target: the NDK's clang on Android, and Xcode's clang with the iPhone or simulator SDK on iOS. So a library needs no toolchain of its own and works for whichever target the app builds.

The `include/` directories of all jars are on the include path, and so is each jar's own `common/`. The native code of one jar becomes an archive that is linked whole. If that archive defines `JNI_OnLoad_<name>`, it becomes a built-in JNI library, loaded by Java with `System.loadLibrary("<name>")`. On Android, the functions in `mobilefx-platform/src/main/resources/META-INF/mobile/native/include/mobile_platform.h` give that code access to Dalvik and the application Context. The same header has `mobile_platform_thread`. It returns the calling thread's handle for calls to the image's entry points.

## A native view in the scene

A module can also show one of the platform's views in the JavaFX scene, for example a map or a player. The native side creates the view and returns its id. On Android, a Dalvik class calls `MobileNativeViews.add` with a Factory that creates the view for an activity and a Closer that tears it down. On iOS, the native code calls `mobile_platform_native_view_add` with one block that creates the UIView and one that closes it. Both return the id right away and create the view on the UI thread. The host then puts the view below the scene and moves it along with its node.

The Java node extends _NativeView_ and passes the id to it with `super(MobileFx.handleOf(NativeViewHandle.of(create0())))`. Here `create0` is the module's downcall returning the id. The id is 0 on the desktop. The node's other downcalls take the id from `getNativeId()`. The id is 0 once the view is closed or when there is no view, and the downcalls then do nothing.

Some views have content of their own for a screen reader, such as a web page or a map. A node for such a view sets `nativeAccessibility` so that VoiceOver and TalkBack enter it. A node whose view is a single element, such as a video, leaves it off, and the reader reads its accessibleText. On Android, a view with its own accessibility delegate keeps that delegate, and the node's accessibleText is not read.

The Java node extends _NativeView_ and passes the id to it. `create0` is the downcall of the module that returns the id:

```java
super(MobileFx.createPeer(NativeViewHandle.of(create0())));
```

Other downcalls of the node take the id from `getNativeId()`. The id is 0 on the desktop and after the view has been closed, and the downcalls should do nothing in this case.

The code that creates the node has to call `close()` when the node is no longer needed, usually when the page leaves the scene. Nothing else closes the node, so a forgotten view stays alive and keeps running.

_MapView_ in `mobilefx-host` is a complete example for both systems.

### Screen readers

Some views have content for a screen reader, such as a web page or a map. A node for such a view calls `setNativeAccessibility(true)`, so that VoiceOver and TalkBack enter the view. For a view that is a single element, such as a video, the property stays off and the reader reads the `accessibleText` of the node.

On Android 10 and later, a view that already has an accessibility delegate keeps it. In this case the `accessibleText` of the node is not read.

## What else a module brings

Besides its native code, a module keeps what each OS needs in one folder, `META-INF/mobile/<os>/`, so a single Maven dependency delivers all of it. Reflection and resource config stay in the standard `META-INF/native-image/` metadata, which native-image reads by itself. _MobilePackageFeature_ handles the following entries of every jar on the class path:

- `META-INF/mobile/android/java/` with the Java sources of the classes that run in Dalvik, one top-level class per file, at the Java 8 language level. When an app builds its Android image, the sources of all jars go into `src/main/java` of the generated library module, and the app's Gradle build compiles them together, so a module's classes can use those of the base.

  The module compiles against its `compileSdk`. That is the `compileSdk` property of the app's `gradle.properties`, or otherwise the newest platform in the SDK passed by the app's profile as `-Dmobile.android.sdk`. It also compiles against the libraries listed by the modules in `dependencies.txt`.
- `META-INF/mobile/android/manifest.xml`, a `<manifest>` with the module's `<uses-permission>` entries. It can also contain an `<application>` whose children are copied into the generated library's manifest, for example a provider that shares files.
- `META-INF/mobile/android/dependencies.txt` with the Android libraries used by the module's Dalvik classes, for example ARCore or Google Maps. It has one `group:artifact:version` per line and `#` for comments. The generated module declares these as `implementation` dependencies, so Gradle resolves them from the app's repositories and the app needs no dependency of its own on them.
- `META-INF/mobile/ios/Partial-Info.plist` with keys for the app's `Info.plist`. They go into `target/mobile/ios/Info.plist.sample`. When several modules set the same key, the value from the jar whose name comes last in alphabetical order is taken.
- `META-INF/mobile/native/include/*.h`, headers for the host, copied into the framework and its module, as the base's `mobile_platform.h` does.

Permissions that Android grants at run time, such as location or the camera, are listed in the module's `manifest.xml` like the others. They are requested with the module's own `requestPermission`. It covers iOS as well. A `<uses-permission>` keeps its other `android:` attributes, such as `android:maxSdkVersion` or `android:usesPermissionFlags`. If another module declares the same permission with different attributes, the permission keeps none of them, and the build logs a line about it. Attributes of other namespaces, such as `tools:`, are left out. The services build their checks and requests on `MobilePermission`. An app that needs a plain Android runtime permission uses `MobilePermission.ofAndroid`, which returns `GRANTED` on iOS and on the desktop, since neither has such a permission.

The base brings one activity for all of these requests, `RequestActivity`, declared by the manifest of the generated library. It has no window, so the system's permission dialog shows over whatever activity the app has in front, and the answer completes the future returned by the call. The app's own activities need no code for it. The same activity can also run an intent for a result, for example a document picker. For that, a module's Android class calls `MobileHost.startForResult` with the intent and a listener. On iOS the module's request shows the system's permission dialog, with the wording from the `Info.plist`.

Every check and request answers with a `PermissionStatus`. It is granted, denied (a request will still ask the user), or blocked. A blocked permission can only be changed on the app's page in the system settings. `openAppSettings` opens that page. The module's `checkPermission` reports the status. On iOS it reports blocked as soon as the user has said no, since iOS asks only once.

A module that needs more than this in the app's manifest publishes an Android library with a manifest of its own and lists it in `dependencies.txt`.

The base jar brings its own native-image arguments, so an app passes none for _MobileLinkFeature_ or _MobilePackageFeature_. The libraries are plain dependencies without target profiles.

The apps that build an image have one profile per target. The three JavaFX apps (`example-hellofx`, `example-services`, and `example-sampler`) take theirs from their parent `examples/pom.xml`, and `example-hello` has its own in its pom. A profile adds `jdk-mobile-libs` (and for JavaFX also `jfx-static-feature` and `jfx-mobile-libs`) and passes the settings a jar cannot know. Every profile passes the target platform. On Android it also passes the NDK's compiler, its API level as the library's `minSdk`, the SDK, and the builder's FFM calling convention. On iOS it passes the lowest iOS version, and for the simulator its target triple. `examples/pom.xml` also has the `desktop` profile. It links JavaFX from `jfx-static-libs` into an executable for the build host, `target/<app.name>`.

A module that needs more than this in the manifest can publish an Android library with a separate manifest and list it in `dependencies.txt`.

### Android libraries

`dependencies.txt` lists the Android libraries that the Dalvik classes use, for example ARCore or Google Maps. It has one `group:artifact:version` per line and `#` for comments. The generated module declares them as `implementation` dependencies, so Gradle downloads them from the repositories of the app, and the app does not need to declare them.

### Info.plist

The keys in `Partial-Info.plist` go into `target/mobile/ios/Info.plist.sample`. When several modules set the same key, the value comes from the jar whose name is last in alphabetical order.

## Permissions at run time

Permissions that Android grants at run time, such as location or the camera, also have to be in the `manifest.xml` of the module.

A module that needs such a permission has a `checkPermission` and a `requestPermission` method, which work on both systems. The services implement them with `MobilePermission`. An app that only needs an Android runtime permission can use `MobilePermission.ofAndroid`, which returns `GRANTED` on iOS and on the desktop because neither of them has such permissions.

Every check and request returns a `PermissionStatus`:

- `GRANTED`: the app has the permission.
- `DENIED`: the app does not have the permission, and a request asks the user.
- `BLOCKED`: the permission can only be changed on the page of the app in the system settings. `MobilePlatform.openAppSettings` opens that page. iOS asks only once, so the status is `BLOCKED` as soon as the user has said no.

On Android, the requests of all modules go through `RequestActivity`, which the manifest of the generated library declares. This activity has no window, so the permission dialog of the system appears on top of the current activity. The answer completes the future returned by the request, so the activities of the app need no code for it. On iOS, the request shows the permission dialog of the system with the wording from the `Info.plist`.

`RequestActivity` can also run an intent for a result, for example a document picker. For this, an Android class of the module calls `MobileHost.startForResult` with the intent and a listener.

## The pom of an app

The jars are plain dependencies without target profiles. `mobilefx-platform` already contains the native-image arguments for _MobileLinkFeature_ and _MobilePackageFeature_, so an app does not pass any.

An app that builds an image has one profile per target. `example-hellofx` and `example-hello` have the profiles in the pom, and `example-services` and `example-sampler` inherit them from `examples/pom.xml`. Each profile adds the libraries of the target and passes the settings that a jar can't know:

| Profile | Libraries | Settings |
|---|---|---|
| `android` | `jdk-mobile-libs`, and for JavaFX also `jfx-static-feature` and `jfx-mobile-libs` | the target platform, the compiler of the NDK, the Android SDK, and the calling convention of the phone for the Foreign Function & Memory API (FFM), because the default is the one of the build machine. The API level of the compiler becomes the `minSdk` of the generated module |
| `ios` | the same as `android` | the target platform and the lowest iOS version |
| `ios-simulator` | the same as `android` | the target platform and the target triple of the simulator with the lowest iOS version |
| `desktop` | `jfx-static-feature` and `jfx-static-libs` | none for the target. The result is an executable for the build host, `target/<app.name>` |

### Names

The pom of an app sets the main class and one CamelCase name, `app.name`. The image and all files used by the host projects are named after it, so there is nothing to keep in sync by hand. For `Services` these files are:

| Target | Image in `target/` | For the host project |
|---|---|---|
| Android | `Services.so` | `android/`, a Gradle library module with the image as `jniLibs/arm64-v8a/libservices.so` and `services` as the library name in its manifest |
| iOS | `Services.dylib` | `iphoneos/Services.framework`, `iphonesimulator/Services.framework` for the simulator |
| Desktop | `Services` (`.exe` on Windows) | |

Android takes the name in snake_case, the convention for its library names. A new word starts at an upper-case letter after a lower-case letter or digit, and at the last capital of a run of capitals. So `HTTPServer` becomes `http_server` and `Mp3Player` becomes `mp3_player`, while a lower-case name stays as it is.

The generated module contains sources. The app's Gradle build compiles them along with the app and includes the module as `:mobile`. [Building](building.md#android) describes how it is set up.

## Parts that only a used module adds

With `META-INF/mobile/mobile-metadata.json`, a jar can add parts under `META-INF/mobile/` only when the app uses certain classes. An app that does not call those classes then gets none of their permissions, usage descriptions, native code, or libraries. `mobilefx-platform` and `mobilefx-host` do this for their services and views, and their files are fuller examples than this one:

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

An entry has a name, a condition, and the parts for each system. It is included when its condition holds after the native image analysis. `typeReached` holds when a method or constructor declared by the class is reachable. `methodReached` takes a list of `Class#method` names and holds when any of them is reachable. An entry without a condition is always included. Under `android` an entry lists `permissions`, the Dalvik `sources`, `natives`, `exports`, `dependencies` in the same form as `dependencies.txt`, and a `manifest` part of its own. Under `ios` it lists `usageDescriptions` with their texts, `natives`, `exports`, and a `plist` fragment of its own. `exports` lists the native symbols that get called from outside of the library, such as `mobile_platform_start`. JNI functions and `@CEntryPoint` methods are always exported.

Paths are relative to `META-INF/mobile/`. A file not listed by any entry is always included. So are the fixed `android/manifest.xml`, `ios/Partial-Info.plist`, and `android/dependencies.txt`. An entry must not list them. The build fails on a path missing from the jar, on a class or method in a condition that does not exist, and on two entries that give one usage key different texts. [Services](services.md#what-a-build-declares) describes the report written by every build.
