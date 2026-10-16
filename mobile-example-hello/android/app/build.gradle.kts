plugins {
    id("com.android.application")
}

android {
    namespace = "us.hebi.mobile.example.hello"
    compileSdk = 36

    defaultConfig {
        applicationId = "us.hebi.mobile.example.hello"
        minSdk = 26 // android.api in the Maven pom
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        ndk {
            abiFilters += "arm64-v8a" // the only ABI graalvm-static-mobile builds
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // The debug key, so that the R8 build installs without a keystore. Replace it with yours
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("us.hebi.mobile:mobile-example-hello:1.0-SNAPSHOT")
}
