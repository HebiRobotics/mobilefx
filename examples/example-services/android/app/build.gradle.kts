plugins {
    id("com.android.application")
}

android {
    namespace = "us.hebi.mobilefx.example.services"
    compileSdk = 36

    defaultConfig {
        applicationId = "us.hebi.mobilefx.example.services"
        minSdk = 28 // android.api in the Maven pom
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }
}

dependencies {
    // mvn -Pandroid package -pl examples/example-services -am writes it for app.name Services: libservices.so, the modules' Android classes and permissions
    implementation(files("../../target/services.aar"))
}
