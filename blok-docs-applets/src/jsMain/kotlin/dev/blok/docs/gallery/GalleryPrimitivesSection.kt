package dev.blok.docs.gallery

import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.components.BadgeTone
import dev.blok.components.statusBadge
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.CellAlign
import dev.blok.primitives.InputKind
import dev.blok.primitives.LinkVariant
import dev.blok.primitives.LivePoliteness
import dev.blok.primitives.PictureSource
import dev.blok.primitives.ScrollAxis
import dev.blok.primitives.SortDirection
import dev.blok.primitives.TableHeaderScope
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.article
import dev.blok.primitives.aside
import dev.blok.primitives.aspectBox
import dev.blok.primitives.button
import dev.blok.primitives.checkbox
import dev.blok.primitives.checkboxGroup
import dev.blok.primitives.choiceGroup
import dev.blok.primitives.codeBlock
import dev.blok.primitives.column
import dev.blok.primitives.containerBox
import dev.blok.primitives.descriptionList
import dev.blok.primitives.dialog
import dev.blok.primitives.disclosure
import dev.blok.primitives.divider
import dev.blok.primitives.fileDropZone
import dev.blok.primitives.form
import dev.blok.primitives.grid
import dev.blok.primitives.heading
import dev.blok.primitives.img
import dev.blok.primitives.inlineText
import dev.blok.primitives.keyed
import dev.blok.primitives.landmarkNav
import dev.blok.primitives.link
import dev.blok.primitives.list
import dev.blok.primitives.liveRegion
import dev.blok.primitives.mainShell
import dev.blok.primitives.meter
import dev.blok.primitives.numberInput
import dev.blok.primitives.picture
import dev.blok.primitives.popover
import dev.blok.primitives.rangeInput
import dev.blok.primitives.row
import dev.blok.primitives.scrollBox
import dev.blok.primitives.section
import dev.blok.primitives.selectField
import dev.blok.primitives.showWhen
import dev.blok.primitives.spacer
import dev.blok.primitives.stickyBox
import dev.blok.primitives.subgrid
import dev.blok.primitives.surface
import dev.blok.primitives.svg
import dev.blok.primitives.switchToggle
import dev.blok.primitives.table
import dev.blok.primitives.text
import dev.blok.primitives.textArea
import dev.blok.primitives.textInput
import dev.blok.primitives.visuallyHidden
import dev.blok.style.AltText
import dev.blok.style.FlexAlign
import dev.blok.style.FlexDirection
import dev.blok.style.FlexJustify
import dev.blok.style.Fr
import dev.blok.style.MediaFit
import dev.blok.style.Percent
import dev.blok.style.Px
import dev.blok.style.Radii
import dev.blok.style.Rem
import dev.blok.style.RepeatAutoFit
import dev.blok.style.Space
import dev.blok.style.SurfaceLayer
import dev.blok.style.SurfaceTone
import dev.blok.topology.LayoutKind
import dev.blok.topology.TopologyScope

private const val DEMO_SVG_DARK_DATA_URI: String =
    "data:image/svg+xml;utf8,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 320 180'%3E%3Cdefs%3E%3ClinearGradient id='g' x1='0' y1='0' x2='1' y2='1'%3E%3Cstop offset='0%25' stop-color='%231e293b'/%3E%3Cstop offset='100%25' stop-color='%23312e81'/%3E%3C/linearGradient%3E%3C/defs%3E%3Crect width='320' height='180' fill='url(%23g)'/%3E%3Ccircle cx='78' cy='90' r='44' fill='%2338bdf8' fill-opacity='0.28'/%3E%3Ccircle cx='240' cy='76' r='56' fill='%23a855f7' fill-opacity='0.24'/%3E%3Ctext x='24' y='100' fill='%23f8fafc' font-family='system-ui,sans-serif' font-size='18' font-weight='700'%3EBlok OKLCH Media%3C/text%3E%3Ctext x='24' y='124' fill='%23cbd5e1' font-family='monospace' font-size='12'%3EAltText + CLS-free 16:9%3C/text%3E%3C/svg%3E"

private const val DEMO_SVG_LIGHT_DATA_URI: String =
    "data:image/svg+xml;utf8,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 320 180'%3E%3Cdefs%3E%3ClinearGradient id='g' x1='0' y1='0' x2='1' y2='1'%3E%3Cstop offset='0%25' stop-color='%23e0f2fe'/%3E%3Cstop offset='100%25' stop-color='%23ede9fe'/%3E%3C/linearGradient%3E%3C/defs%3E%3Crect width='320' height='180' fill='url(%23g)'/%3E%3Ccircle cx='78' cy='90' r='44' fill='%230284c7' fill-opacity='0.18'/%3E%3Ccircle cx='240' cy='76' r='56' fill='%237c3aed' fill-opacity='0.16'/%3E%3Ctext x='24' y='100' fill='%230f172a' font-family='system-ui,sans-serif' font-size='18' font-weight='700'%3EBlok Art-Directed%3C/text%3E%3Ctext x='24' y='124' fill='%23334155' font-family='monospace' font-size='12'%3Epicture + source media%3C/text%3E%3C/svg%3E"

internal fun TopologyScope.galleryCard(
    id: String,
    store: GalleryStore,
    category: GalleryCategory,
    title: String,
    badge: String,
    badgeTone: BadgeTone = BadgeTone.Info,
    subtitle: String,
    keywords: String,
    kotlinDsl: String,
    content: TopologyScope.() -> Unit,
) {
    showWhen(
        id = "$id.visible",
        condition = store.matchesCard(category, "$title $badge $subtitle $keywords"),
    ) {
        surface(
            id = id,
            tone = SurfaceTone.Surface1,
            padding = Space.Md,
            radius = Radii.Md,
            bordered = true,
            tag = "section",
            ariaLabel = title,
        ) {
            column(id = "$id.stack", gap = Space.Md) {
                row(
                    id = "$id.header",
                    gap = Space.Sm,
                    align = FlexAlign.Center,
                    justify = FlexJustify.Between,
                    wrap = true,
                ) {
                    column(id = "$id.titles", gap = Space.Xs) {
                        heading(
                            id = "$id.heading",
                            level = 3,
                            text = title,
                            tone = TextTone.Primary,
                        )
                        text(
                            id = "$id.subtitle",
                            content = subtitle,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                        )
                    }
                    statusBadge(
                        id = "$id.badge",
                        label = badge,
                        tone = badgeTone,
                    )
                }

                content()

                disclosure(
                    id = "$id.dsl",
                    summary = "Kotlin DSL — $title",
                ) {
                    codeBlock(
                        id = "$id.dsl.code",
                        code = kotlinDsl.trimIndent(),
                        language = "kotlin",
                    )
                }
            }
        }
    }
}

internal fun TopologyScope.renderPrimitivesSections(
    store: GalleryStore,
    c: GalleryContract,
) {
    renderLayoutAndLandmarksPrimitives(store, c)
    renderContentAndMediaPrimitives(store, c)
    renderControlsAndFormsPrimitives(store, c)
    renderOverlayPrimitives(store, c)
}

private fun TopologyScope.renderLayoutAndLandmarksPrimitives(
    store: GalleryStore,
    c: GalleryContract,
) {
    galleryCard(
        id = "prim.card.surface",
        store = store,
        category = GalleryCategory.LayoutAndLandmarks,
        title = "surface · OKLCH Semantic Tones",
        badge = "Primitive",
        subtitle = "Contrast-verified SurfaceContext containers propagating background, ink, and border tokens.",
        keywords = "surface tone canvas surface1 surface2 elevated accent info success warning danger cortex brandsolid",
        kotlinDsl = """
            surface("panel", tone = SurfaceTone.Surface2, padding = Space.Md, radius = Radii.Md) {
                text("copy", "Ambient SurfaceContext verified against APCA Lc.")
            }
        """,
    ) {
        grid("prim.surface.grid", columns = RepeatAutoFit(Rem(9.0)), gap = Space.Sm) {
            val tones = listOf(
                SurfaceTone.Surface1 to "Surface1",
                SurfaceTone.Surface2 to "Surface2",
                SurfaceTone.Elevated to "Elevated",
                SurfaceTone.Accent to "Accent",
                SurfaceTone.Info to "Info",
                SurfaceTone.Success to "Success",
                SurfaceTone.Warning to "Warning",
                SurfaceTone.Danger to "Danger",
                SurfaceTone.Cortex to "Cortex",
                SurfaceTone.BrandSolid to "BrandSolid",
            )
            for ((tone, label) in tones) {
                surface(
                    id = "prim.surface.sample.${tone.name.lowercase()}",
                    tone = tone,
                    padding = Space.Sm,
                    radius = Radii.Sm,
                    tag = "div",
                ) {
                    text(
                        id = "prim.surface.sample.${tone.name.lowercase()}.lbl",
                        content = label,
                        tone = TextTone.Primary,
                        emphasis = TextEmphasis.Label,
                        tag = "span",
                    )
                }
            }
        }
    }

    galleryCard(
        id = "prim.card.layout",
        store = store,
        category = GalleryCategory.LayoutAndLandmarks,
        title = "row · column · grid · subgrid · divider · spacer · containerBox",
        badge = "Primitive",
        subtitle = "Logical flex, CSS Grid, subgrid track inheritance, vertical/horizontal dividers, spacers, and container queries.",
        keywords = "row column grid subgrid divider spacer containerBox layout flex",
        kotlinDsl = """
            containerBox("box", containerName = "demo-card", maxInlineSize = Rem(48.0)) {
                grid("g", columns = listOf(Fr(1.0), Fr(1.0), Fr(1.0)), gap = Space.Sm) {
                    subgrid("sg", spanColumns = 3, gap = Space.Sm) {
                        surface("c1", tone = SurfaceTone.Surface2) { text("t1", "Track 1") }
                        surface("c2", tone = SurfaceTone.Surface2) { text("t2", "Track 2") }
                        surface("c3", tone = SurfaceTone.Surface2) { text("t3", "Track 3") }
                    }
                }
            }
        """,
    ) {
        containerBox(
            id = "prim.layout.container",
            containerName = "gallery-layout-demo",
            maxInlineSize = Rem(52.0),
        ) {
            column("prim.layout.col", gap = Space.Sm) {
                row("prim.layout.row", gap = Space.Sm, align = FlexAlign.Center) {
                    surface("prim.layout.r1", tone = SurfaceTone.Surface2, padding = Space.Xs, tag = "div") {
                        text("prim.layout.r1.t", "Row item A", emphasis = TextEmphasis.Caption, tag = "span")
                    }
                    divider("prim.layout.vdiv", vertical = true)
                    surface("prim.layout.r2", tone = SurfaceTone.Surface2, padding = Space.Xs, tag = "div") {
                        text("prim.layout.r2.t", "Vertical divider", emphasis = TextEmphasis.Caption, tag = "span")
                    }
                    spacer("prim.layout.spacer", size = Space.Md)
                    surface("prim.layout.r3", tone = SurfaceTone.Info, padding = Space.Xs, tag = "div") {
                        text("prim.layout.r3.t", "After spacer(Md)", emphasis = TextEmphasis.Caption, tag = "span")
                    }
                }
                divider("prim.layout.hdiv")
                grid(
                    id = "prim.layout.grid",
                    columns = listOf(Fr(1.0), Fr(1.0), Fr(1.0)),
                    gap = Space.Sm,
                ) {
                    subgrid("prim.layout.subgrid", spanColumns = 3, gap = Space.Sm) {
                        surface("prim.layout.sg1", tone = SurfaceTone.Surface2, padding = Space.Sm, tag = "div") {
                            text("prim.layout.sg1.t", "Subgrid Col 1", emphasis = TextEmphasis.Label, tag = "span")
                        }
                        surface("prim.layout.sg2", tone = SurfaceTone.Surface2, padding = Space.Sm, tag = "div") {
                            text("prim.layout.sg2.t", "Subgrid Col 2", emphasis = TextEmphasis.Label, tag = "span")
                        }
                        surface("prim.layout.sg3", tone = SurfaceTone.Surface2, padding = Space.Sm, tag = "div") {
                            text("prim.layout.sg3.t", "Subgrid Col 3", emphasis = TextEmphasis.Label, tag = "span")
                        }
                    }
                }
            }
        }
    }

    galleryCard(
        id = "prim.card.scroll.sticky",
        store = store,
        category = GalleryCategory.LayoutAndLandmarks,
        title = "scrollBox · stickyBox",
        badge = "Primitive",
        subtitle = "Bounded logical scrolling (zero overflow: hidden) with SurfaceLayer.Sticky pinning inside.",
        keywords = "scrollBox stickyBox scroll sticky overflow",
        kotlinDsl = """
            scrollBox("log.scroll", maxBlockSize = Rem(10.0), axis = ScrollAxis.Block) {
                stickyBox("log.header", layer = SurfaceLayer.Sticky, tone = SurfaceTone.Surface2) {
                    text("log.hdr.t", "Pinned Sticky Header", emphasis = TextEmphasis.Label)
                }
                // Scrollable items below...
            }
        """,
    ) {
        scrollBox(
            id = "prim.scroll.demo",
            maxBlockSize = Rem(10.0),
            axis = ScrollAxis.Block,
            padding = Space.Xs,
        ) {
            column("prim.scroll.col", gap = Space.Xs) {
                stickyBox(
                    id = "prim.sticky.demo",
                    insetBlockStart = Space.None,
                    layer = SurfaceLayer.Sticky,
                    tone = SurfaceTone.Surface2,
                ) {
                    row("prim.sticky.row", padding = Space.Xs, justify = FlexJustify.Between) {
                        text("prim.sticky.lbl", "Sticky Header (SurfaceLayer.Sticky)", emphasis = TextEmphasis.Label, tag = "span")
                        statusBadge("prim.sticky.badge", "Scroll ↓", tone = BadgeTone.Info)
                    }
                }
                for (i in 1..6) {
                    surface("prim.scroll.row.$i", tone = SurfaceTone.Surface1, padding = Space.Sm, tag = "div") {
                        text("prim.scroll.row.$i.t", "Chronicle event entry #$i — zero overflow: hidden clipping.", emphasis = TextEmphasis.Caption)
                    }
                }
            }
        }
    }

    galleryCard(
        id = "prim.card.landmarks",
        store = store,
        category = GalleryCategory.LayoutAndLandmarks,
        title = "section (H2→H3→H4) · landmarkNav · aside · article · mainShell",
        badge = "Landmarks",
        badgeTone = BadgeTone.Success,
        subtitle = "Phantom-typed compile-time heading hierarchy, distinct <nav> landmarks, <aside>, <article>, and single-<main> shell.",
        keywords = "section heading phantom landmarkNav aside article mainShell landmarks a11y",
        kotlinDsl = """
            section("outer", title = "Phantom H2 Section", tone = SurfaceTone.Surface2) {
                section("mid", title = "Auto H3 Subsection") {
                    section("inner", title = "Auto H4 Detail") {
                        text("copy", "Heading levels advance at compile time.")
                    }
                }
            }
        """,
    ) {
        column("prim.landmarks.col", gap = Space.Md) {
            section("prim.phantom.h2", title = "Phantom H2 Section", tone = SurfaceTone.Surface2, padding = Space.Sm) {
                section("prim.phantom.h3", title = "Auto-Scoped H3 Subsection", padding = Space.Xs) {
                    section("prim.phantom.h4", title = "Auto-Scoped H4 Leaf", padding = Space.Xs) {
                        text(
                            "prim.phantom.note",
                            "HeadingSectionScope advances H2 → H3 → H4 at compile time with aria-labelledby wired automatically.",
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                        )
                    }
                }
            }

            grid("prim.landmarks.pair", columns = RepeatAutoFit(Rem(14.0)), gap = Space.Sm) {
                article("prim.article.demo", ariaLabel = "Sample semantic article", tone = SurfaceTone.Surface2, padding = Space.Sm) {
                    text("prim.article.title", "Semantic <article>", emphasis = TextEmphasis.Label)
                    text("prim.article.body", "Self-contained composition container with SurfaceContext.", tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                }
                aside("prim.aside.demo", ariaLabel = "Complementary landmark notes", tone = SurfaceTone.Surface2, padding = Space.Sm) {
                    text("prim.aside.title", "Complementary <aside>", emphasis = TextEmphasis.Label)
                    landmarkNav("prim.landmarknav.demo", ariaLabel = "Landmark primitive navigation") {
                        row("prim.landmarknav.links", gap = Space.Xs) {
                            link("prim.landmarknav.l1", c.landmarkNavOverview, "Overview Link", variant = LinkVariant.Nav)
                            link("prim.landmarknav.l2", c.landmarkNavTokens, "Tokens Link", variant = LinkVariant.Nav)
                        }
                    }
                }
            }

            // Live mainShell preview — switches single <main> ownership cleanly with appShell to satisfy a11y.single-main
            showWhen(
                id = "prim.mainshell.live.wrap",
                condition = store.mainLandmarkOwner.map { it == MainLandmarkOwner.MainShellPrimitive },
            ) {
                mainShell(
                    id = "prim.mainshell.demo",
                    header = {
                        row("prim.mainshell.hdr", padding = Space.Sm, justify = FlexJustify.Between) {
                            text("prim.mainshell.hdr.t", "mainShell <header> banner", emphasis = TextEmphasis.Label, tag = "span")
                            statusBadge("prim.mainshell.hdr.b", "Active <main>", tone = BadgeTone.Success)
                        }
                    },
                    footer = {
                        row("prim.mainshell.ftr", padding = Space.Sm, justify = FlexJustify.Between) {
                            text("prim.mainshell.ftr.t", "mainShell <footer> contentinfo", tone = TextTone.Secondary, emphasis = TextEmphasis.Caption, tag = "span")
                            statusBadge("prim.mainshell.ftr.b", "Single <main> Verified", tone = BadgeTone.Info)
                        }
                    },
                ) {
                    text("prim.mainshell.body", "Live <main> landmark emitted by mainShell (100dvh grid shell). Only 1 <main> exists in the document.")
                }
            }

            showWhen(
                id = "prim.mainshell.standby.wrap",
                condition = store.mainLandmarkOwner.map { it != MainLandmarkOwner.MainShellPrimitive },
            ) {
                surface("prim.mainshell.standby", tone = SurfaceTone.Surface2, padding = Space.Sm, tag = "div") {
                    row("prim.mainshell.standby.row", justify = FlexJustify.Between, align = FlexAlign.Center) {
                        text(
                            "prim.mainshell.standby.t",
                            "a11y.single-main active: appShell currently owns the single <main> landmark.",
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                        )
                        button("prim.mainshell.btn.activate", c.activateMainShellPreview, "Mount Live mainShell", variant = ButtonVariant.Secondary)
                    }
                }
            }
        }
    }

    galleryCard(
        id = "prim.card.a11y.conditional",
        store = store,
        category = GalleryCategory.LayoutAndLandmarks,
        title = "visuallyHidden · liveRegion · showWhen",
        badge = "A11y & Reactive",
        badgeTone = BadgeTone.Success,
        subtitle = "Screen-reader-only cues, polite ARIA status regions, and fine-grained reactive conditionals.",
        keywords = "visuallyHidden liveRegion showWhen conditional aria-live screen reader",
        kotlinDsl = """
            liveRegion("status", politeness = LivePoliteness.Polite) {
                text("status.msg", store.liveAnnouncementText)
            }
            showWhen("preview", condition = store.showWhenVisible) {
                text("shown", "Mounted reactively without virtual DOM diffing.")
            }
        """,
    ) {
        column("prim.a11y.col", gap = Space.Sm) {
            row("prim.a11y.controls", gap = Space.Md, align = FlexAlign.Center) {
                button("prim.live.btn", c.announceLive, "Broadcast Live Status", variant = ButtonVariant.Secondary)
                switchToggle("prim.showwhen.sw", c.showWhenToggle, label = "Mount showWhen Panel")
                visuallyHidden("prim.vh.cue", "Visually hidden screen-reader cue active in DOM.")
            }
            liveRegion("prim.live.region", politeness = LivePoliteness.Polite) {
                surface("prim.live.box", tone = SurfaceTone.Info, padding = Space.Sm, tag = "div") {
                    text("prim.live.text", store.liveAnnouncementText, emphasis = TextEmphasis.Caption)
                }
            }
            showWhen("prim.showwhen.box", condition = store.showWhenVisible) {
                surface("prim.showwhen.panel", tone = SurfaceTone.Success, padding = Space.Sm, tag = "div") {
                    text("prim.showwhen.txt", "showWhen is currently MOUNTED. Toggle the switch above to surgically unmount/remount this subtree.", emphasis = TextEmphasis.Caption)
                }
            }
        }
    }
}

private fun TopologyScope.renderContentAndMediaPrimitives(
    store: GalleryStore,
    c: GalleryContract,
) {
    galleryCard(
        id = "prim.card.typography",
        store = store,
        category = GalleryCategory.ContentAndMedia,
        title = "heading · text · inlineText · codeBlock",
        badge = "Primitive",
        subtitle = "Semantic headings, ReadoutHandle-bound text, rich inline runs (strong/em/code/kbd/mark/externalLink), and scrollable code.",
        keywords = "heading text inlineText strong em code kbd mark externalLink codeBlock typography",
        kotlinDsl = """
            inlineText("rich") {
                text("Press ")
                kbd("Cmd+K")
                text(" to open ")
                strong("Blok")
                text(" or run ")
                code("./gradlew check")
                text(" — ")
                mark("0 violations")
            }
        """,
    ) {
        column("prim.typo.col", gap = Space.Sm) {
            heading("prim.typo.h4", level = 4, text = "Heading Level 4 · Display Scale")
            text("prim.typo.lead", "Lead emphasis text paired with OKLCH theme typography.", emphasis = TextEmphasis.Lead)
            text("prim.typo.readout", c.themeSummaryReadout, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            inlineText("prim.typo.inline") {
                text("Inline rich text: ")
                strong("strong")
                text(", ")
                em("emphasized")
                text(", ")
                code("BlokContract")
                text(", ")
                kbd("Cmd+K")
                text(", ")
                mark("APCA verified")
                text(", and ")
                externalLink("Kotlin Multiplatform", "https://kotlinlang.org")
                text(".")
            }
            codeBlock(
                id = "prim.typo.code",
                code = "val report = SemanticAuditor.audit(doc, chronicle, theme)\nassertTrue(report.passed)",
                language = "kotlin",
            )
        }
    }

    galleryCard(
        id = "prim.card.media",
        store = store,
        category = GalleryCategory.ContentAndMedia,
        title = "img · picture · aspectBox · svg · meter",
        badge = "Media & Gauges",
        subtitle = "Mandatory AltText enforcement, art-directed <picture>, CLS-free aspectBox, reactive <svg>, and scalar <meter>.",
        keywords = "img picture aspectBox svg meter altText media gauge",
        kotlinDsl = """
            aspectBox("frame", ratio = "16 / 9") {
                img("hero", src = dataUri, alt = AltText.Description("OKLCH preview"))
            }
            meter("headroom", value = store.meterDoubleValue, low = 30.0, high = 80.0, optimum = 90.0, label = "Cluster Headroom")
        """,
    ) {
        column("prim.media.col", gap = Space.Md) {
            grid("prim.media.grid", columns = RepeatAutoFit(Rem(14.0)), gap = Space.Md) {
                column("prim.media.img.col", gap = Space.Xs) {
                    text("prim.media.img.lbl", "aspectBox(16/9) + img(AltText.Description)", emphasis = TextEmphasis.Label, tag = "span")
                    aspectBox("prim.aspect.demo", ratio = "16 / 9") {
                        img(
                            id = "prim.img.demo",
                            src = DEMO_SVG_DARK_DATA_URI,
                            alt = AltText.Description("Blok OKLCH media card preview"),
                            fit = MediaFit.Cover,
                            radius = Radii.Sm,
                        )
                    }
                }
                column("prim.media.pic.col", gap = Space.Xs) {
                    text("prim.media.pic.lbl", "picture + media <source> + intrinsic dims", emphasis = TextEmphasis.Label, tag = "span")
                    picture(
                        id = "prim.picture.demo",
                        sources = listOf(
                            PictureSource(srcset = DEMO_SVG_DARK_DATA_URI, media = "(prefers-color-scheme: dark)", type = "image/svg+xml"),
                        ),
                        fallbackSrc = DEMO_SVG_LIGHT_DATA_URI,
                        alt = AltText.Description("Art-directed picture primitive sample"),
                        widthPx = 320,
                        heightPx = 180,
                        fit = MediaFit.Cover,
                    )
                }
            }

            grid("prim.gauges.grid", columns = RepeatAutoFit(Rem(15.0)), gap = Space.Md) {
                surface("prim.svg.card", tone = SurfaceTone.Surface2, padding = Space.Sm, tag = "div") {
                    column("prim.svg.col", gap = Space.Xs) {
                        row("prim.svg.hdr", justify = FlexJustify.Between) {
                            text("prim.svg.lbl", "Reactive svg()", emphasis = TextEmphasis.Label, tag = "span")
                            text("prim.svg.val", store.svgPulseLabel, tone = TextTone.Secondary, emphasis = TextEmphasis.Code, tag = "span")
                        }
                        svg(
                            id = "prim.svg.demo",
                            viewBox = "0 0 200 28",
                            accessibleLabel = "Reactive throughput bar",
                            inlineSize = Percent(100.0),
                            blockSize = Px(28),
                        ) {
                            rect(x = "0", y = "4", width = "200", height = "20", rx = "6", fill = "var(--blok-surface-1)")
                            rect(x = "4", y = "8", height = "12", rx = "4", fill = "var(--blok-focus-ring)") {
                                attr("width", store.svgBarWidthAttr)
                            }
                        }
                        row("prim.svg.btns", gap = Space.Xs) {
                            button("prim.svg.btn.dec", c.svgPulseDec, "SVG -12%", variant = ButtonVariant.Ghost)
                            button("prim.svg.btn.inc", c.svgPulseInc, "SVG +12%", variant = ButtonVariant.Secondary)
                        }
                    }
                }

                surface("prim.meter.card", tone = SurfaceTone.Surface2, padding = Space.Sm, tag = "div") {
                    column("prim.meter.col", gap = Space.Xs) {
                        meter(
                            id = "prim.meter.demo",
                            value = store.meterDoubleValue,
                            min = 0.0,
                            max = 100.0,
                            low = 30.0,
                            high = 80.0,
                            optimum = 90.0,
                            label = "Cluster Capacity Meter",
                            valueText = store.meterValueText,
                        )
                        row("prim.meter.btns", gap = Space.Xs) {
                            button("prim.meter.btn.dec", c.meterDec, "Meter -10%", variant = ButtonVariant.Ghost)
                            button("prim.meter.btn.inc", c.meterInc, "Meter +10%", variant = ButtonVariant.Secondary)
                        }
                    }
                }
            }
        }
    }

    galleryCard(
        id = "prim.card.structured",
        store = store,
        category = GalleryCategory.ContentAndMedia,
        title = "list (ul/ol) · descriptionList (dl) · semantic table (thead/tbodyKeyed)",
        badge = "Structured Data",
        subtitle = "HTML5-valid lists, key-value <dl>/<dt>/<dd>, and keyed <table> with reactive per-row contracts.",
        keywords = "list ul ol descriptionList dl dt dd table thead tbodyKeyed tr th td",
        kotlinDsl = """
            table("svc.tbl", caption = "Active Services") {
                thead("svc.thead") {
                    tr("svc.hdr") { th("c1", "Service"); th("c2", "Latency", align = CellAlign.End) }
                }
                tbodyKeyed("svc.body", handle = c.primTableRows) { key, item, rowC ->
                    tr("row.${'$'}key") { td("n.${'$'}key") { text("t.${'$'}key", item.map { it.name }) } }
                }
            }
        """,
    ) {
        column("prim.struct.col", gap = Space.Md) {
            grid("prim.lists.grid", columns = RepeatAutoFit(Rem(13.0)), gap = Space.Md) {
                surface("prim.ul.box", tone = SurfaceTone.Surface2, padding = Space.Sm, tag = "div") {
                    column("prim.ul.col", gap = Space.Xs) {
                        text("prim.ul.title", "Unordered list(ordered = false)", emphasis = TextEmphasis.Label, tag = "span")
                        list("prim.ul.demo", ordered = false) {
                            item("prim.ul.1") { text("prim.ul.1.t", "• Zero VDOM diffing", emphasis = TextEmphasis.Caption, tag = "span") }
                            item("prim.ul.2") { text("prim.ul.2.t", "• Bijective handle accounting", emphasis = TextEmphasis.Caption, tag = "span") }
                        }
                    }
                }
                surface("prim.ol.box", tone = SurfaceTone.Surface2, padding = Space.Sm, tag = "div") {
                    column("prim.ol.col", gap = Space.Xs) {
                        text("prim.ol.title", "Ordered list(ordered = true)", emphasis = TextEmphasis.Label, tag = "span")
                        list("prim.ol.demo", ordered = true) {
                            item("prim.ol.1") { text("prim.ol.1.t", "1. Declare BlokStore & Contract", emphasis = TextEmphasis.Caption, tag = "span") }
                            item("prim.ol.2") { text("prim.ol.2.t", "2. Audit headlessly on JVM/JS", emphasis = TextEmphasis.Caption, tag = "span") }
                        }
                    }
                }
                surface("prim.dl.box", tone = SurfaceTone.Surface2, padding = Space.Sm, tag = "div") {
                    descriptionList("prim.dl.demo", columns = 2, gap = Space.Sm) {
                        entry("prim.dl.e1", term = "Engine", detail = "MVCC Chronicle")
                        entry("prim.dl.e2", term = "Targets", detail = "JVM · JS · WasmJS")
                    }
                }
            }

            scrollBox("prim.table.scroll", maxBlockSize = Rem(16.0), axis = ScrollAxis.Both) {
                table("prim.table.demo", caption = "Primitive Semantic Table (tbodyKeyed)") {
                    thead("prim.table.thead") {
                        tr("prim.table.hdr") {
                            th("prim.table.h.svc", "Service", scope = TableHeaderScope.Col)
                            th("prim.table.h.reg", "Region", scope = TableHeaderScope.Col)
                            th("prim.table.h.lat", "Latency", scope = TableHeaderScope.Col, align = CellAlign.End, sort = constSignal(SortDirection.Ascending))
                            th("prim.table.h.act", "Action", scope = TableHeaderScope.Col, align = CellAlign.End)
                        }
                    }
                    tbodyKeyed(
                        id = "prim.table.tbody",
                        handle = c.primTableRows,
                        emptyColSpan = 4,
                    ) { key, itemSignal, rowContract ->
                        tr("prim.table.row.$key") {
                            td("prim.table.row.$key.name") {
                                text("prim.table.row.$key.name.t", itemSignal.map { it.name }, emphasis = TextEmphasis.Label, tag = "span")
                            }
                            td("prim.table.row.$key.reg") {
                                text("prim.table.row.$key.reg.t", itemSignal.map { it.region }, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption, tag = "span")
                            }
                            td("prim.table.row.$key.lat", align = CellAlign.End) {
                                text("prim.table.row.$key.lat.t", itemSignal.map { "${it.latencyMs} ms" }, emphasis = TextEmphasis.Code, tag = "span")
                            }
                            td("prim.table.row.$key.act", align = CellAlign.End) {
                                button(
                                    id = "prim.table.row.$key.btn",
                                    handle = rowContract.bumpLatency,
                                    label = "Ping",
                                    variant = ButtonVariant.Ghost,
                                    accessibleLabel = itemSignal.map { "Ping ${it.name}" },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun TopologyScope.renderControlsAndFormsPrimitives(
    store: GalleryStore,
    c: GalleryContract,
) {
    galleryCard(
        id = "prim.card.buttons",
        store = store,
        category = GalleryCategory.ControlsAndForms,
        title = "button · All 4 Variants + Live SimulatedGuard",
        badge = "Handle-First",
        badgeTone = BadgeTone.Success,
        subtitle = "Primary, Secondary, Danger, and Ghost buttons plus MVCC dry-run SimulatedGuard blocking/unlocking.",
        keywords = "button variant primary secondary danger ghost simulatedGuard guard invariant",
        kotlinDsl = """
            button("btn.launch", c.guardedLaunch, "Launch Canary", variant = ButtonVariant.Primary)
            // Automatically disabled + shows .blok-guard-hint whenever DomainInvariant fails dryRun!
        """,
    ) {
        column("prim.btn.col", gap = Space.Md) {
            row("prim.btn.variants", gap = Space.Sm) {
                button("prim.btn.v.primary", c.btnPrimary, "Primary Variant", variant = ButtonVariant.Primary)
                button("prim.btn.v.secondary", c.btnSecondary, "Secondary Variant", variant = ButtonVariant.Secondary)
                button("prim.btn.v.danger", c.btnDanger, "Danger Variant", variant = ButtonVariant.Danger)
                button("prim.btn.v.ghost", c.btnGhost, "Ghost Variant", variant = ButtonVariant.Ghost)
            }
            text("prim.btn.log", store.buttonClickLog, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            divider("prim.btn.div")
            surface("prim.guard.demo", tone = SurfaceTone.Surface2, padding = Space.Md, tag = "div") {
                column("prim.guard.col", gap = Space.Sm) {
                    row("prim.guard.row", gap = Space.Md, align = FlexAlign.Center, justify = FlexJustify.Between) {
                        switchToggle("prim.guard.sw", c.guardLockToggle, label = "Safety Lock Invariant Engaged")
                        button("prim.guard.launch.btn", c.guardedLaunch, "Launch Canary", variant = ButtonVariant.Primary)
                    }
                    text("prim.guard.status", store.launchStatusText, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                }
            }
        }
    }

    galleryCard(
        id = "prim.card.form",
        store = store,
        category = GalleryCategory.ControlsAndForms,
        title = "form · textInput · textArea · numberInput · rangeInput · checkbox · switchToggle · checkboxGroup · choiceGroup · selectField",
        badge = "Full Form Suite",
        badgeTone = BadgeTone.Info,
        subtitle = "All Handle-First input primitives wired to a FormHandle with live validation, tri-state Select All, and focus-first-invalid.",
        keywords = "form textInput textArea numberInput rangeInput checkbox switchToggle checkboxGroup choiceGroup selectField input",
        kotlinDsl = """
            form("deploy.form", c.primForm) {
                textInput("email", c.primEmail, label = "On-Call Email", kind = InputKind.Email)
                numberInput("replicas", c.primReplicas, label = "Replicas", unitSuffix = "pods")
                checkboxGroup("caps", c.primCapabilities, label = "Capabilities", showSelectAll = true)
                selectField("region", c.primRegion, label = "Target Region")
                button("submit", c.primFormSubmitBtn, "Submit Primitive Form", variant = ButtonVariant.Primary)
            }
        """,
    ) {
        form("prim.form.demo", c.primForm) {
            grid("prim.form.grid", columns = RepeatAutoFit(Rem(16.0)), gap = Space.Md) {
                textInput(
                    id = "prim.inp.email",
                    handle = c.primEmail,
                    label = "On-Call Email (InputKind.Email)",
                    placeholder = "engineer@blok.dev",
                    kind = InputKind.Email,
                )
                numberInput(
                    id = "prim.inp.replicas",
                    handle = c.primReplicas,
                    label = "Cluster Replicas",
                    unitSuffix = "pods",
                )
                selectField(
                    id = "prim.inp.region",
                    handle = c.primRegion,
                    label = "Target Region (selectField)",
                    hint = "Shares ChoiceHandle with choiceGroup.",
                )
                rangeInput(
                    id = "prim.inp.threshold",
                    handle = c.primThreshold,
                    label = "SLO Alert Threshold",
                    valueSuffix = "%",
                )
            }

            textArea(
                id = "prim.inp.notes",
                handle = c.primNotes,
                label = "Release Verification Notes (textArea)",
                placeholder = "Describe rollout invariants...",
                rows = 3,
            )

            grid("prim.form.choices", columns = RepeatAutoFit(Rem(16.0)), gap = Space.Md) {
                checkboxGroup(
                    id = "prim.inp.caps",
                    handle = c.primCapabilities,
                    label = "Enabled Capabilities (Tri-State Select All)",
                    showSelectAll = true,
                    layout = FlexDirection.Column,
                )
                column("prim.form.toggles", gap = Space.Sm) {
                    choiceGroup(
                        id = "prim.inp.strategy",
                        handle = c.primStrategy,
                        label = "Deployment Strategy (choiceGroup)",
                        layout = FlexDirection.Row,
                    )
                    checkbox(
                        id = "prim.inp.consent",
                        handle = c.primConsent,
                        label = "Require change-control sign-off",
                        hint = "Uncheck to see FormHandle SimulatedGuard block submission.",
                    )
                    switchToggle(
                        id = "prim.inp.autoaudit",
                        handle = c.primAutoAudit,
                        label = "Continuous SemanticAuditor Mode",
                    )
                }
            }

            row("prim.form.footer", gap = Space.Sm, align = FlexAlign.Center, justify = FlexJustify.Between) {
                text("prim.form.result", store.primFormResult, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                button("prim.form.submit.btn", c.primFormSubmitBtn, "Submit Primitive Form", variant = ButtonVariant.Primary)
            }
        }
    }

    galleryCard(
        id = "prim.card.links.files",
        store = store,
        category = GalleryCategory.ControlsAndForms,
        title = "link (NavigationHandle) · fileDropZone (FileDropHandle)",
        badge = "Navigation & Files",
        subtitle = "Crawlable SPA links (Inline/Nav/Button variants with aria-current) and metadata-only drag-and-drop file selection.",
        keywords = "link navigationHandle fileDropZone fileDrop selectedFileMeta upload",
        kotlinDsl = """
            link("nav.inline", c.primLinkInline, "Inline Link", variant = LinkVariant.Inline)
            link("nav.btn", c.primLinkButton, "Button Link", variant = LinkVariant.Button)
            fileDropZone("upload", c.primFileDrop, label = "Attach Chronicle Manifests")
        """,
    ) {
        grid("prim.links.files.grid", columns = RepeatAutoFit(Rem(16.0)), gap = Space.Md) {
            surface("prim.links.box", tone = SurfaceTone.Surface2, padding = Space.Md, tag = "div") {
                column("prim.links.col", gap = Space.Sm) {
                    text("prim.links.title", "link() Variants (NavigationHandle)", emphasis = TextEmphasis.Label)
                    row("prim.links.row", gap = Space.Sm, align = FlexAlign.Center) {
                        link("prim.link.v.inline", c.primLinkInline, "Inline Route", variant = LinkVariant.Inline)
                        link("prim.link.v.nav", c.primLinkNav, "Nav Route", variant = LinkVariant.Nav)
                        link("prim.link.v.button", c.primLinkButton, "Button Route", variant = LinkVariant.Button)
                    }
                    text("prim.links.status", store.primRouteStatus, tone = TextTone.Secondary, emphasis = TextEmphasis.Code)
                }
            }
            surface("prim.files.box", tone = SurfaceTone.Surface2, padding = Space.Md, tag = "div") {
                column("prim.files.col", gap = Space.Sm) {
                    fileDropZone(
                        id = "prim.filedrop.demo",
                        handle = c.primFileDrop,
                        label = "Upload Manifests (fileDropZone)",
                        hint = "Drop real files or click Simulate Sample File below.",
                    )
                    row("prim.files.actions", gap = Space.Xs) {
                        button("prim.files.sample", c.simulateFileBtn, "Simulate Sample File", variant = ButtonVariant.Secondary)
                        button("prim.files.clear", c.clearFilesBtn, "Clear Files", variant = ButtonVariant.Ghost)
                    }
                    text("prim.files.summary", store.selectedFilesSummary, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                }
            }
        }
    }

    galleryCard(
        id = "prim.card.keyed",
        store = store,
        category = GalleryCategory.ControlsAndForms,
        title = "keyed · Identity-Preserving List (Element.moveBefore)",
        badge = "Zero-VDOM",
        badgeTone = BadgeTone.Success,
        subtitle = "Add, reverse, mutate in-place, and remove items with scoped per-item BlokContracts and surgical DOM patching.",
        keywords = "keyed listHandle moveBefore reorder mutate identity",
        kotlinDsl = """
            keyed("queue", handle = c.queueList, layout = LayoutKind.Stack) { key, item, itemC ->
                row("q.${'$'}key") {
                    text("t.${'$'}key", item.map { "${'$'}{it.title} (${'$'}{it.clicks})" })
                    button("b.${'$'}key", itemC.bump, "+1")
                }
            }
        """,
    ) {
        column("prim.keyed.col", gap = Space.Sm) {
            row("prim.keyed.toolbar", gap = Space.Sm) {
                button("prim.keyed.btn.add", c.addQueueItem, "Add Keyed Item", variant = ButtonVariant.Primary)
                button("prim.keyed.btn.rev", c.reverseQueue, "Reverse Order (moveBefore)", variant = ButtonVariant.Secondary)
            }
            keyed(
                id = "prim.keyed.list",
                handle = c.queueList,
                layout = LayoutKind.Stack,
                emptyText = "Queue empty — click Add Keyed Item above.",
            ) { key, itemSignal, itemContract ->
                surface("prim.keyed.card.$key", tone = SurfaceTone.Surface2, padding = Space.Sm, tag = "div") {
                    row("prim.keyed.row.$key", justify = FlexJustify.Between, align = FlexAlign.Center) {
                        row("prim.keyed.info.$key", gap = Space.Sm, align = FlexAlign.Center) {
                            statusBadge("prim.keyed.prio.$key", itemSignal.map { it.priority }, tone = BadgeTone.Info)
                            text(
                                "prim.keyed.title.$key",
                                itemSignal.map { "${it.title} · clicks: ${it.clicks}" },
                                emphasis = TextEmphasis.Label,
                                tag = "span",
                            )
                        }
                        row("prim.keyed.acts.$key", gap = Space.Xs) {
                            button(
                                id = "prim.keyed.bump.$key",
                                handle = itemContract.bump,
                                label = "Bump (+1)",
                                variant = ButtonVariant.Secondary,
                                accessibleLabel = itemSignal.map { "Bump ${it.title}" },
                            )
                            button(
                                id = "prim.keyed.rm.$key",
                                handle = itemContract.remove,
                                label = "Remove",
                                variant = ButtonVariant.Ghost,
                                accessibleLabel = itemSignal.map { "Remove ${it.title}" },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun TopologyScope.renderOverlayPrimitives(
    store: GalleryStore,
    c: GalleryContract,
) {
    galleryCard(
        id = "prim.card.overlays",
        store = store,
        category = GalleryCategory.Overlays,
        title = "dialog · popover (CSS Anchor Positioning) · disclosure",
        badge = "Top-Layer",
        badgeTone = BadgeTone.Warning,
        subtitle = "Native top-layer <dialog>, anchored popover='auto', and native <details><summary> disclosure.",
        keywords = "dialog popover anchor disclosure details summary overlay modal",
        kotlinDsl = """
            button("open", c.openPrimDialog, "Open Modal Dialog", variant = ButtonVariant.Primary)
            dialog("dlg", handle = c.primDialogOverlay, title = "Native Modal Dialog") {
                text("body", "Esc or backdrop click dispatches OverlayHandle.onClose().")
            }
            button("pop.btn", c.togglePrimPopover, "Toggle Anchored Popover", anchorId = "prim-pop")
            popover("pop.gallery.prim", handle = c.primPopoverOverlay, label = "Anchored Popover", anchorId = "prim-pop") {
                text("pop.copy", "Tethered via CSS Anchor Positioning.")
            }
        """,
    ) {
        column("prim.overlays.col", gap = Space.Md) {
            row("prim.overlays.triggers", gap = Space.Sm, align = FlexAlign.Center) {
                button("prim.dlg.open.btn", c.openPrimDialog, "Open Primitive Dialog", variant = ButtonVariant.Primary)
                button(
                    id = "prim.pop.toggle.btn",
                    handle = c.togglePrimPopover,
                    label = "Toggle Anchored Popover",
                    variant = ButtonVariant.Secondary,
                    anchorId = "gallery-prim-pop",
                )
            }

            dialog("prim.dlg.demo", handle = c.primDialogOverlay, title = "Primitive Modal Dialog") {
                column("prim.dlg.body", gap = Space.Md) {
                    heading("prim.dlg.h2", level = 2, text = "Native Top-Layer <dialog>")
                    text("prim.dlg.p", "Rendered on SurfaceLayer.Modal with closedby='any' and automatic focus restoration.")
                    row("prim.dlg.actions", justify = FlexJustify.End) {
                        button("prim.dlg.close.btn", c.closePrimDialog, "Close Dialog", variant = ButtonVariant.Primary)
                    }
                }
            }

            popover(
                id = "pop.gallery.prim",
                handle = c.primPopoverOverlay,
                label = "Primitive Anchored Popover",
                anchorId = "gallery-prim-pop",
            ) {
                column("prim.pop.body", gap = Space.Sm) {
                    text("prim.pop.title", "CSS Anchor-Positioned Popover", emphasis = TextEmphasis.Label)
                    text("prim.pop.desc", "Tethered to --blok-anchor-gallery-prim-pop with top-layer fallback.", tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                    button("prim.pop.close.btn", c.closePrimPopover, "Dismiss Popover", variant = ButtonVariant.Ghost)
                }
            }

            disclosure("prim.disclosure.demo", summary = "Native <details> Disclosure Primitive (click to expand)", initiallyOpen = true) {
                text(
                    "prim.disclosure.body",
                    "Zero-JS native progressive disclosure with WCAG touch-target height on <summary>.",
                    tone = TextTone.Secondary,
                    emphasis = TextEmphasis.Caption,
                )
            }
        }
    }
}
