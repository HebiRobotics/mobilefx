#!/bin/sh
# Prints the version of a store build as KEY=value lines, for $GITHUB_OUTPUT or eval:
#   VERSION_NAME       the tag without its v on a v* tag, otherwise the version of the root pom (versionName)
#   VERSION_CODE       GITHUB_RUN_NUMBER plus VERSION_CODE_OFFSET, 1 outside of GitHub (versionCode)
#   MARKETING_VERSION  VERSION_NAME up to its first -, at most three numbers (CFBundleShortVersionString)
#   BUILD_NUMBER       VERSION_CODE (CFBundleVersion)
# A v* tag has to match the version of the root pom. VERSION_NAME and VERSION_CODE that are already set are kept.
set -eu
root=$(cd "$(dirname "$0")/../.." && pwd)

if [ -z "${VERSION_NAME:-}" ]; then
    case "${GITHUB_REF_TYPE:-}:${GITHUB_REF_NAME:-}" in
        tag:v*)
            VERSION_NAME=${GITHUB_REF_NAME#v}
            pom_version=$(sed -n 's|^    <version>\(.*\)</version>.*$|\1|p' "$root/pom.xml" | head -n 1)
            if [ "$VERSION_NAME" != "$pom_version" ]; then
                echo "version.sh: tag $GITHUB_REF_NAME is not the root pom's version $pom_version" >&2
                exit 1
            fi ;;
        *) VERSION_NAME=$(sed -n 's|^    <version>\(.*\)</version>.*$|\1|p' "$root/pom.xml" | head -n 1) ;;
    esac
fi
if [ -z "${VERSION_CODE:-}" ]; then
    VERSION_CODE=$(( ${GITHUB_RUN_NUMBER:-1} + ${VERSION_CODE_OFFSET:-0} ))
fi
MARKETING_VERSION=${VERSION_NAME%%-*}

if ! printf '%s\n' "$MARKETING_VERSION" | grep -Eq '^[0-9]+(\.[0-9]+){0,2}$'; then
    echo "version.sh: iOS needs one to three numbers before any -suffix, not $VERSION_NAME" >&2
    exit 1
fi
# Play takes up to 2100000000
if [ "$VERSION_CODE" -lt 1 ] || [ "$VERSION_CODE" -gt 2100000000 ]; then
    echo "version.sh: version code $VERSION_CODE is out of Play's range 1 to 2100000000" >&2
    exit 1
fi

echo "VERSION_NAME=$VERSION_NAME"
echo "VERSION_CODE=$VERSION_CODE"
echo "MARKETING_VERSION=$MARKETING_VERSION"
echo "BUILD_NUMBER=$VERSION_CODE"
