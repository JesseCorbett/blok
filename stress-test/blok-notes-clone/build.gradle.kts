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
                outputFileName = "blok-notes-clone.js"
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

    applyDefaultHierarchyTemplate()

    sourceSets {
        commonMain.dependencies {
            implementation(project(":blok-core"))
            implementation(project(":blok-primitives"))
            implementation(project(":blok-components"))
            implementation(project(":blok-runtime"))
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
        }
        jsMain.dependencies {
            implementation("org.jetbrains.kotlinx:kotlinx-browser:0.5.0")
        }
        jvmMain.dependencies {
            implementation("io.ktor:ktor-server-core:3.6.1")
            implementation("io.ktor:ktor-server-cio:3.6.1")
            implementation("io.ktor:ktor-server-content-negotiation:3.6.1")
            implementation("io.ktor:ktor-server-websockets:3.6.1")
            implementation("io.ktor:ktor-serialization-kotlinx-json:3.6.1")
            implementation("ch.qos.logback:logback-classic:1.6.8")
        }
        jvmTest.dependencies {
            implementation("io.ktor:ktor-server-test-host:3.6.1")
            implementation("io.ktor:ktor-client-websockets:3.6.1")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
        }
    }
}

val jvmCompilation = kotlin.jvm().compilations.getByName("main")

tasks.register<JavaExec>("runServer") {
    group = "application"
    description = "Builds the JS browser bundle and serves Mochi Notes (Blok Clone) on port 8090."
    dependsOn("jvmMainClasses", "jsBrowserDistribution")
    mainClass.set("dev.blok.notes.server.MochiServerKt")
    classpath = files(jvmCompilation.output.allOutputs, jvmCompilation.runtimeDependencyFiles)
    systemProperty(
        "blok.notes.js.dist",
        layout.buildDirectory.dir("dist/js/productionExecutable").get().asFile.absolutePath,
    )
    systemProperty(
        "blok.runtime.mode",
        System.getProperty("blok.runtime.mode") ?: "development",
    )
}
