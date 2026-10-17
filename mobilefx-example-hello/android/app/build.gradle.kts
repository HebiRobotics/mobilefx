plugins {
    id("com.android.application")
}

android {
    namespace = "us.hebi.mobile.ui.example.hello"
    compileSdk = 36

    defaultConfig {
        applicationId = "us.hebi.mobile.ui.example.hello"
        minSdk = 26 // android.api in the Maven pom
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }
}

dependencies {
    // mvn -Pandroid package -pl mobilefx-example-hello -am writes it for app.name HelloFx: libhello_fx.so, the modules' Android classes and permissions
    implementation(files("../../target/hello_fx.aar"))
}
