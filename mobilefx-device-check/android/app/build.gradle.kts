plugins {
    id("com.android.application")
}

android {
    namespace = "us.hebi.mobile.ui.devicecheck"
    compileSdk = 36

    defaultConfig {
        applicationId = "us.hebi.mobile.ui.devicecheck"
        minSdk = 26 // android.api in the Maven pom
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }
}

dependencies {
    // mvn -Pandroid package -pl mobilefx-device-check -am writes it for app.name DeviceCheck: libdevice_check.so, the modules' Android classes and permissions
    implementation(files("../../target/device_check.aar"))
}
