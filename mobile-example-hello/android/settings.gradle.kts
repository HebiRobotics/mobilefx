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
        // mvn -Pandroid package -pl mobile-example-hello -am writes it: libhello.so, the modules' Android classes, permissions and dependencies
        maven { url = uri("../target/repo") }
    }
}
rootProject.name = "hello-host"
include(":app")

// The one module that compiles its native code with Gradle, everything else is in the library from target/repo
include(":mobile-example-natives-hostlib")
project(":mobile-example-natives-hostlib").projectDir = file("../../mobile-example-natives-hostlib/android")
