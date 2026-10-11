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
        // mvn -Pandroid package -pl example -am writes it: libhello.so, the modules' Android classes, permissions and dependencies
        maven { url = uri("../target/repo") }
    }
}
rootProject.name = "hello-host"
include(":app")

// The one module that compiles its native code with Gradle, everything else is in the library from target/repo
include(":mobile-stub-hostlib")
project(":mobile-stub-hostlib").projectDir = file("../../mobile-stub-hostlib/android")
