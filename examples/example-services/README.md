# example-services

This JavaFX app shows how to use the services, with a page for each of them. A page has a button for each call and a label that shows the result. [Services](../../docs/services.md) describes the services themselves.

The Host page is for `mobilefx-host` and checks what needs a phone:

- touches, haptics, the keyboard, and a permission
- the safe area, the dark bars, the landscape lock, and keeping the screen on
- the battery, and files opened from other apps

## On the desktop

The app runs from the IDE with the main class `us.hebi.mobilefx.example.services.ServicesApp`. It also runs with Maven from the root of the repository. The first command installs the libraries and is only needed once:

```
mvn install -DskipTests -pl examples/example-services -am
mvn compile exec:java -pl examples/example-services "-Dexec.mainClass=us.hebi.mobilefx.example.services.ServicesApp"
```

## On a phone

The phone builds work like the ones of `example-hellofx`, and [Building](../../docs/building.md) describes the toolchains. These commands build and install the Android app:

```
mvn package -Pandroid -pl examples/example-services -am
cd examples/example-services/android
./gradlew installDebug
```

On a Mac, `mvn -Pios package -pl examples/example-services -am` writes `target/iphoneos/Services.framework`. The Xcode project `ios/Services.xcodeproj` embeds this framework.
