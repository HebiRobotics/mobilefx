plugins {
    id("com.android.application")
}

// The upload key of a store build, a -P property or else the environment variable of scripts/ci/android-release.sh
fun setting(property: String, variable: String): String? =
    providers.gradleProperty(property).orElse(providers.environmentVariable(variable)).orNull

android {
    namespace = "us.hebi.mobilefx.sampler"
    compileSdk = 36

    defaultConfig {
        applicationId = "us.hebi.mobilefx.sampler"
        minSdk = 28 // android.api in the Maven pom
        targetSdk = 36
        versionCode = providers.gradleProperty("versionCode").map(String::toInt).getOrElse(1)
        versionName = providers.gradleProperty("versionName").getOrElse("0.0.0-dev")
        // The Maps app's Google Maps key, a -P property, ~/.gradle/gradle.properties or the environment, never in the repo
        manifestPlaceholders["mapsApiKey"] = setting("mapsApiKey", "GMAPS_API_KEY") ?: ""
    }

    signingConfigs {
        val keystore = setting("uploadKeystore", "ANDROID_KEYSTORE_PATH")
        if (keystore != null) {
            create("upload") {
                storeFile = file(keystore)
                storePassword = setting("uploadKeystorePassword", "ANDROID_KEYSTORE_PASSWORD")
                keyAlias = setting("uploadKeyAlias", "ANDROID_KEY_ALIAS")
                keyPassword = setting("uploadKeyPassword", "ANDROID_KEY_PASSWORD")
            }
        }
    }

    // The one example with R8, which checks the keep rules of the .aar's proguard.txt
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // The upload key when one is given, the debug key otherwise, so that the R8 build installs without a keystore
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
        }
    }
}

dependencies {
    // mvn -Pandroid package -pl examples/example-sampler -am writes it for app.name Sampler: libsampler.so, the modules' Android classes and permissions
    implementation(files("../../target/sampler.aar"))
    // the Maps app's map, maps.version in the Maven pom
    implementation("com.google.android.gms:play-services-maps:20.1.0")
}
