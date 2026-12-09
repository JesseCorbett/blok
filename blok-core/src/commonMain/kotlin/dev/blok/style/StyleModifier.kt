package dev.blok.style

import dev.blok.BlokInternal
import kotlinx.serialization.Serializable

/**
 * Constrained design-system spacing tokens backed by synthesized CSS custom properties.
 *
 * @property cssVar Internal CSS custom property reference emitted by renderers.
 */
@Serializable
enum class SpaceToken(
    @property:BlokInternal
    val cssVar: String,
) {
    /** Zero spacing (`0`). */
    None("0"),

    /** Extra-small spacing (`--blok-space-1`). */
    Xs("var(--blok-space-1)"),

    /** Small spacing (`--blok-space-2`). */
    Sm("var(--blok-space-2)"),

    /** Medium spacing (`--blok-space-3`). */
    Md("var(--blok-space-3)"),

    /** Large spacing (`--blok-space-4`). */
    Lg("var(--blok-space-4)"),

    /** Extra-large spacing (`--blok-space-5`). */
    Xl("var(--blok-space-5)"),

    /** Double-extra-large spacing (`--blok-space-6`). */
    Xxl("var(--blok-space-6)"),
}

/**
 * Constrained surface elevation tiers mapped to OKLCH-verified theme tokens.
 */
@Serializable
enum class SurfaceElevation {
    /** Base page canvas background tier. */
    Canvas,

    /** Primary raised container surface tier. */
    Surface1,

    /** Secondary nested surface tier. */
    Surface2,

    /** Highest floating overlay/dialog surface tier. */
    Elevated;

    /**
     * Serialized `data-blok-elev` attribute value emitted by the framework renderer.
     */
    @BlokInternal
    val attrValue: String
        get() = when (this) {
            Canvas -> "canvas"
            Surface1 -> "surface-1"
            Surface2 -> "surface-2"
            Elevated -> "elevated"
        }

    /**
     * Internal CSS custom property reference backing this elevation tier.
     */
    @BlokInternal
    val cssVar: String
        get() = when (this) {
            Canvas -> "var(--blok-canvas)"
            Surface1 -> "var(--blok-surface-1)"
            Surface2 -> "var(--blok-surface-2)"
            Elevated -> "var(--blok-elevated)"
        }
}

/**
 * Closed, token-governed layout and surface modifier for semantic containers and islands.
 * Exposes only design-token choices—never arbitrary CSS strings or raw pixel overrides.
 *
 * @property padding Optional inner spacing override from [SpaceToken].
 * @property gap Optional child spacing override from [SpaceToken].
 * @property elevation Optional surface elevation override from [SurfaceElevation].
 * @property colSpan Optional grid column span (`>= 1`).
 * @property density Optional minimum interactive target density override from [TargetDensity].
 * @property containerName Optional non-blank CSS container query name (`container-type: inline-size`).
 * @throws IllegalArgumentException if [colSpan] is `< 1` or [containerName] is blank.
 */
@Serializable
data class StyleModifier(
    val padding: SpaceToken? = null,
    val gap: SpaceToken? = null,
    val elevation: SurfaceElevation? = null,
    val colSpan: Int? = null,
    val density: TargetDensity? = null,
    val containerName: String? = null,
) {
    init {
        colSpan?.let { span ->
            require(span >= 1) { "StyleModifier.colSpan must be >= 1, got $span" }
        }
        containerName?.let { name ->
            require(name.isNotBlank()) { "StyleModifier.containerName must not be blank" }
        }
    }

    /**
     * Returns `true` when every modifier property is unset (`null`), allowing renderers to skip
     * emitting redundant attributes and inline custom properties.
     */
    @BlokInternal
    val isEmpty: Boolean
        get() = padding == null &&
            gap == null &&
            elevation == null &&
            colSpan == null &&
            density == null &&
            containerName == null

    /**
     * Returns a copy of this modifier with [padding] set to [token].
     *
     * @param token Design-system spacing token for container padding.
     * @return Updated [StyleModifier].
     */
    fun padding(token: SpaceToken): StyleModifier = copy(padding = token)

    /**
     * Returns a copy of this modifier with [gap] set to [token].
     *
     * @param token Design-system spacing token for spacing between child elements.
     * @return Updated [StyleModifier].
     */
    fun gap(token: SpaceToken): StyleModifier = copy(gap = token)

    /**
     * Returns a copy of this modifier with [elevation] set to [level].
     *
     * @param level Semantic surface elevation tier.
     * @return Updated [StyleModifier].
     */
    fun elevation(level: SurfaceElevation): StyleModifier = copy(elevation = level)

    /**
     * Returns a copy of this modifier with [colSpan] set to [span].
     *
     * @param span Positive number of grid columns to span (`>= 1`).
     * @return Updated [StyleModifier].
     * @throws IllegalArgumentException if [span] is `< 1`.
     */
    fun colSpan(span: Int): StyleModifier = copy(colSpan = span)

    /**
     * Returns a copy of this modifier with [density] set to [target].
     *
     * @param target Interactive hit-target density preset.
     * @return Updated [StyleModifier].
     */
    fun density(target: TargetDensity): StyleModifier = copy(density = target)

    /**
     * Returns a copy of this modifier declaring a named inline-size CSS container query host.
     *
     * @param name Non-blank CSS container name.
     * @return Updated [StyleModifier].
     * @throws IllegalArgumentException if [name] is blank.
     */
    fun container(name: String): StyleModifier = copy(containerName = name)

    /**
     * Composes two modifiers, preferring non-null properties from [other] over `this`.
     *
     * @param other Higher-precedence modifier layered on top of `this`.
     * @return Combined [StyleModifier].
     */
    infix fun then(other: StyleModifier): StyleModifier = StyleModifier(
        padding = other.padding ?: this.padding,
        gap = other.gap ?: this.gap,
        elevation = other.elevation ?: this.elevation,
        colSpan = other.colSpan ?: this.colSpan,
        density = other.density ?: this.density,
        containerName = other.containerName ?: this.containerName,
    )

    companion object {
        /**
         * Neutral identity [StyleModifier] with no overrides configured.
         */
        val Empty: StyleModifier = StyleModifier()
    }
}

/**
 * Projects token-governed fields from this [StyleModifier] onto the `data-blok-*` attribute map
 * and CSS logical inline-style map of a semantic element node.
 *
 * No-ops when [StyleModifier.isEmpty] is `true`.
 *
 * @param attrs Mutable static HTML attribute map receiving `data-blok-*` markers.
 * @param styles Mutable inline CSS declaration map receiving logical properties and CSS variables.
 */
@BlokInternal
fun StyleModifier.applyTo(
    attrs: MutableMap<String, String>,
    styles: MutableMap<String, String>,
) {
    if (isEmpty) return
    padding?.let { pad ->
        attrs["data-blok-pad"] = pad.name.lowercase()
        styles["--blok-pad"] = pad.cssVar
        styles["padding-block"] = pad.cssVar
        styles["padding-inline"] = pad.cssVar
    }
    gap?.let { g ->
        attrs["data-blok-gap"] = g.name.lowercase()
        styles["--blok-gap"] = g.cssVar
        styles["gap"] = g.cssVar
    }
    elevation?.let { elev ->
        attrs["data-blok-elev"] = elev.attrValue
    }
    colSpan?.let { span ->
        attrs["data-blok-col-span"] = span.toString()
        styles["--blok-col-span"] = span.toString()
        styles["grid-column"] = "span $span"
    }
    density?.let { dens ->
        attrs["data-blok-density"] = dens.name.lowercase()
        styles["--blok-target-min"] = "${dens.minTargetPx}px"
    }
    containerName?.let { name ->
        attrs["data-blok-container"] = name
        styles["container-type"] = "inline-size"
        styles["container-name"] = name
    }
}
