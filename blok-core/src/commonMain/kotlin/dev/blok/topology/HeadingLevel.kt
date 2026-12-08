@file:OptIn(BlokInternal::class)

package dev.blok.topology

import dev.blok.BlokInternal
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.style.ApcaContrastTier
import dev.blok.style.LengthToken
import dev.blok.style.Radii
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceContext
import dev.blok.style.SurfaceTone
import dev.blok.style.contextFor

/**
 * Phantom heading depth marker hierarchy representing HTML heading levels `<h1>` through `<h6>`.
 *
 * Used by [HeadingSectionScope], [NextHeading], and `:blok-primitives` `section(...)` overloads to
 * prove at compile time that nested document sections advance monotonically
 * (`H1 -> H2 -> H3 -> H4 -> H5 -> H6`, saturating at `H6`) without ever skipping a heading rank.
 */
sealed interface HeadingLevel {
    /** Numeric HTML heading rank in `1..6`. */
    val rank: Int
}

/** Top-level document heading marker (`<h1>`, rank `1`). */
data object H1 : HeadingLevel {
    override val rank: Int = 1
}

/** Primary section heading marker (`<h2>`, rank `2`). */
data object H2 : HeadingLevel {
    override val rank: Int = 2
}

/** Secondary subsection heading marker (`<h3>`, rank `3`). */
data object H3 : HeadingLevel {
    override val rank: Int = 3
}

/** Third-level section heading marker (`<h4>`, rank `4`). */
data object H4 : HeadingLevel {
    override val rank: Int = 4
}

/** Fourth-level section heading marker (`<h5>`, rank `5`). */
data object H5 : HeadingLevel {
    override val rank: Int = 5
}

/** Deepest HTML heading marker (`<h6>`, rank `6`); further nesting saturates at [H6]. */
data object H6 : HeadingLevel {
    override val rank: Int = 6
}

/**
 * Returns the immediate valid child [HeadingLevel] successor (`H1 -> H2`, `H2 -> H3`,
 * `H3 -> H4`, `H4 -> H5`, `H5 -> H6`, saturating at `H6 -> H6`).
 *
 * @return Next [HeadingLevel] marker in the heading hierarchy.
 */
fun HeadingLevel.next(): HeadingLevel = when (this) {
    H1 -> H2
    H2 -> H3
    H3 -> H4
    H4 -> H5
    H5 -> H6
    H6 -> H6
}

/**
 * Compile-time type witness proving that a section at [Current] advances directly to [Next]
 * (`H1 -> H2`, `H2 -> H3`, `H3 -> H4`, `H4 -> H5`, `H5 -> H6`, and `H6 -> H6`).
 *
 * Generic builders parameterized by a phantom heading level `H : HeadingLevel` can accept a
 * `NextHeading<H, Next>` witness to nest sections while preserving compile-time heading proofs.
 *
 * @param Current Heading level of the enclosing section.
 * @param Next Heading level emitted for an immediately nested child section.
 */
sealed interface NextHeading<Current : HeadingLevel, Next : HeadingLevel> {
    /** Current enclosing [HeadingLevel] marker. */
    val current: Current

    /** Next valid child [HeadingLevel] marker. */
    val next: Next

    /** Compile-time progression witness advancing [H1] to [H2]. */
    data object FromH1 : NextHeading<H1, H2> {
        override val current: H1 = H1
        override val next: H2 = H2
    }

    /** Compile-time progression witness advancing [H2] to [H3]. */
    data object FromH2 : NextHeading<H2, H3> {
        override val current: H2 = H2
        override val next: H3 = H3
    }

    /** Compile-time progression witness advancing [H3] to [H4]. */
    data object FromH3 : NextHeading<H3, H4> {
        override val current: H3 = H3
        override val next: H4 = H4
    }

    /** Compile-time progression witness advancing [H4] to [H5]. */
    data object FromH4 : NextHeading<H4, H5> {
        override val current: H4 = H4
        override val next: H5 = H5
    }

    /** Compile-time progression witness advancing [H5] to [H6]. */
    data object FromH5 : NextHeading<H5, H6> {
        override val current: H5 = H5
        override val next: H6 = H6
    }

    /** Compile-time progression witness saturating [H6] at [H6]. */
    data object FromH6 : NextHeading<H6, H6> {
        override val current: H6 = H6
        override val next: H6 = H6
    }
}

/**
 * Phantom-typed [TopologyScope] tracking the active section heading depth [H] at compile time.
 *
 * Because `HeadingSectionScope<H>` extends [TopologyScope], every existing `:blok-primitives` and
 * `:blok-components` extension function works directly inside a `section(...)` block. Each concrete
 * level scope ([AtH1] through [AtH6]) exposes member `section(...)` overloads that beat the root
 * `TopologyScope.section(...)` extension in Kotlin overload resolution and advance heading levels
 * monotonically (`H1 -> H2 -> H3 -> H4 -> H5 -> H6`, saturating at `H6`) with zero ambiguity.
 *
 * @param H Phantom [HeadingLevel] of the enclosing section heading (`<h1>` through `<h6>`).
 * @property headingLevel Runtime marker matching phantom type parameter [H].
 */
@BlokTopologyDsl
sealed class HeadingSectionScope<H : HeadingLevel> @BlokInternal constructor(
    val headingLevel: H,
    parent: TopologyScope,
    scopeId: String = "${parent.id}.h${headingLevel.rank}",
    initialSurfaceContext: SurfaceContext = parent.surfaceContext,
) : TopologyScope(
    id = scopeId,
    theme = parent.theme,
    contract = parent.contract,
    projectionId = parent.projectionId,
    title = parent.title,
    themeMode = parent.themeMode,
    initialSurfaceContext = initialSurfaceContext,
    guardFactory = parent.activeGuardFactory(),
    sharedBoundHandles = linkedMapOf(),
    sharedMountedContractScopes = mutableListOf(),
) {
    /**
     * Returns an immutable snapshot of the child [SemanticNode]s accumulated in this section scope.
     *
     * @return Immutable list of child [SemanticNode]s in declaration order.
     */
    @BlokInternal
    fun buildSectionChildren(): List<SemanticNode> = scopeNodes.toList()

    /**
     * Generic phantom-typed nested `section` advancing from [H] to [Next] using an explicit
     * [NextHeading] compile-time witness.
     *
     * @param Next Immediately nested child section [HeadingLevel].
     * @param id Stable node identifier for the `<section>` element.
     * @param title Reactive heading text signal rendered inside `<hN>`.
     * @param next Compile-time [NextHeading] witness mapping [H] to [Next].
     * @param tone Optional [SurfaceTone] establishing a surface panel context for this section.
     * @param padding Logical block and inline padding inside the section.
     * @param modifier Token-governed [StyleModifier] overrides applied to the `<section>`.
     * @param content Child projection lambda executing inside `HeadingSectionScope<Next>`.
     */
    fun <Next : HeadingLevel> section(
        id: String,
        title: Signal<String>,
        next: NextHeading<H, Next>,
        tone: SurfaceTone? = null,
        padding: LengthToken = Space.Md,
        modifier: StyleModifier = StyleModifier.Empty,
        content: HeadingSectionScope<Next>.() -> Unit,
    ) = emitHeadingSection(
        id = id,
        headingLevel = next.next,
        title = title,
        tone = tone,
        padding = padding,
        modifier = modifier,
        content = content,
    )

    /**
     * Convenience generic nested `section` overload accepting a static [String] heading and an
     * explicit [NextHeading] witness.
     *
     * @param Next Immediately nested child section [HeadingLevel].
     * @param id Stable node identifier for the `<section>` element.
     * @param title Non-blank static heading text rendered inside `<hN>`.
     * @param next Compile-time [NextHeading] witness mapping [H] to [Next].
     * @param tone Optional [SurfaceTone] establishing a surface panel context for this section.
     * @param padding Logical block and inline padding inside the section.
     * @param modifier Token-governed [StyleModifier] overrides applied to the `<section>`.
     * @param content Child projection lambda executing inside `HeadingSectionScope<Next>`.
     * @throws IllegalArgumentException if [title] is blank.
     */
    fun <Next : HeadingLevel> section(
        id: String,
        title: String,
        next: NextHeading<H, Next>,
        tone: SurfaceTone? = null,
        padding: LengthToken = Space.Md,
        modifier: StyleModifier = StyleModifier.Empty,
        content: HeadingSectionScope<Next>.() -> Unit,
    ) {
        require(title.isNotBlank()) { "section '$id' title must not be blank" }
        section(id, constSignal(title), next, tone, padding, modifier, content)
    }

    /**
     * Phantom-typed section scope at [H1] (`<h1>`), whose nested `section(...)` calls advance to [AtH2] (`<h2>`).
     */
    class AtH1 @BlokInternal constructor(
        parent: TopologyScope,
        scopeId: String = "${parent.id}.h1",
        initialSurfaceContext: SurfaceContext = parent.surfaceContext,
    ) : HeadingSectionScope<H1>(H1, parent, scopeId, initialSurfaceContext) {
        /**
         * Emits a nested `<section aria-labelledby="$id.heading">` with an automatic `<h2>` heading
         * and opens an [AtH2] child scope.
         */
        fun section(
            id: String,
            title: Signal<String>,
            tone: SurfaceTone? = null,
            padding: LengthToken = Space.Md,
            modifier: StyleModifier = StyleModifier.Empty,
            content: AtH2.() -> Unit,
        ) = emitAtH2Section(id, title, tone, padding, modifier, content)

        /**
         * Emits a nested `<section aria-labelledby="$id.heading">` with a static `<h2>` heading
         * and opens an [AtH2] child scope.
         *
         * @throws IllegalArgumentException if [title] is blank.
         */
        fun section(
            id: String,
            title: String,
            tone: SurfaceTone? = null,
            padding: LengthToken = Space.Md,
            modifier: StyleModifier = StyleModifier.Empty,
            content: AtH2.() -> Unit,
        ) {
            require(title.isNotBlank()) { "section '$id' title must not be blank" }
            emitAtH2Section(id, constSignal(title), tone, padding, modifier, content)
        }
    }

    /**
     * Phantom-typed section scope at [H2] (`<h2>`), whose nested `section(...)` calls advance to [AtH3] (`<h3>`).
     */
    class AtH2 @BlokInternal constructor(
        parent: TopologyScope,
        scopeId: String = "${parent.id}.h2",
        initialSurfaceContext: SurfaceContext = parent.surfaceContext,
    ) : HeadingSectionScope<H2>(H2, parent, scopeId, initialSurfaceContext) {
        /**
         * Emits a nested `<section aria-labelledby="$id.heading">` with an automatic `<h3>` heading
         * and opens an [AtH3] child scope.
         */
        fun section(
            id: String,
            title: Signal<String>,
            tone: SurfaceTone? = null,
            padding: LengthToken = Space.Md,
            modifier: StyleModifier = StyleModifier.Empty,
            content: AtH3.() -> Unit,
        ) = emitTypedSection(id, H3, title, tone, padding, modifier, ::AtH3, content)

        /**
         * Emits a nested `<section aria-labelledby="$id.heading">` with a static `<h3>` heading
         * and opens an [AtH3] child scope.
         *
         * @throws IllegalArgumentException if [title] is blank.
         */
        fun section(
            id: String,
            title: String,
            tone: SurfaceTone? = null,
            padding: LengthToken = Space.Md,
            modifier: StyleModifier = StyleModifier.Empty,
            content: AtH3.() -> Unit,
        ) {
            require(title.isNotBlank()) { "section '$id' title must not be blank" }
            emitTypedSection(id, H3, constSignal(title), tone, padding, modifier, ::AtH3, content)
        }
    }

    /**
     * Phantom-typed section scope at [H3] (`<h3>`), whose nested `section(...)` calls advance to [AtH4] (`<h4>`).
     */
    class AtH3 @BlokInternal constructor(
        parent: TopologyScope,
        scopeId: String = "${parent.id}.h3",
        initialSurfaceContext: SurfaceContext = parent.surfaceContext,
    ) : HeadingSectionScope<H3>(H3, parent, scopeId, initialSurfaceContext) {
        /**
         * Emits a nested `<section aria-labelledby="$id.heading">` with an automatic `<h4>` heading
         * and opens an [AtH4] child scope.
         */
        fun section(
            id: String,
            title: Signal<String>,
            tone: SurfaceTone? = null,
            padding: LengthToken = Space.Md,
            modifier: StyleModifier = StyleModifier.Empty,
            content: AtH4.() -> Unit,
        ) = emitTypedSection(id, H4, title, tone, padding, modifier, ::AtH4, content)

        /**
         * Emits a nested `<section aria-labelledby="$id.heading">` with a static `<h4>` heading
         * and opens an [AtH4] child scope.
         *
         * @throws IllegalArgumentException if [title] is blank.
         */
        fun section(
            id: String,
            title: String,
            tone: SurfaceTone? = null,
            padding: LengthToken = Space.Md,
            modifier: StyleModifier = StyleModifier.Empty,
            content: AtH4.() -> Unit,
        ) {
            require(title.isNotBlank()) { "section '$id' title must not be blank" }
            emitTypedSection(id, H4, constSignal(title), tone, padding, modifier, ::AtH4, content)
        }
    }

    /**
     * Phantom-typed section scope at [H4] (`<h4>`), whose nested `section(...)` calls advance to [AtH5] (`<h5>`).
     */
    class AtH4 @BlokInternal constructor(
        parent: TopologyScope,
        scopeId: String = "${parent.id}.h4",
        initialSurfaceContext: SurfaceContext = parent.surfaceContext,
    ) : HeadingSectionScope<H4>(H4, parent, scopeId, initialSurfaceContext) {
        /**
         * Emits a nested `<section aria-labelledby="$id.heading">` with an automatic `<h5>` heading
         * and opens an [AtH5] child scope.
         */
        fun section(
            id: String,
            title: Signal<String>,
            tone: SurfaceTone? = null,
            padding: LengthToken = Space.Md,
            modifier: StyleModifier = StyleModifier.Empty,
            content: AtH5.() -> Unit,
        ) = emitTypedSection(id, H5, title, tone, padding, modifier, ::AtH5, content)

        /**
         * Emits a nested `<section aria-labelledby="$id.heading">` with a static `<h5>` heading
         * and opens an [AtH5] child scope.
         *
         * @throws IllegalArgumentException if [title] is blank.
         */
        fun section(
            id: String,
            title: String,
            tone: SurfaceTone? = null,
            padding: LengthToken = Space.Md,
            modifier: StyleModifier = StyleModifier.Empty,
            content: AtH5.() -> Unit,
        ) {
            require(title.isNotBlank()) { "section '$id' title must not be blank" }
            emitTypedSection(id, H5, constSignal(title), tone, padding, modifier, ::AtH5, content)
        }
    }

    /**
     * Phantom-typed section scope at [H5] (`<h5>`), whose nested `section(...)` calls advance to [AtH6] (`<h6>`).
     */
    class AtH5 @BlokInternal constructor(
        parent: TopologyScope,
        scopeId: String = "${parent.id}.h5",
        initialSurfaceContext: SurfaceContext = parent.surfaceContext,
    ) : HeadingSectionScope<H5>(H5, parent, scopeId, initialSurfaceContext) {
        /**
         * Emits a nested `<section aria-labelledby="$id.heading">` with an automatic `<h6>` heading
         * and opens an [AtH6] child scope.
         */
        fun section(
            id: String,
            title: Signal<String>,
            tone: SurfaceTone? = null,
            padding: LengthToken = Space.Md,
            modifier: StyleModifier = StyleModifier.Empty,
            content: AtH6.() -> Unit,
        ) = emitTypedSection(id, H6, title, tone, padding, modifier, ::AtH6, content)

        /**
         * Emits a nested `<section aria-labelledby="$id.heading">` with a static `<h6>` heading
         * and opens an [AtH6] child scope.
         *
         * @throws IllegalArgumentException if [title] is blank.
         */
        fun section(
            id: String,
            title: String,
            tone: SurfaceTone? = null,
            padding: LengthToken = Space.Md,
            modifier: StyleModifier = StyleModifier.Empty,
            content: AtH6.() -> Unit,
        ) {
            require(title.isNotBlank()) { "section '$id' title must not be blank" }
            emitTypedSection(id, H6, constSignal(title), tone, padding, modifier, ::AtH6, content)
        }
    }

    /**
     * Phantom-typed section scope at [H6] (`<h6>`), whose nested `section(...)` calls saturate at [AtH6] (`<h6>`).
     */
    class AtH6 @BlokInternal constructor(
        parent: TopologyScope,
        scopeId: String = "${parent.id}.h6",
        initialSurfaceContext: SurfaceContext = parent.surfaceContext,
    ) : HeadingSectionScope<H6>(H6, parent, scopeId, initialSurfaceContext) {
        /**
         * Emits a nested `<section aria-labelledby="$id.heading">` saturating at `<h6>`
         * and opens an [AtH6] child scope.
         */
        fun section(
            id: String,
            title: Signal<String>,
            tone: SurfaceTone? = null,
            padding: LengthToken = Space.Md,
            modifier: StyleModifier = StyleModifier.Empty,
            content: AtH6.() -> Unit,
        ) = emitTypedSection(id, H6, title, tone, padding, modifier, ::AtH6, content)

        /**
         * Emits a nested `<section aria-labelledby="$id.heading">` saturating at static `<h6>`
         * and opens an [AtH6] child scope.
         *
         * @throws IllegalArgumentException if [title] is blank.
         */
        fun section(
            id: String,
            title: String,
            tone: SurfaceTone? = null,
            padding: LengthToken = Space.Md,
            modifier: StyleModifier = StyleModifier.Empty,
            content: AtH6.() -> Unit,
        ) {
            require(title.isNotBlank()) { "section '$id' title must not be blank" }
            emitTypedSection(id, H6, constSignal(title), tone, padding, modifier, ::AtH6, content)
        }
    }
}

/**
 * Emits a root-level `<section aria-labelledby="$id.heading">` with an automatic `<h2>` heading
 * and opens a [HeadingSectionScope.AtH2] scope whose nested `section(...)` calls advance
 * `H2 -> H3 -> H4 -> H5 -> H6` automatically.
 *
 * @param id Stable node identifier for the `<section>` element.
 * @param title Reactive heading text signal rendered inside `<h2>`.
 * @param tone Optional [SurfaceTone] establishing a surface panel context for this section.
 * @param padding Logical block and inline padding inside the section.
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<section>`.
 * @param content Child projection lambda executing inside [HeadingSectionScope.AtH2].
 */
@BlokInternal
fun TopologyScope.emitAtH2Section(
    id: String,
    title: Signal<String>,
    tone: SurfaceTone? = null,
    padding: LengthToken = Space.Md,
    modifier: StyleModifier = StyleModifier.Empty,
    content: HeadingSectionScope.AtH2.() -> Unit,
) = emitTypedSection(
    id = id,
    headingLevel = H2,
    title = title,
    tone = tone,
    padding = padding,
    modifier = modifier,
    scopeFactory = { parent, sid, surface -> HeadingSectionScope.AtH2(parent, sid, surface) },
    content = content,
)

/**
 * Internal shared engine emitting a semantic `<section aria-labelledby="$id.heading">` landmark
 * paired with an automatic `<hN id="$id.heading">` heading at [headingLevel] and a child
 * [HeadingSectionScope] typed to [H].
 *
 * @param H Phantom [HeadingLevel] for this section's emitted heading and inner [HeadingSectionScope].
 * @param id Stable node identifier for the `<section>` element.
 * @param headingLevel Concrete [HeadingLevel] marker (`H1`..`H6`) matching [H].
 * @param title Reactive heading text signal rendered inside `<hN>`.
 * @param tone Optional [SurfaceTone] establishing a surface panel context for the section.
 * @param padding Logical block and inline padding inside the section.
 * @param modifier Token-governed [StyleModifier] applied to the `<section>` element.
 * @param content Child projection lambda executing inside `HeadingSectionScope<H>`.
 */
@BlokInternal
@Suppress("UNCHECKED_CAST")
fun <H : HeadingLevel> TopologyScope.emitHeadingSection(
    id: String,
    headingLevel: H,
    title: Signal<String>,
    tone: SurfaceTone? = null,
    padding: LengthToken = Space.Md,
    modifier: StyleModifier = StyleModifier.Empty,
    content: HeadingSectionScope<H>.() -> Unit,
) {
    val factory: (TopologyScope, String, SurfaceContext) -> HeadingSectionScope<H> = { parent, sid, surface ->
        when (headingLevel) {
            H1 -> HeadingSectionScope.AtH1(parent, sid, surface)
            H2 -> HeadingSectionScope.AtH2(parent, sid, surface)
            H3 -> HeadingSectionScope.AtH3(parent, sid, surface)
            H4 -> HeadingSectionScope.AtH4(parent, sid, surface)
            H5 -> HeadingSectionScope.AtH5(parent, sid, surface)
            H6 -> HeadingSectionScope.AtH6(parent, sid, surface)
        } as HeadingSectionScope<H>
    }
    emitTypedSection(id, headingLevel, title, tone, padding, modifier, factory, content)
}

private fun <H : HeadingLevel, S : HeadingSectionScope<H>> TopologyScope.emitTypedSection(
    id: String,
    headingLevel: H,
    title: Signal<String>,
    tone: SurfaceTone?,
    padding: LengthToken,
    modifier: StyleModifier,
    scopeFactory: (TopologyScope, String, SurfaceContext) -> S,
    content: S.() -> Unit,
) {
    val headingId = "$id.heading"
    val rank = headingLevel.rank.coerceIn(1, 6)
    val childSurface = if (tone != null) {
        theme.contextFor(tone, surfaceContext.layer, themeMode.currentUntracked())
    } else {
        surfaceContext
    }

    val attrs = linkedMapOf(
        "aria-labelledby" to headingId,
    )
    val styles = linkedMapOf(
        "display" to "flex",
        "flex-direction" to "column",
        "gap" to Space.Md.cssValue,
        "padding-block" to padding.cssValue,
        "padding-inline" to padding.cssValue,
        "min-inline-size" to "0",
    )
    if (tone != null) {
        applySectionSurfaceTokens(tone, attrs, styles)
    }
    applySectionStyleModifier(modifier, attrs, styles)

    val headingTier = if (rank <= 2) {
        ApcaContrastTier.LargeHeading
    } else {
        ApcaContrastTier.UiControlOrHeading
    }
    val headingNode = PrimitiveElementNode(
        id = NodeId(headingId),
        tag = "h$rank",
        classes = listOf("blok-h$rank"),
        staticAttrs = mapOf("id" to headingId),
        inlineStyles = mapOf(
            "color" to "var(--blok-surface-fg, var(--blok-ink-primary))",
        ),
        text = title,
        surfaceContext = childSurface,
        contrastTier = headingTier,
    )

    val sectionScope = scopeFactory(this, id, childSurface)
    sectionScope.content()
    for ((handleId, nodeIds) in sectionScope.boundHandlesSnapshot()) {
        for (nodeId in nodeIds) {
            recordBoundHandle(handleId, nodeId)
        }
    }
    for (mounted in sectionScope.mountedContractScopesSnapshot()) {
        recordMountedContractScope(mounted)
    }

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "section",
            classes = listOf("blok-section"),
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = childSurface,
            modifier = modifier,
            children = listOf(headingNode) + sectionScope.buildSectionChildren(),
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
}

private fun applySectionSurfaceTokens(
    tone: SurfaceTone,
    attrs: MutableMap<String, String>,
    styles: MutableMap<String, String>,
) {
    val (bgVar, fgVar, accentVar) = when (tone) {
        SurfaceTone.Canvas -> Triple("var(--blok-canvas)", "var(--blok-ink-primary)", "var(--blok-focus-ring)")
        SurfaceTone.Surface1 -> Triple("var(--blok-surface-1)", "var(--blok-ink-primary)", "var(--blok-focus-ring)")
        SurfaceTone.Surface2 -> Triple("var(--blok-surface-2)", "var(--blok-ink-primary)", "var(--blok-focus-ring)")
        SurfaceTone.Elevated -> Triple("var(--blok-elevated)", "var(--blok-ink-primary)", "var(--blok-focus-ring)")
        SurfaceTone.BrandSolid -> Triple(
            "var(--blok-brand-solid-surface)",
            "var(--blok-brand-solid-ink)",
            "var(--blok-focus-ring)",
        )
        SurfaceTone.Neutral,
        SurfaceTone.Accent,
        SurfaceTone.Info,
        SurfaceTone.Success,
        SurfaceTone.Warning,
        SurfaceTone.Danger,
        SurfaceTone.Cortex -> {
            val key = tone.name.lowercase()
            Triple(
                "var(--blok-tone-$key-surface)",
                "var(--blok-tone-$key-ink)",
                "var(--blok-tone-$key-border)",
            )
        }
    }
    val borderVar = when (tone) {
        SurfaceTone.Canvas,
        SurfaceTone.Surface1,
        SurfaceTone.Surface2,
        SurfaceTone.Elevated -> "var(--blok-border-subtle)"
        SurfaceTone.BrandSolid -> "var(--blok-brand-solid-surface)"
        SurfaceTone.Neutral,
        SurfaceTone.Accent,
        SurfaceTone.Info,
        SurfaceTone.Success,
        SurfaceTone.Warning,
        SurfaceTone.Danger,
        SurfaceTone.Cortex -> "var(--blok-tone-${tone.name.lowercase()}-border)"
    }
    attrs["data-blok-surface"] = tone.name.lowercase()
    styles["background"] = bgVar
    styles["color"] = fgVar
    styles["--blok-surface-bg"] = bgVar
    styles["--blok-surface-fg"] = fgVar
    styles["--blok-surface-accent"] = accentVar
    styles["border"] = "var(--blok-border-width, 1px) solid $borderVar"
    styles["border-radius"] = Radii.Md.cssValue
}

private fun applySectionStyleModifier(
    modifier: StyleModifier,
    attrs: MutableMap<String, String>,
    styles: MutableMap<String, String>,
) {
    if (modifier.isEmpty) return
    modifier.padding?.let { pad ->
        attrs["data-blok-pad"] = pad.name.lowercase()
        styles["--blok-pad"] = pad.cssVar
        styles["padding-block"] = pad.cssVar
        styles["padding-inline"] = pad.cssVar
    }
    modifier.gap?.let { gap ->
        attrs["data-blok-gap"] = gap.name.lowercase()
        styles["--blok-gap"] = gap.cssVar
        styles["gap"] = gap.cssVar
    }
    modifier.elevation?.let { elev ->
        attrs["data-blok-elev"] = elev.attrValue
    }
    modifier.colSpan?.let { span ->
        attrs["data-blok-col-span"] = span.toString()
        styles["--blok-col-span"] = span.toString()
        styles["grid-column"] = "span $span"
    }
    modifier.density?.let { density ->
        attrs["data-blok-density"] = density.name.lowercase()
        styles["--blok-target-min"] = "${density.minTargetPx}px"
    }
    modifier.containerName?.let { name ->
        attrs["data-blok-container"] = name
        styles["container-type"] = "inline-size"
        styles["container-name"] = name
    }
}
