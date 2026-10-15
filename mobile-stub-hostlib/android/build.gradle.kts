plugins {
    id("com.android.library")
}

android {
    namespace = "us.hebi.mobile.example.natives.hostlib.android"
    compileSdk = 36
    ndkVersion = "29.0.14206865" // r29, the NDK that builds the image

    defaultConfig {
        minSdk = 26 // android.api in the Maven pom
        consumerProguardFiles("consumer-rules.pro")
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
