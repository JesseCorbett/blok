package dev.blok.style

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.KeyedSignal
import dev.blok.chronicle.Signal
import dev.blok.chronicle.map
import kotlinx.serialization.Serializable

/**
 * Serializable snapshot of client/headless viewport and accessibility media characteristics
 * evaluated by [MediaSignals] and [MediaQuery].
 *
 * @property viewportWidthPx Simulated or observed viewport width in CSS pixels (`> 0`).
 * @property rootFontSizePx Document root `font-size` in CSS pixels used to compute `rem` width (`> 0`).
 * @property prefersReducedMotion Whether `prefers-reduced-motion: reduce` is active.
 * @property prefersColorScheme Preferred OS/browser color scheme ([ThemeMode.Dark] or [ThemeMode.Light]).
 * @property prefersContrastMore Whether `prefers-contrast: more` is active.
 * @property forcedColors Whether OS `forced-colors: active` mode is enabled.
 * @property pointer Primary pointing device accuracy ([PointerKind]).
 * @property canHover Whether the primary input mechanism supports hover (`hover: hover`).
 * @property orientation Current viewport aspect orientation ([ViewportOrientation]).
 * @property isPrint Whether print media (`print`) is active instead of `screen`.
 * @throws IllegalArgumentException if [viewportWidthPx] `<= 0` or [rootFontSizePx] is non-finite or `<= 0.0`.
 */
@Serializable
data class MediaEnvironment(
    val viewportWidthPx: Int = 1440,
    val rootFontSizePx: Double = 16.0,
    val prefersReducedMotion: Boolean = false,
    val prefersColorScheme: ThemeMode = ThemeMode.Dark,
    val prefersContrastMore: Boolean = false,
    val forcedColors: Boolean = false,
    val pointer: PointerKind = PointerKind.Fine,
    val canHover: Boolean = true,
    val orientation: ViewportOrientation = ViewportOrientation.Landscape,
    val isPrint: Boolean = false,
) {
    init {
        require(viewportWidthPx > 0) {
            "MediaEnvironment.viewportWidthPx must be > 0, got $viewportWidthPx"
        }
        require(rootFontSizePx.isFinite() && rootFontSizePx > 0.0) {
            "MediaEnvironment.rootFontSizePx must be finite and > 0, got $rootFontSizePx"
        }
    }

    /**
     * Effective viewport width in `rem` (`viewportWidthPx / rootFontSizePx`).
     */
    val viewportWidthRem: Double
        get() = viewportWidthPx.toDouble() / rootFontSizePx

    /**
     * Evaluates whether this [MediaEnvironment] satisfies [query] under [breakpoints].
     *
     * Follows the exact inclusive/exclusive semantics documented on [MediaQuery]:
     * - [MediaQuery.MinWidth]: `viewportWidthRem >= threshold` (inclusive)
     * - [MediaQuery.MaxWidth]: `viewportWidthRem < threshold` (exclusive)
     * - [MediaQuery.Between]: `[min, max)`
     * - [MediaQuery.MinRem]/[MediaQuery.MaxRem]/[MediaQuery.MinPx]/[MediaQuery.MaxPx]: inclusive `>=` / `<=`
     *
     * @param query [MediaQuery] expression to evaluate.
     * @param breakpoints [BreakpointSpec] thresholds resolving named [Breakpoint] tiers.
     * @return `true` if [query] matches this environment.
     */
    fun matches(
        query: MediaQuery,
        breakpoints: BreakpointSpec = BreakpointSpec(),
    ): Boolean = when (query) {
        is MediaQuery.MinWidth -> viewportWidthRem >= breakpoints.threshold(query.breakpoint).value
        is MediaQuery.MaxWidth -> viewportWidthRem < breakpoints.threshold(query.breakpoint).value
        is MediaQuery.Between ->
            viewportWidthRem >= breakpoints.threshold(query.min).value &&
                viewportWidthRem < breakpoints.threshold(query.max).value
        is MediaQuery.MinRem -> viewportWidthRem >= query.rem
        is MediaQuery.MaxRem -> viewportWidthRem <= query.rem
        is MediaQuery.MinPx -> viewportWidthPx >= query.px
        is MediaQuery.MaxPx -> viewportWidthPx <= query.px
        is MediaQuery.PrefersReducedMotion -> prefersReducedMotion == query.reduced
        is MediaQuery.PrefersColorScheme -> prefersColorScheme == query.mode
        is MediaQuery.PrefersContrast -> prefersContrastMore == query.more
        is MediaQuery.ForcedColors -> forcedColors == query.active
        is MediaQuery.Pointer -> pointer == query.kind
        is MediaQuery.HoverCapability -> canHover == query.canHover
        is MediaQuery.Orientation -> orientation == query.orientation
        MediaQuery.Print -> isPrint
        MediaQuery.Screen -> !isPrint
        is MediaQuery.And -> query.queries.all { matches(it, breakpoints) }
        is MediaQuery.Or -> query.queries.any { matches(it, breakpoints) }
        is MediaQuery.Not -> !matches(query.query, breakpoints)
    }

    /**
     * Returns the highest [Breakpoint] satisfied by [viewportWidthRem], or `null` if the viewport
     * is narrower than [BreakpointSpec.sm].
     *
     * @param breakpoints [BreakpointSpec] thresholds to evaluate against.
     * @return Active [Breakpoint], or `null` below `sm`.
     */
    fun activeBreakpoint(breakpoints: BreakpointSpec = BreakpointSpec()): Breakpoint? {
        val w = viewportWidthRem
        return when {
            w >= breakpoints.xxl.value -> Breakpoint.Xxl
            w >= breakpoints.xl.value -> Breakpoint.Xl
            w >= breakpoints.lg.value -> Breakpoint.Lg
            w >= breakpoints.md.value -> Breakpoint.Md
            w >= breakpoints.sm.value -> Breakpoint.Sm
            else -> null
        }
    }

    companion object {
        /** Standard desktop environment (`1440px`, fine pointer, hover capable, landscape). */
        val Desktop: MediaEnvironment = MediaEnvironment(
            viewportWidthPx = 1440,
            pointer = PointerKind.Fine,
            canHover = true,
            orientation = ViewportOrientation.Landscape,
        )

        /** Standard tablet environment (`834px`, coarse pointer, no hover, portrait). */
        val Tablet: MediaEnvironment = MediaEnvironment(
            viewportWidthPx = 834,
            pointer = PointerKind.Coarse,
            canHover = false,
            orientation = ViewportOrientation.Portrait,
        )

        /** Standard mobile environment (`390px`, coarse pointer, no hover, portrait). */
        val Mobile: MediaEnvironment = MediaEnvironment(
            viewportWidthPx = 390,
            pointer = PointerKind.Coarse,
            canHover = false,
            orientation = ViewportOrientation.Portrait,
        )

        /** Desktop environment with `prefers-reduced-motion: reduce` enabled. */
        val ReducedMotion: MediaEnvironment = Desktop.copy(prefersReducedMotion = true)
    }
}

/**
 * Reactive media-query and viewport environment signals backed by a [Chronicle.keyedSignal] so
 * live viewport/media changes trigger surgical DOM updates without creating MVCC [dev.blok.chronicle.RevisionEntry]
 * records in history.
 *
 * Exposed on `TopologyScope.media` and `BlokInstance.media`. In headless tests, call
 * [updateEnvironment] (or `BlokInstance.updateMediaEnvironment`) to simulate viewport and media
 * preference changes deterministically; in browser mounts, `SurgicalDomMount` binds live
 * `window.matchMedia` listeners via the `@BlokInternal` override hooks.
 *
 * @param chronicle Owning [Chronicle] hosting the backing keyed signals.
 * @property breakpoints [BreakpointSpec] used to evaluate named [Breakpoint] queries.
 * @param initial Initial [MediaEnvironment] snapshot (defaults to [MediaEnvironment.Desktop]).
 */
class MediaSignals(
    private val chronicle: Chronicle,
    @property:BlokInternal
    val breakpoints: BreakpointSpec = BreakpointSpec(),
    initial: MediaEnvironment = MediaEnvironment.Desktop,
) {
    private val envSignal: KeyedSignal<MediaEnvironment> =
        chronicle.keyedSignal(ENV_SIGNAL_ID, initial, label = "MediaEnvironment")

    private val watchedQueriesMap: MutableMap<String, MediaQuery> = linkedMapOf()
    private val queryOverrides: MutableMap<String, Boolean> = linkedMapOf()
    private val queryMatchSignals: MutableMap<String, KeyedSignal<Boolean>> = linkedMapOf()

    /** Reactive [MediaEnvironment] snapshot signal. */
    val environment: Signal<MediaEnvironment>
        get() = envSignal

    /** Reactive active [Breakpoint] (`null` when narrower than [BreakpointSpec.sm]). */
    @OptIn(BlokInternal::class)
    val breakpoint: Signal<Breakpoint?> = envSignal.map("media.breakpoint") {
        it.activeBreakpoint(breakpoints)
    }

    /** Reactive `prefers-reduced-motion: reduce` state. */
    val prefersReducedMotion: Signal<Boolean> = envSignal.map("media.prefersReducedMotion") {
        it.prefersReducedMotion
    }

    /** Reactive `prefers-color-scheme` preference ([ThemeMode]). */
    val prefersColorScheme: Signal<ThemeMode> = envSignal.map("media.prefersColorScheme") {
        it.prefersColorScheme
    }

    /** Reactive `prefers-contrast: more` state. */
    val prefersContrastMore: Signal<Boolean> = envSignal.map("media.prefersContrastMore") {
        it.prefersContrastMore
    }

    /** Reactive primary [PointerKind]. */
    val pointer: Signal<PointerKind> = envSignal.map("media.pointer") {
        it.pointer
    }

    /** Reactive primary hover capability (`hover: hover`). */
    val canHover: Signal<Boolean> = envSignal.map("media.canHover") {
        it.canHover
    }

    /** Reactive [ViewportOrientation]. */
    val orientation: Signal<ViewportOrientation> = envSignal.map("media.orientation") {
        it.orientation
    }

    /**
     * Returns a reactive [Signal] emitting `true` while [query] matches the active media state.
     *
     * Records [query] in the internal watched-query registry so browser mounts can attach a live
     * `window.matchMedia` listener via [watchedQueries] and [setQueryOverride], while falling back
     * to [MediaEnvironment.matches] headlessly or when no override is set.
     *
     * @param query [MediaQuery] to track reactively.
     * @return Reactive boolean [Signal] reflecting whether [query] currently matches.
     */
    @OptIn(BlokInternal::class)
    fun matches(query: MediaQuery): Signal<Boolean> {
        val css = query.toCss(breakpoints)
        watchedQueriesMap[css] = query
        return queryMatchSignals.getOrPut(css) {
            val initialMatch = queryOverrides[css] ?: envSignal.currentUntracked().matches(query, breakpoints)
            chronicle.keyedSignal("$QUERY_MATCH_PREFIX$css", initialMatch, label = "media.matches($css)")
        }
    }

    /**
     * Updates the simulated/observed [MediaEnvironment], clearing any live browser
     * `matchMedia` overrides so headless tests remain deterministic, and surgically patches
     * all dependent bindings without creating an MVCC history revision.
     *
     * @param environment New [MediaEnvironment] snapshot.
     */
    @OptIn(BlokInternal::class)
    fun updateEnvironment(environment: MediaEnvironment) {
        queryOverrides.clear()
        envSignal.updateValue(environment)
        for ((css, signal) in queryMatchSignals) {
            val query = watchedQueriesMap[css] ?: continue
            signal.updateValue(environment.matches(query, breakpoints))
        }
    }

    /**
     * Returns the set of compiled CSS media-query strings registered via [matches] so
     * `SurgicalDomMount` can attach `window.matchMedia` listeners in browser runtimes.
     */
    @BlokInternal
    fun watchedQueries(): Set<String> = watchedQueriesMap.keys.toSet()

    /**
     * Sets or clears a live browser `matchMedia` override for [queryCss], surgically notifying
     * any reactive bindings subscribed to [matches] for that query.
     *
     * @param queryCss Compiled CSS media query string matching an entry from [watchedQueries].
     * @param matched Browser `MediaQueryList.matches` value, or `null` to fall back to [environment].
     */
    @BlokInternal
    fun setQueryOverride(queryCss: String, matched: Boolean?) {
        if (matched == null) {
            queryOverrides.remove(queryCss)
        } else {
            queryOverrides[queryCss] = matched
        }
        val signal = queryMatchSignals[queryCss] ?: return
        val query = watchedQueriesMap[queryCss] ?: return
        val effective = matched ?: envSignal.currentUntracked().matches(query, breakpoints)
        signal.updateValue(effective)
    }

    /**
     * Clears all per-query browser overrides, restoring pure [MediaEnvironment.matches] evaluation.
     */
    @BlokInternal
    fun clearQueryOverrides() {
        if (queryOverrides.isEmpty()) return
        queryOverrides.clear()
        val env = envSignal.currentUntracked()
        for ((css, signal) in queryMatchSignals) {
            val query = watchedQueriesMap[css] ?: continue
            signal.updateValue(env.matches(query, breakpoints))
        }
    }

    companion object {
        private const val ENV_SIGNAL_ID = "__blok.media.env"
        private const val QUERY_MATCH_PREFIX = "__blok.media.match."

        /**
         * Creates a standalone [MediaSignals] instance backed by its own ephemeral [Chronicle],
         * suitable for detached [dev.blok.topology.TopologyScope] construction in tests or SSR helpers.
         *
         * @param breakpoints [BreakpointSpec] thresholds for breakpoint resolution.
         * @param initial Initial [MediaEnvironment] snapshot.
         * @return Detached [MediaSignals] instance.
         */
        fun detached(
            breakpoints: BreakpointSpec = BreakpointSpec(),
            initial: MediaEnvironment = MediaEnvironment.Desktop,
        ): MediaSignals = MediaSignals(Chronicle(), breakpoints, initial)
    }
}
