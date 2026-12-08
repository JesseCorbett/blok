plugins {
    kotlin("multiplatform") version "2.5.0" apply false
    kotlin("plugin.serialization") version "2.5.0" apply false
    id("org.jetbrains.dokka") version "2.3.0"
}

allprojects {
    group = "dev.blok"
    version = "0.1.0-experimental"
}

dependencies {
    dokka(project(":blok-core"))
    dokka(project(":blok-primitives"))
    dokka(project(":blok-components"))
    dokka(project(":blok-kotlinx-html"))
    dokka(project(":blok-markup"))
    dokka(project(":blok-runtime"))
}

dokka {
    moduleName.set("Blok")
    dokkaPublications.html {
        outputDirectory.set(layout.buildDirectory.dir("dokka/html"))
    }
}

val syncDokkaToDocs = tasks.register<Sync>("syncDokkaToDocs") {
    group = "documentation"
    description = "Syncs aggregated Dokka HTML API reference into docs/api/."
    dependsOn(":dokkaGeneratePublicationHtml")
    from(layout.buildDirectory.dir("dokka/html"))
    into(layout.projectDirectory.dir("docs/api"))
}

val copyAppletsToDocs = tasks.register<Copy>("copyAppletsToDocs") {
    group = "documentation"
    description = "Copies compiled Kotlin/JS docs applets into docs/assets/."
    dependsOn(":blok-docs-applets:jsBrowserDistribution")
    from(project(":blok-docs-applets").layout.buildDirectory.dir("dist/js/productionExecutable")) {
        include("*.js")
    }
    into(layout.projectDirectory.dir("docs/assets"))
}

tasks.register("buildDocsSite") {
    group = "documentation"
    description = "Builds and updates docs/api/ (Dokka HTML) and docs/assets/blok-docs-applets.js for GitHub Pages."
    dependsOn(syncDokkaToDocs, copyAppletsToDocs)

    val docsDir = layout.projectDirectory.dir("docs")
    doLast {
        docsDir.file(".nojekyll").asFile.writeText("")
    }
}
