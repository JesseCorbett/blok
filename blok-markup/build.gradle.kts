@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

plugins {
    kotlin("multiplatform")
    id("org.jetbrains.dokka")
}

kotlin {
    jvmToolchain(21)

    jvm()
    js {
        browser {
            testTask {
                enabled = false
            }
        }
        nodejs()
    }
    wasmJs {
        browser {
            testTask {
                enabled = false
            }
        }
        nodejs()
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":blok-core"))
            compileOnly("org.jetbrains.kotlinx:kotlinx-html:0.12.0")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.kotlinx:kotlinx-html:0.12.0")
        }
    }
}
