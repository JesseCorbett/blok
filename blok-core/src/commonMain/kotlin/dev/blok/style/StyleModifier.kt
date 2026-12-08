package dev.blok.style

import kotlinx.serialization.Serializable

/**
 * Constrained design-system spacing tokens backed by synthesized CSS custom properties.
 */
@Serializable
enum class SpaceToken(val cssVar: String) {
    None("0"),
    Xs("var(--blok-space-1)"),
    Sm("var(--blok-space-2)"),
    Md("var(--blok-space-3)"),
    Lg("var(--blok-space-4)"),
    Xl("var(--blok-space-5)"),
    Xxl("var(--blok-space-6)"),
}

/**
 * Constrained surface elevation tiers mapped to OKLCH-verified theme tokens.
 */
@Serializable
enum class SurfaceElevation {
    Canvas,
    Surface1,
    Surface2,
    Elevated;

    val attrValue: String
        get() = when (this) {
            Canvas -> "canvas"
            Surface1 -> "surface-1"
            Surface2 -> "surface-2"
            Elevated -> "elevated"
        }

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

    val isEmpty: Boolean
        get() = padding == null &&
            gap == null &&
            elevation == null &&
            colSpan == null &&
            density == null &&
            containerName == null

    fun padding(token: SpaceToken): StyleModifier = copy(padding = token)

    fun gap(token: SpaceToken): StyleModifier = copy(gap = token)

    fun elevation(level: SurfaceElevation): StyleModifier = copy(elevation = level)

    fun colSpan(span: Int): StyleModifier = copy(colSpan = span)

    fun density(target: TargetDensity): StyleModifier = copy(density = target)

    fun container(name: String): StyleModifier = copy(containerName = name)

    /**
     * Composes two modifiers, preferring non-null properties from [other] over `this`.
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
        val Empty: StyleModifier = StyleModifier()
    }
}
