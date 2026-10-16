#!/bin/sh
# Builds libhellofx for iPhones and the arm64 simulator and wraps both into target/HelloFx.xcframework,
# which the Xcode project next to this script embeds. Needs an arm64 Mac with Xcode, Maven and
# GraalVM in JAVA_HOME; extra arguments go to Maven.
set -e
cd "$(dirname "$0")/../.."
T=mobilefx-example-hello/target
OUT=$T/ios
rm -rf "$OUT" $T/HelloFx.xcframework

for SDK in iphoneos iphonesimulator; do
    if [ $SDK = iphoneos ]; then PROFILE=ios; PLATFORM=iPhoneOS; else PROFILE=ios-simulator; PLATFORM=iPhoneSimulator; fi
    mvn -q -B package -P$PROFILE -pl mobilefx-example-hello -am "$@"

    # The framework's binary is the library, apps find it as @rpath/HelloFx.framework/HelloFx
    F=$OUT/$SDK/HelloFx.framework
    mkdir -p "$F/Headers" "$F/Modules"
    cp $T/libhellofx.dylib "$F/HelloFx"
    install_name_tool -id @rpath/HelloFx.framework/HelloFx "$F/HelloFx" 2>/dev/null
    cp $T/graal_isolate.h mobile-platform/src/main/native/include/mobile_platform.h "$F/Headers/"
    # A framework module resolves the sibling header only with quotes
    sed 's/#include <graal_isolate.h>/#include "graal_isolate.h"/' $T/libhellofx.h > "$F/Headers/libhellofx.h"
    cat > "$F/Modules/module.modulemap" <<MAP
framework module HelloFx {
    header "libhellofx.h"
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
    <string>HelloFx</string>
    <key>CFBundleIdentifier</key>
    <string>us.hebi.mobile.ui.example.hello.HelloFx</string>
    <key>CFBundleName</key>
    <string>HelloFx</string>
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
    sh mobile-platform/ios/merge-info-plist.sh $T/attach/ios $T/attach/ios/Info.plist.sample > /dev/null
    # MobilePackageFeature rewrites target/attach/ios per image, the optional merge phase of the Xcode project reads this copy
    if [ -d $T/attach/ios ]; then cp -R $T/attach/ios "$OUT/$SDK/attach"; fi
done
xcodebuild -create-xcframework \
    -framework "$OUT/iphoneos/HelloFx.framework" \
    -framework "$OUT/iphonesimulator/HelloFx.framework" \
    -output $T/HelloFx.xcframework
