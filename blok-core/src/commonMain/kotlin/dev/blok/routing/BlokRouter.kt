package dev.blok.routing

import dev.blok.chronicle.Cell
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.Computed
import dev.blok.chronicle.Signal
import dev.blok.chronicle.WriteScope

/**
 * Bidirectional codec mapping typed application route objects [R] to URL path strings.
 */
interface RouteCodec<R : Any> {
    fun encodePath(route: R): String
    fun decodePath(path: String): R
}

/**
 * Chronicle-native typed router storing the active route in a transactional MVCC [Cell].
 *
 * Route transitions mutate [routeCell] inside [Chronicle.transact] via [navigate], so registered
 * `DomainInvariant`s atomically enforce route guards and [SimulatedGuard]s auto-disable blocked
 * navigation triggers.
 */
class BlokRouter<R : Any>(
    private val chronicle: Chronicle,
    initialRoute: R,
    val codec: RouteCodec<R>,
    cellId: String = "router.route",
) {
    val routeCell: Cell<R> = chronicle.cell(
        id = cellId,
        initial = initialRoute,
        label = "Route",
        formatter = { codec.encodePath(it) },
    )

    val route: Signal<R> get() = routeCell

    val currentPath: Computed<String> = chronicle.computed(
        id = "$cellId.path",
        label = "Current Path",
        formatter = { it },
    ) {
        codec.encodePath(routeCell.value)
    }

    fun WriteScope.navigate(target: R) {
        routeCell.set(target)
    }

    /**
     * Bridges bidirectional browser history synchronization without requiring `org.w3c.dom`
     * dependencies in `commonMain`. Returns a disposal callback that unsubscribes the binding
     * and ignores subsequent popstate notifications.
     */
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
