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

tasks.register<Sync>("buildDocsSite") {
    group = "documentation"
    description = "Assembles the static docs site, aggregated Dokka HTML API reference, and interactive JS applets into site/."
    dependsOn(":dokkaGeneratePublicationHtml", ":blok-docs-applets:jsBrowserDistribution")

    val siteDir = layout.projectDirectory.dir("site")
    val docsSiteDir = layout.projectDirectory.dir("docs-site")
    val dokkaHtmlDir = layout.buildDirectory.dir("dokka/html")
    val appletsDistDir = project(":blok-docs-applets").layout.buildDirectory.dir("dist/js/productionExecutable")

    into(siteDir)
    from(docsSiteDir)
    from(dokkaHtmlDir) {
        into("api")
    }
    from(appletsDistDir) {
        into("assets")
    }

    doLast {
        siteDir.file(".nojekyll").asFile.writeText("")
    }
}
