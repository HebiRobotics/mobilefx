#!/bin/sh
# Fails unless docker/android builds its image with the GraalVM of graalvm.version in the root pom.
set -eu
root=$(cd "$(dirname "$0")/../.." && pwd)

expected=$(sed -n 's|^.*<graalvm.version>\(.*\)</graalvm.version>.*$|\1|p' "$root/pom.xml" | head -n 1)
actual=$(sed -n 's|^ARG GRAALVM_VERSION=\(.*\)$|\1|p' "$root/docker/android/Dockerfile" | tr -d '\r' | head -n 1)
if [ "$actual" != "$expected" ]; then
    echo "check-docker-graalvm.sh: docker/android/Dockerfile has GraalVM ${actual:-none}, the pom's graalvm.version is $expected" >&2
    exit 1
fi
echo "docker/android GraalVM $actual"
