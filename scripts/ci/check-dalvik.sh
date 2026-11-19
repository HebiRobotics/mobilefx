#!/bin/sh
# Compiles the modules' Dalvik sources as MobilePackageFeature does when an app builds its Android image: all of them in
# one javac run at Java 8 against the android.jar of the newest platform in ANDROID_HOME. Catches a source that only
# fails on an Android image build.
set -eu
root=$(cd "$(dirname "$0")/../.." && pwd)

jar=$(ls -d "${ANDROID_HOME:?ANDROID_HOME is not set}"/platforms/android-*/android.jar | sort -V | tail -n 1)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
find "$root" -path "$root/examples" -prune -o -path '*/src/main/resources/META-INF/mobile/android/java/*' -name '*.java' -print > "$work/sources.txt"
javac --release 8 -Xlint:-options -classpath "$jar" -d "$work" "@$work/sources.txt"
echo "$(wc -l < "$work/sources.txt") Dalvik sources compile against $jar"
