# Writing a module with native code

A jar can add native code, Android classes, permissions, and `Info.plist` entries to the app that depends on it, so the app only needs a single Maven dependency. The jars of this repository, such as `mobilefx-platform`, are built this way.

## Native code in a module

A jar contains the native code as sources under `META-INF/mobile/native/`:

- `common/` is compiled for both systems.
- `android/` and `ios/` are only compiled for one system.
- `include/` has headers for the host and for the native code of other jars.

The modules in this repository keep these sources in `src/main/resources/META-INF/mobile/native/`, so Maven packages them like any other resource. Other libraries can do the same, or they can map a different directory to `META-INF/mobile/native/` with a `<resource>` in the pom.

When the build compiles an app into a native image, _MobileLinkFeature_ compiles the `.c` and `.m` files of every jar on the class path. It uses the same compiler and target as the image, which is the clang of the NDK on Android, and the clang of Xcode with the iPhone or simulator SDK on iOS. The library therefore needs no separate toolchain and works for every target that the app builds.

The `include/` directories of all jars are on the include path. `common/` is only on the include path of the same jar. The native code of a jar becomes an archive that is linked whole. If the archive defines `JNI_OnLoad_<name>`, it becomes a built-in JNI library that Java loads with `System.loadLibrary("<name>")`.

The header `mobilefx-platform/src/main/resources/META-INF/mobile/native/include/mobile_platform.h` has helper functions for native code. On Android they give access to Dalvik and to the application Context. On both systems, `mobile_platform_thread` returns the handle of the calling thread, which is required for calls to the entry points of the image.

## A native view in the scene

A module can also show a native view in the JavaFX scene, for example a map or a video player. The native code creates the view and returns an id:

- Android: a Dalvik class calls `MobileNativeViews.add` with a `Factory` that creates the view for an activity, and a `Closer` that tears it down.
- iOS: the native code calls `mobile_platform_native_view_add` with a block that creates the UIView, and a block that closes it.

Both calls return the id right away, while the view is created on the UI thread. The host then places the view below the scene and moves it along with the node.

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

A module keeps everything that an OS needs in one folder, `META-INF/mobile/<os>/`, so a single Maven dependency is enough. Reflection and resource metadata stay in the standard `META-INF/native-image/`, which native-image reads by itself.

_MobilePackageFeature_ handles the following files of every jar on the class path:

| File | Content |
|---|---|
| `META-INF/mobile/android/java/` | Java sources of the classes that run in Dalvik |
| `META-INF/mobile/android/manifest.xml` | permissions and other parts of the Android manifest |
| `META-INF/mobile/android/dependencies.txt` | Android libraries used by the Dalvik classes |
| `META-INF/mobile/ios/Partial-Info.plist` | keys for the `Info.plist` of the app |
| `META-INF/mobile/native/include/*.h` | headers for the host. They are copied into the iOS framework and its module, like `mobile_platform.h` |

### Dalvik classes

The sources are at the Java 8 language level, with one top-level class per file. When an app builds an Android image, the sources of all jars go into `src/main/java` of the generated library module. The Gradle build of the app compiles them together, so the classes of a module can use the ones of `mobilefx-platform`.

The sources compile against the libraries listed in `dependencies.txt` and against the `compileSdk` of the generated module. This is the `compileSdk` property in the `gradle.properties` of the app, or otherwise the newest platform in the SDK that the app passes as `-Dmobile.android.sdk`.

### Android manifest

`manifest.xml` is a `<manifest>` with the `<uses-permission>` entries of the module. It can also contain a `<queries>` element and an `<application>`. Their children are copied into the manifest of the generated library, for example a provider that shares files.

A `<uses-permission>` keeps other `android:` attributes, such as `android:maxSdkVersion` or `android:usesPermissionFlags`. If two modules declare the same permission with different attributes, the permission keeps none of them, and the build prints a line about it. Attributes of other namespaces, such as `tools:`, are left out.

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

On Android, the requests of all modules go through `RequestActivity`, which is declared in the manifest of the generated library. This activity has no window, so the permission dialog of the system appears on top of the current activity. The answer completes the future returned by the request, so the activities of the app need no code for it. On iOS, the request shows the permission dialog of the system with the wording from the `Info.plist`.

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

Android uses the name in snake_case, which is the convention for library names. A new word starts at an upper-case letter that follows a lower-case letter or a digit, and at the last capital of a run of capitals. For example, `HTTPServer` becomes `http_server`, and `Mp3Player` becomes `mp3_player`. A lower-case name stays as it is.

[Building](building.md#android) describes how the generated module is set up and how the app includes it as `:mobile`.

## Parts that only a used module adds

A jar can contain parts that are only added when the app uses certain classes. An app that does not call these classes then gets none of their permissions, usage descriptions, native code, or libraries. The parts are listed in `META-INF/mobile/mobile-metadata.json`:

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

`mobilefx-platform` and `mobilefx-host` do this for the services and views, and their files are more complete examples.

An entry has a name, a condition, and the parts for each system. The condition is checked after the analysis of native-image:

- `typeReached` is true if a method or constructor declared by the class is reachable.
- `methodReached` takes a list of `Class#method` names. It is true if any of them is reachable.
- An entry without a condition is always included.

An entry can list the following parts:

| Key | System | Content |
|---|---|---|
| `permissions` | Android | names of permissions |
| `sources` | Android | Dalvik sources |
| `dependencies` | Android | Android libraries in the same form as in `dependencies.txt` |
| `manifest` | Android | an additional manifest file |
| `usageDescriptions` | iOS | usage description keys with their texts |
| `plist` | iOS | an additional `Info.plist` fragment |
| `natives` | both | native sources |
| `exports` | both | native functions that are called from outside of the library, such as `mobile_platform_start`. JNI functions and `@CEntryPoint` methods are always exported |

Paths are relative to `META-INF/mobile/`. Files that no entry lists are always included. The same is true for the fixed files `android/manifest.xml`, `ios/Partial-Info.plist`, and `android/dependencies.txt`, so an entry must not list them.

The build fails in the following cases:

- A path is missing from the jar.
- A class or method in a condition does not exist.
- Two entries have different texts for the same usage key.

Every build also writes a report about the included entries, see [Services](services.md#what-a-build-declares).
