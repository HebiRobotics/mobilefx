#!/bin/sh
# Compiles the Dalvik sources of the modules and examples as the app's Gradle build compiles the library module of an
# Android image: all of them in one Gradle library at Java 8, against the newest platform in ANDROID_HOME and the
# Android libraries of every dependencies.txt, with the Gradle and Android Gradle Plugin of the generated app project.
# Catches a source that only fails in the app's build.
set -eu
root=$(cd "$(dirname "$0")/../.." && pwd)
template=$root/mobilefx-platform/src/main/resources/us/hebi/mobile/platform/internal/android-project

platform=$(ls -d "${ANDROID_HOME:?ANDROID_HOME is not set}"/platforms/android-* | sort -V | tail -n 1)
compile_sdk=$(basename "$platform" | sed 's/^android-//; s/\..*//')
min_sdk=$(sed -n 's:.*<android.api>\([0-9]*\)</android.api>.*:\1:p' "$root/pom.xml")
agp=$(sed -n 's/.*id("com.android.application") version "\([^"]*\)".*/\1/p' "$template/build.gradle.kts")

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/gradle/wrapper" "$work/src/main/java"
cp "$template/gradlew" "$work/"
cp "$template/gradle/wrapper/gradle-wrapper.jar" "$template/gradle/wrapper/gradle-wrapper.properties" "$work/gradle/wrapper/"
find "$root" -path "$root/.git" -prune -o -path '*/target' -prune -o -type d -path '*/src/main/resources/META-INF/mobile/android/java' -print > "$work/sources.txt"
while read -r sources; do
    cp -R "$sources/." "$work/src/main/java/"
done < "$work/sources.txt"
find "$root" -path "$root/.git" -prune -o -path '*/target' -prune -o -path '*/src/main/resources/META-INF/mobile/android/dependencies.txt' -print > "$work/dependencies.txt"
dependencies=$(xargs -r cat < "$work/dependencies.txt" | sed 's/#.*//; s/[[:space:]]//g; /^$/d' | sort -u | sed 's/.*/    implementation("&")/')

cat > "$work/settings.gradle.kts" <<EOF
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "check-dalvik"
EOF
cat > "$work/build.gradle.kts" <<EOF
plugins {
    id("com.android.library") version "$agp"
}

android {
    namespace = "us.hebi.mobile.check"
    compileSdk = $compile_sdk

    defaultConfig {
        minSdk = $min_sdk
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.add("-Xlint:-options")
}

dependencies {
$dependencies
}
EOF

sh "$work/gradlew" -q -p "$work" --no-daemon compileReleaseJavaWithJavac
echo "$(find "$work/src/main/java" -name '*.java' | wc -l) Dalvik sources of $(wc -l < "$work/sources.txt") modules compile against android-$compile_sdk and $(wc -l < "$work/dependencies.txt") dependencies.txt"
