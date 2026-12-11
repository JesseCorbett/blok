package dev.blok.docs.gallery

import dev.blok.chronicle.asSignal
import dev.blok.chronicle.combine
import dev.blok.chronicle.map
import dev.blok.components.BadgeTone
import dev.blok.components.StatItem
import dev.blok.components.statStrip
import dev.blok.components.statusBadge
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.ScrollAxis
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.column
import dev.blok.primitives.containerBox
import dev.blok.primitives.dialog
import dev.blok.primitives.disclosure
import dev.blok.primitives.grid
import dev.blok.primitives.heading
import dev.blok.primitives.popover
import dev.blok.primitives.row
import dev.blok.primitives.scrollBox
import dev.blok.primitives.stickyBox
import dev.blok.primitives.surface
import dev.blok.primitives.svg
import dev.blok.primitives.text
import dev.blok.style.Breakpoint
import dev.blok.style.ContainerQuery
import dev.blok.style.DurationToken
import dev.blok.style.EasingToken
import dev.blok.style.FlexAlign
import dev.blok.style.FlexDirection
import dev.blok.style.FlexJustify
import dev.blok.style.Fr
import dev.blok.style.IterationCount
import dev.blok.style.MediaQuery
import dev.blok.style.MotionOffset
import dev.blok.style.MotionPreset
import dev.blok.style.Px
import dev.blok.style.Radii
import dev.blok.style.Rem
import dev.blok.style.RepeatAutoFit
import dev.blok.style.ScrollMotionPreset
import dev.blok.style.ScrollMotionSpec
import dev.blok.style.ScrollRangeSpec
import dev.blok.style.ScrollTimelineAxis
import dev.blok.style.ScrollTimelineSource
import dev.blok.style.ScrollTimelineSpec
import dev.blok.style.ShadowToken
import dev.blok.style.Space
import dev.blok.style.SpaceToken
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceElevation
import dev.blok.style.SurfaceTone
import dev.blok.style.TransitionProperty
import dev.blok.style.TransitionSpec
import dev.blok.style.keyframes
import dev.blok.topology.TopologyScope

internal fun TopologyScope.renderMotionAndMediaSection(
    store: GalleryStore,
    c: GalleryContract,
) {
    renderMotionPresetsCard(store)
    renderInteractiveStatesCard(store)
    renderResponsiveMediaCard(store)
    renderTopLayerAndScrollCard(store, c)
}

private fun TopologyScope.renderMotionPresetsCard(store: GalleryStore) {
    val orbitKeyframes = keyframes("gallery-orbit-float") {
        from {
            opacity = 0.78
            translateBlock = MotionOffset.Px(4)
        }
        at(50) {
            opacity = 1.0
            translateBlock = MotionOffset.Px(-4)
            scale = 1.03
        }
        to {
            opacity = 0.78
            translateBlock = MotionOffset.Px(4)
        }
    }

    galleryCard(
        id = "motion.card.presets",
        store = store,
        category = GalleryCategory.MotionAndResponsive,
        title = "MotionPreset & keyframes(...)",
        module = ":blok-core",
        handleSpec = "StyleModifier.animate",
        htmlSemantics = "@layer blok.motion [data-blok-motion] + scoped @keyframes with prefers-reduced-motion degradation",
        description = "Pre-synthesized compositor-safe presets (FadeIn, SlideUp, ScaleIn, Spin, Pulse, Shimmer) alongside custom validated keyframes(...). Infinite status/loading animations declare isStatusOrLoading = true and >= 340ms duration for SemanticAuditor compliance.",
        guardrails = "SemanticAuditor enforces motion.flash-frequency (< 340ms repeating forbidden) and motion.infinite-without-pause (requires isStatusOrLoading = true or ARIA status/busy context).",
        badgeTone = BadgeTone.Info,
        keywords = "motion animation preset fadeIn slideUp scaleIn spin pulse shimmer keyframes reduced motion",
        kotlinDsl = """
            val orbit = keyframes("gallery-orbit-float") {
                from { opacity = 0.78; translateBlock = MotionOffset.Px(4) }
                at(50) { opacity = 1.0; translateBlock = MotionOffset.Px(-4); scale = 1.03 }
                to { opacity = 0.78; translateBlock = MotionOffset.Px(4) }
            }
            grid("motion.grid", columns = RepeatAutoFit(Rem(11.0)), gap = Space.Sm) {
                surface("m.fade", modifier = StyleModifier.Empty.animate(MotionPreset.FadeIn)) { ... }
                surface("m.slide", modifier = StyleModifier.Empty.animate(MotionPreset.SlideUp)) { ... }
                surface("m.scale", modifier = StyleModifier.Empty.animate(MotionPreset.ScaleIn)) { ... }
                surface("m.spin") {
                    svg("m.spin.icon", viewBox = "0 0 24 24", modifier = StyleModifier.Empty.animate(MotionPreset.Spin, isStatusOrLoading = true)) { ... }
                }
                surface("m.pulse", modifier = StyleModifier.Empty.animate(MotionPreset.Pulse, isStatusOrLoading = true)) { ... }
                surface("m.shimmer", modifier = StyleModifier.Empty.animate(MotionPreset.Shimmer, isStatusOrLoading = true)) { ... }
                surface("m.custom", modifier = StyleModifier.Empty.animate(orbit, duration = DurationToken.Ms(1600), easing = EasingToken.EaseInOut, iterations = IterationCount.Infinite, isStatusOrLoading = true)) { ... }
            }
        """,
    ) {
        grid("motion.presets.grid", columns = RepeatAutoFit(Rem(11.5)), gap = Space.Sm) {
            val entrancePresets = listOf(
                Triple("fadein", "FadeIn", MotionPreset.FadeIn),
                Triple("slideup", "SlideUp", MotionPreset.SlideUp),
                Triple("scalein", "ScaleIn", MotionPreset.ScaleIn),
            )
            for ((slug, label, preset) in entrancePresets) {
                surface(
                    id = "motion.preset.$slug",
                    tone = SurfaceTone.Surface2.asSignal,
                    padding = Space.Sm,
                    radius = Radii.Sm,
                    tag = "div",
                    modifier = StyleModifier.Empty.animate(preset),
                ) {
                    column("motion.preset.$slug.col", gap = Space.Xs) {
                        statusBadge("motion.preset.$slug.badge", label.asSignal, tone = BadgeTone.Info.asSignal)
                        text(
                            "motion.preset.$slug.cap",
                            "Preset.${preset.name} (1x entrance)".asSignal,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                            tag = "span",
                        )
                    }
                }
            }

            surface(
                id = "motion.preset.spin",
                tone = SurfaceTone.Surface2.asSignal,
                padding = Space.Sm,
                radius = Radii.Sm,
                tag = "div",
            ) {
                row("motion.preset.spin.row", gap = Space.Sm, align = FlexAlign.Center) {
                    svg(
                        id = "motion.preset.spin.svg",
                        viewBox = "0 0 24 24",
                        accessibleLabel = "Active spinner indicator".asSignal,
                        inlineSize = Px(20),
                        blockSize = Px(20),
                        modifier = StyleModifier.Empty.animate(MotionPreset.Spin, isStatusOrLoading = true),
                    ) {
                        circle(
                            cx = "12",
                            cy = "12",
                            r = "9",
                            fill = "none",
                            stroke = "var(--blok-border-subtle)",
                            strokeWidth = "3",
                        )
                        path(
                            d = "M12 3a9 9 0 0 1 9 9",
                            fill = "none",
                            stroke = "var(--blok-tone-info-border)",
                            strokeWidth = "3",
                            strokeLinecap = "round",
                        )
                    }
                    column("motion.preset.spin.col", gap = Space.Xs) {
                        statusBadge("motion.preset.spin.badge", "Spin".asSignal, tone = BadgeTone.Info.asSignal)
                        text(
                            "motion.preset.spin.cap",
                            "isStatusOrLoading = true".asSignal,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                            tag = "span",
                        )
                    }
                }
            }

            surface(
                id = "motion.preset.pulse",
                tone = SurfaceTone.Surface2.asSignal,
                padding = Space.Sm,
                radius = Radii.Sm,
                tag = "div",
                modifier = StyleModifier.Empty.animate(MotionPreset.Pulse, isStatusOrLoading = true),
            ) {
                column("motion.preset.pulse.col", gap = Space.Xs) {
                    statusBadge("motion.preset.pulse.badge", "Pulse".asSignal, tone = BadgeTone.Success.asSignal)
                    text(
                        "motion.preset.pulse.cap",
                        "isStatusOrLoading = true".asSignal,
                        tone = TextTone.Secondary,
                        emphasis = TextEmphasis.Caption,
                        tag = "span",
                    )
                }
            }

            surface(
                id = "motion.preset.shimmer",
                tone = SurfaceTone.Surface2.asSignal,
                padding = Space.Sm,
                radius = Radii.Sm,
                tag = "div",
                modifier = StyleModifier.Empty.animate(MotionPreset.Shimmer, isStatusOrLoading = true),
            ) {
                column("motion.preset.shimmer.col", gap = Space.Xs) {
                    statusBadge("motion.preset.shimmer.badge", "Shimmer".asSignal, tone = BadgeTone.Warning.asSignal)
                    text(
                        "motion.preset.shimmer.cap",
                        "isStatusOrLoading = true".asSignal,
                        tone = TextTone.Secondary,
                        emphasis = TextEmphasis.Caption,
                        tag = "span",
                    )
                }
            }

            surface(
                id = "motion.custom.orbit",
                tone = SurfaceTone.Surface1.asSignal,
                padding = Space.Sm,
                radius = Radii.Sm,
                tag = "div",
                modifier = StyleModifier.Empty.animate(
                    keyframe = orbitKeyframes,
                    duration = DurationToken.Ms(1600),
                    easing = EasingToken.EaseInOut,
                    iterations = IterationCount.Infinite,
                    isStatusOrLoading = true,
                ),
            ) {
                column("motion.custom.orbit.col", gap = Space.Xs) {
                    statusBadge("motion.custom.orbit.badge", "Custom keyframes".asSignal, tone = BadgeTone.Info.asSignal)
                    text(
                        "motion.custom.orbit.cap",
                        "gallery-orbit-float (1600ms)".asSignal,
                        tone = TextTone.Secondary,
                        emphasis = TextEmphasis.Caption,
                        tag = "span",
                    )
                }
            }
        }
    }
}

private fun TopologyScope.renderInteractiveStatesCard(store: GalleryStore) {
    galleryCard(
        id = "motion.card.states",
        store = store,
        category = GalleryCategory.MotionAndResponsive,
        title = "Interactive States (.onHover, .onGroupHover, .transition, .viewTransition)",
        module = ":blok-core",
        handleSpec = "StyleModifier State Rules",
        htmlSemantics = "FNV-1a scoped [data-blok-s] CSS rules + [data-blok-group] ancestor hover/focus-within + view-transition-name",
        description = "Tokenized compositor transitions (.transition) paired with :hover, :focus-visible, :active, :focus-within, and ancestor-scoped .group(...) + .onGroupHover(...) / .onGroupFocusWithin(...) rules—all compiled deterministically into @layer blok.motion.",
        guardrails = "SemanticAuditor validates motion.invalid-group-reference (ensuring matching ancestor .group()) and motion.duplicate-view-transition (unique active view-transition-name).",
        badgeTone = BadgeTone.Success,
        keywords = "onHover onGroupHover onFocusVisible onActive group transition shadow elevation viewTransition",
        kotlinDsl = """
            grid("states.grid", columns = RepeatAutoFit(Rem(15.0)), gap = Space.Md) {
                surface(
                    id = "states.group.card",
                    modifier = StyleModifier.Empty
                        .group("motionDemoGroup")
                        .transition(TransitionSpec.Standard)
                        .onHover {
                            elevation = SurfaceElevation.Elevated
                            shadow = ShadowToken.Md
                            translateBlock = MotionOffset.Px(-2)
                        }
                        .onFocusWithin { shadow = ShadowToken.Lg }
                        .viewTransition("gallery-motion-state-card"),
                ) {
                    surface(
                        id = "states.group.pill",
                        modifier = StyleModifier.Empty
                            .transition(TransitionSpec.Fast)
                            .onGroupHover("motionDemoGroup") {
                                translateInline = MotionOffset.Px(4)
                                scale = 1.05
                                shadow = ShadowToken.Sm
                            }
                            .onGroupFocusWithin("motionDemoGroup") { scale = 1.05 },
                    ) { ... }
                }
                surface(
                    id = "states.spring.tile",
                    modifier = StyleModifier.Empty
                        .transition(TransitionProperty.Interactive, duration = DurationToken.Emphasized, easing = EasingToken.Spring)
                        .onHover { scale = 1.03; shadow = ShadowToken.Md }
                        .onActive { scale = 0.98 },
                ) { ... }
            }
        """,
    ) {
        grid("motion.states.grid", columns = RepeatAutoFit(Rem(15.0)), gap = Space.Md) {
            surface(
                id = "motion.states.group.card",
                tone = SurfaceTone.Surface1.asSignal,
                padding = Space.Md,
                radius = Radii.Md,
                tag = "article",
                ariaLabel = "Group Hover Interactive Card".asSignal,
                modifier = StyleModifier.Empty
                    .group("motionDemoGroup")
                    .transition(TransitionSpec.Standard)
                    .onHover {
                        elevation = SurfaceElevation.Elevated
                        shadow = ShadowToken.Md
                        translateBlock = MotionOffset.Px(-2)
                    }
                    .onFocusWithin {
                        shadow = ShadowToken.Lg
                    }
                    .viewTransition("gallery-motion-state-card"),
            ) {
                column("motion.states.group.col", gap = Space.Sm) {
                    row("motion.states.group.hdr", justify = FlexJustify.Between, align = FlexAlign.Center, wrap = true) {
                        text(
                            "motion.states.group.title",
                            ".group(\"motionDemoGroup\") Card".asSignal,
                            emphasis = TextEmphasis.Label,
                            tag = "span",
                        )
                        surface(
                            id = "motion.states.group.pill",
                            tone = SurfaceTone.Accent.asSignal,
                            padding = Space.Xs,
                            radius = Radii.Pill,
                            bordered = false,
                            tag = "div",
                            modifier = StyleModifier.Empty
                                .transition(TransitionSpec.Fast)
                                .onGroupHover("motionDemoGroup") {
                                    translateInline = MotionOffset.Px(4)
                                    scale = 1.05
                                    shadow = ShadowToken.Sm
                                }
                                .onGroupFocusWithin("motionDemoGroup") {
                                    scale = 1.05
                                },
                        ) {
                            text(
                                "motion.states.group.pill.txt",
                                ".onGroupHover".asSignal,
                                emphasis = TextEmphasis.Code,
                                tag = "span",
                            )
                        }
                    }
                    text(
                        "motion.states.group.desc",
                        "Hover or focus inside this card: parent elevates with ShadowToken.Md while the pill shifts via .onGroupHover.".asSignal,
                        tone = TextTone.Secondary,
                        emphasis = TextEmphasis.Caption,
                    )
                    disclosure(
                        id = "motion.states.group.disc",
                        summary = "Keyboard Tab target (.onFocusWithin / .onGroupFocusWithin)".asSignal,
                    ) {
                        text(
                            "motion.states.group.disc.txt",
                            "Focusing this native <details> summary triggers :focus-within on the ancestor group.".asSignal,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                        )
                    }
                }
            }

            surface(
                id = "motion.states.spring.tile",
                tone = SurfaceTone.Surface2.asSignal,
                padding = Space.Md,
                radius = Radii.Md,
                tag = "div",
                modifier = StyleModifier.Empty
                    .transition(
                        TransitionProperty.Interactive,
                        duration = DurationToken.Emphasized,
                        easing = EasingToken.Spring,
                    )
                    .onHover {
                        elevation = SurfaceElevation.Elevated
                        scale = 1.03
                        shadow = ShadowToken.Md
                    }
                    .onActive {
                        scale = 0.98
                    },
            ) {
                column("motion.states.spring.col", gap = Space.Sm) {
                    statusBadge("motion.states.spring.badge", "EasingToken.Spring".asSignal, tone = BadgeTone.Info.asSignal)
                    text(
                        "motion.states.spring.title",
                        "Interactive Spring Transition Tile".asSignal,
                        emphasis = TextEmphasis.Label,
                        tag = "span",
                    )
                    text(
                        "motion.states.spring.desc",
                        "Hover to scale(1.03) with ShadowToken.Md; press to compress with .onActive { scale = 0.98 }.".asSignal,
                        tone = TextTone.Secondary,
                        emphasis = TextEmphasis.Caption,
                    )
                }
            }
        }
    }
}

private fun TopologyScope.renderResponsiveMediaCard(store: GalleryStore) {
    val bpAndMatchSignal = combine(
        media.breakpoint,
        media.matches(MediaQuery.MinWidth(Breakpoint.Md)),
        label = "motion.gallery.bpAndMatch",
    ) { bp, isMdUp ->
        "${bp?.name ?: "Xs"} (Md+=$isMdUp)"
    }

    val reducedMotionSignal = media.prefersReducedMotion.map("motion.gallery.reduced") { reduced ->
        if (reduced) "reduce (active)" else "no-preference"
    }

    val inputCapSignal = combine(
        media.pointer,
        media.canHover,
        label = "motion.gallery.inputCap",
    ) { pointer, canHover ->
        "${pointer.name} · hover=$canHover"
    }

    galleryCard(
        id = "motion.card.responsive",
        store = store,
        category = GalleryCategory.MotionAndResponsive,
        title = "@media, @container & Live MediaSignals",
        module = ":blok-core",
        handleSpec = "TopologyScope.media + StyleModifier",
        htmlSemantics = "@layer blok.responsive (@media / @container) + Chronicle.keyedSignal live window.matchMedia listeners",
        description = "Combines pure-CSS @media (.atBreakpoint / .belowBreakpoint / .atMedia) and named @container (.atContainer) overrides with live TopologyScope.media signals (breakpoint, prefersReducedMotion, pointer, canHover, matches(...)) backed by zero-revision KeyedSignals.",
        guardrails = "MediaQuery.MinWidth (>=) and MediaQuery.MaxWidth (<) are mutually exclusive; MediaSignals updates never pollute MVCC revision history.",
        badgeTone = BadgeTone.Info,
        keywords = "media query container query breakpoint responsive MediaSignals prefersReducedMotion matchMedia",
        kotlinDsl = """
            // Live reactive MediaSignals on TopologyScope.media
            val bpSig = media.breakpoint
            val reducedSig = media.prefersReducedMotion
            val mdUpSig = media.matches(MediaQuery.MinWidth(Breakpoint.Md))

            containerBox("resp.box", containerName = "motionDemoBox") {
                grid(
                    id = "resp.grid",
                    columns = listOf(Fr(1.0)),
                    gap = Space.Sm,
                    modifier = StyleModifier.Empty
                        .atBreakpoint(Breakpoint.Md) { padding = SpaceToken.Md }
                        .belowBreakpoint(Breakpoint.Md) { padding = SpaceToken.Sm }
                        .atMedia(MediaQuery.PrefersReducedMotion(true)) { shadow = ShadowToken.None }
                        .atContainer(ContainerQuery.MinInline(28.0), containerName = "motionDemoBox") {
                            gridColumns(Fr(1.0), Fr(1.0))
                        }
                        .atContainer(ContainerQuery.MaxInline(27.99), containerName = "motionDemoBox") {
                            gridColumns(Fr(1.0))
                        },
                ) { ... }
            }
        """,
    ) {
        column("motion.resp.col", gap = Space.Md) {
            statStrip(
                id = "motion.resp.media-strip",
                items = listOf(
                    StatItem(
                        id = "bp",
                        label = "media.breakpoint".asSignal,
                        value = bpAndMatchSignal,
                        detail = "Viewport BreakpointSpec tier".asSignal,
                        tone = BadgeTone.Info.asSignal,
                    ),
                    StatItem(
                        id = "reduced",
                        label = "media.prefersReducedMotion".asSignal,
                        value = reducedMotionSignal,
                        detail = "Live OS motion preference".asSignal,
                        tone = media.prefersReducedMotion.map("motion.gallery.reducedTone") { reduced ->
                            if (reduced) BadgeTone.Warning else BadgeTone.Success
                        },
                    ),
                    StatItem(
                        id = "input",
                        label = "media.pointer / canHover".asSignal,
                        value = inputCapSignal,
                        detail = "Primary pointing capability".asSignal,
                        tone = BadgeTone.Neutral.asSignal,
                    ),
                ),
            )

            containerBox(
                id = "motion.resp.container",
                containerName = "motionDemoBox",
            ) {
                grid(
                    id = "motion.resp.grid",
                    columns = listOf(Fr(1.0)),
                    gap = Space.Sm,
                    modifier = StyleModifier.Empty
                        .atBreakpoint(Breakpoint.Md) {
                            padding = SpaceToken.Md
                            elevation = SurfaceElevation.Surface1
                        }
                        .belowBreakpoint(Breakpoint.Md) {
                            padding = SpaceToken.Sm
                        }
                        .atMedia(MediaQuery.PrefersReducedMotion(true)) {
                            shadow = ShadowToken.None
                        }
                        .atContainer(ContainerQuery.MinInline(28.0), containerName = "motionDemoBox") {
                            gridColumns(Fr(1.0), Fr(1.0))
                        }
                        .atContainer(ContainerQuery.MaxInline(27.99), containerName = "motionDemoBox") {
                            gridColumns(Fr(1.0))
                        },
                ) {
                    surface(
                        id = "motion.resp.pane.a",
                        tone = SurfaceTone.Surface2.asSignal,
                        padding = Space.Sm,
                        radius = Radii.Sm,
                        tag = "div",
                    ) {
                        column("motion.resp.pane.a.col", gap = Space.Xs) {
                            statusBadge("motion.resp.pane.a.badge", "@container >= 28rem".asSignal, tone = BadgeTone.Info.asSignal)
                            text(
                                "motion.resp.pane.a.txt",
                                "Switches between 1-column and 2-column grid tracks based on containerBox(\"motionDemoBox\") inline-size.".asSignal,
                                tone = TextTone.Secondary,
                                emphasis = TextEmphasis.Caption,
                            )
                        }
                    }
                    surface(
                        id = "motion.resp.pane.b",
                        tone = SurfaceTone.Surface2.asSignal,
                        padding = Space.Sm,
                        radius = Radii.Sm,
                        tag = "div",
                    ) {
                        column("motion.resp.pane.b.col", gap = Space.Xs) {
                            statusBadge("motion.resp.pane.b.badge", "@media Breakpoint.Md".asSignal, tone = BadgeTone.Success.asSignal)
                            text(
                                "motion.resp.pane.b.txt",
                                "Uses mutually exclusive .atBreakpoint(Md) (>=) and .belowBreakpoint(Md) (<) CSS rules.".asSignal,
                                tone = TextTone.Secondary,
                                emphasis = TextEmphasis.Caption,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun TopologyScope.renderTopLayerAndScrollCard(
    store: GalleryStore,
    c: GalleryContract,
) {
    galleryCard(
        id = "motion.card.toplayer",
        store = store,
        category = GalleryCategory.MotionAndResponsive,
        title = "Top-Layer Transitions & Scroll-Driven Motion",
        module = ":blok-primitives",
        handleSpec = "OverlayHandle + scrollReveal",
        htmlSemantics = "@starting-style + transition-behavior: allow-discrete + overlay + ::details-content interpolate-size + @supports (animation-timeline: view())",
        description = "Native top-layer entry/exit transitions on dialog, popover, and disclosure using @starting-style, separate allow-discrete / overlay properties, and interpolate-size: allow-keywords—paired with pure-CSS Scroll-Driven view() reveals and scroll() progress bars.",
        guardrails = "Zero JavaScript dialog/popover exit timers or scroll listeners; scroll-driven rules live strictly inside @supports (animation-timeline: view()) and @media (prefers-reduced-motion: no-preference).",
        badgeTone = BadgeTone.Warning,
        keywords = "starting-style dialog popover disclosure details-content interpolate-size scrollReveal ScrollMotionSpec view scroll timeline",
        kotlinDsl = """
            // 1. Native top-layer transitions (@starting-style + allow-discrete + ::details-content)
            button("dlg.open", c.openMotionDialog, "Open @starting-style Dialog".asSignal)
            dialog("dlg.demo", handle = c.motionDialogOverlay, title = "Starting-Style Top-Layer Dialog".asSignal) { ... }
            button("pop.btn", c.toggleMotionPopover, "Toggle @starting-style Popover".asSignal, anchorId = "gallery-motion-pop")
            popover("pop.demo", handle = c.motionPopoverOverlay, label = "Top-Layer Motion Popover".asSignal, anchorId = "gallery-motion-pop") { ... }
            disclosure("disc.demo", summary = "Native ::details-content interpolate-size Disclosure".asSignal) { ... }

            // 2. Scroll-Driven progress bar + view() reveals
            scrollBox("scroll.box", maxBlockSize = Rem(14.0), axis = ScrollAxis.Block) {
                stickyBox("scroll.sticky", tone = SurfaceTone.Elevated.asSignal) {
                    surface(
                        id = "scroll.progress",
                        tone = SurfaceTone.Accent.asSignal,
                        modifier = StyleModifier.Empty.scrollMotion(
                            ScrollMotionSpec(
                                preset = ScrollMotionPreset.ProgressScaleX,
                                timeline = ScrollTimelineSpec.Scroll(ScrollTimelineSource.Nearest, ScrollTimelineAxis.Block),
                            ),
                        ),
                    ) {}
                }
                surface("reveal.1", modifier = StyleModifier.Empty.scrollReveal(ScrollMotionPreset.RevealFade)) { ... }
                surface("reveal.2", modifier = StyleModifier.Empty.scrollReveal(ScrollMotionPreset.RevealSlideUp)) { ... }
                surface("reveal.3", modifier = StyleModifier.Empty.scrollReveal(ScrollMotionPreset.RevealScaleIn)) { ... }
            }
        """,
    ) {
        column("motion.toplayer.col", gap = Space.Md) {
            row("motion.toplayer.triggers", gap = Space.Sm, align = FlexAlign.Center, wrap = true) {
                button(
                    id = "motion.dlg.open.btn",
                    handle = c.openMotionDialog,
                    label = "Open @starting-style Dialog".asSignal,
                    variant = ButtonVariant.Primary.asSignal,
                )
                button(
                    id = "motion.pop.toggle.btn",
                    handle = c.toggleMotionPopover,
                    label = "Toggle @starting-style Popover".asSignal,
                    variant = ButtonVariant.Secondary.asSignal,
                    anchorId = "gallery-motion-pop",
                )
            }

            dialog(
                id = "motion.dlg.demo",
                handle = c.motionDialogOverlay,
                title = "Starting-Style Top-Layer Dialog".asSignal,
            ) {
                column("motion.dlg.body", gap = Space.Md) {
                    heading("motion.dlg.h2", level = 2, text = "Native @starting-style <dialog>".asSignal)
                    text(
                        "motion.dlg.p",
                        "Animates opacity and scale on top-layer entry/exit via CSS @starting-style, overlay allow-discrete, and ::backdrop transitions without JS timers.".asSignal,
                    )
                    row("motion.dlg.actions", justify = FlexJustify.End) {
                        button(
                            id = "motion.dlg.close.btn",
                            handle = c.closeMotionDialog,
                            label = "Close Motion Dialog".asSignal,
                            variant = ButtonVariant.Primary.asSignal,
                        )
                    }
                }
            }

            popover(
                id = "motion.pop.demo",
                handle = c.motionPopoverOverlay,
                label = "Top-Layer Motion Popover".asSignal,
                anchorId = "gallery-motion-pop",
            ) {
                column("motion.pop.body", gap = Space.Sm) {
                    text("motion.pop.title", "@starting-style Anchored Popover".asSignal, emphasis = TextEmphasis.Label)
                    text(
                        "motion.pop.desc",
                        "Anchored via --blok-anchor-gallery-motion-pop with discrete top-layer entry/exit transitions.".asSignal,
                        tone = TextTone.Secondary,
                        emphasis = TextEmphasis.Caption,
                    )
                    button(
                        id = "motion.pop.close.btn",
                        handle = c.closeMotionPopover,
                        label = "Dismiss Motion Popover".asSignal,
                        variant = ButtonVariant.Ghost.asSignal,
                    )
                }
            }

            disclosure(
                id = "motion.disc.demo",
                summary = "Native ::details-content interpolate-size Disclosure (click to animate)".asSignal,
                initiallyOpen = false,
            ) {
                text(
                    "motion.disc.body",
                    "Expands and collapses block-size smoothly in supporting browsers using interpolate-size: allow-keywords and ::details-content CSS rules.".asSignal,
                    tone = TextTone.Secondary,
                    emphasis = TextEmphasis.Caption,
                )
            }

            scrollBox(
                id = "motion.scroll.box",
                maxBlockSize = Rem(14.0),
                axis = ScrollAxis.Block,
                padding = Space.Sm,
            ) {
                column("motion.scroll.inner", gap = Space.Sm) {
                    stickyBox(
                        id = "motion.scroll.sticky",
                        insetBlockStart = Space.None,
                        tone = SurfaceTone.Elevated.asSignal,
                    ) {
                        column("motion.scroll.sticky.col", gap = Space.Xs) {
                            text(
                                "motion.scroll.sticky.lbl",
                                "Scroll inside this container: ProgressScaleX (scroll(nearest block)) + view() reveals below".asSignal,
                                tone = TextTone.Secondary,
                                emphasis = TextEmphasis.Caption,
                            )
                            surface(
                                id = "motion.scroll.progress.bar",
                                tone = SurfaceTone.Accent.asSignal,
                                padding = Space.Xs,
                                radius = Radii.Pill,
                                bordered = false,
                                tag = "div",
                                ariaLabel = "Scroll progress bar".asSignal,
                                modifier = StyleModifier.Empty.scrollMotion(
                                    ScrollMotionSpec(
                                        preset = ScrollMotionPreset.ProgressScaleX,
                                        timeline = ScrollTimelineSpec.Scroll(
                                            source = ScrollTimelineSource.Nearest,
                                            axis = ScrollTimelineAxis.Block,
                                        ),
                                    ),
                                ),
                            ) {
                                text(
                                    "motion.scroll.progress.txt",
                                    "scroll(nearest block) progress".asSignal,
                                    emphasis = TextEmphasis.Caption,
                                    tag = "span",
                                )
                            }
                        }
                    }

                    val scrollItems = listOf(
                        Triple("fade", "ScrollMotionPreset.RevealFade", ScrollMotionPreset.RevealFade),
                        Triple("slideup", "ScrollMotionPreset.RevealSlideUp", ScrollMotionPreset.RevealSlideUp),
                        Triple("scalein", "ScrollMotionPreset.RevealScaleIn", ScrollMotionPreset.RevealScaleIn),
                        Triple("entry", "ScrollRangeSpec.Entry (view(block))", ScrollMotionPreset.RevealSlideUp),
                    )
                    for ((slug, title, preset) in scrollItems) {
                        surface(
                            id = "motion.scroll.item.$slug",
                            tone = SurfaceTone.Surface2.asSignal,
                            padding = Space.Md,
                            radius = Radii.Sm,
                            tag = "div",
                            modifier = StyleModifier.Empty.scrollReveal(
                                preset = preset,
                                timeline = ScrollTimelineSpec.View(axis = ScrollTimelineAxis.Block),
                                range = ScrollRangeSpec.Entry,
                            ),
                        ) {
                            column("motion.scroll.item.$slug.col", gap = Space.Xs) {
                                statusBadge("motion.scroll.item.$slug.badge", title.asSignal, tone = BadgeTone.Info.asSignal)
                                text(
                                    "motion.scroll.item.$slug.cap",
                                    "Pure-CSS animation-timeline: view(block) gated by @supports and prefers-reduced-motion.".asSignal,
                                    tone = TextTone.Secondary,
                                    emphasis = TextEmphasis.Caption,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
