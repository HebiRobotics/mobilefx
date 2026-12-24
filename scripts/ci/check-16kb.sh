#!/bin/sh
# Fails unless every shared library in the given AABs, APKs, or AARs has its LOAD segments aligned to 16 KB or more,
# which Google Play requires of apps for Android 15 and later. READELF picks another readelf, such as
# llvm-readelf of the NDK.
set -eu
[ $# -gt 0 ] || { echo "usage: check-16kb.sh app.aab..." >&2; exit 2; }
readelf=${READELF:-readelf}
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

failed=0
checked=0
for archive in "$@"; do
    for entry in $(unzip -Z1 "$archive" | grep '\.so$'); do
        unzip -p "$archive" "$entry" > "$work/lib.so"
        aligns=$("$readelf" -lW "$work/lib.so" | awk '$1 == "LOAD" { print $NF }')
        if [ -z "$aligns" ]; then
            echo "$archive $entry: no LOAD segments" >&2
            failed=1
            continue
        fi
        for align in $aligns; do
            if [ $((align)) -lt 16384 ]; then
                echo "$archive $entry: LOAD segment aligned to $align, below 16 KB" >&2
                failed=1
            fi
        done
        echo "$entry: $(echo $aligns | tr ' ' ',')"
        checked=$((checked + 1))
    done
done
if [ "$checked" -eq 0 ]; then
    echo "check-16kb.sh: no .so in $*" >&2
    exit 1
fi
exit $failed
