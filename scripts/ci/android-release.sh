#!/bin/sh
# Builds the Play bundle of an example app: the Android image with Maven, then the release AAB with Gradle, and
# checks its libraries for 16 KB pages. Runs on Linux x86_64 from any directory, for example
#   scripts/ci/android-release.sh examples/example-sampler
# Needs JAVA_HOME (the GraalVM of the root pom), ANDROID_HOME and ANDROID_NDK_HOME as the README's Android section
# describes. The upload key comes from ANDROID_KEYSTORE_PATH, ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS and
# ANDROID_KEY_PASSWORD, the app's debug key signs without them. GMAPS_API_KEY is the sampler's Google Maps key, a
# flat placeholder shows without it. The version comes from version.sh, MAVEN_ARGS adds
# Maven options such as -Dnative.optimization=b.
set -eu
app=${1:?usage: android-release.sh <app directory, such as examples/example-sampler>}
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../.." && pwd)

eval "$(sh "$here/version.sh")"
sh "$here/check-graalvm.sh"
echo "Building $app $VERSION_NAME ($VERSION_CODE)"

cd "$root"
mvn -B clean package -Pandroid -pl "$app" -am -DskipTests

cd "$root/$app/android"
sh ./gradlew --no-daemon bundleRelease "-PversionCode=$VERSION_CODE" "-PversionName=$VERSION_NAME"

aab="$root/$app/android/app/build/outputs/bundle/release/app-release.aab"
sh "$here/check-16kb.sh" "$aab"
echo "AAB: $aab"
