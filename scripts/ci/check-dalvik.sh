#!/bin/sh
# Compiles the modules' Dalvik sources as the app's Gradle build does with the library module of an Android image: all
# of them in one javac run at Java 8 against the android.jar of the newest platform in ANDROID_HOME. Catches a source
# that only fails in the app's build. The modules list no Android libraries yet, which javac cannot resolve.
set -eu
root=$(cd "$(dirname "$0")/../.." && pwd)

jar=$(ls -d "${ANDROID_HOME:?ANDROID_HOME is not set}"/platforms/android-*/android.jar | sort -V | tail -n 1)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
find "$root" -path "$root/examples" -prune -o -path '*/src/main/resources/META-INF/mobile/android/java/*' -name '*.java' -print > "$work/sources.txt"
find "$root" -path "$root/examples" -prune -o -path '*/src/main/resources/META-INF/mobile/android/dependencies.txt' -print > "$work/dependencies.txt"
if [ -s "$work/dependencies.txt" ]; then
    echo "Modules list Android libraries, which javac cannot resolve: switch this check to a Gradle compile" >&2
    cat "$work/dependencies.txt" >&2
    exit 1
fi
javac --release 8 -Xlint:-options -classpath "$jar" -d "$work" "@$work/sources.txt"
echo "$(wc -l < "$work/sources.txt") Dalvik sources compile against $jar"
