@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

plugins {
    kotlin("multiplatform")
    kotlin("plugin.serialization")
}

kotlin {
    jvmToolchain(21)

    jvm()
    js {
        browser {
            commonWebpackConfig {
                outputFileName = "blok-showcase.js"
            }
            testTask {
                enabled = false
            }
        }
        nodejs()
        binaries.executable()
    }
    wasmJs {
        browser {
            commonWebpackConfig {
                outputFileName = "blok-showcase-wasm.js"
            }
            testTask {
                enabled = false
            }
        }
        nodejs()
        binaries.executable()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":blok-core"))
            implementation(project(":blok-runtime"))
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
        }
        wasmJsMain.dependencies {
            implementation("org.jetbrains.kotlinx:kotlinx-browser:0.5.0")
        }
        jvmMain.dependencies {
            implementation("io.ktor:ktor-server-core-jvm:3.6.1")
            implementation("io.ktor:ktor-server-cio-jvm:3.6.1")
            implementation("io.ktor:ktor-server-websockets-jvm:3.6.1")
            implementation("io.ktor:ktor-server-content-negotiation-jvm:3.6.1")
            implementation("io.ktor:ktor-serialization-kotlinx-json-jvm:3.6.1")
            implementation("ch.qos.logback:logback-classic:1.6.8")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

tasks.register<JavaExec>("runServer") {
    group = "application"
    description = "Builds the browser bundle and runs the Ktor server + Agent Control Plane."
    dependsOn("jsBrowserDistribution")
    mainClass.set("dev.blok.showcase.server.ServerKt")
    val jvmCompilation = kotlin.jvm().compilations["main"]
    classpath = files(
        jvmCompilation.output.allOutputs,
        jvmCompilation.runtimeDependencyFiles
    )
    val distDir = layout.buildDirectory.dir("dist/js/productionExecutable")
    systemProperty("blok.webDistDir", distDir.get().asFile.absolutePath)
}
