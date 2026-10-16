plugins {
    id("com.android.application")
}

android {
    namespace = "us.hebi.graalvm.mobile.tryout.services"
    compileSdk = 36

    defaultConfig {
        applicationId = "us.hebi.graalvm.mobile.tryout.services"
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
}

dependencies {
    // mvn -Pandroid package -pl mobilefx-example-services -am writes it: libservices.so, the modules' Android classes and permissions
    implementation(files("../../target/services.aar"))
}
