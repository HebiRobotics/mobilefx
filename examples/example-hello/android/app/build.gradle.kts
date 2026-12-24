plugins {
    id("com.android.application")
}

android {
    namespace = providers.gradleProperty("applicationId").get()
    compileSdk = providers.gradleProperty("compileSdk").get().toInt()

    defaultConfig {
        applicationId = providers.gradleProperty("applicationId").get()
        minSdk = providers.gradleProperty("minSdk").get().toInt()
        targetSdk = providers.gradleProperty("targetSdk").get().toInt()
        versionCode = providers.gradleProperty("versionCode").map(String::toInt).getOrElse(1)
        versionName = providers.gradleProperty("versionName").getOrElse("1.0")
        manifestPlaceholders["label"] = providers.gradleProperty("label").get()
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
