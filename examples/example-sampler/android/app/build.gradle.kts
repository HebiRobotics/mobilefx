plugins {
    id("com.android.application")
}

// A -P property, or the environment variable of scripts/ci/android-release.sh if the property is not set
fun setting(property: String, variable: String): String? =
    providers.gradleProperty(property).orElse(providers.environmentVariable(variable)).orNull

android {
    namespace = providers.gradleProperty("applicationId").get()
    compileSdk = providers.gradleProperty("compileSdk").get().toInt()

    defaultConfig {
        applicationId = providers.gradleProperty("applicationId").get()
        minSdk = providers.gradleProperty("minSdk").get().toInt()
        targetSdk = providers.gradleProperty("targetSdk").get().toInt()
        versionCode = providers.gradleProperty("versionCode").map(String::toInt).getOrElse(1)
        versionName = providers.gradleProperty("versionName").getOrElse("0.0.0-dev")
        manifestPlaceholders["label"] = providers.gradleProperty("label").get()
        // The Google Maps key of the Maps app, set with -P, in ~/.gradle/gradle.properties, or in the environment. It
        // must not be in the repo.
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

    // The only example that uses R8, so it also tests the keep rules in consumer-rules.pro of the library module
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // The debug key if there is no upload key, so the R8 build can be installed without a keystore
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
        }
    }

    // Java 8 like :mobile, because Gradle on GraalVM can't build the JDK image for a higher level
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}

// Without javac's warning that Java 8 is obsolete
tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.add("-Xlint:-options")
}

dependencies {
    implementation(project(":mobile"))
}
