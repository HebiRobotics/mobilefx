plugins {
    id("com.android.application")
}

android {
    namespace = "us.hebi.graalvm.mobile.tryout"
    compileSdk = 36

    defaultConfig {
        applicationId = "us.hebi.graalvm.mobile.tryout"
        minSdk = 26 // android.api in the Maven pom
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        ndk {
            abiFilters += "arm64-v8a" // the only ABI graalvm-static-mobile builds
        }
    }

    // mobile-stub-hostlib's library has to be a file the image can load, AGP leaves libraries in the APK otherwise
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("us.hebi.graalvm:mobile-example:1.0-SNAPSHOT")
    implementation(project(":mobile-stub-hostlib"))
}
