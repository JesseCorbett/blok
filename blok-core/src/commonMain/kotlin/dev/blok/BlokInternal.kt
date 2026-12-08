package dev.blok

/**
 * Marks declarations that are internal to the Blok framework implementation.
 *
 * These APIs exist to support cross-module framework plumbing (between `:blok-core`,
 * `:blok-primitives`, `:blok-kotlinx-html`, `:blok-markup`, and `:blok-runtime`),
 * low-level Semantic IR construction, or platform DOM/interop seams. They are **not**
 * part of the stable application API surface and may change or be removed without notice.
 *
 * Application code should build features using the public handle-first APIs in
 * `BlokStore`, `BlokContract`, `BlokDefinition`, `:blok-primitives`, `:blok-components`,
 * and `:blok-runtime`.
 */
@RequiresOptIn(
    level = RequiresOptIn.Level.ERROR,
    message = "This is an internal Blok framework API and may change or be removed without notice.",
)
@Retention(AnnotationRetention.BINARY)
@Target(
    AnnotationTarget.CLASS,
    AnnotationTarget.FUNCTION,
    AnnotationTarget.PROPERTY,
    AnnotationTarget.CONSTRUCTOR,
    AnnotationTarget.TYPEALIAS,
)
annotation class BlokInternal
