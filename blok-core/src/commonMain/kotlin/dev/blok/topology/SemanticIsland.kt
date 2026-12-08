package dev.blok.topology

import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.style.Tone
import kotlinx.serialization.Serializable

/**
 * Declared keyboard interaction pattern for an open [SemanticIslandNode], audited by
 * [dev.blok.spec.SemanticAuditor] to ensure third-party or canvas islands document their
 * keyboard accessibility contract honestly.
 */
@Serializable
enum class KeyboardModel {
    /** Non-interactive display island with no keyboard focus stops (e.g., static visualization). */
    None,

    /** Single focusable trigger activated via `Enter` and `Space`. */
    Button,

    /** Composite widget managing a single tab stop via roving `tabindex` (`0` / `-1`). */
    RovingTabindex,

    /** Composite widget supporting directional arrow-key navigation across items or cells. */
    ArrowNavigation,

    /** Full custom interactive widget (e.g., rich-text editor, canvas, map) managing its own shortcuts. */
    InteractiveWidget,
}

/**
 * DOM isolation boundary mode for an open [SemanticIslandNode].
 */
@Serializable
enum class IslandIsolation {
    /** Encapsulates island markup and styles inside an open Shadow DOM root (default). */
    Shadow,

    /** Mounts island markup directly into the host element's light DOM. */
    Light,
}

/**
 * Auditable accessibility and visual contract for custom-rendered semantic islands
 * (e.g., WebGL canvases, rich-text editors, map SDKs, custom charts) embedded in a Blok topology.
 *
 * Every [TopologyScope.island] must provide an honest manifest so [dev.blok.spec.SemanticAuditor]
 * can verify ARIA roles, accessible naming, touch-target sizes, and contrast pairs headlessly.
 *
 * @property islandType Stable registry key matching the platform renderer registered in `IslandRegistry`.
 * @property role Explicit WAI-ARIA role exposed on the island host container (e.g., `"img"`, `"application"`, `"region"`).
 * @property accessibleName Reactive accessible name announced by assistive technologies.
 * @property keyboardModel Declared [KeyboardModel] describing keyboard focus and navigation behavior.
 * @property minTargetPx Minimum interactive target size in CSS pixels enforced within the island.
 * @property tone Reactive semantic [Tone] applied to the island host container.
 * @property usedContrastPairs Diagnostic list of theme contrast pair names relied upon by the island.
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
 * patching inside [dev.blok.chronicle.Chronicle] and deterministic cleanup on unmount.
 */
interface IslandMountHandle {
    /**
     * Re-evaluates reactive island props inside [readScope] and applies imperative updates to
     * the mounted third-party or canvas surface.
     *
     * @param readScope Active [ReadScope] used to read tracked [Signal] dependencies.
     */
    fun patch(readScope: ReadScope)

    /**
     * Releases all DOM listeners, animation frames, WebGL contexts, or third-party SDK resources
     * owned by this mounted island instance.
     */
    fun dispose()
}
