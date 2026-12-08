package dev.blok.topology

import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.style.Tone
import kotlinx.serialization.Serializable

/**
 * Declared keyboard interaction pattern for an open [SemanticIslandNode].
 */
@Serializable
enum class KeyboardModel {
    None,
    Button,
    RovingTabindex,
    ArrowNavigation,
    InteractiveWidget,
}

/**
 * DOM isolation boundary mode for an open [SemanticIslandNode].
 */
@Serializable
enum class IslandIsolation {
    Shadow,
    Light,
}

/**
 * Auditable accessibility and visual contract for custom-rendered semantic islands
 * (e.g., SVG charts, canvas editors, tree/grid widgets) embedded in a Blok topology.
 */
data class SemanticIslandManifest(
    val islandType: String,
    val role: String,
    val accessibleName: Signal<String>,
    val keyboardModel: KeyboardModel,
    val minTargetPx: Int = 36,
    val tone: Signal<Tone> = constSignal(Tone.Neutral),
    val usedContrastPairs: List<String> = emptyList(),
)

/**
 * Lifecycle handle returned by a platform island renderer for fine-grained reactive
 * patching inside [Chronicle] and deterministic cleanup on unmount.
 */
interface IslandMountHandle {
    fun patch(readScope: ReadScope)
    fun dispose()
}
