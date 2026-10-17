#!/bin/sh
# Builds libservices for iPhones and the arm64 simulator and wraps both into target/ExampleServices.xcframework,
# which the Xcode project next to this script embeds. Needs an arm64 Mac with Xcode, Maven and
# GraalVM in JAVA_HOME; extra arguments go to Maven.
set -e
cd "$(dirname "$0")/../.."
T=mobilefx-example-services/target
OUT=$T/ios
rm -rf "$OUT" $T/ExampleServices.xcframework

for SDK in iphoneos iphonesimulator; do
    if [ $SDK = iphoneos ]; then PROFILE=ios; PLATFORM=iPhoneOS; else PROFILE=ios-simulator; PLATFORM=iPhoneSimulator; fi
    mvn -q -B package -P$PROFILE -pl mobilefx-example-services -am "$@"

    # The framework's binary is the library, apps find it as @rpath/ExampleServices.framework/ExampleServices
    F=$OUT/$SDK/ExampleServices.framework
    mkdir -p "$F/Headers" "$F/Modules"
    cp $T/libservices.dylib "$F/ExampleServices"
    install_name_tool -id @rpath/ExampleServices.framework/ExampleServices "$F/ExampleServices" 2>/dev/null
    cp $T/graal_isolate.h mobile-platform/src/main/native/include/mobile_platform.h "$F/Headers/"
    # A framework module resolves the sibling header only with quotes
    sed 's/#include <graal_isolate.h>/#include "graal_isolate.h"/' $T/libservices.h > "$F/Headers/libservices.h"
    cat > "$F/Modules/module.modulemap" <<MAP
framework module ExampleServices {
    header "libservices.h"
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
    <string>ExampleServices</string>
    <key>CFBundleIdentifier</key>
    <string>us.hebi.mobile.ui.example.services.ExampleServices</string>
    <key>CFBundleName</key>
    <string>ExampleServices</string>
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
    -framework "$OUT/iphoneos/ExampleServices.framework" \
    -framework "$OUT/iphonesimulator/ExampleServices.framework" \
    -output $T/ExampleServices.xcframework
