package dev.blok.routing

import dev.blok.BlokInternal
import dev.blok.chronicle.Cell
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.Computed
import dev.blok.chronicle.Signal
import dev.blok.chronicle.WriteScope
import kotlinx.serialization.builtins.serializer

/**
 * Bidirectional codec mapping typed application route objects [R] to URL path strings.
 *
 * Implementations should ensure round-trip consistency (`decodePath(encodePath(r)) == r`)
 * and gracefully map unknown paths to a fallback route.
 *
 * @param R Typed application route model (typically a sealed class or enum).
 */
interface RouteCodec<R : Any> {
    /**
     * Encodes a typed [route] into its canonical URL path string (for example, `"/workstreams/42"`).
     *
     * @param route Typed route to encode.
     * @return Canonical path string suitable for browser history and SSR routing.
     */
    fun encodePath(route: R): String

    /**
     * Decodes a URL [path] string into a typed route [R].
     *
     * @param path Raw URL pathname received from SSR or the browser History API.
     * @return Decoded route object, or a safe default/not-found route if [path] is unrecognized.
     */
    fun decodePath(path: String): R
}

/**
 * Chronicle-native typed router storing the active route in a transactional MVCC [Cell].
 *
 * Route transitions mutate [routeCell] inside [Chronicle.transact] via [navigate], so registered
 * [dev.blok.chronicle.DomainInvariant]s atomically enforce route guards and simulated guards via
 * [Chronicle.dryRun] auto-disable blocked navigation triggers.
 *
 * @param R Typed application route model.
 * @param chronicle Backing [Chronicle] that owns [routeCell] and [currentPath].
 * @param initialRoute Starting route value stored in [routeCell].
 * @property codec Bidirectional [RouteCodec] used to convert between [R] and URL path strings.
 * @param cellId Identifier for [routeCell] inside [chronicle] (defaults to `"router.route"`).
 */
class BlokRouter<R : Any>(
    private val chronicle: Chronicle,
    initialRoute: R,
    val codec: RouteCodec<R>,
    cellId: String = "router.route",
) {
    /**
     * Transactional MVCC [Cell] holding the currently active route [R].
     */
    val routeCell: Cell<R> = chronicle.cell(
        id = cellId,
        initial = initialRoute,
        label = "Route",
        formatter = { codec.encodePath(it) },
        encoder = { chronicle.json.encodeToString(String.serializer(), codec.encodePath(it)) },
        decoder = { raw ->
            val path = runCatching {
                chronicle.json.decodeFromString(String.serializer(), raw)
            }.getOrDefault(raw)
            codec.decodePath(path)
        },
    )

    /**
     * Read-only [Signal] view of [routeCell] for reactive UI bindings and derived computations.
     */
    val route: Signal<R> get() = routeCell

    /**
     * Memoized [Computed] signal projecting the active [routeCell] through [RouteCodec.encodePath].
     */
    val currentPath: Computed<String> = chronicle.computed(
        id = "$cellId.path",
        label = "Current Path",
        formatter = { it },
    ) {
        codec.encodePath(routeCell.value)
    }

    /**
     * Updates the active route inside an atomic [WriteScope] transaction or dry-run.
     *
     * @param target Destination route to assign to [routeCell].
     */
    fun WriteScope.navigate(target: R) {
        routeCell.set(target)
    }

    /**
     * Bridges bidirectional browser history synchronization without requiring `org.w3c.dom`
     * dependencies in `commonMain`.
     *
     * On invocation, reads the initial browser path via [readPath] and dispatches a route intent
     * if it differs from [currentPath]. Subscribes to [currentPath] changes to call [pushPath]
     * for in-app navigations, and listens to [onPopState] to dispatch intents on browser back/forward
     * without creating feedback loops.
     *
     * @param readPath Callback returning the current browser URL path (e.g. `window.location.pathname`).
     * @param pushPath Callback pushing a new path onto browser history (e.g. `window.history.pushState`).
     * @param onPopState Registration hook that invokes its listener with the new path on browser `popstate` events.
     * @param dispatchRouteIntent Callback dispatching a decoded route [R] as an application intent.
     * @return Disposal callback that unsubscribes the Chronicle binding and ignores subsequent `popstate` events.
     */
    @OptIn(BlokInternal::class)
    fun bindBrowserHistory(
        readPath: () -> String,
        pushPath: (String) -> Unit,
        onPopState: ((String) -> Unit) -> Unit,
        dispatchRouteIntent: (R) -> Unit,
    ): () -> Unit {
        var active = true
        var isSyncingFromBrowser = false

        val initialBrowserPath = readPath()
        val initialStorePath = chronicle.readNow { currentPath.value }
        if (initialBrowserPath.isNotBlank() && initialBrowserPath != initialStorePath) {
            val decoded = codec.decodePath(initialBrowserPath)
            isSyncingFromBrowser = true
            try {
                dispatchRouteIntent(decoded)
            } finally {
                isSyncingFromBrowser = false
            }
        }

        var initialized = false
        var lastSyncedPath = chronicle.readNow { currentPath.value }

        val bindingHandle = chronicle.subscribeBinding("router.history.${routeCell.id.value}") {
            val path = currentPath.value
            if (!initialized) {
                initialized = true
                lastSyncedPath = path
                return@subscribeBinding
            }
            if (path != lastSyncedPath) {
                lastSyncedPath = path
                if (!isSyncingFromBrowser) {
                    pushPath(path)
                }
            }
        }

        onPopState { incomingPath ->
            if (!active) return@onPopState
            val current = chronicle.readNow { currentPath.value }
            if (incomingPath == current) return@onPopState
            val decoded = codec.decodePath(incomingPath)
            isSyncingFromBrowser = true
            try {
                dispatchRouteIntent(decoded)
            } finally {
                isSyncingFromBrowser = false
            }
        }

        return {
            active = false
            bindingHandle.dispose()
        }
    }
}
