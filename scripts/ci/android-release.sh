#!/bin/sh
# Builds the Play bundle of an example app: the Android image with Maven, then the release AAB with Gradle, and
# checks its libraries for 16 KB pages. Runs on Linux x86_64 from any directory, for example
#   scripts/ci/android-release.sh examples/example-sampler
# Needs JAVA_HOME (the GraalVM of the root pom), ANDROID_HOME, and ANDROID_NDK_HOME, see docs/store-publishing.md.
# The upload key comes from ANDROID_KEYSTORE_PATH, ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS, and
# ANDROID_KEY_PASSWORD. Without them the sampler is signed with the debug key. GMAPS_API_KEY is the Google Maps key of
# the sampler. Without it the map is a flat placeholder. The version comes from version.sh, and MAVEN_ARGS adds Maven
# options such as -Dnative.optimization=b.
set -eu
app=${1:?usage: android-release.sh <app directory, such as examples/example-sampler>}
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../.." && pwd)

eval "$(sh "$here/version.sh")"
echo "Building $app $VERSION_NAME ($VERSION_CODE)"

cd "$root"
mvn -B clean package -Pandroid -pl "$app" -am -DskipTests

cd "$root/$app/android"
sh ./gradlew --no-daemon bundleRelease "-PversionCode=$VERSION_CODE" "-PversionName=$VERSION_NAME"

aab="$root/$app/android/app/build/outputs/bundle/release/app-release.aab"
sh "$here/check-16kb.sh" "$aab"
echo "AAB: $aab"
