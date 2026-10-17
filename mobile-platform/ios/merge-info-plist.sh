#!/bin/sh
# Adds the Partial-Info.plist fragments of the modules on the class path (extracted next to the image
# by MobilePackageFeature, directory in $1) to the property list in $2, which is created when missing.
# Top-level keys only, whole values; a key that the list already has is kept.
# Without $2 it is the built app's Info.plist, for an optional Xcode Run Script phase:
#   sh "$SRCROOT/<path>/merge-info-plist.sh" "$SRCROOT/<image dir>/ios/$PLATFORM_NAME/mobile"
set -e
PLIST="${2:-$TARGET_BUILD_DIR/$INFOPLIST_PATH}"
FORMAT=xml1
if [ -f "$PLIST" ] && head -c 6 "$PLIST" | grep -q bplist; then FORMAT=binary1; fi

# PlistBuddy skips keys that exist, so the reverse order lets the later name win as in Substrate
ls -r "$1"/*-Partial-Info.plist 2>/dev/null | while read -r FRAGMENT; do
    echo "Info.plist: merging $FRAGMENT"
    plutil -lint -s "$FRAGMENT" || { echo "error: $FRAGMENT is not a property list"; exit 1; }
    /usr/libexec/PlistBuddy -c "Merge \"$FRAGMENT\"" "$PLIST" > /dev/null
done
if [ ! -f "$PLIST" ]; then exit 0; fi
# PlistBuddy saves as XML
plutil -convert $FORMAT "$PLIST"

# App Store review rejects empty usage descriptions
plutil -convert xml1 -o - "$PLIST" | grep -A1 'UsageDescription</key>' | grep -v '^--$' | paste - - \
    | grep -E '<string/>|<string> *</string>' | while read -r LINE; do
    echo "warning: empty usage description in Info.plist: $LINE"
done
