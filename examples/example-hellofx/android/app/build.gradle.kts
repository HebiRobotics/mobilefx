plugins {
    id("com.android.application")
}

android {
    namespace = "us.hebi.mobilefx.example.hello"
    compileSdk = 36

    defaultConfig {
        applicationId = "us.hebi.mobilefx.example.hello"
        minSdk = 28 // android.api in the Maven pom
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
}

dependencies {
    // mvn -Pandroid package -pl examples/example-hellofx -am writes it for app.name HelloFx: libhello_fx.so, the modules' Android classes and permissions
    implementation(files("../../target/hello_fx.aar"))
}
