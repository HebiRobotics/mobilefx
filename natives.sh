#!/bin/sh
# Compiles a module's src/main/native/{common,<os>}/*.{c,m} into <classes dir>/native/<os>/lib<name>.a,
# where MobileLinkFeature finds it on the class path and links it into the image. The name is the artifact
# id with underscores. The target profiles of the parent pom run it for every module, one without
# native sources is skipped. The simulator compiles the ios directory.
# On Android the Java sources under src/main/native/android/dalvik, the classes that run in Dalvik,
# are compiled against android.jar into <classes dir>/META-INF/substrate/dalvik/precompiled/classes,
# the place of the Attach jar layout, which MobilePackageFeature takes them from.
# usage: natives.sh android|ios|ios-simulator <module dir> <classes dir> <artifact id>
# Android needs ANDROID_NDK_HOME (and ANDROID_API, 26 by default), for Dalvik classes also ANDROID_JAR
# and JAVA_HOME. iOS needs JAVA_HOME for jni.h.
set -e
OS=$1
MODULE=$2
OUT=$3/native/$OS
NAME=$(echo "$4" | tr - _)
ROOT=$(cd "$(dirname "$0")" && pwd)
NATIVE=$MODULE/src/main/native

if [ "$OS" = android ] && [ -d "$NATIVE/android/dalvik" ]; then
    if [ ! -f "$ANDROID_JAR" ]; then
        echo "$4 has Dalvik classes, which need ANDROID_JAR (or -Dandroid.jar) to point at an SDK platform's android.jar" >&2
        exit 1
    fi
    DALVIK=$3/META-INF/substrate/dalvik/precompiled/classes
    rm -rf "$DALVIK"
    mkdir -p "$DALVIK"
    # The base's classes are there for the modules. Java 8 is the newest level javac takes a boot class path for
    BASE=$ROOT/mobile-platform/target/classes/META-INF/substrate/dalvik/precompiled/classes
    "$JAVA_HOME/bin/javac" -source 8 -target 8 -Xlint:-options -bootclasspath "$ANDROID_JAR" -classpath "$BASE" \
        -d "$DALVIK" $(find "$NATIVE/android/dalvik" -name '*.java')
    echo "built $DALVIK"
fi

if [ "$OS" = ios-simulator ]; then DIR=ios; else DIR=$OS; fi
SOURCES=$(ls "$NATIVE"/common/*.c "$NATIVE/$DIR"/*.c "$NATIVE/$DIR"/*.m 2>/dev/null || true)
if [ -z "$SOURCES" ]; then
    exit 0
fi

case $OS in
android)
    BIN=$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin
    CC="$BIN/aarch64-linux-android${ANDROID_API:-26}-clang -fPIC"
    AR="$BIN/llvm-ar rcs"
    ;;
ios | ios-simulator)
    if [ "$OS" = ios ]; then SDK=iphoneos; TARGET=arm64-apple-ios15.0; else SDK=iphonesimulator; TARGET=arm64-apple-ios15.0-simulator; fi
    # -fmodules records the frameworks in the objects, so the image's link needs no list of them
    CC="xcrun --sdk $SDK clang -target $TARGET -fobjc-arc -fmodules -I$JAVA_HOME/include -I$JAVA_HOME/include/darwin"
    AR="xcrun libtool -static -o"
    ;;
*)
    echo "unknown target $OS" >&2
    exit 1
    ;;
esac

TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
for FILE in $SOURCES; do
    $CC -c -O2 -Wall -I"$ROOT/mobile-platform/src/main/native/include" -I"$NATIVE/common" \
        -o "$TMP/$(basename "$FILE").o" "$FILE"
done
mkdir -p "$OUT"
rm -f "$OUT/lib$NAME.a"
$AR "$OUT/lib$NAME.a" "$TMP"/*.o
echo "built $OUT/lib$NAME.a"
