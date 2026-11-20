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
}

dependencies {
    implementation(project(":mobile"))
}
