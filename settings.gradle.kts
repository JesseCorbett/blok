pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "blok"

include(":blok-core")
include(":blok-primitives")
include(":blok-components")
include(":blok-kotlinx-html")
include(":blok-markup")
include(":blok-runtime")
include(":blok-showcase")
include(":blok-docs-applets")
include(":blok-notes-clone")
project(":blok-notes-clone").projectDir = file("stress-test/blok-notes-clone")
