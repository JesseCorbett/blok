package dev.blok.docs.gallery

import dev.blok.chronicle.asSignal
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
    module: String,
    handleSpec: String,
    htmlSemantics: String,
    description: String,
    guardrails: String,
    badgeTone: BadgeTone = BadgeTone.Info,
    keywords: String = "",
    kotlinDsl: String,
    content: TopologyScope.() -> Unit,
) {
    showWhen(
        id = "$id.visible",
        condition = store.matchesCard(category, "$title $module $handleSpec $htmlSemantics $description $guardrails $keywords"),
    ) {
        surface(
            id = id,
            tone = SurfaceTone.Canvas.asSignal,
            padding = Space.None,
            radius = Radii.None,
            bordered = false,
            tag = "section",
            ariaLabel = title.asSignal,
        ) {
            column(id = "$id.stack", gap = Space.Md) {
                row(
                    id = "$id.header",
                    gap = Space.Sm,
                    align = FlexAlign.Center,
                    justify = FlexJustify.Between,
                    wrap = true,
                ) {
                    heading(
                        id = "$id.heading",
                        level = 3,
                        text = title.asSignal,
                        tone = TextTone.Primary,
                    )
                    row(id = "$id.badges", gap = Space.Xs, align = FlexAlign.Center, wrap = true) {
                        statusBadge(id = "$id.mod", label = module.asSignal, tone = BadgeTone.Neutral.asSignal)
                        statusBadge(id = "$id.badge", label = handleSpec.asSignal, tone = badgeTone.asSignal)
                    }
                }

                text(
                    id = "$id.desc",
                    content = description.asSignal,
                    tone = TextTone.Primary,
                    emphasis = TextEmphasis.Body,
                )

                surface(
                    id = "$id.specs",
                    tone = SurfaceTone.Surface2.asSignal,
                    padding = Space.Sm,
                    radius = Radii.Sm,
                    bordered = false,
                    tag = "div",
                ) {
                    column(id = "$id.specs.col", gap = Space.Xs) {
                        text(
                            id = "$id.spec.html",
                            content = "HTML / ARIA: $htmlSemantics".asSignal,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Code,
                        )
                        text(
                            id = "$id.spec.guard",
                            content = "Guardrails: $guardrails".asSignal,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                        )
                    }
                }

                surface(
                    id = "$id.preview",
                    tone = SurfaceTone.Canvas.asSignal,
                    padding = Space.Md,
                    radius = Radii.Md,
                    bordered = true,
                    tag = "div",
                ) {
                    column(id = "$id.preview.col", gap = Space.Sm) {
                        text(
                            id = "$id.preview.lbl",
                            content = "LIVE PREVIEW".asSignal,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Label,
                            tag = "span",
                        )
                        content()
                    }
                }

                disclosure(
                    id = "$id.dsl",
                    summary = "Complete Kotlin DSL — exact code for this preview".asSignal,
                ) {
                    codeBlock(
                        id = "$id.dsl.code",
                        code = kotlinDsl.trimIndent().asSignal,
                        language = "kotlin",
                    )
                }

                divider(id = "$id.sep")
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
        title = "surface",
        module = ":blok-primitives",
        handleSpec = "Layout (no handle)",
        htmlSemantics = "<section> / <div> with --blok-surface-bg, --blok-surface-fg, data-blok-surface",
        description = "Establishes a lexical SurfaceContext for its subtree. Child text, borders, and icons automatically inherit OKLCH foreground/accent tokens proven to pass APCA contrast against the chosen SurfaceTone.",
        guardrails = "Re-solves contrast across Dark/Light palettes; separates soft SurfaceTone.Info from solid SurfaceTone.BrandSolid CTAs.",
        badgeTone = BadgeTone.Info,
        keywords = "surface tone canvas surface1 surface2 elevated accent info success warning danger cortex brandsolid",
        kotlinDsl = """
            grid("prim.surface.grid", columns = RepeatAutoFit(Rem(9.0)), gap = Space.Sm) {
                listOf(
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
                ).forEach { (tone, label) ->
                    surface("sample.${'$'}{tone.name}", tone = tone.asSignal, padding = Space.Sm, radius = Radii.Sm, tag = "div") {
                        text("lbl.${'$'}{tone.name}", label.asSignal, emphasis = TextEmphasis.Label, tag = "span")
                    }
                }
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
                    tone = tone.asSignal,
                    padding = Space.Sm,
                    radius = Radii.Sm,
                    tag = "div",
                ) {
                    text(
                        id = "prim.surface.sample.${tone.name.lowercase()}.lbl",
                        content = label.asSignal,
                        tone = TextTone.Primary,
                        emphasis = TextEmphasis.Label,
                        tag = "span",
                    )
                }
            }
        }
    }

    galleryCard(
        id = "prim.card.rowcol",
        store = store,
        category = GalleryCategory.LayoutAndLandmarks,
        title = "row & column",
        module = ":blok-primitives",
        handleSpec = "Layout (no handle)",
        htmlSemantics = "<div> flex containers with logical gap, padding-inline/block, and safe alignment",
        description = "Core horizontal (row) and vertical (column) Flexbox containers. Always enforce min-inline-size: 0 to prevent flex child blowout and use safe alignment keywords so overflowing labels stay readable.",
        guardrails = "Uses tokenized Space.* gaps and CSS logical properties; wrap = true prevents narrow-viewport horizontal overflow.",
        keywords = "row column flex justify align gap wrap layout",
        kotlinDsl = """
            column("rowcol.demo", gap = Space.Sm) {
                text("row.caption", "row(justify = FlexJustify.Between, wrap = true):".asSignal, emphasis = TextEmphasis.Caption)
                row("demo.row", gap = Space.Sm, align = FlexAlign.Center, justify = FlexJustify.Between, wrap = true) {
                    surface("r.start", tone = SurfaceTone.Surface2.asSignal, padding = Space.Xs, tag = "div") {
                        text("r.start.t", "Start Item".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                    }
                    surface("r.end", tone = SurfaceTone.Info.asSignal, padding = Space.Xs, tag = "div") {
                        text("r.end.t", "End Item".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                    }
                }
                text("col.caption", "column(gap = Space.Xs):".asSignal, emphasis = TextEmphasis.Caption)
                column("demo.col", gap = Space.Xs) {
                    surface("c.1", tone = SurfaceTone.Surface2.asSignal, padding = Space.Xs, tag = "div") {
                        text("c.1.t", "Stacked Item 1".asSignal, emphasis = TextEmphasis.Caption, tag = "span")
                    }
                    surface("c.2", tone = SurfaceTone.Surface2.asSignal, padding = Space.Xs, tag = "div") {
                        text("c.2.t", "Stacked Item 2".asSignal, emphasis = TextEmphasis.Caption, tag = "span")
                    }
                }
            }
        """,
    ) {
        column("prim.rowcol.demo", gap = Space.Sm) {
            text("prim.rowcol.row.cap", "row(justify = FlexJustify.Between, wrap = true):".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            row("prim.rowcol.row", gap = Space.Sm, align = FlexAlign.Center, justify = FlexJustify.Between, wrap = true) {
                surface("prim.rowcol.r1", tone = SurfaceTone.Surface2.asSignal, padding = Space.Xs, tag = "div") {
                    text("prim.rowcol.r1.t", "Start Item".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                }
                surface("prim.rowcol.r2", tone = SurfaceTone.Info.asSignal, padding = Space.Xs, tag = "div") {
                    text("prim.rowcol.r2.t", "End Item".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                }
            }
            text("prim.rowcol.col.cap", "column(gap = Space.Xs):".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            column("prim.rowcol.col", gap = Space.Xs) {
                surface("prim.rowcol.c1", tone = SurfaceTone.Surface2.asSignal, padding = Space.Xs, tag = "div") {
                    text("prim.rowcol.c1.t", "Stacked Item 1".asSignal, emphasis = TextEmphasis.Caption, tag = "span")
                }
                surface("prim.rowcol.c2", tone = SurfaceTone.Surface2.asSignal, padding = Space.Xs, tag = "div") {
                    text("prim.rowcol.c2.t", "Stacked Item 2".asSignal, emphasis = TextEmphasis.Caption, tag = "span")
                }
            }
        }
    }

    galleryCard(
        id = "prim.card.divspacer",
        store = store,
        category = GalleryCategory.LayoutAndLandmarks,
        title = "divider & spacer",
        module = ":blok-primitives",
        handleSpec = "Layout (no handle)",
        htmlSemantics = "<hr> (horizontal) or <div role=\"separator\" aria-orientation=\"vertical\">; <div aria-hidden=\"true\"> for spacer",
        description = "Semantic hairlines (divider) and explicit proportional whitespace (spacer). Use divider(vertical = true) between inline toolbar clusters, divider() between stacked blocks, and spacer(Space.Xl) to push elements apart without ad-hoc CSS margins.",
        guardrails = "Uses theme --blok-border-subtle and tokenized Space.* lengths; zero raw pixel margins or decorative ARIA noise.",
        keywords = "divider spacer separator whitespace vertical horizontal layout",
        kotlinDsl = """
            column("divspacer.demo", gap = Space.Sm) {
                text("lbl.top", "row() with vertical divider(vertical = true) and spacer(Space.Xl):".asSignal, emphasis = TextEmphasis.Caption)
                row("toolbar", gap = Space.Sm, align = FlexAlign.Center, wrap = true) {
                    surface("left.a", tone = SurfaceTone.Surface2.asSignal, padding = Space.Xs, tag = "div") {
                        text("left.a.t", "Left A".asSignal, emphasis = TextEmphasis.Caption, tag = "span")
                    }
                    divider("v.sep", vertical = true)
                    surface("left.b", tone = SurfaceTone.Surface2.asSignal, padding = Space.Xs, tag = "div") {
                        text("left.b.t", "Left B (after vertical divider)".asSignal, emphasis = TextEmphasis.Caption, tag = "span")
                    }
                    spacer("gap.xl", size = Space.Xl)
                    surface("right.c", tone = SurfaceTone.Info.asSignal, padding = Space.Xs, tag = "div") {
                        text("right.c.t", "Pushed right by spacer(Space.Xl)".asSignal, emphasis = TextEmphasis.Caption, tag = "span")
                    }
                }
                text("lbl.mid", "Horizontal divider() separating the top row from the bottom note:".asSignal, emphasis = TextEmphasis.Caption)
                divider("h.sep")
                text("lbl.bot", "Content below horizontal <hr> divider().".asSignal, emphasis = TextEmphasis.Caption)
            }
        """,
    ) {
        column("prim.divspacer.demo", gap = Space.Sm) {
            text("prim.divspacer.lbl.top", "row() with vertical divider(vertical = true) and spacer(Space.Xl):".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            row("prim.layout.row", gap = Space.Sm, align = FlexAlign.Center, wrap = true) {
                surface("prim.layout.r1", tone = SurfaceTone.Surface2.asSignal, padding = Space.Xs, tag = "div") {
                    text("prim.layout.r1.t", "Left A".asSignal, emphasis = TextEmphasis.Caption, tag = "span")
                }
                divider("prim.layout.vdiv", vertical = true)
                surface("prim.layout.r2", tone = SurfaceTone.Surface2.asSignal, padding = Space.Xs, tag = "div") {
                    text("prim.layout.r2.t", "Left B (after vertical divider)".asSignal, emphasis = TextEmphasis.Caption, tag = "span")
                }
                spacer("prim.layout.spacer", size = Space.Xl)
                surface("prim.layout.r3", tone = SurfaceTone.Info.asSignal, padding = Space.Xs, tag = "div") {
                    text("prim.layout.r3.t", "Pushed right by spacer(Space.Xl)".asSignal, emphasis = TextEmphasis.Caption, tag = "span")
                }
            }
            text("prim.divspacer.lbl.mid", "Horizontal divider() separating the top row from the bottom note:".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            divider("prim.layout.hdiv")
            text("prim.divspacer.lbl.bot", "Content below horizontal <hr> divider().".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
        }
    }

    galleryCard(
        id = "prim.card.grid",
        store = store,
        category = GalleryCategory.LayoutAndLandmarks,
        title = "grid, subgrid & containerBox",
        module = ":blok-primitives",
        handleSpec = "Layout (no handle)",
        htmlSemantics = "<div style=\"display:grid\">, grid-template-columns: subgrid, and container-type: inline-size",
        description = "Responsive CSS Grid (Fr or RepeatAutoFit tracks), CSS Subgrid inheriting parent column tracks across nested cards, and containerBox establishing an inline-size Container Query boundary so components adapt to their own box width rather than the browser viewport.",
        guardrails = "Bans raw vw/vh track sizes; enforces min-inline-size: 0 on grid items so long text wraps instead of blowing out tracks.",
        keywords = "grid subgrid containerBox container query fr repeatautofit layout",
        kotlinDsl = """
            containerBox("box", containerName = "demo-card", maxInlineSize = Rem(52.0)) {
                column("box.col", gap = Space.Sm) {
                    text("box.lbl", "3-column grid(Fr(1), Fr(1), Fr(1)) + subgrid(spanColumns = 3):".asSignal, emphasis = TextEmphasis.Caption)
                    grid("grid", columns = listOf(Fr(1.0), Fr(1.0), Fr(1.0)), gap = Space.Sm) {
                        subgrid("sg", spanColumns = 3, gap = Space.Sm) {
                            surface("sg1", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                                text("sg1.t", "Subgrid Col 1".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                            }
                            surface("sg2", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                                text("sg2.t", "Subgrid Col 2".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                            }
                            surface("sg3", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                                text("sg3.t", "Subgrid Col 3".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                            }
                        }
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
                text("prim.grid.lbl", "3-column grid(Fr(1), Fr(1), Fr(1)) + subgrid(spanColumns = 3):".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                grid(
                    id = "prim.layout.grid",
                    columns = listOf(Fr(1.0), Fr(1.0), Fr(1.0)),
                    gap = Space.Sm,
                ) {
                    subgrid("prim.layout.subgrid", spanColumns = 3, gap = Space.Sm) {
                        surface("prim.layout.sg1", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                            text("prim.layout.sg1.t", "Subgrid Col 1".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                        }
                        surface("prim.layout.sg2", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                            text("prim.layout.sg2.t", "Subgrid Col 2".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                        }
                        surface("prim.layout.sg3", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                            text("prim.layout.sg3.t", "Subgrid Col 3".asSignal, emphasis = TextEmphasis.Label, tag = "span")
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
        title = "scrollBox & stickyBox",
        module = ":blok-primitives",
        handleSpec = "Layout (no handle)",
        htmlSemantics = "Logical overflow-block/inline: auto + overscroll-behavior: contain; position: sticky + SurfaceLayer z-index",
        description = "scrollBox provides bounded scrollable regions without breaking sticky descendants (unlike overflow: hidden). stickyBox pins headers or toolbars to insetBlockStart using a semantic SurfaceLayer instead of arbitrary z-index numbers.",
        guardrails = "Never emits overflow: hidden or magic numeric z-index values; scroll the box below to see the header stick.",
        keywords = "scrollBox stickyBox scroll sticky overflow overscroll surfaceLayer",
        kotlinDsl = """
            scrollBox("scroll.demo", maxBlockSize = Rem(10.0), axis = ScrollAxis.Block, padding = Space.Xs) {
                column("scroll.col", gap = Space.Xs) {
                    stickyBox("sticky.demo", insetBlockStart = Space.None, layer = SurfaceLayer.Sticky, tone = SurfaceTone.Surface2.asSignal) {
                        row("sticky.row", padding = Space.Xs, justify = FlexJustify.Between) {
                            text("sticky.lbl", "Sticky Header (SurfaceLayer.Sticky)".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                            statusBadge("sticky.badge", "Scroll ↓".asSignal, tone = BadgeTone.Info.asSignal)
                        }
                    }
                    for (i in 1..6) {
                        surface("row.${'$'}i", tone = SurfaceTone.Surface1.asSignal, padding = Space.Sm, tag = "div") {
                            text("row.${'$'}i.t", "Chronicle event entry #${'$'}i — zero overflow: hidden clipping.".asSignal, emphasis = TextEmphasis.Caption)
                        }
                    }
                }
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
                    tone = SurfaceTone.Surface2.asSignal,
                ) {
                    row("prim.sticky.row", padding = Space.Xs, justify = FlexJustify.Between) {
                        text("prim.sticky.lbl", "Sticky Header (SurfaceLayer.Sticky)".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                        statusBadge("prim.sticky.badge", "Scroll ↓".asSignal, tone = BadgeTone.Info.asSignal)
                    }
                }
                for (i in 1..6) {
                    surface("prim.scroll.row.$i", tone = SurfaceTone.Surface1.asSignal, padding = Space.Sm, tag = "div") {
                        text("prim.scroll.row.$i.t", "Chronicle event entry #$i — zero overflow: hidden clipping.".asSignal, emphasis = TextEmphasis.Caption)
                    }
                }
            }
        }
    }

    galleryCard(
        id = "prim.card.section",
        store = store,
        category = GalleryCategory.LayoutAndLandmarks,
        title = "section (Phantom-Typed H2 → H3 → H4)",
        module = ":blok-primitives",
        handleSpec = "HeadingSectionScope<H>",
        htmlSemantics = "<section aria-labelledby=\"...\"> + auto-ranked <h2>, <h3>, <h4>, <h5>, <h6>",
        description = "Replaces untyped integer heading levels with compile-time phantom HeadingLevel progression. Nesting section { ... } automatically advances H2 -> H3 -> H4 -> H5 -> H6 and links aria-labelledby to the generated heading.",
        guardrails = "Makes skipped heading levels unrepresentable in DSL blocks while SemanticAuditor double-checks the flattened DOM.",
        badgeTone = BadgeTone.Success,
        keywords = "section headingLevel phantom H2 H3 H4 aria-labelledby",
        kotlinDsl = """
            section("outer", title = "Phantom H2 Section".asSignal, tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm) {
                section("mid", title = "Auto-Scoped H3 Subsection".asSignal, padding = Space.Xs) {
                    section("inner", title = "Auto-Scoped H4 Leaf".asSignal, padding = Space.Xs) {
                        text("note", "HeadingSectionScope advances H2 → H3 → H4 at compile time with aria-labelledby wired automatically.".asSignal)
                    }
                }
            }
        """,
    ) {
        section("prim.phantom.h2", title = "Phantom H2 Section".asSignal, tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm) {
            section("prim.phantom.h3", title = "Auto-Scoped H3 Subsection".asSignal, padding = Space.Xs) {
                section("prim.phantom.h4", title = "Auto-Scoped H4 Leaf".asSignal, padding = Space.Xs) {
                    text(
                        "prim.phantom.note",
                        "HeadingSectionScope advances H2 → H3 → H4 at compile time with aria-labelledby wired automatically.".asSignal,
                        tone = TextTone.Secondary,
                        emphasis = TextEmphasis.Caption,
                    )
                }
            }
        }
    }

    galleryCard(
        id = "prim.card.landmarks",
        store = store,
        category = GalleryCategory.LayoutAndLandmarks,
        title = "landmarkNav · aside · article · mainShell",
        module = ":blok-primitives",
        handleSpec = "NavigationHandle / ActionHandle",
        htmlSemantics = "<nav aria-label>, <aside aria-label>, <article>, and <header>+<main>+<footer> shell",
        description = "Semantic HTML5 landmark wrappers. landmarkNav requires an explicit aria-label (audited by a11y.nav-distinct-labels when multiple <nav>s exist); mainShell builds a 100dvh outer page skeleton while enforcing at most one <main> landmark.",
        guardrails = "Enforces a11y.single-main (toggle below to hand <main> between mainShell and appShell) and a11y.nav-distinct-labels.",
        badgeTone = BadgeTone.Success,
        keywords = "landmarkNav aside article mainShell landmarks nav main a11y",
        kotlinDsl = """
            grid("pair", columns = RepeatAutoFit(Rem(14.0)), gap = Space.Sm) {
                article("art", ariaLabel = "Sample semantic article".asSignal, tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm) {
                    text("art.h", "Semantic <article>".asSignal, emphasis = TextEmphasis.Label)
                    text("art.p", "Self-contained composition container with SurfaceContext.".asSignal)
                }
                aside("aside", ariaLabel = "Complementary landmark notes".asSignal, tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm) {
                    text("aside.h", "Complementary <aside>".asSignal, emphasis = TextEmphasis.Label)
                    landmarkNav("nav", ariaLabel = "Landmark primitive navigation".asSignal) {
                        row("links", gap = Space.Xs) {
                            link("l1", c.landmarkNavOverview, "Overview Link".asSignal, variant = LinkVariant.Nav.asSignal)
                            link("l2", c.landmarkNavTokens, "Tokens Link".asSignal, variant = LinkVariant.Nav.asSignal)
                        }
                    }
                }
            }
            showWhen("live", condition = store.mainLandmarkOwner.map { it == MainLandmarkOwner.MainShellPrimitive }) {
                mainShell("shell", header = { /* banner */ }, footer = { /* contentinfo */ }) {
                    text("body", "Live <main> landmark emitted by mainShell (100dvh grid shell).".asSignal)
                }
            }
        """,
    ) {
        column("prim.landmarks.col", gap = Space.Md) {
            grid("prim.landmarks.pair", columns = RepeatAutoFit(Rem(14.0)), gap = Space.Sm) {
                article("prim.article.demo", ariaLabel = "Sample semantic article".asSignal, tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm) {
                    text("prim.article.title", "Semantic <article>".asSignal, emphasis = TextEmphasis.Label)
                    text("prim.article.body", "Self-contained composition container with SurfaceContext.".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                }
                aside("prim.aside.demo", ariaLabel = "Complementary landmark notes".asSignal, tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm) {
                    text("prim.aside.title", "Complementary <aside>".asSignal, emphasis = TextEmphasis.Label)
                    landmarkNav("prim.landmarknav.demo", ariaLabel = "Landmark primitive navigation".asSignal) {
                        row("prim.landmarknav.links", gap = Space.Xs) {
                            link("prim.landmarknav.l1", c.landmarkNavOverview, "Overview Link".asSignal, variant = LinkVariant.Nav.asSignal)
                            link("prim.landmarknav.l2", c.landmarkNavTokens, "Tokens Link".asSignal, variant = LinkVariant.Nav.asSignal)
                        }
                    }
                }
            }

            showWhen(
                id = "prim.mainshell.live.wrap",
                condition = store.mainLandmarkOwner.map { it == MainLandmarkOwner.MainShellPrimitive },
            ) {
                mainShell(
                    id = "prim.mainshell.demo",
                    header = {
                        row("prim.mainshell.hdr", padding = Space.Sm, justify = FlexJustify.Between) {
                            text("prim.mainshell.hdr.t", "mainShell <header> banner".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                            statusBadge("prim.mainshell.hdr.b", "Active <main>".asSignal, tone = BadgeTone.Success.asSignal)
                        }
                    },
                    footer = {
                        row("prim.mainshell.ftr", padding = Space.Sm, justify = FlexJustify.Between) {
                            text("prim.mainshell.ftr.t", "mainShell <footer> contentinfo".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption, tag = "span")
                            statusBadge("prim.mainshell.ftr.b", "Single <main> Verified".asSignal, tone = BadgeTone.Info.asSignal)
                        }
                    },
                ) {
                    text("prim.mainshell.body", "Live <main> landmark emitted by mainShell (100dvh grid shell). Part 2's appShell preview is on standby so the document maintains a single <main> landmark.".asSignal)
                }
            }

            showWhen(
                id = "prim.mainshell.standby.wrap",
                condition = store.mainLandmarkOwner.map { it != MainLandmarkOwner.MainShellPrimitive },
            ) {
                surface("prim.mainshell.standby", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                    row("prim.mainshell.standby.row", justify = FlexJustify.Between, align = FlexAlign.Center) {
                        text(
                            "prim.mainshell.standby.t",
                            "On standby (WCAG a11y.single-main): Part 2's appShell preview currently holds the page's single <main> landmark. Click below to hand <main> to mainShell.".asSignal,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                        )
                        button("prim.mainshell.btn.activate", c.activateMainShellPreview, "Mount Live mainShell (<main>)".asSignal, variant = ButtonVariant.Primary.asSignal)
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
        module = ":blok-primitives",
        handleSpec = "ActionHandle / BooleanFieldHandle",
        htmlSemantics = "<span class=\"visually-hidden\">, <div role=\"status\" aria-live=\"polite\">, and lazy ConditionalNode",
        description = "Accessibility and conditional rendering primitives: visuallyHidden injects screen-reader context without visual clutter, liveRegion announces async updates politely, and showWhen lazily mounts or toggles subtrees on Signal<Boolean>.",
        guardrails = "showWhen(keepAlive = false) disposes child subscriptions when hidden so unmounted branches consume zero reactive overhead.",
        badgeTone = BadgeTone.Success,
        keywords = "visuallyHidden liveRegion showWhen conditional aria-live screen reader",
        kotlinDsl = """
            column("a11y.col", gap = Space.Sm) {
                row("a11y.controls", gap = Space.Md, align = FlexAlign.Center) {
                    button("live.btn", c.announceLive, "Broadcast Live Status".asSignal, variant = ButtonVariant.Secondary.asSignal)
                    switchToggle("sw", c.showWhenToggle, label = "Mount showWhen Panel".asSignal)
                    visuallyHidden("vh.cue", "Visually hidden screen-reader cue active in DOM.".asSignal)
                }
                liveRegion("live.region", politeness = LivePoliteness.Polite) {
                    surface("live.box", tone = SurfaceTone.Info.asSignal, padding = Space.Sm, tag = "div") {
                        text("live.text", store.liveAnnouncementText, emphasis = TextEmphasis.Caption)
                    }
                }
                showWhen("showwhen.box", condition = store.showWhenVisible) {
                    surface("showwhen.panel", tone = SurfaceTone.Success.asSignal, padding = Space.Sm, tag = "div") {
                        text("showwhen.txt", "showWhen is currently MOUNTED. Toggle the switch above to surgically unmount/remount this subtree.".asSignal)
                    }
                }
            }
        """,
    ) {
        column("prim.a11y.col", gap = Space.Sm) {
            row("prim.a11y.controls", gap = Space.Md, align = FlexAlign.Center) {
                button("prim.live.btn", c.announceLive, "Broadcast Live Status".asSignal, variant = ButtonVariant.Secondary.asSignal)
                switchToggle("prim.showwhen.sw", c.showWhenToggle, label = "Mount showWhen Panel".asSignal)
                visuallyHidden("prim.vh.cue", "Visually hidden screen-reader cue active in DOM.".asSignal)
            }
            liveRegion("prim.live.region", politeness = LivePoliteness.Polite) {
                surface("prim.live.box", tone = SurfaceTone.Info.asSignal, padding = Space.Sm, tag = "div") {
                    text("prim.live.text", store.liveAnnouncementText, emphasis = TextEmphasis.Caption)
                }
            }
            showWhen("prim.showwhen.box", condition = store.showWhenVisible) {
                surface("prim.showwhen.panel", tone = SurfaceTone.Success.asSignal, padding = Space.Sm, tag = "div") {
                    text("prim.showwhen.txt", "showWhen is currently MOUNTED. Toggle the switch above to surgically unmount/remount this subtree.".asSignal, emphasis = TextEmphasis.Caption)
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
        id = "prim.card.heading.text",
        store = store,
        category = GalleryCategory.ContentAndMedia,
        title = "heading & text",
        module = ":blok-primitives",
        handleSpec = "ReadoutHandle<T> / Signal<String>",
        htmlSemantics = "<h1>–<h6> and <p>/<span> tagged with ApcaContrastTier",
        description = "Typography primitives that bind either static strings, reactive Signals, or ReadoutHandle<T>s. Each emphasis tier carries its APCA perceptual contrast threshold so SemanticAuditor catches low-contrast body or caption copy before launch.",
        guardrails = "Enforces APCA |Lc| >= 75 (Body/Caption), >= 60 (Label/Lead/h3–h6), and >= 45 (h1–h2) inside ambient SurfaceContext.",
        keywords = "heading text readoutHandle typography emphasis tone apca",
        kotlinDsl = """
            column("typo.col", gap = Space.Sm) {
                heading("h4", level = 4, text = "Heading Level 4 · Display Scale".asSignal)
                text("lead", "Lead emphasis text paired with OKLCH theme typography.".asSignal, emphasis = TextEmphasis.Lead)
                text("readout", c.themeSummaryReadout, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            }
        """,
    ) {
        column("prim.typo.col", gap = Space.Sm) {
            heading("prim.typo.h4", level = 4, text = "Heading Level 4 · Display Scale".asSignal)
            text("prim.typo.lead", "Lead emphasis text paired with OKLCH theme typography.".asSignal, emphasis = TextEmphasis.Lead)
            text("prim.typo.readout", c.themeSummaryReadout, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
        }
    }

    galleryCard(
        id = "prim.card.inlinetext",
        store = store,
        category = GalleryCategory.ContentAndMedia,
        title = "inlineText & codeBlock",
        module = ":blok-primitives",
        handleSpec = "RichTextBuilder (no handle)",
        htmlSemantics = "<p> with <strong>, <em>, <code>, <kbd>, <mark>, <a rel=\"noopener noreferrer\">; <pre><code>",
        description = "inlineText lets you mix formatted spans, keyboard shortcuts (<kbd>), highlights (<mark>), and external links in one paragraph without dropping to rawHtml. codeBlock renders scrollable preformatted snippets with logical sizing.",
        guardrails = "External links automatically add rel=\"noopener noreferrer\"; codeBlock avoids overflow: hidden clipping.",
        keywords = "inlineText richText strong em code kbd mark externalLink codeBlock",
        kotlinDsl = """
            column("rich.col", gap = Space.Sm) {
                inlineText("rich") {
                    text("Inline rich text: ".asSignal)
                    strong("strong".asSignal)
                    text(", ".asSignal)
                    em("emphasized".asSignal)
                    text(", ".asSignal)
                    code("BlokContract".asSignal)
                    text(", ".asSignal)
                    kbd("Cmd+K".asSignal)
                    text(", ".asSignal)
                    mark("APCA verified".asSignal)
                    text(", and ".asSignal)
                    externalLink("Kotlin Multiplatform".asSignal, "https://kotlinlang.org")
                    text(".".asSignal)
                }
                codeBlock(
                    id = "code",
                    code = "val report = SemanticAuditor.audit(doc, chronicle, theme)\nassertTrue(report.passed)".asSignal,
                    language = "kotlin",
                )
            }
        """,
    ) {
        column("prim.rich.col", gap = Space.Sm) {
            inlineText("prim.typo.inline") {
                text("Inline rich text: ".asSignal)
                strong("strong".asSignal)
                text(", ".asSignal)
                em("emphasized".asSignal)
                text(", ".asSignal)
                code("BlokContract".asSignal)
                text(", ".asSignal)
                kbd("Cmd+K".asSignal)
                text(", ".asSignal)
                mark("APCA verified".asSignal)
                text(", and ".asSignal)
                externalLink("Kotlin Multiplatform".asSignal, "https://kotlinlang.org")
                text(".".asSignal)
            }
            codeBlock(
                id = "prim.typo.code",
                code = "val report = SemanticAuditor.audit(doc, chronicle, theme)\nassertTrue(report.passed)".asSignal,
                language = "kotlin",
            )
        }
    }

    galleryCard(
        id = "prim.card.media",
        store = store,
        category = GalleryCategory.ContentAndMedia,
        title = "img · picture · aspectBox",
        module = ":blok-primitives",
        handleSpec = "Media (AltText required)",
        htmlSemantics = "<img>, <picture><source media=...><img ...>, and aspect-ratio + overflow: clip frame",
        description = "CLS-free responsive media primitives. img and picture require an explicit AltText (either Description or Decorative), while aspectBox reserves exact box geometry before pixels arrive using overflow: clip.",
        guardrails = "SemanticAuditor fails primitive.img-alt if alt is blank without explicit AltText.Decorative; zero CLS layout shift.",
        keywords = "img picture aspectBox altText media responsive image",
        kotlinDsl = """
            grid("media.grid", columns = RepeatAutoFit(Rem(14.0)), gap = Space.Md) {
                column("img.col", gap = Space.Xs) {
                    text("img.lbl", "aspectBox(16/9) + img(AltText.Description)".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                    aspectBox("frame", ratio = "16 / 9") {
                        img("img", src = darkSvgUri.asSignal, alt = AltText.Description("Blok OKLCH media card preview"), fit = MediaFit.Cover, radius = Radii.Sm)
                    }
                }
                column("pic.col", gap = Space.Xs) {
                    text("pic.lbl", "picture + media <source> + intrinsic dims".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                    picture(
                        id = "pic",
                        sources = listOf(PictureSource(srcset = darkSvgUri, media = "(prefers-color-scheme: dark)", type = "image/svg+xml")),
                        fallbackSrc = lightSvgUri.asSignal,
                        alt = AltText.Description("Art-directed picture primitive sample"),
                        widthPx = 320,
                        heightPx = 180,
                        fit = MediaFit.Cover,
                    )
                }
            }
        """,
    ) {
        grid("prim.media.grid", columns = RepeatAutoFit(Rem(14.0)), gap = Space.Md) {
            column("prim.media.img.col", gap = Space.Xs) {
                text("prim.media.img.lbl", "aspectBox(16/9) + img(AltText.Description)".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                aspectBox("prim.aspect.demo", ratio = "16 / 9") {
                    img(
                        id = "prim.img.demo",
                        src = DEMO_SVG_DARK_DATA_URI.asSignal,
                        alt = AltText.Description("Blok OKLCH media card preview"),
                        fit = MediaFit.Cover,
                        radius = Radii.Sm,
                    )
                }
            }
            column("prim.media.pic.col", gap = Space.Xs) {
                text("prim.media.pic.lbl", "picture + media <source> + intrinsic dims".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                picture(
                    id = "prim.picture.demo",
                    sources = listOf(
                        PictureSource(srcset = DEMO_SVG_DARK_DATA_URI, media = "(prefers-color-scheme: dark)", type = "image/svg+xml"),
                    ),
                    fallbackSrc = DEMO_SVG_LIGHT_DATA_URI.asSignal,
                    alt = AltText.Description("Art-directed picture primitive sample"),
                    widthPx = 320,
                    heightPx = 180,
                    fit = MediaFit.Cover,
                )
            }
        }
    }

    galleryCard(
        id = "prim.card.svg.meter",
        store = store,
        category = GalleryCategory.ContentAndMedia,
        title = "svg & meter",
        module = ":blok-primitives",
        handleSpec = "ActionHandle (demo controls)",
        htmlSemantics = "Inline <svg role=\"img\" aria-label> and native <label> + <meter min max low high optimum>",
        description = "svg builds SSR-identical, surgically hydrated vector graphics using theme CSS custom properties—no charting JS libraries needed. meter renders native HTML5 scalar gauges with low/high/optimum threshold regions.",
        guardrails = "Interactive SVG graphics require accessibleLabel; meter binds aria-valuetext for screen-reader precision.",
        keywords = "svg meter gauge vector chart graphics",
        kotlinDsl = """
            grid("gauges", columns = RepeatAutoFit(Rem(15.0)), gap = Space.Md) {
                surface("svg.card", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                    column("svg.col", gap = Space.Xs) {
                        row("svg.hdr", justify = FlexJustify.Between) {
                            text("svg.lbl", "Reactive svg()".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                            text("svg.val", store.svgPulseLabel, emphasis = TextEmphasis.Code, tag = "span")
                        }
                        svg("svg.demo", viewBox = "0 0 200 28", accessibleLabel = "Reactive throughput bar".asSignal, inlineSize = Percent(100.0), blockSize = Px(28)) {
                            rect(x = "0", y = "4", width = "200", height = "20", rx = "6", fill = "var(--blok-surface-1)")
                            rect(x = "4", y = "8", height = "12", rx = "4", fill = "var(--blok-focus-ring)") { attr("width", store.svgBarWidthAttr) }
                        }
                        row("svg.btns", gap = Space.Xs) {
                            button("svg.dec", c.svgPulseDec, "SVG -12%".asSignal, variant = ButtonVariant.Ghost.asSignal)
                            button("svg.inc", c.svgPulseInc, "SVG +12%".asSignal, variant = ButtonVariant.Secondary.asSignal)
                        }
                    }
                }
                surface("meter.card", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                    column("meter.col", gap = Space.Xs) {
                        meter("meter.demo", value = store.meterDoubleValue, min = 0.0, max = 100.0, low = 30.0, high = 80.0, optimum = 90.0, label = "Cluster Capacity Meter".asSignal, valueText = store.meterValueText)
                        row("meter.btns", gap = Space.Xs) {
                            button("meter.dec", c.meterDec, "Meter -10%".asSignal, variant = ButtonVariant.Ghost.asSignal)
                            button("meter.inc", c.meterInc, "Meter +10%".asSignal, variant = ButtonVariant.Secondary.asSignal)
                        }
                    }
                }
            }
        """,
    ) {
        grid("prim.gauges.grid", columns = RepeatAutoFit(Rem(15.0)), gap = Space.Md) {
            surface("prim.svg.card", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                column("prim.svg.col", gap = Space.Xs) {
                    row("prim.svg.hdr", justify = FlexJustify.Between) {
                        text("prim.svg.lbl", "Reactive svg()".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                        text("prim.svg.val", store.svgPulseLabel, tone = TextTone.Secondary, emphasis = TextEmphasis.Code, tag = "span")
                    }
                    svg(
                        id = "prim.svg.demo",
                        viewBox = "0 0 200 28",
                        accessibleLabel = "Reactive throughput bar".asSignal,
                        inlineSize = Percent(100.0),
                        blockSize = Px(28),
                    ) {
                        rect(x = "0", y = "4", width = "200", height = "20", rx = "6", fill = "var(--blok-surface-1)")
                        rect(x = "4", y = "8", height = "12", rx = "4", fill = "var(--blok-focus-ring)") {
                            attr("width", store.svgBarWidthAttr)
                        }
                    }
                    row("prim.svg.btns", gap = Space.Xs) {
                        button("prim.svg.btn.dec", c.svgPulseDec, "SVG -12%".asSignal, variant = ButtonVariant.Ghost.asSignal)
                        button("prim.svg.btn.inc", c.svgPulseInc, "SVG +12%".asSignal, variant = ButtonVariant.Secondary.asSignal)
                    }
                }
            }

            surface("prim.meter.card", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                column("prim.meter.col", gap = Space.Xs) {
                    meter(
                        id = "prim.meter.demo",
                        value = store.meterDoubleValue,
                        min = 0.0,
                        max = 100.0,
                        low = 30.0,
                        high = 80.0,
                        optimum = 90.0,
                        label = "Cluster Capacity Meter".asSignal,
                        valueText = store.meterValueText,
                    )
                    row("prim.meter.btns", gap = Space.Xs) {
                        button("prim.meter.btn.dec", c.meterDec, "Meter -10%".asSignal, variant = ButtonVariant.Ghost.asSignal)
                        button("prim.meter.btn.inc", c.meterInc, "Meter +10%".asSignal, variant = ButtonVariant.Secondary.asSignal)
                    }
                }
            }
        }
    }

    galleryCard(
        id = "prim.card.lists",
        store = store,
        category = GalleryCategory.ContentAndMedia,
        title = "list & descriptionList",
        module = ":blok-primitives",
        handleSpec = "Layout / Readout",
        htmlSemantics = "<ul> / <ol> with <li> (supports ariaCurrent), and <dl> with <dt> / <dd>",
        description = "Native HTML list primitives so screen readers announce exact item counts and structure instead of flat stacked <div>s. descriptionList formats responsive key-value metadata specs.",
        guardrails = "Supports reactive ariaCurrent (e.g. \"step\" or \"page\") per <li> without wrapper divs breaking list semantics.",
        keywords = "list ul ol li descriptionList dl dt dd metadata",
        kotlinDsl = """
            grid("lists", columns = RepeatAutoFit(Rem(13.0)), gap = Space.Md) {
                surface("ul.box", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                    column("ul.col", gap = Space.Xs) {
                        text("ul.title", "Unordered list(ordered = false)".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                        list("ul.demo", ordered = false) {
                            item("ul.1") { text("ul.1.t", "• Zero VDOM diffing".asSignal, emphasis = TextEmphasis.Caption, tag = "span") }
                            item("ul.2") { text("ul.2.t", "• Bijective handle accounting".asSignal, emphasis = TextEmphasis.Caption, tag = "span") }
                        }
                    }
                }
                surface("ol.box", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                    column("ol.col", gap = Space.Xs) {
                        text("ol.title", "Ordered list(ordered = true)".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                        list("ol.demo", ordered = true) {
                            item("ol.1") { text("ol.1.t", "1. Declare BlokStore & Contract".asSignal, emphasis = TextEmphasis.Caption, tag = "span") }
                            item("ol.2") { text("ol.2.t", "2. Audit headlessly on JVM/JS".asSignal, emphasis = TextEmphasis.Caption, tag = "span") }
                        }
                    }
                }
                surface("dl.box", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                    descriptionList("dl.demo", columns = 2, gap = Space.Sm) {
                        entry("dl.e1", term = "Engine".asSignal, detail = "MVCC Chronicle".asSignal)
                        entry("dl.e2", term = "Targets".asSignal, detail = "JVM · JS · WasmJS".asSignal)
                    }
                }
            }
        """,
    ) {
        grid("prim.lists.grid", columns = RepeatAutoFit(Rem(13.0)), gap = Space.Md) {
            surface("prim.ul.box", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                column("prim.ul.col", gap = Space.Xs) {
                    text("prim.ul.title", "Unordered list(ordered = false)".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                    list("prim.ul.demo", ordered = false) {
                        item("prim.ul.1") { text("prim.ul.1.t", "• Zero VDOM diffing".asSignal, emphasis = TextEmphasis.Caption, tag = "span") }
                        item("prim.ul.2") { text("prim.ul.2.t", "• Bijective handle accounting".asSignal, emphasis = TextEmphasis.Caption, tag = "span") }
                    }
                }
            }
            surface("prim.ol.box", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                column("prim.ol.col", gap = Space.Xs) {
                    text("prim.ol.title", "Ordered list(ordered = true)".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                    list("prim.ol.demo", ordered = true) {
                        item("prim.ol.1") { text("prim.ol.1.t", "1. Declare BlokStore & Contract".asSignal, emphasis = TextEmphasis.Caption, tag = "span") }
                        item("prim.ol.2") { text("prim.ol.2.t", "2. Audit headlessly on JVM/JS".asSignal, emphasis = TextEmphasis.Caption, tag = "span") }
                    }
                }
            }
            surface("prim.dl.box", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                descriptionList("prim.dl.demo", columns = 2, gap = Space.Sm) {
                    entry("prim.dl.e1", term = "Engine".asSignal, detail = "MVCC Chronicle".asSignal)
                    entry("prim.dl.e2", term = "Targets".asSignal, detail = "JVM · JS · WasmJS".asSignal)
                }
            }
        }
    }

    galleryCard(
        id = "prim.card.table",
        store = store,
        category = GalleryCategory.ContentAndMedia,
        title = "table · thead · tbodyKeyed · th · td",
        module = ":blok-primitives",
        handleSpec = "ListHandle<T, ItemC>",
        htmlSemantics = "<table>, <caption>, <thead>, keyed <tbody>, <tr>, <th scope=\"col\" aria-sort>, <td>",
        description = "Genuine HTML5 table primitives with keyed O(1) row updates via tbodyKeyed. Each row receives a reactive Signal<T> and its own scoped ItemC contract (click Ping to mutate a row's latency in place without remounting DOM nodes).",
        guardrails = "Never nests <div> inside <tbody>; requires non-blank caption and scope=\"col\"|\"row\" on every <th>.",
        badgeTone = BadgeTone.Success,
        keywords = "table thead tbody tbodyKeyed tr th td aria-sort listHandle",
        kotlinDsl = """
            scrollBox("tbl.scroll", maxBlockSize = Rem(16.0), axis = ScrollAxis.Both) {
                table("tbl", caption = "Primitive Semantic Table (tbodyKeyed)".asSignal) {
                    thead("thead") {
                        tr("hdr") {
                            th("h.svc", "Service".asSignal, scope = TableHeaderScope.Col)
                            th("h.reg", "Region".asSignal, scope = TableHeaderScope.Col)
                            th("h.lat", "Latency".asSignal, scope = TableHeaderScope.Col, align = CellAlign.End, sort = constSignal(SortDirection.Ascending))
                            th("h.act", "Action".asSignal, scope = TableHeaderScope.Col, align = CellAlign.End)
                        }
                    }
                    tbodyKeyed("tbody", handle = c.primTableRows, emptyColSpan = 4) { key, itemSignal, rowContract ->
                        tr("row.${'$'}key") {
                            td("row.${'$'}key.name") { text("n.${'$'}key", itemSignal.map { it.name }, emphasis = TextEmphasis.Label, tag = "span") }
                            td("row.${'$'}key.reg") { text("r.${'$'}key", itemSignal.map { it.region }, emphasis = TextEmphasis.Caption, tag = "span") }
                            td("row.${'$'}key.lat", align = CellAlign.End) { text("l.${'$'}key", itemSignal.map { "${'$'}{it.latencyMs} ms" }, emphasis = TextEmphasis.Code, tag = "span") }
                            td("row.${'$'}key.act", align = CellAlign.End) {
                                button("btn.${'$'}key", rowContract.bumpLatency, "Ping".asSignal, variant = ButtonVariant.Ghost.asSignal, accessibleLabel = itemSignal.map { "Ping ${'$'}{it.name}" })
                            }
                        }
                    }
                }
            }
        """,
    ) {
        scrollBox("prim.table.scroll", maxBlockSize = Rem(16.0), axis = ScrollAxis.Both) {
            table("prim.table.demo", caption = "Primitive Semantic Table (tbodyKeyed)".asSignal) {
                thead("prim.table.thead") {
                    tr("prim.table.hdr") {
                        th("prim.table.h.svc", "Service".asSignal, scope = TableHeaderScope.Col)
                        th("prim.table.h.reg", "Region".asSignal, scope = TableHeaderScope.Col)
                        th("prim.table.h.lat", "Latency".asSignal, scope = TableHeaderScope.Col, align = CellAlign.End, sort = constSignal(SortDirection.Ascending))
                        th("prim.table.h.act", "Action".asSignal, scope = TableHeaderScope.Col, align = CellAlign.End)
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
                                label = "Ping".asSignal,
                                variant = ButtonVariant.Ghost.asSignal,
                                accessibleLabel = itemSignal.map { "Ping ${it.name}" },
                            )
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
        title = "button (4 Variants + SimulatedGuard)",
        module = ":blok-primitives",
        handleSpec = "ActionHandle<I>",
        htmlSemantics = "<button type=\"button\"> with aria-disabled=\"true\", aria-description, data-blok-impact, .blok-guard-hint",
        description = "Contract-bound action trigger supporting Primary (solid Brand CTA), Secondary, Danger, and Ghost variants. ActionHandle auto-derives SimulatedGuard via Chronicle.dryRun—keeping the button keyboard-focusable with aria-disabled=\"true\" and announcing why it's blocked on click.",
        guardrails = "Never accepts raw () -> Intent callbacks; enforces --blok-target-min (24px WCAG floor / 36px Standard / 44px Touch).",
        badgeTone = BadgeTone.Success,
        keywords = "button variant primary secondary danger ghost simulatedGuard guard invariant",
        kotlinDsl = """
            column("btn.col", gap = Space.Md) {
                row("btn.variants", gap = Space.Sm, wrap = true) {
                    button("v.primary", c.btnPrimary, "Primary Variant".asSignal, variant = ButtonVariant.Primary.asSignal)
                    button("v.secondary", c.btnSecondary, "Secondary Variant".asSignal, variant = ButtonVariant.Secondary.asSignal)
                    button("v.danger", c.btnDanger, "Danger Variant".asSignal, variant = ButtonVariant.Danger.asSignal)
                    button("v.ghost", c.btnGhost, "Ghost Variant".asSignal, variant = ButtonVariant.Ghost.asSignal)
                }
                text("btn.log", store.buttonClickLog, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                divider("btn.div")
                surface("guard.demo", tone = SurfaceTone.Surface2.asSignal, padding = Space.Md, tag = "div") {
                    column("guard.col", gap = Space.Sm) {
                        row("guard.row", gap = Space.Md, align = FlexAlign.Center, justify = FlexJustify.Between, wrap = true) {
                            switchToggle("guard.sw", c.guardLockToggle, label = "Safety Lock Invariant Engaged".asSignal)
                            button("guard.launch", c.guardedLaunch, "Launch Canary".asSignal, variant = ButtonVariant.Primary.asSignal)
                        }
                        text("guard.status", store.launchStatusText, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                    }
                }
            }
        """,
    ) {
        column("prim.btn.col", gap = Space.Md) {
            row("prim.btn.variants", gap = Space.Sm, wrap = true) {
                button("prim.btn.v.primary", c.btnPrimary, "Primary Variant".asSignal, variant = ButtonVariant.Primary.asSignal)
                button("prim.btn.v.secondary", c.btnSecondary, "Secondary Variant".asSignal, variant = ButtonVariant.Secondary.asSignal)
                button("prim.btn.v.danger", c.btnDanger, "Danger Variant".asSignal, variant = ButtonVariant.Danger.asSignal)
                button("prim.btn.v.ghost", c.btnGhost, "Ghost Variant".asSignal, variant = ButtonVariant.Ghost.asSignal)
            }
            text("prim.btn.log", store.buttonClickLog, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            divider("prim.btn.div")
            surface("prim.guard.demo", tone = SurfaceTone.Surface2.asSignal, padding = Space.Md, tag = "div") {
                column("prim.guard.col", gap = Space.Sm) {
                    row("prim.guard.row", gap = Space.Md, align = FlexAlign.Center, justify = FlexJustify.Between, wrap = true) {
                        switchToggle("prim.guard.sw", c.guardLockToggle, label = "Safety Lock Invariant Engaged".asSignal)
                        button("prim.guard.launch.btn", c.guardedLaunch, "Launch Canary".asSignal, variant = ButtonVariant.Primary.asSignal)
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
        title = "form & textInput",
        module = ":blok-primitives",
        handleSpec = "FormHandle<I> + TextFieldHandle<I>",
        htmlSemantics = "<form novalidate> + <label for> + <input type=\"email\" inputmode=\"email\" aria-invalid aria-describedby>",
        description = "form coordinates native Enter-to-submit, autofill grouping, and FormHandle SimulatedGuard validation—automatically focusing the first [aria-invalid=\"true\"] field if blocked. textInput accepts closed InputKind and AutocompleteToken values plus hint/error signals.",
        guardrails = "Clear the email below to watch aria-invalid=\"true\", error text, and FormHandle's SimulatedGuard block submission.",
        badgeTone = BadgeTone.Info,
        keywords = "form textInput inputKind email autocomplete validation error hint focus",
        kotlinDsl = """
            form("prim.form.demo", c.primForm) {
                textInput(
                    id = "prim.inp.email",
                    handle = c.primEmail,
                    label = "On-Call Email (InputKind.Email)".asSignal,
                    placeholder = "engineer@blok.dev".asSignal,
                    kind = InputKind.Email,
                )
                row("prim.form.footer", gap = Space.Sm, align = FlexAlign.Center, justify = FlexJustify.Between, wrap = true) {
                    text("prim.form.result", store.primFormResult, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                    button("prim.form.submit.btn", c.primFormSubmitBtn, "Submit Primitive Form".asSignal, variant = ButtonVariant.Primary.asSignal)
                }
            }
        """,
    ) {
        form("prim.form.demo", c.primForm) {
            textInput(
                id = "prim.inp.email",
                handle = c.primEmail,
                label = "On-Call Email (InputKind.Email)".asSignal,
                placeholder = "engineer@blok.dev".asSignal,
                kind = InputKind.Email,
            )
            row("prim.form.footer", gap = Space.Sm, align = FlexAlign.Center, justify = FlexJustify.Between, wrap = true) {
                text("prim.form.result", store.primFormResult, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                button("prim.form.submit.btn", c.primFormSubmitBtn, "Submit Primitive Form".asSignal, variant = ButtonVariant.Primary.asSignal)
            }
        }
    }

    galleryCard(
        id = "prim.card.textarea",
        store = store,
        category = GalleryCategory.ControlsAndForms,
        title = "textArea",
        module = ":blok-primitives",
        handleSpec = "TextFieldHandle<I>",
        htmlSemantics = "<label for> + optional hint + <textarea rows=... style=\"resize:block; field-sizing:content\"> + error",
        description = "Multi-line text input bound to the same TextFieldHandle as textInput. Supports progressive CSS field-sizing: content auto-growth capped cleanly by max-block-size.",
        guardrails = "Requires a non-blank label; enforces logical resize: block so users never break narrow column layouts.",
        keywords = "textArea multiline textFieldHandle notes",
        kotlinDsl = """
            textArea(
                id = "prim.inp.notes",
                handle = c.primNotes,
                label = "Release Verification Notes (textArea)".asSignal,
                placeholder = "Describe rollout invariants...".asSignal,
                rows = 3,
            )
        """,
    ) {
        textArea(
            id = "prim.inp.notes",
            handle = c.primNotes,
            label = "Release Verification Notes (textArea)".asSignal,
            placeholder = "Describe rollout invariants...".asSignal,
            rows = 3,
        )
    }

    galleryCard(
        id = "prim.card.numbers",
        store = store,
        category = GalleryCategory.ControlsAndForms,
        title = "numberInput & rangeInput",
        module = ":blok-primitives",
        handleSpec = "NumberFieldHandle<I> + RangeFieldHandle<I>",
        htmlSemantics = "<input type=\"number\"> with +/- stepper buttons and <input type=\"range\" aria-valuetext>",
        description = "Bounded numeric controls. numberInput preserves intermediate typing states cleanly while enforcing min/max/step and optional unit suffixes; rangeInput pairs a slider with a live monospace readout.",
        guardrails = "Touch-safe --blok-target-min hit targets on stepper buttons and range tracks; binds aria-valuetext automatically.",
        keywords = "numberInput rangeInput slider stepper numeric unitSuffix",
        kotlinDsl = """
            grid("num.grid", columns = RepeatAutoFit(Rem(16.0)), gap = Space.Md) {
                numberInput(
                    id = "replicas",
                    handle = c.primReplicas,
                    label = "Cluster Replicas".asSignal,
                    unitSuffix = "pods".asSignal,
                )
                rangeInput(
                    id = "threshold",
                    handle = c.primThreshold,
                    label = "SLO Alert Threshold".asSignal,
                    valueSuffix = "%".asSignal,
                )
            }
        """,
    ) {
        grid("prim.num.grid", columns = RepeatAutoFit(Rem(16.0)), gap = Space.Md) {
            numberInput(
                id = "prim.inp.replicas",
                handle = c.primReplicas,
                label = "Cluster Replicas".asSignal,
                unitSuffix = "pods".asSignal,
            )
            rangeInput(
                id = "prim.inp.threshold",
                handle = c.primThreshold,
                label = "SLO Alert Threshold".asSignal,
                valueSuffix = "%".asSignal,
            )
        }
    }

    galleryCard(
        id = "prim.card.booleans",
        store = store,
        category = GalleryCategory.ControlsAndForms,
        title = "checkbox & switchToggle",
        module = ":blok-primitives",
        handleSpec = "BooleanFieldHandle<I>",
        htmlSemantics = "<label><input type=\"checkbox\"></label> vs <button type=\"button\" role=\"switch\" aria-checked>",
        description = "Two distinct projections over the same BooleanFieldHandle<I>: use checkbox for form-submitted consent/options (with wrapping --blok-target-min label hit area) and switchToggle for instant-effect settings.",
        guardrails = "Uncheck consent below to watch FormHandle's SimulatedGuard block the Submit button in the form card above.",
        keywords = "checkbox switchToggle boolean booleanFieldHandle aria-checked",
        kotlinDsl = """
            column("booleans.col", gap = Space.Sm) {
                checkbox(
                    id = "consent",
                    handle = c.primConsent,
                    label = "Require change-control sign-off".asSignal,
                    hint = "Uncheck to see FormHandle SimulatedGuard block submission.".asSignal,
                )
                switchToggle(
                    id = "autoaudit",
                    handle = c.primAutoAudit,
                    label = "Continuous SemanticAuditor Mode".asSignal,
                )
            }
        """,
    ) {
        column("prim.form.toggles", gap = Space.Sm) {
            checkbox(
                id = "prim.inp.consent",
                handle = c.primConsent,
                label = "Require change-control sign-off".asSignal,
                hint = "Uncheck to see FormHandle SimulatedGuard block submission.".asSignal,
            )
            switchToggle(
                id = "prim.inp.autoaudit",
                handle = c.primAutoAudit,
                label = "Continuous SemanticAuditor Mode".asSignal,
            )
        }
    }

    galleryCard(
        id = "prim.card.checkboxgroup",
        store = store,
        category = GalleryCategory.ControlsAndForms,
        title = "checkboxGroup",
        module = ":blok-primitives",
        handleSpec = "MultiChoiceHandle<T, I>",
        htmlSemantics = "<fieldset><legend>...</legend> + Select All (aria-checked=\"mixed\" / indeterminate) + checkboxes</fieldset>",
        description = "Multi-select option list bound to Signal<Set<T>>. Setting showSelectAll = true renders a tri-state master checkbox that automatically enters aria-checked=\"mixed\" and DOM indeterminate when partially selected.",
        guardrails = "Each checkbox row preserves >= var(--blok-target-min) hit height and clean <fieldset>/<legend> grouping.",
        keywords = "checkboxGroup multiChoiceHandle select all indeterminate mixed",
        kotlinDsl = """
            checkboxGroup(
                id = "prim.inp.caps",
                handle = c.primCapabilities,
                label = "Enabled Capabilities (Tri-State Select All)".asSignal,
                showSelectAll = true,
                layout = FlexDirection.Column,
            )
        """,
    ) {
        checkboxGroup(
            id = "prim.inp.caps",
            handle = c.primCapabilities,
            label = "Enabled Capabilities (Tri-State Select All)".asSignal,
            showSelectAll = true,
            layout = FlexDirection.Column,
        )
    }

    galleryCard(
        id = "prim.card.choices",
        store = store,
        category = GalleryCategory.ControlsAndForms,
        title = "choiceGroup & selectField",
        module = ":blok-primitives",
        handleSpec = "ChoiceHandle<T, I>",
        htmlSemantics = "<fieldset> + <button aria-pressed> (choiceGroup) vs <label> + <select><option> (selectField)",
        description = "Two projections over the exact same ChoiceHandle<T, I>: use choiceGroup segmented pills for 2–5 short options and native selectField dropdowns for longer lists (regions, models, timezones).",
        guardrails = "Guarantees accessible <legend> / <label> associations and reactive aria-pressed / selected option synchronization.",
        keywords = "choiceGroup selectField choiceHandle segmented select dropdown",
        kotlinDsl = """
            grid("choices.grid", columns = RepeatAutoFit(Rem(16.0)), gap = Space.Md) {
                choiceGroup(
                    id = "strategy",
                    handle = c.primStrategy,
                    label = "Deployment Strategy (choiceGroup)".asSignal,
                    layout = FlexDirection.Row,
                )
                selectField(
                    id = "region",
                    handle = c.primRegion,
                    label = "Target Region (selectField)".asSignal,
                    hint = "Shares ChoiceHandle with choiceGroup.".asSignal,
                )
            }
        """,
    ) {
        grid("prim.choices.grid", columns = RepeatAutoFit(Rem(16.0)), gap = Space.Md) {
            choiceGroup(
                id = "prim.inp.strategy",
                handle = c.primStrategy,
                label = "Deployment Strategy (choiceGroup)".asSignal,
                layout = FlexDirection.Row,
            )
            selectField(
                id = "prim.inp.region",
                handle = c.primRegion,
                label = "Target Region (selectField)".asSignal,
                hint = "Shares ChoiceHandle with choiceGroup.".asSignal,
            )
        }
    }

    galleryCard(
        id = "prim.card.link",
        store = store,
        category = GalleryCategory.ControlsAndForms,
        title = "link",
        module = ":blok-primitives",
        handleSpec = "NavigationHandle<I>",
        htmlSemantics = "<a href=\"...\" aria-current=\"page\" rel=\"noopener noreferrer\">",
        description = "Crawlable SSR-friendly navigation primitive supporting Inline, Nav, and Button visual variants. Plain left-clicks dispatch BlokRouter SPA intents while Cmd/Ctrl+click, middle-click, and external URLs behave natively.",
        guardrails = "Sets aria-current=\"page\" reactively when isCurrent is true and adds rel=\"noopener noreferrer\" when external.",
        keywords = "link navigationHandle href aria-current router spa",
        kotlinDsl = """
            column("links.col", gap = Space.Sm) {
                text("links.title", "link() Variants (NavigationHandle)".asSignal, emphasis = TextEmphasis.Label)
                row("links.row", gap = Space.Sm, align = FlexAlign.Center, wrap = true) {
                    link("l.inline", c.primLinkInline, "Inline Route".asSignal, variant = LinkVariant.Inline.asSignal)
                    link("l.nav", c.primLinkNav, "Nav Route".asSignal, variant = LinkVariant.Nav.asSignal)
                    link("l.btn", c.primLinkButton, "Button Route".asSignal, variant = LinkVariant.Button.asSignal)
                }
                text("links.status", store.primRouteStatus, tone = TextTone.Secondary, emphasis = TextEmphasis.Code)
            }
        """,
    ) {
        column("prim.links.col", gap = Space.Sm) {
            text("prim.links.title", "link() Variants (NavigationHandle)".asSignal, emphasis = TextEmphasis.Label)
            row("prim.links.row", gap = Space.Sm, align = FlexAlign.Center, wrap = true) {
                link("prim.link.v.inline", c.primLinkInline, "Inline Route".asSignal, variant = LinkVariant.Inline.asSignal)
                link("prim.link.v.nav", c.primLinkNav, "Nav Route".asSignal, variant = LinkVariant.Nav.asSignal)
                link("prim.link.v.button", c.primLinkButton, "Button Route".asSignal, variant = LinkVariant.Button.asSignal)
            }
            text("prim.links.status", store.primRouteStatus, tone = TextTone.Secondary, emphasis = TextEmphasis.Code)
        }
    }

    galleryCard(
        id = "prim.card.filedrop",
        store = store,
        category = GalleryCategory.ControlsAndForms,
        title = "fileDropZone",
        module = ":blok-primitives",
        handleSpec = "FileDropHandle<I>",
        htmlSemantics = "Keyboard-focusable <label> wrapping <input type=\"file\"> + drag/drop handlers",
        description = "Drag-and-drop and click-to-browse file selector exposing metadata-only SelectedFileMeta (name, mimeType, sizeBytes) to commonMain so ChaosExplorer and SimulatedGuard can validate file types and sizes headlessly on the JVM.",
        guardrails = "Rejects files exceeding maxBytes cleanly via Chronicle computed error signals; click Simulate Sample File to test without OS dialogs.",
        keywords = "fileDropZone fileDropHandle selectedFileMeta upload drag drop",
        kotlinDsl = """
            column("files.col", gap = Space.Sm) {
                fileDropZone(
                    id = "upload",
                    handle = c.primFileDrop,
                    label = "Upload Manifests (fileDropZone)".asSignal,
                    hint = "Drop real files or click Simulate Sample File below.".asSignal,
                )
                row("files.actions", gap = Space.Xs) {
                    button("sample", c.simulateFileBtn, "Simulate Sample File".asSignal, variant = ButtonVariant.Secondary.asSignal)
                    button("clear", c.clearFilesBtn, "Clear Files".asSignal, variant = ButtonVariant.Ghost.asSignal)
                }
                text("summary", store.selectedFilesSummary, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            }
        """,
    ) {
        column("prim.files.col", gap = Space.Sm) {
            fileDropZone(
                id = "prim.filedrop.demo",
                handle = c.primFileDrop,
                label = "Upload Manifests (fileDropZone)".asSignal,
                hint = "Drop real files or click Simulate Sample File below.".asSignal,
            )
            row("prim.files.actions", gap = Space.Xs) {
                button("prim.files.sample", c.simulateFileBtn, "Simulate Sample File".asSignal, variant = ButtonVariant.Secondary.asSignal)
                button("prim.files.clear", c.clearFilesBtn, "Clear Files".asSignal, variant = ButtonVariant.Ghost.asSignal)
            }
            text("prim.files.summary", store.selectedFilesSummary, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
        }
    }

    galleryCard(
        id = "prim.card.keyed",
        store = store,
        category = GalleryCategory.ControlsAndForms,
        title = "keyed",
        module = ":blok-primitives",
        handleSpec = "ListHandle<T, ItemC>",
        htmlSemantics = "Keyed container reconciled in O(1) via Element.moveBefore() + KeyedSignal<T>",
        description = "Identity-preserving reactive list primitive. Item mutations flow surgically through KeyedSignal<T> and scoped ItemC contracts without recreating DOM nodes, while reorders use Element.moveBefore() to preserve focus and CSS state.",
        guardrails = "SemanticAuditor audits ItemC handles per item for strict bijective completeness; click Bump (+1) or Reverse Order below.",
        badgeTone = BadgeTone.Success,
        keywords = "keyed listHandle moveBefore reorder mutate identity",
        kotlinDsl = """
            column("keyed.col", gap = Space.Sm) {
                row("keyed.toolbar", gap = Space.Sm) {
                    button("add", c.addQueueItem, "Add Keyed Item".asSignal, variant = ButtonVariant.Primary.asSignal)
                    button("rev", c.reverseQueue, "Reverse Order (moveBefore)".asSignal, variant = ButtonVariant.Secondary.asSignal)
                }
                keyed("list", handle = c.queueList, layout = LayoutKind.Stack, emptyText = "Queue empty — click Add Keyed Item above.") { key, itemSignal, itemContract ->
                    surface("card.${'$'}key", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                        row("row.${'$'}key", justify = FlexJustify.Between, align = FlexAlign.Center) {
                            row("info.${'$'}key", gap = Space.Sm, align = FlexAlign.Center) {
                                statusBadge("prio.${'$'}key", itemSignal.map { it.priority }, tone = BadgeTone.Info.asSignal)
                                text("title.${'$'}key", itemSignal.map { "${'$'}{it.title} · clicks: ${'$'}{it.clicks}" }, emphasis = TextEmphasis.Label, tag = "span")
                            }
                            row("acts.${'$'}key", gap = Space.Xs) {
                                button("bump.${'$'}key", itemContract.bump, "Bump (+1)".asSignal, variant = ButtonVariant.Secondary.asSignal, accessibleLabel = itemSignal.map { "Bump ${'$'}{it.title}" })
                                button("rm.${'$'}key", itemContract.remove, "Remove".asSignal, variant = ButtonVariant.Ghost.asSignal, accessibleLabel = itemSignal.map { "Remove ${'$'}{it.title}" })
                            }
                        }
                    }
                }
            }
        """,
    ) {
        column("prim.keyed.col", gap = Space.Sm) {
            row("prim.keyed.toolbar", gap = Space.Sm) {
                button("prim.keyed.btn.add", c.addQueueItem, "Add Keyed Item".asSignal, variant = ButtonVariant.Primary.asSignal)
                button("prim.keyed.btn.rev", c.reverseQueue, "Reverse Order (moveBefore)".asSignal, variant = ButtonVariant.Secondary.asSignal)
            }
            keyed(
                id = "prim.keyed.list",
                handle = c.queueList,
                layout = LayoutKind.Stack,
                emptyText = "Queue empty — click Add Keyed Item above.",
            ) { key, itemSignal, itemContract ->
                surface("prim.keyed.card.$key", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                    row("prim.keyed.row.$key", justify = FlexJustify.Between, align = FlexAlign.Center) {
                        row("prim.keyed.info.$key", gap = Space.Sm, align = FlexAlign.Center) {
                            statusBadge("prim.keyed.prio.$key", itemSignal.map { it.priority }, tone = BadgeTone.Info.asSignal)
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
                                label = "Bump (+1)".asSignal,
                                variant = ButtonVariant.Secondary.asSignal,
                                accessibleLabel = itemSignal.map { "Bump ${it.title}" },
                            )
                            button(
                                id = "prim.keyed.rm.$key",
                                handle = itemContract.remove,
                                label = "Remove".asSignal,
                                variant = ButtonVariant.Ghost.asSignal,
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
        id = "prim.card.dialog",
        store = store,
        category = GalleryCategory.Overlays,
        title = "dialog",
        module = ":blok-primitives",
        handleSpec = "OverlayHandle<I>",
        htmlSemantics = "<dialog aria-modal=\"true\" closedby=\"any\" data-blok-layer=\"modal\">",
        description = "Native HTML top-layer modal dialog bound to an OverlayHandle. Opens via showModal(), traps focus automatically, dismisses on Escape or backdrop click via OverlayHandle.onClose(), and never needs numeric z-index hacks.",
        guardrails = "Uses SurfaceTone.Elevated + SurfaceLayer.Modal; restores focus to the trigger button when closed.",
        badgeTone = BadgeTone.Warning,
        keywords = "dialog modal overlayHandle top-layer closedby focus",
        kotlinDsl = """
            button("open", c.openPrimDialog, "Open Primitive Dialog".asSignal, variant = ButtonVariant.Primary.asSignal)
            dialog("dlg", handle = c.primDialogOverlay, title = "Primitive Modal Dialog".asSignal) {
                column("dlg.body", gap = Space.Md) {
                    heading("dlg.h2", level = 2, text = "Native Top-Layer <dialog>".asSignal)
                    text("dlg.p", "Rendered on SurfaceLayer.Modal with closedby='any' and automatic focus restoration.".asSignal)
                    row("dlg.actions", justify = FlexJustify.End) {
                        button("close", c.closePrimDialog, "Close Dialog".asSignal, variant = ButtonVariant.Primary.asSignal)
                    }
                }
            }
        """,
    ) {
        column("prim.dlg.wrap", gap = Space.Sm) {
            row("prim.dlg.triggers", gap = Space.Sm, align = FlexAlign.Center) {
                button("prim.dlg.open.btn", c.openPrimDialog, "Open Primitive Dialog".asSignal, variant = ButtonVariant.Primary.asSignal)
                text("prim.dlg.note", "Opens native <dialog> on SurfaceLayer.Modal (press Esc or click backdrop to close).".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            }
            dialog("prim.dlg.demo", handle = c.primDialogOverlay, title = "Primitive Modal Dialog".asSignal) {
                column("prim.dlg.body", gap = Space.Md) {
                    heading("prim.dlg.h2", level = 2, text = "Native Top-Layer <dialog>".asSignal)
                    text("prim.dlg.p", "Rendered on SurfaceLayer.Modal with closedby='any' and automatic focus restoration.".asSignal)
                    row("prim.dlg.actions", justify = FlexJustify.End) {
                        button("prim.dlg.close.btn", c.closePrimDialog, "Close Dialog".asSignal, variant = ButtonVariant.Primary.asSignal)
                    }
                }
            }
        }
    }

    galleryCard(
        id = "prim.card.popover",
        store = store,
        category = GalleryCategory.Overlays,
        title = "popover (CSS Anchor Positioning)",
        module = ":blok-primitives",
        handleSpec = "OverlayHandle<I>",
        htmlSemantics = "<div popover=\"auto\" role=\"region\" style=\"position-anchor:--blok-anchor-...; position-try-fallbacks:flip-block,flip-inline\">",
        description = "Native top-layer popover tethered directly to its invoker button via CSS Anchor Positioning (anchorId)—eliminating Popper.js / Floating UI JavaScript dependencies with clean centered fallback on older engines.",
        guardrails = "Uses SurfaceLayer.Popover top-layer rendering; zero overflow: hidden clipping from ancestor cards.",
        badgeTone = BadgeTone.Warning,
        keywords = "popover anchor anchorId position-anchor overlayHandle top-layer",
        kotlinDsl = """
            button("pop.btn", c.togglePrimPopover, "Toggle Anchored Popover".asSignal, variant = ButtonVariant.Secondary.asSignal, anchorId = "gallery-prim-pop")
            popover("pop.gallery.prim", handle = c.primPopoverOverlay, label = "Primitive Anchored Popover".asSignal, anchorId = "gallery-prim-pop") {
                column("pop.body", gap = Space.Sm) {
                    text("pop.title", "CSS Anchor-Positioned Popover".asSignal, emphasis = TextEmphasis.Label)
                    text("pop.desc", "Tethered to --blok-anchor-gallery-prim-pop with top-layer fallback.".asSignal, emphasis = TextEmphasis.Caption)
                    button("pop.close", c.closePrimPopover, "Dismiss Popover".asSignal, variant = ButtonVariant.Ghost.asSignal)
                }
            }
        """,
    ) {
        column("prim.pop.wrap", gap = Space.Sm) {
            row("prim.pop.triggers", gap = Space.Sm, align = FlexAlign.Center) {
                button(
                    id = "prim.pop.toggle.btn",
                    handle = c.togglePrimPopover,
                    label = "Toggle Anchored Popover".asSignal,
                    variant = ButtonVariant.Secondary.asSignal,
                    anchorId = "gallery-prim-pop",
                )
                text("prim.pop.note", "Tethered via --blok-anchor-gallery-prim-pop.".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            }
            popover(
                id = "pop.gallery.prim",
                handle = c.primPopoverOverlay,
                label = "Primitive Anchored Popover".asSignal,
                anchorId = "gallery-prim-pop",
            ) {
                column("prim.pop.body", gap = Space.Sm) {
                    text("prim.pop.title", "CSS Anchor-Positioned Popover".asSignal, emphasis = TextEmphasis.Label)
                    text("prim.pop.desc", "Tethered to --blok-anchor-gallery-prim-pop with top-layer fallback.".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                    button("prim.pop.close.btn", c.closePrimPopover, "Dismiss Popover".asSignal, variant = ButtonVariant.Ghost.asSignal)
                }
            }
        }
    }

    galleryCard(
        id = "prim.card.disclosure",
        store = store,
        category = GalleryCategory.Overlays,
        title = "disclosure",
        module = ":blok-primitives",
        handleSpec = "Local UI Chrome (no handle)",
        htmlSemantics = "<details><summary>...</summary>...</details>",
        description = "Native HTML progressive disclosure container. Because expanding local explanatory content does not mutate domain state, disclosure is explicitly exempted from contract.unregistered-interactive.",
        guardrails = "Requires a non-blank summary and enforces --blok-target-min touch height on the clickable <summary> row.",
        keywords = "disclosure details summary progressive local chrome",
        kotlinDsl = """
            disclosure("disc", summary = "Native <details> Disclosure Primitive (click to expand)".asSignal, initiallyOpen = true) {
                text("body", "Zero-JS native progressive disclosure with WCAG touch-target height on <summary>.".asSignal, emphasis = TextEmphasis.Caption)
            }
        """,
    ) {
        disclosure("prim.disclosure.demo", summary = "Native <details> Disclosure Primitive (click to expand)".asSignal, initiallyOpen = true) {
            text(
                "prim.disclosure.body",
                "Zero-JS native progressive disclosure with WCAG touch-target height on <summary>.".asSignal,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Caption,
            )
        }
    }
}
