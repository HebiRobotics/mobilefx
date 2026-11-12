#!/bin/sh
# Builds the App Store archive of an example app and hands it to App Store Connect: the framework with Maven, then
# xcodebuild archive and -exportArchive with the app's ios/ExportOptions.plist. Runs on an Apple Silicon Mac with
# Xcode from any directory, for example
#   APPLE_TEAM_ID=ABCDE12345 scripts/ci/ios-release.sh examples/example-sampler
# Needs JAVA_HOME, the GraalVM of the root pom. APPLE_TEAM_ID is the team that signs. ASC_KEY_PATH, ASC_KEY_ID and
# ASC_ISSUER_ID are an App Store Connect API key, without which Xcode uses the accounts it is signed in to.
# IOS_UPLOAD_TOOL is xcodebuild (the default) to upload in the export, altool to export an .ipa and upload it with
# xcrun altool, or none to only export the .ipa. IOS_BUNDLE_ID, when set, has to be the archive's bundle id.
# The version comes from version.sh, MAVEN_ARGS adds Maven options. Results go to <app>/ios/build.
set -eu
app=${1:?usage: ios-release.sh <app directory, such as examples/example-sampler>}
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../.." && pwd)
team=${APPLE_TEAM_ID:?APPLE_TEAM_ID is the team id of the Apple developer account}
tool=${IOS_UPLOAD_TOOL:-xcodebuild}
case "$tool" in
    xcodebuild|altool|none) ;;
    *) echo "ios-release.sh: IOS_UPLOAD_TOOL is xcodebuild, altool or none, not $tool" >&2; exit 2 ;;
esac

eval "$(sh "$here/version.sh")"
sh "$here/check-graalvm.sh"

ios="$root/$app/ios"
project=$(ls -d "$ios"/*.xcodeproj | head -n 1)
scheme=$(basename "$project" .xcodeproj)
build="$ios/build"
archive="$build/$scheme.xcarchive"
echo "Building $app $MARKETING_VERSION ($BUILD_NUMBER), scheme $scheme"

# The API key signs in for automatic signing, without it Xcode takes the accounts of its settings
set --
if [ -n "${ASC_KEY_PATH:-}" ]; then
    set -- -authenticationKeyPath "$ASC_KEY_PATH" \
        -authenticationKeyID "${ASC_KEY_ID:?ASC_KEY_ID goes with ASC_KEY_PATH}" \
        -authenticationKeyIssuerID "${ASC_ISSUER_ID:?ASC_ISSUER_ID goes with ASC_KEY_PATH}"
fi

cd "$root"
mvn -B clean package -Pios -pl "$app" -am -DskipTests

rm -rf "$build"
mkdir -p "$build"
xcodebuild archive -project "$project" -scheme "$scheme" -configuration Release \
    -destination 'generic/platform=iOS' -archivePath "$archive" -allowProvisioningUpdates "$@" \
    DEVELOPMENT_TEAM="$team" MARKETING_VERSION="$MARKETING_VERSION" CURRENT_PROJECT_VERSION="$BUILD_NUMBER"

bundle=$(/usr/libexec/PlistBuddy -c 'Print :ApplicationProperties:CFBundleIdentifier' "$archive/Info.plist")
if [ -n "${IOS_BUNDLE_ID:-}" ] && [ "$bundle" != "$IOS_BUNDLE_ID" ]; then
    echo "ios-release.sh: the archive's bundle id is $bundle, IOS_BUNDLE_ID is $IOS_BUNDLE_ID" >&2
    exit 1
fi

# Apple asks for a privacy manifest entry for each of these, the ones found here have to be in PrivacyInfo.xcprivacy
for binary in "$archive"/Products/Applications/*.app/"$scheme" "$archive"/Products/Applications/*.app/Frameworks/*.framework/*; do
    [ -f "$binary" ] && [ -x "$binary" ] || continue
    found=$( (nm -u "$binary" 2>/dev/null || true) | awk '{ print $NF }' | grep -Ex \
        '_(stat|fstat|lstat|fstatat|getattrlist|getattrlistbulk|fgetattrlist|getattrlistat|statfs|fstatfs|statvfs|fstatvfs|mach_absolute_time|OBJC_CLASS_\$_NSUserDefaults)' \
        | tr '\n' ' ' || true)
    echo "Required-reason symbols in $(basename "$binary"): ${found:-none}"
done

options="$build/ExportOptions.plist"
cp "$ios/ExportOptions.plist" "$options"
/usr/libexec/PlistBuddy -c "Set :teamID $team" "$options"
if [ "$tool" != xcodebuild ]; then
    /usr/libexec/PlistBuddy -c 'Set :destination export' "$options"
fi
xcodebuild -exportArchive -archivePath "$archive" -exportPath "$build/export" -exportOptionsPlist "$options" \
    -allowProvisioningUpdates "$@"

if [ "$tool" = altool ]; then
    # altool finds the key by its id in a private_keys directory
    keys="$build/private_keys"
    mkdir -p "$keys"
    cp "${ASC_KEY_PATH:?altool needs the API key}" "$keys/AuthKey_$ASC_KEY_ID.p8"
    API_PRIVATE_KEYS_DIR="$keys" xcrun altool --upload-app --type ios --file "$(ls "$build"/export/*.ipa | head -n 1)" \
        --apiKey "$ASC_KEY_ID" --apiIssuer "$ASC_ISSUER_ID"
    rm -rf "$keys"
fi
echo "Archive: $archive"
