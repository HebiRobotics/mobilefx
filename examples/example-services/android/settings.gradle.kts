pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "Services"
include(":app")
// The library module that the Android image build writes next to the image, with the image, the modules'
// Android sources and their permissions
include(":mobile")
project(":mobile").projectDir = file("../target/android")
