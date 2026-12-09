plugins {
    kotlin("multiplatform")
    kotlin("plugin.serialization")
}

kotlin {
    js {
        browser {
            commonWebpackConfig {
                outputFileName = "blok-docs-applets.js"
            }
            testTask {
                enabled = false
            }
        }
        nodejs {
            testTask {
                useMocha {
                    timeout = "15s"
                }
            }
        }
        binaries.executable()
    }

    sourceSets {
        jsMain.dependencies {
            implementation(project(":blok-core"))
            implementation(project(":blok-runtime"))
            implementation(project(":blok-primitives"))
            implementation(project(":blok-components"))
            implementation(project(":blok-kotlinx-html"))
            implementation(project(":blok-markup"))
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")
            implementation("org.jetbrains.kotlinx:kotlinx-browser:0.5.0")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
