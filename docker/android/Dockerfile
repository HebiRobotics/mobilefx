# The Android toolchain for building in a Linux container on Windows and Mac hosts (see docs/building.md): Oracle
# GraalVM 25.6, the NDK r29, an Android SDK with platform 36, its build tools, and Maven. Run Maven in it with the app
# mounted at /app.
# The image is x86_64 on any host, because it contains the Linux x86_64 builds of GraalVM and the NDK. A Mac with Apple
# silicon emulates it.
FROM --platform=linux/amd64 ubuntu:24.04

# graalvm.version of the root pom, the GraalVM that jdk-mobile-libs was built for (scripts/ci/check-docker-graalvm.sh)
ARG GRAALVM_VERSION=25.6.5.1
ARG GRAALVM_URL=https://gds.oracle.com/download/graal/25i6/archive/graalvm-jdk-25i6-25.0.5.1_linux-x64_bin.tar.gz
ARG GRAALVM_SHA256=c258365739c022ee2189bc83dac72c3627f34cb0b02668e4bd3969380ed54b69
ARG MAVEN_VERSION=3.9.11
ARG MAVEN_SHA512=bcfe4fe305c962ace56ac7b5fc7a08b87d5abd8b7e89027ab251069faebee516b0ded8961445d6d91ec1985dfe30f8153268843c89aa392733d1a3ec956c9978
ARG ANDROID_TOOLS=commandlinetools-linux-13114758_latest.zip
ARG ANDROID_TOOLS_SHA256=7ec965280a073311c339e571cd5de778b9975026cfcbe79f2b1cdcb1e15317ee
ARG NDK_VERSION=29.0.14206865
ARG ANDROID_PLATFORM=36
ARG BUILD_TOOLS=36.0.0

# libfreetype6 and libpangoft2-1.0-0 are for the JavaFX fonts in the tests of the app. The tests run headless and draw
# in software, so they don't need X11 or OpenGL.
RUN apt-get update \
 && apt-get install -y --no-install-recommends ca-certificates curl unzip gcc libc6-dev zlib1g-dev libfreetype6 libpangoft2-1.0-0 \
 && rm -rf /var/lib/apt/lists/*

RUN curl -fsSL -o /tmp/graalvm.tar.gz "$GRAALVM_URL" \
 && echo "$GRAALVM_SHA256  /tmp/graalvm.tar.gz" | sha256sum -c - \
 && mkdir /opt/graalvm \
 && tar xzf /tmp/graalvm.tar.gz -C /opt/graalvm --strip-components=1 \
 && rm /tmp/graalvm.tar.gz \
 && grep -Fx "GRAALVM_VERSION=\"$GRAALVM_VERSION\"" /opt/graalvm/release

RUN curl -fsSL -o /tmp/maven.tar.gz "https://archive.apache.org/dist/maven/maven-3/$MAVEN_VERSION/binaries/apache-maven-$MAVEN_VERSION-bin.tar.gz" \
 && echo "$MAVEN_SHA512  /tmp/maven.tar.gz" | sha512sum -c - \
 && mkdir /opt/maven \
 && tar xzf /tmp/maven.tar.gz -C /opt/maven --strip-components=1 \
 && rm /tmp/maven.tar.gz

ENV JAVA_HOME=/opt/graalvm \
    ANDROID_HOME=/opt/android-sdk \
    ANDROID_NDK_HOME=/opt/android-sdk/ndk/$NDK_VERSION
ENV PATH=$JAVA_HOME/bin:/opt/maven/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH

RUN curl -fsSL -o /tmp/tools.zip "https://dl.google.com/android/repository/$ANDROID_TOOLS" \
 && echo "$ANDROID_TOOLS_SHA256  /tmp/tools.zip" | sha256sum -c - \
 && mkdir -p $ANDROID_HOME/cmdline-tools \
 && unzip -q /tmp/tools.zip -d $ANDROID_HOME/cmdline-tools \
 && mv $ANDROID_HOME/cmdline-tools/cmdline-tools $ANDROID_HOME/cmdline-tools/latest \
 && rm /tmp/tools.zip \
 && yes | sdkmanager --licenses > /dev/null \
 && sdkmanager --install "platforms;android-$ANDROID_PLATFORM" "build-tools;$BUILD_TOOLS" platform-tools "ndk;$NDK_VERSION" > /dev/null

WORKDIR /app
