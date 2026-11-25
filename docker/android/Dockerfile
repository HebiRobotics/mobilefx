# The Android toolchain of Building in a Linux container, for Windows and Mac hosts: Oracle GraalVM 25.5, the NDK r29,
# an Android SDK with platform 36, its build tools and Maven. Run Maven in it with the app mounted at /app, see docs/building.md.
FROM ubuntu:24.04

ARG GRAALVM_URL=https://gds.oracle.com/download/graal/25i5/latest/graalvm-jdk-25i5-25_linux-x64_bin.tar.gz
ARG MAVEN_VERSION=3.9.11
ARG ANDROID_TOOLS=commandlinetools-linux-13114758_latest.zip
ARG NDK_VERSION=29.0.14206865
ARG ANDROID_PLATFORM=36
ARG BUILD_TOOLS=36.0.0

RUN apt-get update \
 && apt-get install -y --no-install-recommends ca-certificates curl unzip gcc libc6-dev zlib1g-dev \
 && rm -rf /var/lib/apt/lists/*

RUN mkdir /opt/graalvm \
 && curl -fsSL "$GRAALVM_URL" | tar xz -C /opt/graalvm --strip-components=1 \
 && grep GRAALVM_VERSION /opt/graalvm/release

RUN mkdir /opt/maven \
 && curl -fsSL "https://archive.apache.org/dist/maven/maven-3/$MAVEN_VERSION/binaries/apache-maven-$MAVEN_VERSION-bin.tar.gz" \
    | tar xz -C /opt/maven --strip-components=1

ENV JAVA_HOME=/opt/graalvm \
    ANDROID_HOME=/opt/android-sdk \
    ANDROID_NDK_HOME=/opt/android-sdk/ndk/$NDK_VERSION
ENV PATH=$JAVA_HOME/bin:/opt/maven/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH

RUN curl -fsSL -o /tmp/tools.zip "https://dl.google.com/android/repository/$ANDROID_TOOLS" \
 && mkdir -p $ANDROID_HOME/cmdline-tools \
 && unzip -q /tmp/tools.zip -d $ANDROID_HOME/cmdline-tools \
 && mv $ANDROID_HOME/cmdline-tools/cmdline-tools $ANDROID_HOME/cmdline-tools/latest \
 && rm /tmp/tools.zip \
 && yes | sdkmanager --licenses > /dev/null \
 && sdkmanager --install "platforms;android-$ANDROID_PLATFORM" "build-tools;$BUILD_TOOLS" platform-tools "ndk;$NDK_VERSION" > /dev/null

WORKDIR /app
