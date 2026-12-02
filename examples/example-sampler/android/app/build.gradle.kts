plugins {
    id("com.android.application")
}

// The upload key of a store build, a -P property or else the environment variable of scripts/ci/android-release.sh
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

    // The one example with R8, which checks the keep rules of the library module's consumer-rules.pro
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // The upload key when one is given, the debug key otherwise, so that the R8 build installs without a keystore
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
        }
    }

    // Java 8 like :mobile, as Gradle on GraalVM cannot build the JDK image of a higher level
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
