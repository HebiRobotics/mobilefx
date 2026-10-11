plugins {
    id("com.android.application")
}

android {
    namespace = "us.hebi.graalvm.mobile.tryout.fx"
    compileSdk = 36

    defaultConfig {
        applicationId = "us.hebi.graalvm.mobile.tryout.fx"
        minSdk = 26 // android.api in the Maven pom
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        ndk {
            abiFilters += "arm64-v8a" // the only ABI graalvm-static-mobile builds
        }
    }
}

dependencies {
    // mvn -Pandroid package -pl example-jfx -am writes it: libhellofx.so, the modules' Android classes and permissions
    implementation(files("../../target/hellofx.aar"))
}
