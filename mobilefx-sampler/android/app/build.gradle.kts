plugins {
    id("com.android.application")
}

android {
    namespace = "us.hebi.graalvm.mobile.sampler"
    compileSdk = 36

    defaultConfig {
        applicationId = "us.hebi.graalvm.mobile.sampler"
        minSdk = 26 // android.api in the Maven pom
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    // The one example with R8, which checks the keep rules of the .aar's proguard.txt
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
    // mvn -Pandroid package -pl mobilefx-sampler -am writes it for app.name Sampler: libsampler.so, the modules' Android classes and permissions
    implementation(files("../../target/sampler.aar"))
}
