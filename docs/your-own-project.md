# Your own project

The JavaFX apps `example-services` and `example-sampler` take their build from `examples/pom.xml`. The pom of `example-hello`, on the other hand, is complete on its own, apart from the versions it takes from the root pom. `examples/pom.xml` serves only the examples here and is not meant to be inherited. An app of your own has a parent of its own, so its pom states every version and flag itself, as the pom of `example-hellofx` does.

<!-- Not on Maven Central until the 0.1 release: before it these artifacts resolve only after mvn install in a checkout of this repository. The Android container reads its own volume and does not see them, so they go into it as well, from the checkout: docker run --rm -v "${PWD}:/src:ro" -v mobilefx-m2:/root/.m2 mobilefx-android sh -c "cp -r /src /tmp/src && cd /tmp/src && mvn install -DskipTests" -->

On the desktop, an app's settings land in the system's folder for app data. The folder is named after the system property `mobile.app.name`, which the examples' poms and the pom below set to `app.name` for the JVM preview and the desktop image. Without that property, the settings land in the working directory.

The versions that an app pins move together with each mobile release. An app that has drifted, for example to an older GraalVM or feature version, updates all of them from this table. The JavaFX fixes that mobilefx needs on the phones and in its desktop images have been part of `jfx-static-feature` since 1.2, so an older feature builds an app without them. The libraries' jars are built for Java 25, so an app compiles with release 25 as well.

| What | Property in the pom | This release |
|---|---|---|
| Mobile libraries | `mobile.version` | 0.1.0-SNAPSHOT |
| GraalVM, also of `jdk-mobile-libs` | `graalvm.version` | 25.6.5.1 |
| OpenJFX from Maven Central | `openjfx.version` | 27.0.1 |
| `jfx-mobile-libs` and `jfx-static-libs` | `jfx.static.version` | 27.0.1-1 |
| `jfx-static-feature` | `jfx.static.feature.version` | 1.2 |
| `reachability-annotations` and `reachability-processor`, for an app with `@Reachable` | version of the dependency | 1.0.0-RC5 |
| Java | `maven.compiler.release` | 25 |
| Android API level, the minSdk | `android.api` | 28 |
| iOS minimum | `ios.min.version` | 15.0 |
| `native-maven-plugin` | version of the plugin | 1.0.0 |
| `maven-compiler-plugin` | version of the plugin | 3.13.0 |
| `exec-maven-plugin` | version of the plugin | 3.6.3 |
| `maven-surefire-plugin` | version of the plugin | 3.5.6 |
| JUnit Jupiter, for the app's tests | version of the dependency | 6.1.3 |

This is `examples/example-hellofx/pom.xml`, the whole pom of a JavaFX app. Its main class is `us.hebi.mobilefx.example.hello.HelloFx`, a _MobileApplication_. An app `MyApp` with the main class `com.example.myapp.MyApp` copies this pom and changes the coordinates, `app.name`, and `app.mainClass`. The services come with `mobilefx-host`, as [Services](services.md) describes. The commands and file names below are those of `MyApp`.

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <groupId>us.hebi.mobile</groupId>
    <artifactId>example-hellofx</artifactId>
    <version>0.1.0-SNAPSHOT</version>
    <name>example-hellofx</name>
    <description>The smallest MobileFX app, hosted by the apps in android/ and ios/</description>

    <properties>
        <maven.compiler.release>25</maven.compiler.release>
        <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
        <app.name>HelloFx</app.name> <!-- names the image (lib<app.name in snake case>.so in target/android, <app.name>.framework) and the desktop's support directory -->
        <app.mainClass>us.hebi.mobilefx.example.hello.HelloFx</app.mainClass>
        <mobile.version>0.1.0-SNAPSHOT</mobile.version> <!-- the MobileFX libraries, not on Maven Central until the 0.1 release -->
        <graalvm.version>25.6.5.1</graalvm.version> <!-- the GraalVM that builds the image -->
        <openjfx.version>27.0.1</openjfx.version>
        <jfx.static.version>27.0.1-1</jfx.static.version> <!-- jfx-mobile-libs and jfx-static-libs -->
        <jfx.static.feature.version>1.2</jfx.static.feature.version>
        <native.optimization>2</native.optimization> <!-- -Dnative.optimization=b for quick exploration builds -->
        <skipNativeBuild>true</skipNativeBuild> <!-- a target profile turns it on -->
        <android.ndk>${env.ANDROID_NDK_HOME}</android.ndk>
        <android.api>28</android.api> <!-- the minSdk of the generated library module and the app project -->
        <android.sdk>${env.ANDROID_HOME}</android.sdk>
        <ios.min.version>15.0</ios.min.version> <!-- the Xcode project's IPHONEOS_DEPLOYMENT_TARGET has to follow -->
        <maven.deploy.skip>true</maven.deploy.skip> <!-- an app does not go to a Maven repository -->
        <mobile.bundle.dir>${project.basedir}</mobile.bundle.dir> <!-- holds android/ and ios/, which the image build writes the missing files of -->
        <android.gradle/> <!-- the Gradle tasks -Pandroid runs in android/ after the image, such as installDebug -->
        <android.gradle.skip>true</android.gradle.skip> <!-- the android-gradle profile turns it off -->
    </properties>

    <dependencies>
        <dependency>
            <groupId>us.hebi.mobile</groupId>
            <artifactId>mobilefx-host</artifactId>
            <version>${mobile.version}</version>
        </dependency>
        <dependency>
            <groupId>org.openjfx</groupId>
            <artifactId>javafx-controls</artifactId>
            <version>${openjfx.version}</version>
        </dependency>
        <dependency>
            <groupId>org.junit.jupiter</groupId>
            <artifactId>junit-jupiter</artifactId>
            <version>6.1.3</version>
            <scope>test</scope>
        </dependency>
    </dependencies>

    <build>
        <plugins>
            <plugin>
                <groupId>org.apache.maven.plugins</groupId>
                <artifactId>maven-compiler-plugin</artifactId>
                <version>3.13.0</version>
            </plugin>
            <plugin>
                <groupId>org.apache.maven.plugins</groupId>
                <artifactId>maven-surefire-plugin</artifactId>
                <version>3.5.6</version>
                <configuration>
                    <systemPropertyVariables>
                        <!-- animations in steps of 1/60 s per pulse, which a @FxTest steps without the wall clock -->
                        <com.sun.scenario.animation.fixed.pulse.length>true</com.sun.scenario.animation.fixed.pulse.length>
                    </systemPropertyVariables>
                </configuration>
            </plugin>
            <plugin>
                <groupId>org.graalvm.buildtools</groupId>
                <artifactId>native-maven-plugin</artifactId>
                <version>1.0.0</version>
                <executions>
                    <execution>
                        <id>build-native</id>
                        <phase>package</phase>
                        <goals>
                            <goal>compile-no-fork</goal>
                        </goals>
                    </execution>
                </executions>
                <configuration>
                    <imageName>${app.name}</imageName>
                    <mainClass>${app.mainClass}</mainClass>
                    <sharedLibrary>true</sharedLibrary>
                    <buildArgs>
                        <buildArg>-H:+UnlockExperimentalVMOptions</buildArg> <!-- for the simulator's CCompilerOption -->
                        <buildArg>-O${native.optimization}</buildArg>
                    </buildArgs>
                    <metadataRepository>
                        <enabled>false</enabled>
                    </metadataRepository>
                </configuration>
            </plugin>
            <!-- the JVM preview, mvn compile exec:java -->
            <plugin>
                <groupId>org.codehaus.mojo</groupId>
                <artifactId>exec-maven-plugin</artifactId>
                <version>3.6.3</version>
                <configuration>
                    <mainClass>${app.mainClass}</mainClass>
                    <systemProperties>
                        <systemProperty>
                            <key>mobile.app.name</key>
                            <value>${app.name}</value>
                        </systemProperty>
                    </systemProperties>
                </configuration>
            </plugin>
        </plugins>
    </build>

    <profiles>
        <!-- arm64-v8a, on a Linux x86_64 host with the NDK in ANDROID_NDK_HOME -->
        <profile>
            <id>android</id>
            <properties>
                <skipNativeBuild>false</skipNativeBuild>
            </properties>
            <dependencies>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jdk-mobile-libs</artifactId>
                    <version>${graalvm.version}</version>
                    <scope>runtime</scope>
                </dependency>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jfx-static-feature</artifactId>
                    <version>${jfx.static.feature.version}</version>
                    <scope>runtime</scope>
                </dependency>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jfx-mobile-libs</artifactId>
                    <version>${jfx.static.version}</version>
                    <scope>runtime</scope>
                </dependency>
            </dependencies>
            <build>
                <plugins>
                    <plugin>
                        <groupId>org.graalvm.buildtools</groupId>
                        <artifactId>native-maven-plugin</artifactId>
                        <configuration>
                            <buildArgs combine.children="append">
                                <buildArg>-Dsvm.platform=org.graalvm.nativeimage.Platform$ANDROID_AARCH64</buildArg>
                                <!-- nothing on mobile needs AWT, a new path into it fails the build -->
                                <buildArg>-H:AbortOnTypeReachable=java.awt.*</buildArg>
                                <buildArg>-H:AbortOnTypeReachable=sun.awt.*</buildArg>
                                <buildArg>-H:CCompilerPath=${android.ndk}/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android${android.api}-clang</buildArg>
                                <buildArg>-Dmobile.android.sdk=${android.sdk}</buildArg>
                                <!-- the app project goes to android/ next to the pom -->
                                <buildArg>-Dmobile.bundle.dir=${mobile.bundle.dir}</buildArg>
                                <!-- FFM stubs follow the builder's calling convention, the JDK reads it before any feature runs -->
                                <buildArg>-J-Djdk.internal.foreign.CABI=LINUX_AARCH_64</buildArg>
                                <!-- 16 KB pages, which Google Play requires for Android 15 and later, also with an NDK before r28 that links for 4 KB -->
                                <buildArg>-H:NativeLinkerOption=-Wl,-z,max-page-size=16384</buildArg>
                                <!-- jdk-mobile-libs unpacks into the working directory otherwise -->
                                <buildArg>-H:CAPCacheDir=${project.build.directory}/jdk-mobile-libs/cap</buildArg>
                                <buildArg>-H:CLibraryPath=${project.build.directory}/jdk-mobile-libs/lib</buildArg>
                            </buildArgs>
                        </configuration>
                    </plugin>
                    <plugin>
                        <groupId>org.codehaus.mojo</groupId>
                        <artifactId>exec-maven-plugin</artifactId>
                        <executions>
                            <execution>
                                <id>gradle</id>
                                <phase>package</phase> <!-- after the image, since native-maven-plugin comes first in <build> -->
                                <goals>
                                    <goal>exec</goal>
                                </goals>
                                <configuration>
                                    <skip>${android.gradle.skip}</skip>
                                    <executable>${mobile.bundle.dir}/android/gradlew</executable>
                                    <workingDirectory>${mobile.bundle.dir}/android</workingDirectory>
                                    <commandlineArgs>${android.gradle}</commandlineArgs>
                                </configuration>
                            </execution>
                        </executions>
                    </plugin>
                </plugins>
            </build>
        </profile>
        <!-- iPhones, on an arm64 Mac with Xcode -->
        <profile>
            <id>ios</id>
            <properties>
                <skipNativeBuild>false</skipNativeBuild>
            </properties>
            <dependencies>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jdk-mobile-libs</artifactId>
                    <version>${graalvm.version}</version>
                    <scope>runtime</scope>
                </dependency>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jfx-static-feature</artifactId>
                    <version>${jfx.static.feature.version}</version>
                    <scope>runtime</scope>
                </dependency>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jfx-mobile-libs</artifactId>
                    <version>${jfx.static.version}</version>
                    <scope>runtime</scope>
                </dependency>
            </dependencies>
            <build>
                <plugins>
                    <plugin>
                        <groupId>org.graalvm.buildtools</groupId>
                        <artifactId>native-maven-plugin</artifactId>
                        <configuration>
                            <buildArgs combine.children="append">
                                <buildArg>-Dsvm.platform=org.graalvm.nativeimage.Platform$IOS_AARCH64</buildArg>
                                <!-- nothing on mobile needs AWT, a new path into it fails the build -->
                                <buildArg>-H:AbortOnTypeReachable=java.awt.*</buildArg>
                                <buildArg>-H:AbortOnTypeReachable=sun.awt.*</buildArg>
                                <buildArg>-H:CCompilerOption=--target=arm64-apple-ios${ios.min.version}</buildArg>
                                <!-- the app project goes to ios/ next to the pom -->
                                <buildArg>-Dmobile.bundle.dir=${mobile.bundle.dir}</buildArg>
                                <buildArg>-H:CAPCacheDir=${project.build.directory}/jdk-mobile-libs/cap</buildArg>
                                <buildArg>-H:CLibraryPath=${project.build.directory}/jdk-mobile-libs/lib</buildArg>
                            </buildArgs>
                        </configuration>
                    </plugin>
                </plugins>
            </build>
        </profile>
        <!-- the arm64 simulator, on an arm64 Mac with Xcode -->
        <profile>
            <id>ios-simulator</id>
            <properties>
                <skipNativeBuild>false</skipNativeBuild>
            </properties>
            <dependencies>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jdk-mobile-libs</artifactId>
                    <version>${graalvm.version}</version>
                    <scope>runtime</scope>
                </dependency>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jfx-static-feature</artifactId>
                    <version>${jfx.static.feature.version}</version>
                    <scope>runtime</scope>
                </dependency>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jfx-mobile-libs</artifactId>
                    <version>${jfx.static.version}</version>
                    <scope>runtime</scope>
                </dependency>
            </dependencies>
            <build>
                <plugins>
                    <plugin>
                        <groupId>org.graalvm.buildtools</groupId>
                        <artifactId>native-maven-plugin</artifactId>
                        <configuration>
                            <buildArgs combine.children="append">
                                <buildArg>-Dsvm.platform=org.graalvm.nativeimage.Platform$IOS_AARCH64</buildArg>
                                <!-- nothing on mobile needs AWT, a new path into it fails the build -->
                                <buildArg>-H:AbortOnTypeReachable=java.awt.*</buildArg>
                                <buildArg>-H:AbortOnTypeReachable=sun.awt.*</buildArg>
                                <buildArg>-H:CCompilerOption=--target=arm64-apple-ios${ios.min.version}-simulator</buildArg>
                                <!-- the app project goes to ios/ next to the pom -->
                                <buildArg>-Dmobile.bundle.dir=${mobile.bundle.dir}</buildArg>
                                <buildArg>-H:CAPCacheDir=${project.build.directory}/jdk-mobile-libs/cap</buildArg>
                                <buildArg>-H:CLibraryPath=${project.build.directory}/jdk-mobile-libs/lib</buildArg>
                            </buildArgs>
                        </configuration>
                    </plugin>
                </plugins>
            </build>
        </profile>
        <!-- an executable for the build host's OS, target/<app.name> -->
        <profile>
            <id>desktop</id>
            <properties>
                <skipNativeBuild>false</skipNativeBuild>
            </properties>
            <dependencies>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jfx-static-feature</artifactId>
                    <version>${jfx.static.feature.version}</version>
                    <scope>runtime</scope>
                </dependency>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jfx-static-libs</artifactId>
                    <version>${jfx.static.version}</version>
                    <scope>runtime</scope>
                </dependency>
            </dependencies>
            <build>
                <plugins>
                    <plugin>
                        <groupId>org.graalvm.buildtools</groupId>
                        <artifactId>native-maven-plugin</artifactId>
                        <configuration>
                            <sharedLibrary>false</sharedLibrary>
                            <buildArgs combine.children="append">
                                <buildArg>-Dmobile.app.name=${app.name}</buildArg>
                            </buildArgs>
                        </configuration>
                    </plugin>
                </plugins>
            </build>
        </profile>
        <!-- the Gradle step of -Pandroid, active when android.gradle names tasks -->
        <profile>
            <id>android-gradle</id>
            <activation>
                <property>
                    <name>android.gradle</name>
                </property>
            </activation>
            <properties>
                <android.gradle.skip>false</android.gradle.skip>
            </properties>
        </profile>
    </profiles>

</project>
```

With the host projects next to the pom in `android/` and `ios/`, as in the examples, these are the builds. Each one runs on the host that [Building](building.md) names for it:

```
mvn compile exec:java          # the JVM preview, no native build
mvn -Pandroid package          # target/android, and android/ where it is missing
mvn -Pios package              # target/iphoneos/MyApp.framework, and ios/ where it is missing
mvn -Pios-simulator package    # target/iphonesimulator/MyApp.framework, and ios/ where it is missing
mvn -Pdesktop package          # target/MyApp, an executable for the build host
```

The Android build stops at the library module. `./gradlew installDebug` or `./gradlew bundleRelease` in `android/` then builds the app from it, which is what `scripts/ci/android-release.sh` does for a release.

The module carries only its namespace, `compileSdk`, `minSdk`, Java 8, and the dependency list, so `targetSdk`, the version, signing, and the build types stay in the app's project. The app module compiles at Java 8 too, since Gradle on GraalVM cannot build the JDK image of a higher level. Its `compileSdk` comes from the `compileSdk` property in `android/gradle.properties` when the project sets it. Otherwise it is the newest platform installed in the SDK.

The pom's `gradle` execution in the `android` profile and its `android-gradle` profile form an optional last step. This step runs the Gradle tasks in `android.gradle` from Maven, for example `mvn -Pandroid package "-Dandroid.gradle=installDebug"`.

The JVM preview runs the app's `main` inside Maven's JVM, with JavaFX from Maven Central for the desktop it runs on. There, a _MobileApplication_ gets the theme and a window of `desktopSize()`, which is a phone's size by default, and Escape stands in for Android's back button. Since the main class is not an _Application_, JavaFX logs "Unsupported JavaFX configuration: classes were loaded from 'unnamed module'" at launch. This is expected and harmless.

`mvn test`, like every build that runs past the test phase, runs the app's tests headless on the desktop JVM. It uses JUnit Jupiter in the test scope and the surefire property that [Testing an app](testing.md) explains.

In a project of several modules, `mvn -pl myapp -am compile exec:java` runs the goal in each module of the reactor. The parent therefore declares the plugin with `<skip>true</skip>` and a placeholder `<mainClass>`, and the app's module turns it back on.

The Android project depends on the generated library module alone. `android/settings.gradle.kts` includes it as `:mobile` with `project(":mobile").projectDir = file("../target/android")`, and `android/app/build.gradle.kts` has `implementation(project(":mobile"))`. The library's manifest has the permissions of the modules. For a JavaFX app, it also has `FxActivity` as the launcher activity and the main class in the application meta-data. The app's manifest therefore has only its label and icon, plus what the app adds itself, such as the intent filters of `example-services`.

The Android build writes such a project to `android/` in `-Dmobile.bundle.dir`. That is the pom's property `mobile.bundle.dir`, set to `${project.basedir}`, which all three phone profiles pass. The build writes the project file by file wherever one is missing, so the first build writes all of it and later builds write only what was deleted. From then on, the project belongs to the app, to commit and change. A new module, permission, main class, or version of the libraries needs no change there. A build says in one line when the project's Gradle wrapper or Android Gradle Plugin is older than the one it would write.

The project's `gradle.properties` holds the app's `applicationId`, which is `-Dmobile.app.id` or else the package of the main class. It also holds the `label`, which is `-Dmobile.app.label` or else `app.name`, as well as `compileSdk` and `targetSdk` at the newest platform of the SDK. The project's scripts read these properties, and `-P` overrides them. The Android Gradle Plugin itself does not read them.

An existing Android app that does not start from the generated project adds three things. These are the two `:mobile` lines in its `settings.gradle.kts`, the dependency, and a `compileSdk=` line in its `gradle.properties` that matches the app's own, so that `:mobile` compiles against the same platform. Without that line, `:mobile` takes the newest platform installed in the SDK.

A project that is checked out on Windows and built on Linux, for example in a container, has to keep `gradlew` and its shell scripts at LF line endings. Otherwise, the Linux side fails to run them. These are the two lines that this repository's `.gitattributes` has for them:

```
*.sh text eol=lf
gradlew text eol=lf
```

The iOS builds write the Xcode project to `ios/` in the same directory and in the same way. It is `ios/App.xcodeproj` with the target and scheme `App`, as [Building](building.md#ios) describes. The project embeds `../target/$(PLATFORM_NAME)/MyApp.framework` with Embed & Sign and has `$(SRCROOT)/../target/$(PLATFORM_NAME)` in its framework search paths. It adds `MobileFxHost` as a local package from `../target/mobile/ios/MobileFxHost`, which every iOS build writes, and it runs the app's main class from `ios/App/main.swift`. Its `ios/Info.plist` has what the modules ask for, and `target/mobile/ios/Info.plist.sample` shows what a module added later asks for.

An app that calls C functions of its own through `@CFunction`, like those of `MobileNatives`, adds `org.graalvm.sdk:nativeimage` at `${graalvm.version}`. Its C sources go where [Writing a module with native code](native-modules.md) says.

An app that declares its reflection metadata with `@Reachable` adds `us.hebi.graalvm:reachability-annotations` 1.0.0-RC5 in the provided scope. It also adds `reachability-processor` of the same version as an annotation processor of the compiler plugin. The root `pom.xml` and `mobilefx-controls/pom.xml` set them up this way.

An app without JavaFX is a library with entry points of its own, like `example-hello`. It uses the same pom without `mobilefx-host` and `javafx-controls`, and without `app.mainClass`, the exec plugin, and the `desktop` profile. Its target profiles contain only `jdk-mobile-libs`, as in `examples/example-hello/pom.xml`. It depends on `mobilefx-platform`, and on `org.graalvm.sdk:nativeimage` for its `@CEntryPoint` functions.

Its hosts start the library themselves. The Android activity calls `MobileHost.start(this)`, as `examples/example-hello/android/app/src/main/java/us/hebi/mobile/example/hello/MainActivity.java` does, and an iOS host calls `mobile_platform_start()`, as `examples/example-hello/ios/Hello/HelloApp.swift` does.
