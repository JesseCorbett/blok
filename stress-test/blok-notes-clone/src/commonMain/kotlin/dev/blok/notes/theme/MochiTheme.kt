package dev.blok.notes.theme

import dev.blok.notes.model.NoteColor
import dev.blok.notes.model.NotebookId
import dev.blok.style.BreakpointSpec
import dev.blok.style.Ch
import dev.blok.style.ColorProfile
import dev.blok.style.CustomToneSpec
import dev.blok.style.MotionSpec
import dev.blok.style.Oklch
import dev.blok.style.Rem
import dev.blok.style.ShapeProfile
import dev.blok.style.SpacingSpec
import dev.blok.style.SurfaceStyle
import dev.blok.style.SurfaceTone
import dev.blok.style.TargetDensity
import dev.blok.style.ThemeSpec
import dev.blok.style.TypeScale
import dev.blok.style.TypographySpec

/**
 * Typed custom tone keys registered on [MochiTheme.spec] for use with
 * `StyleModifier.customTone(...)` and `surface(customTone = ...)`.
 */
object MochiCustomTones {
    const val APP_BG: String = "mochi-app-bg"
    const val SIDEBAR: String = "mochi-sidebar"
    const val LIST_PANE: String = "mochi-list-pane"
    const val EDITOR_BACKDROP: String = "mochi-editor-backdrop"
    const val PAPER_CARD: String = "mochi-paper-card"
    const val PAPER_MUTED: String = "mochi-paper-muted"
    const val CTA_BERRY: String = "mochi-cta-berry"
    const val NAV_ACTIVE: String = "mochi-nav-active"
    const val PIN_ACTIVE: String = "mochi-pin-active"
    const val FAV_ACTIVE: String = "mochi-fav-active"
    const val TRASH_BANNER: String = "mochi-trash-banner"
    const val DANGER_PILL: String = "mochi-danger-pill"
    const val DANGER_SOLID: String = "mochi-danger-solid"
    const val JAR_CARD: String = "mochi-jar-card"
    const val TOAST_DARK: String = "mochi-toast"

    fun noteCardTone(color: NoteColor): String = color.customToneKey
    fun noteCardHoverTone(color: NoteColor): String = "${color.customToneKey}-hover"
    fun noteEditorTone(color: NoteColor): String = "${color.customToneKey}-editor"
    fun notePillTone(color: NoteColor): String = "${color.customToneKey}-pill"
    fun notebookTone(notebook: NotebookId): String = notebook.customToneKey
}

/**
 * Pastel palette metadata for each [NoteColor] theme (`butter`, `peach`, `blush`, `lavender`, `mint`, `sky`).
 *
 * Pre-tuned OKLCH coordinates and reference hex tokens align with Mochi Notes' warm paper aesthetic
 * so cards, editor surfaces, color swatches, and header pills stay visually harmonious.
 */
data class NoteColorPalette(
    val color: NoteColor,
    val bgHex: String,
    val hoverBgHex: String,
    val borderHex: String,
    val accentHex: String,
    val pillBgHex: String,
    val pillInkHex: String,
    val bgOklch: Oklch,
    val hoverBgOklch: Oklch,
    val fgOklch: Oklch,
    val borderOklch: Oklch,
    val accentOklch: Oklch,
    val pillBgOklch: Oklch,
    val pillInkOklch: Oklch,
    val swatchOklch: Oklch,
    val fallbackTone: SurfaceTone,
) {
    val cardToneKey: String get() = color.customToneKey
    val hoverToneKey: String get() = "${color.customToneKey}-hover"
    val editorToneKey: String get() = "${color.customToneKey}-editor"
    val pillToneKey: String get() = "${color.customToneKey}-pill"
}

/**
 * Notebook visual color metadata matching the 4 Mochi notebooks.
 */
data class NotebookPalette(
    val notebook: NotebookId,
    val dotHex: String,
    val pillBgHex: String,
    val pillInkHex: String,
    val bgOklch: Oklch,
    val fgOklch: Oklch,
    val borderOklch: Oklch,
    val accentOklch: Oklch,
)

/**
 * Cyclic tag badge palette (5 soft pastel combinations).
 */
data class TagChipPalette(
    val customToneKey: String,
    val bgHex: String,
    val inkHex: String,
    val bgOklch: Oklch,
    val fgOklch: Oklch,
    val borderOklch: Oklch,
)

/**
 * Mochi Notes visual design system tokens and OKLCH + APCA-verified [ThemeSpec].
 */
object MochiTheme {
    // Core shell tokens matching stress-test/reference-notes/styles.css
    const val BG_APP_HEX: String = "#FFFBF5"
    const val BG_SIDEBAR_START_HEX: String = "#FFF5EA"
    const val BG_SIDEBAR_END_HEX: String = "#FFF1E4"
    const val BG_LIST_PANE_HEX: String = "#FFFDF9"
    const val BG_EDITOR_BACKDROP_HEX: String = "#F8F1E7"
    const val INK_PRIMARY_HEX: String = "#2D221F"
    const val INK_SECONDARY_HEX: String = "#5E4E47"
    const val INK_MUTED_HEX: String = "#74625A"
    const val ACCENT_PRIMARY_HEX: String = "#C82E58"
    const val ACCENT_CTA_START_HEX: String = "#FF7A9C"
    const val ACCENT_CTA_END_HEX: String = "#FF5B7F"
    const val ACCENT_SECONDARY_HEX: String = "#CC4234"
    const val TOAST_BG_HEX: String = "#2D221F"
    const val TOAST_DOT_HEX: String = "#FF9EB8"
    const val TOAST_UNDO_HEX: String = "#FFE066"
    const val TRASH_BANNER_BG_HEX: String = "#FFF0F2"
    const val TRASH_BANNER_BORDER_HEX: String = "#F6C5CE"
    const val TRASH_BANNER_INK_HEX: String = "#8C2037"

    // Shared OKLCH ink & surface anchors
    val inkPrimaryOklch: Oklch = Oklch(0.25, 0.020, 35.0)
    val inkSecondaryOklch: Oklch = Oklch(0.41, 0.022, 40.0)
    val inkWhiteOklch: Oklch = Oklch(0.992, 0.003, 75.0)
    val editorEndWhiteOklch: Oklch = Oklch(0.996, 0.002, 75.0)
    val warmBorderOklch: Oklch = Oklch(0.90, 0.018, 65.0)
    val berryAccentOklch: Oklch = Oklch(0.52, 0.195, 6.0)
    val pinGoldOklch: Oklch = Oklch(0.68, 0.145, 78.0)

    val noteColors: Map<NoteColor, NoteColorPalette> = linkedMapOf(
        NoteColor.Butter to NoteColorPalette(
            color = NoteColor.Butter,
            bgHex = "#FFF7D6",
            hoverBgHex = "#FFF1BA",
            borderHex = "#F0DC92",
            accentHex = "#D99B16",
            pillBgHex = "#FCEAA4",
            pillInkHex = "#6B4C06",
            bgOklch = Oklch(0.97, 0.055, 92.0),
            hoverBgOklch = Oklch(0.955, 0.070, 92.0),
            fgOklch = inkPrimaryOklch,
            borderOklch = Oklch(0.89, 0.095, 88.0),
            accentOklch = Oklch(0.71, 0.145, 78.0),
            pillBgOklch = Oklch(0.94, 0.085, 90.0),
            pillInkOklch = Oklch(0.39, 0.095, 76.0),
            swatchOklch = Oklch(0.92, 0.115, 90.0),
            fallbackTone = SurfaceTone.Warning,
        ),
        NoteColor.Peach to NoteColorPalette(
            color = NoteColor.Peach,
            bgHex = "#FFECE0",
            hoverBgHex = "#FFE1CE",
            borderHex = "#F5C6AA",
            accentHex = "#DA6842",
            pillBgHex = "#FFD8C2",
            pillInkHex = "#7A341C",
            bgOklch = Oklch(0.95, 0.048, 45.0),
            hoverBgOklch = Oklch(0.93, 0.062, 44.0),
            fgOklch = inkPrimaryOklch,
            borderOklch = Oklch(0.85, 0.085, 45.0),
            accentOklch = Oklch(0.65, 0.155, 36.0),
            pillBgOklch = Oklch(0.915, 0.072, 42.0),
            pillInkOklch = Oklch(0.39, 0.115, 36.0),
            swatchOklch = Oklch(0.885, 0.095, 42.0),
            fallbackTone = SurfaceTone.Warning,
        ),
        NoteColor.Blush to NoteColorPalette(
            color = NoteColor.Blush,
            bgHex = "#FFEAF0",
            hoverBgHex = "#FFDCE6",
            borderHex = "#F5BED0",
            accentHex = "#C82E58",
            pillBgHex = "#FFD4E2",
            pillInkHex = "#801F3A",
            bgOklch = Oklch(0.95, 0.042, 4.0),
            hoverBgOklch = Oklch(0.93, 0.058, 4.0),
            fgOklch = inkPrimaryOklch,
            borderOklch = Oklch(0.84, 0.088, 3.0),
            accentOklch = Oklch(0.55, 0.190, 5.0),
            pillBgOklch = Oklch(0.915, 0.065, 4.0),
            pillInkOklch = Oklch(0.38, 0.145, 5.0),
            swatchOklch = Oklch(0.88, 0.092, 4.0),
            fallbackTone = SurfaceTone.Accent,
        ),
        NoteColor.Lavender to NoteColorPalette(
            color = NoteColor.Lavender,
            bgHex = "#F2ECFF",
            hoverBgHex = "#E8DFFF",
            borderHex = "#D2C2F6",
            accentHex = "#7B52C7",
            pillBgHex = "#E2D5FE",
            pillInkHex = "#4B2E8A",
            bgOklch = Oklch(0.95, 0.040, 292.0),
            hoverBgOklch = Oklch(0.925, 0.056, 292.0),
            fgOklch = inkPrimaryOklch,
            borderOklch = Oklch(0.84, 0.085, 292.0),
            accentOklch = Oklch(0.55, 0.165, 292.0),
            pillBgOklch = Oklch(0.91, 0.065, 292.0),
            pillInkOklch = Oklch(0.37, 0.140, 292.0),
            swatchOklch = Oklch(0.875, 0.090, 292.0),
            fallbackTone = SurfaceTone.Cortex,
        ),
        NoteColor.Mint to NoteColorPalette(
            color = NoteColor.Mint,
            bgHex = "#E7F8EE",
            hoverBgHex = "#D9F2E4",
            borderHex = "#B4E2C7",
            accentHex = "#2A9461",
            pillBgHex = "#C8EED8",
            pillInkHex = "#1A5F3D",
            bgOklch = Oklch(0.96, 0.038, 152.0),
            hoverBgOklch = Oklch(0.938, 0.052, 152.0),
            fgOklch = inkPrimaryOklch,
            borderOklch = Oklch(0.86, 0.080, 152.0),
            accentOklch = Oklch(0.59, 0.135, 154.0),
            pillBgOklch = Oklch(0.92, 0.058, 152.0),
            pillInkOklch = Oklch(0.38, 0.105, 152.0),
            swatchOklch = Oklch(0.885, 0.085, 152.0),
            fallbackTone = SurfaceTone.Success,
        ),
        NoteColor.Sky to NoteColorPalette(
            color = NoteColor.Sky,
            bgHex = "#E7F3FF",
            hoverBgHex = "#D8EBFF",
            borderHex = "#B7D6F7",
            accentHex = "#2E78C7",
            pillBgHex = "#CCE3FD",
            pillInkHex = "#1D4F85",
            bgOklch = Oklch(0.95, 0.038, 245.0),
            hoverBgOklch = Oklch(0.925, 0.052, 245.0),
            fgOklch = inkPrimaryOklch,
            borderOklch = Oklch(0.85, 0.080, 245.0),
            accentOklch = Oklch(0.57, 0.145, 248.0),
            pillBgOklch = Oklch(0.91, 0.058, 246.0),
            pillInkOklch = Oklch(0.37, 0.115, 248.0),
            swatchOklch = Oklch(0.875, 0.085, 246.0),
            fallbackTone = SurfaceTone.Info,
        ),
    )

    val notebooks: Map<NotebookId, NotebookPalette> = linkedMapOf(
        NotebookId.Personal to NotebookPalette(
            notebook = NotebookId.Personal,
            dotHex = "#EE5B84",
            pillBgHex = "#FFE3EC",
            pillInkHex = "#8A1E3D",
            bgOklch = Oklch(0.94, 0.045, 4.0),
            fgOklch = Oklch(0.39, 0.145, 4.0),
            borderOklch = Oklch(0.86, 0.082, 4.0),
            accentOklch = Oklch(0.62, 0.175, 4.0),
        ),
        NotebookId.Ideas to NotebookPalette(
            notebook = NotebookId.Ideas,
            dotHex = "#E5A017",
            pillBgHex = "#FFF1C7",
            pillInkHex = "#6E4A06",
            bgOklch = Oklch(0.95, 0.060, 86.0),
            fgOklch = Oklch(0.39, 0.105, 76.0),
            borderOklch = Oklch(0.87, 0.095, 86.0),
            accentOklch = Oklch(0.73, 0.145, 80.0),
        ),
        NotebookId.Recipes to NotebookPalette(
            notebook = NotebookId.Recipes,
            dotHex = "#E26D44",
            pillBgHex = "#FFE5D8",
            pillInkHex = "#7E3219",
            bgOklch = Oklch(0.94, 0.050, 42.0),
            fgOklch = Oklch(0.39, 0.125, 36.0),
            borderOklch = Oklch(0.86, 0.085, 40.0),
            accentOklch = Oklch(0.65, 0.155, 38.0),
        ),
        NotebookId.Study to NotebookPalette(
            notebook = NotebookId.Study,
            dotHex = "#845EC2",
            pillBgHex = "#EDE3FF",
            pillInkHex = "#4B2E8A",
            bgOklch = Oklch(0.93, 0.048, 292.0),
            fgOklch = Oklch(0.37, 0.140, 292.0),
            borderOklch = Oklch(0.84, 0.085, 292.0),
            accentOklch = Oklch(0.56, 0.165, 292.0),
        ),
    )

    val tagPalettes: List<TagChipPalette> = listOf(
        TagChipPalette(
            customToneKey = "mochi-tag-0",
            bgHex = "#FFE6EE",
            inkHex = "#8A1E3D",
            bgOklch = Oklch(0.94, 0.045, 4.0),
            fgOklch = Oklch(0.39, 0.140, 4.0),
            borderOklch = Oklch(0.87, 0.075, 4.0),
        ),
        TagChipPalette(
            customToneKey = "mochi-tag-1",
            bgHex = "#FFF2C9",
            inkHex = "#6B4B06",
            bgOklch = Oklch(0.95, 0.055, 88.0),
            fgOklch = Oklch(0.39, 0.105, 76.0),
            borderOklch = Oklch(0.88, 0.090, 88.0),
        ),
        TagChipPalette(
            customToneKey = "mochi-tag-2",
            bgHex = "#E3F6EA",
            inkHex = "#1B5E3C",
            bgOklch = Oklch(0.95, 0.040, 152.0),
            fgOklch = Oklch(0.39, 0.105, 152.0),
            borderOklch = Oklch(0.86, 0.075, 152.0),
        ),
        TagChipPalette(
            customToneKey = "mochi-tag-3",
            bgHex = "#E4F0FF",
            inkHex = "#1E4E86",
            bgOklch = Oklch(0.94, 0.040, 245.0),
            fgOklch = Oklch(0.38, 0.115, 248.0),
            borderOklch = Oklch(0.86, 0.075, 245.0),
        ),
        TagChipPalette(
            customToneKey = "mochi-tag-4",
            bgHex = "#EFE6FF",
            inkHex = "#4B2E8A",
            bgOklch = Oklch(0.94, 0.042, 292.0),
            fgOklch = Oklch(0.37, 0.135, 292.0),
            borderOklch = Oklch(0.85, 0.080, 292.0),
        ),
    )

    fun paletteFor(color: NoteColor): NoteColorPalette = noteColors.getValue(color)

    fun paletteFor(notebook: NotebookId): NotebookPalette = notebooks.getValue(notebook)

    fun tagPaletteFor(tag: String): TagChipPalette =
        tagPalettes[dev.blok.notes.model.tagPaletteIndex(tag)]

    private fun buildCustomTones(): Map<String, CustomToneSpec> = buildMap {
        // Core workspace surfaces
        put(
            MochiCustomTones.APP_BG,
            CustomToneSpec(
                bg = Oklch(0.988, 0.012, 72.0),
                fg = inkPrimaryOklch,
                border = warmBorderOklch,
                accent = berryAccentOklch,
            ),
        )
        put(
            MochiCustomTones.SIDEBAR,
            CustomToneSpec(
                bg = Oklch(0.975, 0.020, 68.0),
                fg = inkPrimaryOklch,
                border = Oklch(0.91, 0.022, 62.0),
                accent = berryAccentOklch,
                bgGradientEnd = Oklch(0.962, 0.026, 60.0),
                gradientAngleDeg = 180,
            ),
        )
        put(
            MochiCustomTones.LIST_PANE,
            CustomToneSpec(
                bg = Oklch(0.994, 0.008, 72.0),
                fg = inkPrimaryOklch,
                border = Oklch(0.91, 0.020, 65.0),
                accent = berryAccentOklch,
            ),
        )
        put(
            MochiCustomTones.EDITOR_BACKDROP,
            CustomToneSpec(
                bg = Oklch(0.962, 0.018, 68.0),
                fg = inkPrimaryOklch,
                border = Oklch(0.89, 0.024, 64.0),
                accent = berryAccentOklch,
            ),
        )
        put(
            MochiCustomTones.PAPER_CARD,
            CustomToneSpec(
                bg = Oklch(0.996, 0.004, 72.0),
                fg = inkPrimaryOklch,
                border = Oklch(0.90, 0.020, 64.0),
                accent = berryAccentOklch,
            ),
        )
        put(
            MochiCustomTones.PAPER_MUTED,
            CustomToneSpec(
                bg = Oklch(0.945, 0.020, 65.0),
                fg = inkPrimaryOklch,
                border = Oklch(0.88, 0.026, 62.0),
                accent = berryAccentOklch,
            ),
        )
        put(
            MochiCustomTones.CTA_BERRY,
            CustomToneSpec(
                bg = Oklch(0.515, 0.195, 7.0),
                fg = inkWhiteOklch,
                border = Oklch(0.45, 0.190, 5.0),
                accent = inkWhiteOklch,
                bgGradientEnd = Oklch(0.475, 0.195, 4.0),
                gradientAngleDeg = 135,
            ),
        )
        put(
            MochiCustomTones.NAV_ACTIVE,
            CustomToneSpec(
                bg = Oklch(0.94, 0.042, 4.0),
                fg = Oklch(0.38, 0.145, 5.0),
                border = Oklch(0.85, 0.085, 4.0),
                accent = berryAccentOklch,
            ),
        )
        put(
            MochiCustomTones.PIN_ACTIVE,
            CustomToneSpec(
                bg = Oklch(0.945, 0.070, 88.0),
                fg = Oklch(0.39, 0.105, 76.0),
                border = Oklch(0.84, 0.110, 82.0),
                accent = pinGoldOklch,
            ),
        )
        put(
            MochiCustomTones.FAV_ACTIVE,
            CustomToneSpec(
                bg = Oklch(0.935, 0.055, 4.0),
                fg = Oklch(0.38, 0.150, 5.0),
                border = Oklch(0.84, 0.095, 4.0),
                accent = berryAccentOklch,
            ),
        )
        put(
            MochiCustomTones.TRASH_BANNER,
            CustomToneSpec(
                bg = Oklch(0.958, 0.024, 8.0),
                fg = Oklch(0.38, 0.155, 8.0),
                border = Oklch(0.86, 0.068, 8.0),
                accent = Oklch(0.50, 0.195, 10.0),
            ),
        )
        put(
            MochiCustomTones.DANGER_PILL,
            CustomToneSpec(
                bg = Oklch(0.935, 0.042, 10.0),
                fg = Oklch(0.38, 0.160, 10.0),
                border = Oklch(0.84, 0.085, 10.0),
                accent = Oklch(0.50, 0.195, 10.0),
            ),
        )
        put(
            MochiCustomTones.DANGER_SOLID,
            CustomToneSpec(
                bg = Oklch(0.505, 0.198, 12.0),
                fg = inkWhiteOklch,
                border = Oklch(0.44, 0.190, 12.0),
                accent = inkWhiteOklch,
                bgGradientEnd = Oklch(0.465, 0.195, 10.0),
                gradientAngleDeg = 135,
            ),
        )
        put(
            MochiCustomTones.JAR_CARD,
            CustomToneSpec(
                bg = Oklch(0.994, 0.008, 72.0),
                fg = inkPrimaryOklch,
                border = Oklch(0.89, 0.036, 62.0),
                accent = berryAccentOklch,
                bgGradientEnd = Oklch(0.968, 0.025, 62.0),
                gradientAngleDeg = 180,
            ),
        )
        put(
            MochiCustomTones.TOAST_DARK,
            CustomToneSpec(
                bg = Oklch(0.25, 0.022, 35.0),
                fg = Oklch(0.985, 0.004, 75.0),
                border = Oklch(0.36, 0.028, 35.0),
                accent = Oklch(0.89, 0.145, 94.0),
            ),
        )

        // 6 Pastel Note Themes (card flat, card hover, editor top-to-white gradient, and pill)
        for (p in noteColors.values) {
            put(
                p.cardToneKey,
                CustomToneSpec(
                    bg = p.bgOklch,
                    fg = p.fgOklch,
                    border = p.borderOklch,
                    accent = p.accentOklch,
                ),
            )
            put(
                p.hoverToneKey,
                CustomToneSpec(
                    bg = p.hoverBgOklch,
                    fg = p.fgOklch,
                    border = p.borderOklch,
                    accent = p.accentOklch,
                ),
            )
            put(
                p.editorToneKey,
                CustomToneSpec(
                    bg = p.bgOklch,
                    fg = p.fgOklch,
                    border = p.borderOklch,
                    accent = p.accentOklch,
                    bgGradientEnd = editorEndWhiteOklch,
                    gradientAngleDeg = 180,
                ),
            )
            put(
                p.pillToneKey,
                CustomToneSpec(
                    bg = p.pillBgOklch,
                    fg = p.pillInkOklch,
                    border = p.borderOklch,
                    accent = p.accentOklch,
                ),
            )
        }

        // 4 Notebook palettes
        for (nb in notebooks.values) {
            put(
                nb.notebook.customToneKey,
                CustomToneSpec(
                    bg = nb.bgOklch,
                    fg = nb.fgOklch,
                    border = nb.borderOklch,
                    accent = nb.accentOklch,
                ),
            )
        }

        // 5 Cyclic tag chip palettes
        for (tag in tagPalettes) {
            put(
                tag.customToneKey,
                CustomToneSpec(
                    bg = tag.bgOklch,
                    fg = tag.fgOklch,
                    border = tag.borderOklch,
                    accent = tag.fgOklch,
                ),
            )
        }
    }

    /**
     * Synthesized OKLCH + APCA-verified Blok [ThemeSpec] tuned to Mochi Notes' warm cream
     * neutrals, berry-coral primary accent, rounded bubbly geometry, `540px / 900px / 1180px`
     * breakpoints, and full [CustomToneSpec] registration.
     */
    val spec: ThemeSpec = ThemeSpec.synthesize(
        name = "Mochi Notes Warm Pastel",
        colors = ColorProfile(
            brandHue = 8.0,
            neutralHue = 62.0,
            neutralChromaScale = 0.65,
            surfaceContrastStep = 0.046,
            infoHue = 246.0,
            successHue = 152.0,
            warningHue = 82.0,
            dangerHue = 14.0,
            cortexHue = 292.0,
        ),
        typography = TypographySpec(
            fontSans = "'Nunito', 'Quicksand', ui-rounded, 'SF Pro Rounded', 'Segoe UI', system-ui, sans-serif",
            fontDisplay = "'Nunito', 'Quicksand', ui-rounded, 'SF Pro Rounded', 'Segoe UI', system-ui, sans-serif",
            fontMono = "'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace",
            baseSizeRem = 0.9375,
            scale = TypeScale.MinorThird,
            headingWeight = 800,
            headingTracking = "-0.02em",
            lineMeasureCh = 68,
        ),
        shape = ShapeProfile.Rounded,
        spacing = SpacingSpec(
            baseUnitRem = 0.25,
            densityScale = 1.0,
            pageMaxInline = Rem(120.0),
            proseMaxInline = Ch(68.0),
            sidebarInline = Rem(16.375),
        ),
        surfaceStyle = SurfaceStyle.FlatBordered,
        motion = MotionSpec(
            fastMs = 120,
            normalMs = 200,
            emphasizedMs = 280,
            easingStandard = "cubic-bezier(0.22, 1, 0.36, 1)",
            enableViewTransitions = false,
        ),
        targetDensity = TargetDensity.Standard,
        borderWidthPx = 1,
        breakpoints = BreakpointSpec(
            sm = Rem(33.75),
            md = Rem(56.25),
            lg = Rem(73.75),
            xl = Rem(88.0),
            xxl = Rem(104.0),
        ),
        customTones = buildCustomTones(),
    )
}
