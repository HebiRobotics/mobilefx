#!/bin/sh
# Fails unless JAVA_HOME is the GraalVM of graalvm.version in the root pom, the one jdk-mobile-libs was built for.
# A newer GraalVM builds an image whose JDK natives no longer match its classes.
set -eu
root=$(cd "$(dirname "$0")/../.." && pwd)

expected=$(sed -n 's|^.*<graalvm.version>\(.*\)</graalvm.version>.*$|\1|p' "$root/pom.xml" | head -n 1)
release="${JAVA_HOME:?JAVA_HOME is not set}/release"
actual=$(sed -n 's|^GRAALVM_VERSION="\(.*\)".*$|\1|p' "$release" 2>/dev/null | head -n 1)
if [ "$actual" != "$expected" ]; then
    echo "check-graalvm.sh: JAVA_HOME is GraalVM ${actual:-unknown} ($release), the pom's graalvm.version is $expected" >&2
    exit 1
fi
echo "GraalVM $actual"
