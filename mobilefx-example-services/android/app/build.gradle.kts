plugins {
    id("com.android.application")
}

android {
    namespace = "us.hebi.mobile.ui.example.services"
    compileSdk = 36

    defaultConfig {
        applicationId = "us.hebi.mobile.ui.example.services"
        minSdk = 26 // android.api in the Maven pom
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }
}

dependencies {
    // mvn -Pandroid package -pl mobilefx-example-services -am writes it for app.name Services: libservices.so, the modules' Android classes and permissions
    implementation(files("../../target/services.aar"))
}
