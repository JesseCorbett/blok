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
        nodejs {
            testTask {
                useMocha {
                    timeout = "15s"
                }
            }
        }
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

    applyDefaultHierarchyTemplate()

    sourceSets {
        commonMain.dependencies {
            implementation(project(":blok-core"))
            implementation(project(":blok-primitives"))
            implementation(project(":blok-components"))
            implementation(project(":blok-kotlinx-html"))
            implementation(project(":blok-markup"))
            implementation(project(":blok-runtime"))
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
        }
        val webMain by getting {
            dependencies {
                implementation("org.jetbrains.kotlinx:kotlinx-browser:0.5.0")
            }
        }
        jvmMain.dependencies {
            implementation("io.ktor:ktor-server-core-jvm:3.6.1")
            implementation("io.ktor:ktor-server-cio-jvm:3.6.1")
            implementation("io.ktor:ktor-server-websockets-jvm:3.6.1")
            implementation("io.ktor:ktor-server-content-negotiation-jvm:3.6.1")
            implementation("io.ktor:ktor-serialization-kotlinx-json-jvm:3.6.1")
            implementation("ch.qos.logback:logback-classic:1.6.8")
        }
        jvmTest.dependencies {
            implementation("io.ktor:ktor-server-test-host-jvm:3.6.1")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

tasks.register<JavaExec>("runServer") {
    group = "application"
    description = "Builds the JS + Wasm browser bundles and runs the Ktor server + Agent Control Plane + MCP."
    dependsOn("jsBrowserDistribution", "wasmJsBrowserDistribution")
    mainClass.set("dev.blok.showcase.server.ServerKt")
    val jvmCompilation = kotlin.jvm().compilations["main"]
    classpath = files(
        jvmCompilation.output.allOutputs,
        jvmCompilation.runtimeDependencyFiles
    )
    val distDir = layout.buildDirectory.dir("dist/js/productionExecutable")
    val wasmDistDir = layout.buildDirectory.dir("dist/wasmJs/productionExecutable")
    systemProperty("blok.webDistDir", distDir.get().asFile.absolutePath)
    systemProperty("blok.wasmDistDir", wasmDistDir.get().asFile.absolutePath)
}

tasks.register<JavaExec>("runMcpStdio") {
    group = "application"
    description = "Runs the Blok native MCP JSON-RPC 2.0 server over stdin/stdout."
    mainClass.set("dev.blok.showcase.server.McpStdioMainKt")
    val jvmCompilation = kotlin.jvm().compilations["main"]
    classpath = files(
        jvmCompilation.output.allOutputs,
        jvmCompilation.runtimeDependencyFiles
    )
    standardInput = System.`in`
}
