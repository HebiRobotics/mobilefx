#!/bin/sh
# Builds libsampler for iPhones and the arm64 simulator and wraps both into target/Sampler.xcframework,
# which the Xcode project next to this script embeds. Needs an arm64 Mac with Xcode, Maven and
# GraalVM in JAVA_HOME; extra arguments go to Maven.
set -e
cd "$(dirname "$0")/../.."
T=mobilefx-sampler/target
OUT=$T/ios
rm -rf "$OUT" $T/Sampler.xcframework

for SDK in iphoneos iphonesimulator; do
    if [ $SDK = iphoneos ]; then PROFILE=ios; PLATFORM=iPhoneOS; else PROFILE=ios-simulator; PLATFORM=iPhoneSimulator; fi
    mvn -q -B package -DskipTests -P$PROFILE -pl mobilefx-sampler -am "$@"

    # The framework's binary is the library, apps find it as @rpath/Sampler.framework/Sampler
    F=$OUT/$SDK/Sampler.framework
    mkdir -p "$F/Headers" "$F/Modules"
    cp $T/libsampler.dylib "$F/Sampler"
    install_name_tool -id @rpath/Sampler.framework/Sampler "$F/Sampler" 2>/dev/null
    cp $T/graal_isolate.h mobile-platform/src/main/native/include/mobile_platform.h "$F/Headers/"
    # A framework module resolves the sibling header only with quotes
    sed 's/#include <graal_isolate.h>/#include "graal_isolate.h"/' $T/libsampler.h > "$F/Headers/libsampler.h"
    cat > "$F/Modules/module.modulemap" <<MAP
framework module Sampler {
    header "libsampler.h"
    header "mobile_platform.h"
    export *
}
MAP
    cat > "$F/Info.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
    <key>CFBundleExecutable</key>
    <string>Sampler</string>
    <key>CFBundleIdentifier</key>
    <string>us.hebi.graalvm.mobile.sampler.Sampler</string>
    <key>CFBundleName</key>
    <string>Sampler</string>
    <key>CFBundlePackageType</key>
    <string>FMWK</string>
    <key>CFBundleShortVersionString</key>
    <string>1.0</string>
    <key>CFBundleVersion</key>
    <string>1</string>
    <key>CFBundleSupportedPlatforms</key>
    <array>
        <string>$PLATFORM</string>
    </array>
    <key>MinimumOSVersion</key>
    <string>15.0</string>
</dict>
</plist>
PLIST
    # What the modules ask for in the app's Info.plist, as one file to copy from
    sh mobile-platform/ios/merge-info-plist.sh $T/mobile/ios $T/mobile/ios/Info.plist.sample > /dev/null
    # MobilePackageFeature rewrites target/mobile/ios per image, the optional merge phase of the Xcode project reads this copy
    if [ -d $T/mobile/ios ]; then cp -R $T/mobile/ios "$OUT/$SDK/mobile"; fi
done
xcodebuild -create-xcframework \
    -framework "$OUT/iphoneos/Sampler.framework" \
    -framework "$OUT/iphonesimulator/Sampler.framework" \
    -output $T/Sampler.xcframework
