package dev.blok.notes.theme

import dev.blok.chronicle.Signal
import dev.blok.primitives.svg
import dev.blok.style.LengthToken
import dev.blok.style.Px
import dev.blok.style.StyleModifier
import dev.blok.topology.TopologyScope

/**
 * Data-URI SVG favicon for Mochi Notes (prevents browser `/favicon.ico` 404 requests and
 * displays the signature strawberry-topped mochi mascot in the tab bar).
 */
const val MOCHI_FAVICON_DATA_URI: String =
    "data:image/svg+xml," +
        "%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 64 64'%3E" +
        "%3Ccircle cx='32' cy='32' r='30' fill='%23FFF0F3'/%3E" +
        "%3Cpath d='M16 39 C16 24, 48 24, 48 39 C48 48, 41 51, 32 51 C23 51, 16 48, 16 39 Z' " +
        "fill='%23FFFDF9' stroke='%232D221F' stroke-width='2.6'/%3E" +
        "%3Cellipse cx='23' cy='41' rx='3.2' ry='1.9' fill='%23FFA6BE' opacity='0.7'/%3E" +
        "%3Cellipse cx='41' cy='41' rx='3.2' ry='1.9' fill='%23FFA6BE' opacity='0.7'/%3E" +
        "%3Ccircle cx='26' cy='37' r='2.1' fill='%232D221F'/%3E" +
        "%3Ccircle cx='38' cy='37' r='2.1' fill='%232D221F'/%3E" +
        "%3Cpath d='M29 40 Q32 43 35 40' fill='none' stroke='%232D221F' stroke-width='2' stroke-linecap='round'/%3E" +
        "%3Cpath d='M32 13 C27 13, 25 18, 28 24 C30 27, 34 27, 36 24 C39 18, 37 13, 32 13 Z' " +
        "fill='%23FF5B7F' stroke='%232D221F' stroke-width='2.2'/%3E" +
        "%3Cpath d='M28 16 Q32 12 36 16' fill='none' stroke='%234BA876' stroke-width='2.4' stroke-linecap='round'/%3E" +
        "%3C/svg%3E"

/**
 * Reusable inline SVG icons and illustrations built strictly from `:blok-primitives` `svg()`.
 * Every decorative vector keeps `accessibleLabel = null` (audited as `presentation`), while
 * standalone illustrations carry meaningful [Signal] labels when appropriate.
 */
object MochiIcons {

    /** Signature 64x64 kawaii strawberry-daifuku Mochi mascot for the sidebar brand header. */
    fun TopologyScope.mochiMascotSvg(
        id: String,
        inlineSize: LengthToken = Px(44),
        blockSize: LengthToken = Px(44),
        accessibleLabel: Signal<String>? = null,
        modifier: StyleModifier = StyleModifier.Empty,
    ) {
        svg(
            id = id,
            viewBox = "0 0 64 64",
            accessibleLabel = accessibleLabel,
            inlineSize = inlineSize,
            blockSize = blockSize,
            modifier = modifier,
        ) {
            defs {
                linearGradient(id = "$id-badge-grad", x1 = "0%", y1 = "0%", x2 = "100%", y2 = "100%") {
                    stop(offset = "0%", stopColor = "#FFE7EE")
                    stop(offset = "100%", stopColor = "#FFF4DA")
                }
                linearGradient(id = "$id-berry-grad", x1 = "0%", y1 = "0%", x2 = "0%", y2 = "100%") {
                    stop(offset = "0%", stopColor = "#FF86A6")
                    stop(offset = "100%", stopColor = "#EE4E74")
                }
            }
            circle(cx = "32", cy = "32", r = "29", fill = "url(#$id-badge-grad)", stroke = "#F2D8C8", strokeWidth = "1.5")
            circle(cx = "32", cy = "48", r = "14", fill = "#F6DFD2", opacity = "0.65")
            path(
                d = "M15 40 C15 24, 49 24, 49 40 C49 49.5, 41.5 53, 32 53 C22.5 53, 15 49.5, 15 40 Z",
                fill = "#FFFDF9",
                stroke = "#2D221F",
                strokeWidth = "2.6",
                strokeLinejoin = "round",
            )
            // Soft rosy cheeks (circle elements via path/circle)
            circle(cx = "22", cy = "42", r = "3.1", fill = "#FFA6BE", opacity = "0.72")
            circle(cx = "42", cy = "42", r = "3.1", fill = "#FFA6BE", opacity = "0.72")
            // Cocoa ink eyes + tiny shine
            circle(cx = "26", cy = "38", r = "2.2", fill = "#2D221F")
            circle(cx = "38", cy = "38", r = "2.2", fill = "#2D221F")
            circle(cx = "25.3", cy = "37.2", r = "0.75", fill = "#FFFDF9")
            circle(cx = "37.3", cy = "37.2", r = "0.75", fill = "#FFFDF9")
            // Gentle smile
            path(
                d = "M29.2 41.2 Q32 44.2 34.8 41.2",
                fill = "none",
                stroke = "#2D221F",
                strokeWidth = "2",
                strokeLinecap = "round",
            )
            // Strawberry cap & mint calyx
            path(
                d = "M32 13 C26.5 13, 24.5 18.2, 27.5 23.8 C29.6 26.8, 34.4 26.8, 36.5 23.8 C39.5 18.2, 37.5 13, 32 13 Z",
                fill = "url(#$id-berry-grad)",
                stroke = "#2D221F",
                strokeWidth = "2.1",
                strokeLinejoin = "round",
            )
            path(
                d = "M26.5 17.2 Q32 13.5 37.5 17.2",
                fill = "none",
                stroke = "#47A777",
                strokeWidth = "2.6",
                strokeLinecap = "round",
            )
            circle(cx = "30", cy = "19.5", r = "0.8", fill = "#FFE7EE")
            circle(cx = "33.5", cy = "21.5", r = "0.8", fill = "#FFE7EE")
        }
    }

    /** Compact 24x24 mochi badge for the mobile top bar. */
    fun TopologyScope.mochiMiniLogoSvg(
        id: String,
        inlineSize: LengthToken = Px(24),
        blockSize: LengthToken = Px(24),
    ) {
        mochiMascotSvg(id = id, inlineSize = inlineSize, blockSize = blockSize, accessibleLabel = null)
    }

    /** Cozy stacked-notes & dreaming-mochi illustration (`200x150`) for `#notes-empty-state`. */
    fun TopologyScope.notesEmptySvg(
        id: String,
        inlineSize: LengthToken = Px(200),
        blockSize: LengthToken = Px(150),
        accessibleLabel: Signal<String>? = null,
    ) {
        svg(
            id = id,
            viewBox = "0 0 200 150",
            accessibleLabel = accessibleLabel,
            inlineSize = inlineSize,
            blockSize = blockSize,
        ) {
            circle(cx = "100", cy = "78", r = "62", fill = "#FFF0DF")
            // Back tilted butter sheet
            rect(
                x = "44",
                y = "30",
                width = "88",
                height = "94",
                rx = "14",
                fill = "#FFF6CC",
                stroke = "#E6CFA2",
                strokeWidth = "2",
                transform = "rotate(-7 88 77)",
            )
            // Front blush paper card
            rect(
                x = "64",
                y = "26",
                width = "90",
                height = "96",
                rx = "14",
                fill = "#FFFDF9",
                stroke = "#EED5C4",
                strokeWidth = "2",
                transform = "rotate(4 109 74)",
            )
            path(d = "M82 50 L134 54", fill = "none", stroke = "#F2B6C6", strokeWidth = "4", strokeLinecap = "round")
            path(d = "M81 66 L124 69", fill = "none", stroke = "#EAE0D5", strokeWidth = "3.5", strokeLinecap = "round")
            path(d = "M80 80 L116 82", fill = "none", stroke = "#EAE0D5", strokeWidth = "3.5", strokeLinecap = "round")
            // Little mochi mascot peeking in front
            path(
                d = "M52 110 C52 93, 94 93, 94 110 C94 121, 85 125, 73 125 C61 125, 52 121, 52 110 Z",
                fill = "#FFE7EE",
                stroke = "#2D221F",
                strokeWidth = "2.4",
            )
            circle(cx = "65", cy = "109", r = "2.1", fill = "#2D221F")
            circle(cx = "81", cy = "109", r = "2.1", fill = "#2D221F")
            path(d = "M70 113 Q73 116 76 113", fill = "none", stroke = "#2D221F", strokeWidth = "2", strokeLinecap = "round")
            // Sparkles
            path(
                d = "M162 42 L164 48 L170 50 L164 52 L162 58 L160 52 L154 50 L160 48 Z",
                fill = "#FF7A9C",
            )
            path(
                d = "M34 52 L35.5 56 L39.5 57.5 L35.5 59 L34 63 L32.5 59 L28.5 57.5 L32.5 56 Z",
                fill = "#F4BA4E",
            )
        }
    }

    /** Cozy notebook, tea cup & mochi illustration (`220x156`) for `#editor-empty-state`. */
    fun TopologyScope.editorEmptySvg(
        id: String,
        inlineSize: LengthToken = Px(220),
        blockSize: LengthToken = Px(156),
        accessibleLabel: Signal<String>? = null,
    ) {
        svg(
            id = id,
            viewBox = "0 0 220 156",
            accessibleLabel = accessibleLabel,
            inlineSize = inlineSize,
            blockSize = blockSize,
        ) {
            circle(cx = "110", cy = "82", r = "66", fill = "#F3E8DB")
            // Open notebook spread
            rect(x = "40", y = "36", width = "122", height = "90", rx = "16", fill = "#FFFDF9", stroke = "#DCCBB9", strokeWidth = "2.2")
            line(x1 = "101", y1 = "42", x2 = "101", y2 = "120", stroke = "#EADCD0", strokeWidth = "2")
            // Pastel ruled lines
            path(d = "M54 58 L89 58", fill = "none", stroke = "#FFB4C8", strokeWidth = "4", strokeLinecap = "round")
            path(d = "M54 72 L85 72", fill = "none", stroke = "#E7DDD2", strokeWidth = "3", strokeLinecap = "round")
            path(d = "M54 84 L80 84", fill = "none", stroke = "#E7DDD2", strokeWidth = "3", strokeLinecap = "round")
            path(d = "M113 58 L148 58", fill = "none", stroke = "#CDE9D7", strokeWidth = "4", strokeLinecap = "round")
            path(d = "M113 72 L144 72", fill = "none", stroke = "#E7DDD2", strokeWidth = "3", strokeLinecap = "round")
            path(d = "M113 84 L138 84", fill = "none", stroke = "#E7DDD2", strokeWidth = "3", strokeLinecap = "round")
            // Warm ceramic tea mug
            rect(x = "150", y = "84", width = "38", height = "34", rx = "10", fill = "#FFF2D6", stroke = "#2D221F", strokeWidth = "2.2")
            path(d = "M188 92 C197 92, 197 108, 188 108", fill = "none", stroke = "#2D221F", strokeWidth = "2.2", strokeLinecap = "round")
            path(d = "M162 72 Q165 66 162 60", fill = "none", stroke = "#C7B2A1", strokeWidth = "2", strokeLinecap = "round")
            path(d = "M174 72 Q177 65 174 58", fill = "none", stroke = "#C7B2A1", strokeWidth = "2", strokeLinecap = "round")
            // Sparkle star
            path(d = "M46 28 L48 34 L54 36 L48 38 L46 44 L44 38 L38 36 L44 34 Z", fill = "#FF6D90")
        }
    }

    // --- 24x24 UI Icons ---

    fun TopologyScope.plusIcon(id: String, size: LengthToken = Px(16), color: String = "currentColor") {
        iconSvg(id, size) {
            path(d = "M12 5V19M5 12H19", fill = "none", stroke = color, strokeWidth = "2.4", strokeLinecap = "round")
        }
    }

    fun TopologyScope.closeIcon(id: String, size: LengthToken = Px(16), color: String = "currentColor") {
        iconSvg(id, size) {
            path(d = "M6 6L18 18M18 6L6 18", fill = "none", stroke = color, strokeWidth = "2.2", strokeLinecap = "round")
        }
    }

    fun TopologyScope.allNotesIcon(id: String, size: LengthToken = Px(17), color: String = "currentColor") {
        iconSvg(id, size) {
            rect(x = "4", y = "4", width = "16", height = "16", rx = "4", fill = "none", stroke = color, strokeWidth = "2")
            path(d = "M8 9H16M8 13H16M8 17H13", fill = "none", stroke = color, strokeWidth = "2", strokeLinecap = "round")
        }
    }

    fun TopologyScope.pinIcon(
        id: String,
        filled: Boolean = false,
        size: LengthToken = Px(17),
        color: String = "currentColor",
        fillColor: String = color,
    ) {
        iconSvg(id, size) {
            path(
                d = "M12 17v5M9 4h6l1 6 2 3H6l2-3 1-6Z",
                fill = if (filled) fillColor else "none",
                stroke = color,
                strokeWidth = "2",
                strokeLinecap = "round",
                strokeLinejoin = "round",
            )
        }
    }

    fun TopologyScope.favoriteIcon(
        id: String,
        filled: Boolean = false,
        size: LengthToken = Px(17),
        color: String = "currentColor",
        fillColor: String = color,
    ) {
        iconSvg(id, size) {
            path(
                d = "M12 20.5s-7-4.4-8.8-8.6C1.7 8.4 4.1 5 7.5 5c2 0 3.6 1 4.5 2.5C12.9 6 14.5 5 16.5 5c3.4 0 5.8 3.4 4.3 6.9-1.8 4.2-8.8 8.6-8.8 8.6Z",
                fill = if (filled) fillColor else "none",
                stroke = color,
                strokeWidth = "2",
                strokeLinecap = "round",
                strokeLinejoin = "round",
            )
        }
    }

    fun TopologyScope.trashIcon(id: String, size: LengthToken = Px(17), color: String = "currentColor") {
        iconSvg(id, size) {
            path(d = "M3 6h18", fill = "none", stroke = color, strokeWidth = "2", strokeLinecap = "round")
            path(
                d = "M8 6V4a1 1 0 0 1 1-1h6a1 1 0 0 1 1 1v2m2 0v13a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V6",
                fill = "none",
                stroke = color,
                strokeWidth = "2",
                strokeLinecap = "round",
                strokeLinejoin = "round",
            )
        }
    }

    fun TopologyScope.sparklesIcon(id: String, size: LengthToken = Px(16), color: String = "currentColor") {
        iconSvg(id, size) {
            path(
                d = "M12 3l1.6 4.4L18 9l-4.4 1.6L12 15l-1.6-4.4L6 9l4.4-1.6L12 3Z",
                fill = "none",
                stroke = color,
                strokeWidth = "2",
                strokeLinejoin = "round",
            )
            path(
                d = "M19 15l.8 2.2L22 18l-2.2.8L19 21l-.8-2.2L16 18l2.2-.8L19 15Z",
                fill = color,
            )
        }
    }

    fun TopologyScope.menuIcon(id: String, size: LengthToken = Px(20), color: String = "currentColor") {
        iconSvg(id, size) {
            path(d = "M4 7H20M4 12H20M4 17H20", fill = "none", stroke = color, strokeWidth = "2.2", strokeLinecap = "round")
        }
    }

    fun TopologyScope.searchIcon(id: String, size: LengthToken = Px(16), color: String = "currentColor") {
        iconSvg(id, size) {
            circle(cx = "11", cy = "11", r = "7", fill = "none", stroke = color, strokeWidth = "2.1")
            path(d = "M16.5 16.5L20.5 20.5", fill = "none", stroke = color, strokeWidth = "2.1", strokeLinecap = "round")
        }
    }

    fun TopologyScope.sortIcon(id: String, size: LengthToken = Px(16), color: String = "currentColor") {
        iconSvg(id, size) {
            path(d = "M4 7H16M4 12H13M4 17H10", fill = "none", stroke = color, strokeWidth = "2", strokeLinecap = "round")
            path(d = "M18 9v10m0 0-2.5-2.5M18 19l2.5-2.5", fill = "none", stroke = color, strokeWidth = "2", strokeLinecap = "round", strokeLinejoin = "round")
        }
    }

    fun TopologyScope.chevronDownIcon(id: String, size: LengthToken = Px(14), color: String = "currentColor") {
        iconSvg(id, size) {
            path(d = "M6 9l6 6 6-6", fill = "none", stroke = color, strokeWidth = "2.2", strokeLinecap = "round", strokeLinejoin = "round")
        }
    }

    fun TopologyScope.listIcon(id: String, size: LengthToken = Px(16), color: String = "currentColor") {
        iconSvg(id, size) {
            path(d = "M8 6H20M8 12H20M8 18H20", fill = "none", stroke = color, strokeWidth = "2.1", strokeLinecap = "round")
            circle(cx = "4.5", cy = "6", r = "1.2", fill = color)
            circle(cx = "4.5", cy = "12", r = "1.2", fill = color)
            circle(cx = "4.5", cy = "18", r = "1.2", fill = color)
        }
    }

    fun TopologyScope.gridIcon(id: String, size: LengthToken = Px(16), color: String = "currentColor") {
        iconSvg(id, size) {
            rect(x = "4", y = "4", width = "7", height = "7", rx = "2", fill = "none", stroke = color, strokeWidth = "2")
            rect(x = "13", y = "4", width = "7", height = "7", rx = "2", fill = "none", stroke = color, strokeWidth = "2")
            rect(x = "4", y = "13", width = "7", height = "7", rx = "2", fill = "none", stroke = color, strokeWidth = "2")
            rect(x = "13", y = "13", width = "7", height = "7", rx = "2", fill = "none", stroke = color, strokeWidth = "2")
        }
    }

    fun TopologyScope.backIcon(id: String, size: LengthToken = Px(16), color: String = "currentColor") {
        iconSvg(id, size) {
            path(d = "M15 6l-6 6 6 6", fill = "none", stroke = color, strokeWidth = "2.3", strokeLinecap = "round", strokeLinejoin = "round")
        }
    }

    fun TopologyScope.duplicateIcon(id: String, size: LengthToken = Px(17), color: String = "currentColor") {
        iconSvg(id, size) {
            rect(x = "8", y = "8", width = "12", height = "12", rx = "3", fill = "none", stroke = color, strokeWidth = "2")
            path(
                d = "M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1",
                fill = "none",
                stroke = color,
                strokeWidth = "2",
                strokeLinecap = "round",
            )
        }
    }

    fun TopologyScope.checklistIcon(id: String, size: LengthToken = Px(16), color: String = "currentColor") {
        iconSvg(id, size) {
            rect(x = "3.5", y = "4", width = "17", height = "16", rx = "4", fill = "none", stroke = color, strokeWidth = "2")
            path(d = "M8 12l2.6 2.6L16.2 9", fill = "none", stroke = color, strokeWidth = "2.1", strokeLinecap = "round", strokeLinejoin = "round")
        }
    }

    fun TopologyScope.tagHashIcon(id: String, size: LengthToken = Px(16), color: String = "currentColor") {
        iconSvg(id, size) {
            path(d = "M4 9H20M4 15H20M10 4L8 20M16 4L14 20", fill = "none", stroke = color, strokeWidth = "2", strokeLinecap = "round")
        }
    }

    fun TopologyScope.checkIcon(id: String, size: LengthToken = Px(14), color: String = "currentColor") {
        iconSvg(id, size) {
            path(d = "M5 12.5l4.2 4.2L19 7", fill = "none", stroke = color, strokeWidth = "2.5", strokeLinecap = "round", strokeLinejoin = "round")
        }
    }

    fun TopologyScope.restoreIcon(id: String, size: LengthToken = Px(16), color: String = "currentColor") {
        iconSvg(id, size) {
            path(d = "M4 10a8 8 0 1 1 2.3 5.7", fill = "none", stroke = color, strokeWidth = "2.1", strokeLinecap = "round")
            path(d = "M4 5v5h5", fill = "none", stroke = color, strokeWidth = "2.1", strokeLinecap = "round", strokeLinejoin = "round")
        }
    }

    private inline fun TopologyScope.iconSvg(
        id: String,
        size: LengthToken,
        crossinline draw: dev.blok.primitives.SvgBuilder.() -> Unit,
    ) {
        svg(
            id = id,
            viewBox = "0 0 24 24",
            accessibleLabel = null,
            inlineSize = size,
            blockSize = size,
        ) {
            draw()
        }
    }
}
