package dev.blok.components

import dev.blok.chronicle.Signal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.combine
import dev.blok.chronicle.map
import dev.blok.components.builder.ActionSpec
import dev.blok.components.builder.actionButtonRow
import dev.blok.components.builder.actionFooterRow
import dev.blok.components.builder.cardFrame
import dev.blok.components.builder.cardHeader
import dev.blok.components.builder.requireNonBlankIfConstant
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.Bound
import dev.blok.contract.ListHandle
import dev.blok.contract.OverlayHandle
import dev.blok.contract.TextFieldHandle
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.InputKind
import dev.blok.primitives.ScrollAxis
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.aside
import dev.blok.primitives.button
import dev.blok.primitives.column
import dev.blok.primitives.containerBox
import dev.blok.primitives.dialog
import dev.blok.primitives.divider
import dev.blok.primitives.grid
import dev.blok.primitives.inlineText
import dev.blok.primitives.keyed
import dev.blok.primitives.row
import dev.blok.primitives.scrollBox
import dev.blok.primitives.showWhen
import dev.blok.primitives.surface
import dev.blok.primitives.text
import dev.blok.primitives.textInput
import dev.blok.style.Dvh
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.LengthToken
import dev.blok.style.Radii
import dev.blok.style.Rem
import dev.blok.style.RepeatAutoFit
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceTone
import dev.blok.topology.LayoutKind
import dev.blok.topology.TopologyScope

// -----------------------------------------------------------------------------
// Entity Card & Workstream Card
// -----------------------------------------------------------------------------

/**
 * Domain-neutral operational entity card composed strictly from `:blok-primitives` [surface],
 * [column], [row], [dev.blok.primitives.heading], [text], [divider], [button], [statusBadge],
 * and [progressBar].
 *
 * Displays a structured header (title, optional subtitle, optional reactive [statusBadge]),
 * an optional custom [body] topology slot, an optional reactive [progressBar], and a Handle-First
 * action footer binding [primaryAction] alongside optional [secondaryAction] and [footer] controls.
 *
 * @param I Intent type dispatched by the bound [ActionHandle]s.
 * @param id Stable node identifier.
 * @param title Non-blank reactive card heading.
 * @param subtitle Optional reactive secondary descriptive subtitle (omitted when constant and blank).
 * @param statusLabel Optional reactive status badge text signal.
 * @param statusTone Reactive semantic [BadgeTone] applied to the status badge and optional progress bar.
 * @param progress Optional reactive integer progress value (`0..progressMax`).
 * @param progressLabel Reactive accessible label for the optional progress bar (defaults to `"Progress"`).
 * @param progressMax Reactive maximum scale value for [progress] (defaults to `100`).
 * @param progressSuffix Reactive unit suffix appended to the progress readout (defaults to `"%"`).
 * @param primaryAction Contract [ActionHandle] bound to the primary call-to-action button.
 * @param primaryLabel Non-blank reactive label for [primaryAction].
 * @param secondaryAction Optional contract [ActionHandle] bound to a secondary button.
 * @param secondaryLabel Reactive label for [secondaryAction] (must be non-null and non-blank when [secondaryAction] is non-null).
 * @param tone Reactive semantic [SurfaceTone] establishing the card surface context.
 * @param headingLevel Semantic heading rank (`1..6`, defaults to `2`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the card surface.
 * @param footer Optional extra controls rendered inside the footer action row.
 * @param body Optional custom body topology slot rendered between the header and progress/footer.
 * @return [Bound] receipt confirming [primaryAction] was bound to the topology.
 * @throws IllegalArgumentException if [title] or [primaryLabel] is constant and blank, or if
 *   [secondaryAction] is provided without a valid [secondaryLabel].
 */
fun <I : Any> TopologyScope.entityCard(
    id: String,
    title: Signal<String>,
    subtitle: Signal<String>? = null,
    statusLabel: Signal<String>? = null,
    statusTone: Signal<BadgeTone> = BadgeTone.Info.asSignal,
    progress: Signal<Int>? = null,
    progressLabel: Signal<String> = "Progress".asSignal,
    progressMax: Signal<Int> = 100.asSignal,
    progressSuffix: Signal<String> = "%".asSignal,
    primaryAction: ActionHandle<I>,
    primaryLabel: Signal<String>,
    secondaryAction: ActionHandle<I>? = null,
    secondaryLabel: Signal<String>? = null,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    headingLevel: Int = 2,
    modifier: StyleModifier = StyleModifier.Empty,
    footer: (TopologyScope.() -> Unit)? = null,
    body: (TopologyScope.() -> Unit)? = null,
): Bound<ActionHandle<I>> {
    requireNonBlankIfConstant(title) { "entityCard '$id' title must not be blank" }
    requireNonBlankIfConstant(primaryLabel) { "entityCard '$id' primaryLabel must not be blank" }
    if (secondaryAction != null) {
        require(secondaryLabel != null) {
            "entityCard '$id' secondaryLabel must not be null when secondaryAction is provided"
        }
        requireNonBlankIfConstant(secondaryLabel) {
            "entityCard '$id' secondaryLabel must not be blank when secondaryAction is provided"
        }
    }

    return renderEntityCardShell(
        id = id,
        title = title,
        subtitle = subtitle,
        statusLabel = statusLabel,
        statusTone = statusTone,
        progress = progress,
        progressLabel = progressLabel,
        progressMax = progressMax,
        progressSuffix = progressSuffix,
        tone = tone,
        headingLevel = headingLevel,
        modifier = modifier,
        body = body,
        hasFooter = true,
    ) {
        if (secondaryAction != null && secondaryLabel != null) {
            button(
                id = "$id.secondary",
                handle = secondaryAction,
                label = secondaryLabel,
                variant = ButtonVariant.Secondary.asSignal,
            )
        }
        val primaryReceipt = button(
            id = "$id.primary",
            handle = primaryAction,
            label = primaryLabel,
            variant = ButtonVariant.Primary.asSignal,
        )
        footer?.invoke(this)
        primaryReceipt
    }
}

/**
 * Informational [entityCard] overload without a required primary [ActionHandle], suitable for
 * read-only entity summaries or cards supplying custom controls via [footer] or [body].
 */
fun TopologyScope.entityCard(
    id: String,
    title: Signal<String>,
    subtitle: Signal<String>? = null,
    statusLabel: Signal<String>? = null,
    statusTone: Signal<BadgeTone> = BadgeTone.Info.asSignal,
    progress: Signal<Int>? = null,
    progressLabel: Signal<String> = "Progress".asSignal,
    progressMax: Signal<Int> = 100.asSignal,
    progressSuffix: Signal<String> = "%".asSignal,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    headingLevel: Int = 2,
    modifier: StyleModifier = StyleModifier.Empty,
    footer: (TopologyScope.() -> Unit)? = null,
    body: (TopologyScope.() -> Unit)? = null,
) {
    requireNonBlankIfConstant(title) { "entityCard '$id' title must not be blank" }

    renderEntityCardShell(
        id = id,
        title = title,
        subtitle = subtitle,
        statusLabel = statusLabel,
        statusTone = statusTone,
        progress = progress,
        progressLabel = progressLabel,
        progressMax = progressMax,
        progressSuffix = progressSuffix,
        tone = tone,
        headingLevel = headingLevel,
        modifier = modifier,
        body = body,
        hasFooter = footer != null,
    ) {
        footer?.invoke(this)
    }
}

private fun <R> TopologyScope.renderEntityCardShell(
    id: String,
    title: Signal<String>,
    subtitle: Signal<String>?,
    statusLabel: Signal<String>?,
    statusTone: Signal<BadgeTone>,
    progress: Signal<Int>?,
    progressLabel: Signal<String>,
    progressMax: Signal<Int>,
    progressSuffix: Signal<String>,
    tone: Signal<SurfaceTone>,
    headingLevel: Int,
    modifier: StyleModifier,
    body: (TopologyScope.() -> Unit)?,
    hasFooter: Boolean,
    footerSlot: TopologyScope.() -> R,
): R = cardFrame(
    id = id,
    tone = tone,
    padding = Space.Md,
    radius = Radii.Md,
    bordered = true,
    tag = "article",
    ariaLabel = title,
    stackGap = Space.Md,
    modifier = modifier,
) {
    cardHeader(
        id = id,
        title = title,
        subtitle = subtitle,
        headingLevel = headingLevel,
        wrap = false,
        trailing = statusLabel?.let { lbl ->
            {
                statusBadge(
                    id = "$id.status",
                    label = lbl,
                    tone = statusTone,
                )
            }
        },
    )

    if (body != null) {
        column(id = "$id.body", gap = Space.Sm, content = body)
    }

    if (progress != null) {
        progressBar(
            id = "$id.progress",
            label = progressLabel,
            value = progress,
            max = progressMax,
            suffix = progressSuffix,
            tone = statusTone,
        )
    }

    if (hasFooter) {
        actionFooterRow(id = id, content = footerSlot)
    } else {
        footerSlot()
    }
}

/**
 * Operational workflow card displaying a title, subtitle, reactive [statusBadge], reactive
 * [progressBar], and Handle-First primary (plus optional secondary) action buttons.
 *
 * Delegates directly to the domain-neutral [entityCard] generalization while preserving full
 * API and node-ID compatibility for existing callers and showcase projections. New domain-agnostic
 * features should prefer [entityCard].
 *
 * @param I Intent type dispatched by the bound [ActionHandle]s.
 * @param id Stable node identifier.
 * @param title Non-blank reactive card heading.
 * @param subtitle Reactive secondary descriptive subtitle (omitted if blank).
 * @param statusLabel Reactive status badge text signal.
 * @param statusTone Reactive semantic [BadgeTone] applied to both the status badge and progress bar.
 * @param progress Reactive integer completion percentage (`0..100`).
 * @param primaryAction Contract [ActionHandle] bound to the primary call-to-action button.
 * @param primaryLabel Non-blank reactive label for the primary action button.
 * @param secondaryAction Optional contract [ActionHandle] bound to a secondary button.
 * @param secondaryLabel Reactive label for [secondaryAction] (must be non-blank when [secondaryAction] is non-null).
 * @param modifier Token-governed [StyleModifier] overrides applied to the card surface.
 * @return [Bound] receipt confirming [primaryAction] was bound to the topology.
 */
fun <I : Any> TopologyScope.workstreamCard(
    id: String,
    title: Signal<String>,
    subtitle: Signal<String>,
    statusLabel: Signal<String>,
    statusTone: Signal<BadgeTone> = BadgeTone.Info.asSignal,
    progress: Signal<Int>,
    primaryAction: ActionHandle<I>,
    primaryLabel: Signal<String>,
    secondaryAction: ActionHandle<I>? = null,
    secondaryLabel: Signal<String>? = null,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ActionHandle<I>> = entityCard(
    id = id,
    title = title,
    subtitle = subtitle,
    statusLabel = statusLabel,
    statusTone = statusTone,
    progress = progress,
    progressLabel = "Progress".asSignal,
    progressMax = 100.asSignal,
    progressSuffix = "%".asSignal,
    primaryAction = primaryAction,
    primaryLabel = primaryLabel,
    secondaryAction = secondaryAction,
    secondaryLabel = secondaryLabel,
    modifier = modifier,
)

// -----------------------------------------------------------------------------
// Command Bar & Command Palette (Cmd+K Modal)
// -----------------------------------------------------------------------------

/**
 * Search-and-action command bar rendered inside a `<search>` landmark surface, binding a
 * [TextFieldHandle] via [textInput] alongside optional [ActionSpec] buttons.
 *
 * @param I Intent type dispatched by the bound handles.
 * @param id Stable node identifier.
 * @param searchHandle Contract [TextFieldHandle] bound to the search input.
 * @param searchLabel Non-blank reactive accessible field label for the search input.
 * @param searchPlaceholder Reactive placeholder hint shown inside the search input.
 * @param actions Optional [ActionSpec] action buttons rendered alongside the search input.
 * @param modifier Token-governed [StyleModifier] overrides applied to the search bar surface.
 * @return [Bound] receipt confirming [searchHandle] was bound to the topology.
 * @throws IllegalArgumentException if [searchLabel] is constant and blank.
 */
fun <I : Any> TopologyScope.commandBar(
    id: String,
    searchHandle: TextFieldHandle<I>,
    searchLabel: Signal<String> = "Filter".asSignal,
    searchPlaceholder: Signal<String> = "Search...".asSignal,
    actions: List<ActionSpec<I>> = emptyList(),
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<TextFieldHandle<I>> {
    requireNonBlankIfConstant(searchLabel) { "commandBar '$id' searchLabel must not be blank" }

    return surface(
        id = id,
        tone = SurfaceTone.Surface2.asSignal,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "search",
        ariaLabel = searchLabel,
        modifier = modifier,
    ) {
        row(
            id = "$id.row",
            gap = Space.Md,
            align = FlexAlign.End,
            justify = FlexJustify.Between,
            wrap = true,
        ) {
            val searchReceipt = textInput(
                id = "$id.search",
                handle = searchHandle,
                label = searchLabel,
                placeholder = searchPlaceholder,
                kind = InputKind.Search,
            )
            if (actions.isNotEmpty()) {
                actionButtonRow(
                    id = "$id.actions",
                    actions = actions,
                    itemIdPrefix = id,
                    justify = FlexJustify.Start,
                )
            }
            searchReceipt
        }
    }
}

/**
 * Single executable command descriptor displayed inside [commandPalette].
 *
 * @property id Stable unique command identifier (used as [ListHandle.keyOf]).
 * @property title Non-blank human-readable command label (e.g., `"Deploy Canary"`).
 * @property category Optional grouping badge label (e.g., `"Navigation"`, `"Release"`).
 * @property description Optional concise description explaining what the command does.
 * @property shortcut Optional keyboard shortcut hint rendered in `<kbd>` (e.g., `"G D"`).
 * @property tone Semantic [BadgeTone] applied to the optional [category] badge.
 * @throws IllegalArgumentException if [id] or [title] is blank.
 */
data class CommandItem(
    val id: String,
    val title: String,
    val category: String? = null,
    val description: String? = null,
    val shortcut: String? = null,
    val tone: BadgeTone = BadgeTone.Neutral,
) {
    init {
        require(id.isNotBlank()) { "CommandItem.id must not be blank" }
        require(title.isNotBlank()) { "CommandItem.title must not be blank" }
    }
}

/**
 * Per-item [BlokContract] for commands inside [commandPalette], declaring the contract-bound
 * [execute] [ActionHandle] triggered when a command row is activated.
 *
 * @param I Intent type dispatched when the command executes.
 * @param commandId Stable command identifier used in the handle ID (`"command.<commandId>.execute"`).
 * @param description Human-readable description for audits and agent inspection.
 * @param additionalEnabled Optional extra enabled gate combined with auto-derived `SimulatedGuard`.
 * @param onExecute Factory producing the intent to dispatch when this command is run.
 */
open class CommandItemContract<I : Any>(
    commandId: String,
    description: String = "",
    additionalEnabled: Signal<Boolean>? = null,
    onExecute: () -> I,
) : BlokContract() {
    /** Contract [ActionHandle] bound to this command's run button inside [commandPalette]. */
    val execute: ActionHandle<I> = action(
        id = "command.$commandId.execute",
        additionalEnabled = additionalEnabled,
        description = description.ifBlank { "Execute command $commandId" },
        intent = onExecute,
    )
}

/**
 * Keyboard-friendly `Cmd+K` command palette modal composed strictly from `:blok-primitives`
 * [dialog] ([OverlayHandle]), [textInput] ([TextFieldHandle]), [scrollBox], and [keyed]
 * ([ListHandle] of [CommandItem] with per-command [CommandItemContract] `ActionHandle`s).
 *
 * @param I Intent type dispatched by the overlay, search, close, and command execute handles.
 * @param id Stable node identifier for the `<dialog>` element.
 * @param overlayHandle Contract [OverlayHandle] controlling open/close state of the palette modal.
 * @param searchHandle Contract [TextFieldHandle] bound to the live command search input.
 * @param resultsHandle Contract [ListHandle] providing filtered [CommandItem]s and per-item
 *   [CommandItemContract] execution handles.
 * @param title Non-blank reactive accessible dialog title (defaults to `"Command Palette"`).
 * @param searchLabel Non-blank reactive label for the search input (defaults to `"Search commands"`).
 * @param searchPlaceholder Reactive placeholder hint shown inside the search input.
 * @param shortcutHint Optional reactive keyboard shortcut cap displayed in the header (defaults to `"Cmd+K"`).
 * @param closeAction Optional contract [ActionHandle] bound to an explicit dismiss button.
 * @param closeLabel Visible reactive label for [closeAction] (defaults to `"Close"`).
 * @param emptyText Message displayed when no commands match the current search query.
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<dialog>`.
 * @return [Bound] receipt confirming [overlayHandle] was bound to the topology.
 * @throws IllegalArgumentException if [title], [searchLabel], or [closeLabel] (when [closeAction]
 *   is non-null) is constant and blank.
 */
fun <I : Any> TopologyScope.commandPalette(
    id: String,
    overlayHandle: OverlayHandle<I>,
    searchHandle: TextFieldHandle<I>,
    resultsHandle: ListHandle<CommandItem, CommandItemContract<I>>,
    title: Signal<String> = "Command Palette".asSignal,
    searchLabel: Signal<String> = "Search commands".asSignal,
    searchPlaceholder: Signal<String> = "Type a command or search...".asSignal,
    shortcutHint: Signal<String> = "Cmd+K".asSignal,
    closeAction: ActionHandle<I>? = null,
    closeLabel: Signal<String> = "Close".asSignal,
    emptyText: String = "No matching commands.",
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<OverlayHandle<I>> {
    requireNonBlankIfConstant(title) { "commandPalette '$id' title must not be blank" }
    requireNonBlankIfConstant(searchLabel) { "commandPalette '$id' searchLabel must not be blank" }
    if (closeAction != null) {
        requireNonBlankIfConstant(closeLabel) { "commandPalette '$id' closeLabel must not be blank" }
    }

    return dialog(
        id = id,
        handle = overlayHandle,
        title = title,
        modifier = StyleModifier.Empty.container("command-palette").then(modifier),
    ) {
        column(id = "$id.stack", gap = Space.Md) {
            cardHeader(
                id = id,
                title = title,
                headingLevel = 2,
                trailing = {
                    row(
                        id = "$id.header.controls",
                        gap = Space.Sm,
                        align = FlexAlign.Center,
                    ) {
                        showWhen(
                            id = "$id.shortcut.show",
                            condition = shortcutHint.map { it.isNotBlank() },
                        ) {
                            inlineText(
                                id = "$id.shortcut",
                                emphasis = TextEmphasis.Caption,
                                tone = TextTone.Secondary,
                                tag = "span",
                            ) {
                                kbd(shortcutHint)
                            }
                        }
                        if (closeAction != null) {
                            button(
                                id = "$id.close",
                                handle = closeAction,
                                label = closeLabel,
                                variant = ButtonVariant.Ghost.asSignal,
                                accessibleLabel = combine(closeLabel, title) { close, t -> "$close $t" },
                            )
                        }
                    }
                },
            )

            textInput(
                id = "$id.search",
                handle = searchHandle,
                label = searchLabel,
                placeholder = searchPlaceholder,
                kind = InputKind.Search,
            )

            divider(id = "$id.divider")

            scrollBox(
                id = "$id.results.scroll",
                maxBlockSize = Rem(22.0),
                axis = ScrollAxis.Block,
            ) {
                keyed(
                    id = "$id.results",
                    handle = resultsHandle,
                    layout = LayoutKind.Stack,
                    emptyText = emptyText,
                ) { key, itemSignal, itemContract ->
                    surface(
                        id = "$id.cmd.$key",
                        tone = SurfaceTone.Surface1.asSignal,
                        padding = Space.Sm,
                        radius = Radii.Sm,
                        bordered = true,
                        tag = "div",
                    ) {
                        row(
                            id = "$id.cmd.$key.row",
                            gap = Space.Sm,
                            align = FlexAlign.Center,
                            justify = FlexJustify.Between,
                            wrap = true,
                        ) {
                            column(id = "$id.cmd.$key.meta", gap = Space.Xs) {
                                row(
                                    id = "$id.cmd.$key.top",
                                    gap = Space.Xs,
                                    align = FlexAlign.Center,
                                    wrap = true,
                                ) {
                                    text(
                                        id = "$id.cmd.$key.title",
                                        content = itemSignal.map { it.title },
                                        tone = TextTone.Primary,
                                        emphasis = TextEmphasis.Label,
                                        tag = "span",
                                    )
                                    showWhen(
                                        id = "$id.cmd.$key.cat.wrap",
                                        condition = itemSignal.map { !it.category.isNullOrBlank() },
                                    ) {
                                        statusBadge(
                                            id = "$id.cmd.$key.cat",
                                            label = itemSignal.map { it.category.orEmpty() },
                                            tone = itemSignal.map { it.tone },
                                        )
                                    }
                                }
                                showWhen(
                                    id = "$id.cmd.$key.desc.wrap",
                                    condition = itemSignal.map { !it.description.isNullOrBlank() },
                                ) {
                                    text(
                                        id = "$id.cmd.$key.desc",
                                        content = itemSignal.map { it.description.orEmpty() },
                                        tone = TextTone.Secondary,
                                        emphasis = TextEmphasis.Caption,
                                        tag = "p",
                                    )
                                }
                            }
                            row(
                                id = "$id.cmd.$key.actions",
                                gap = Space.Sm,
                                align = FlexAlign.Center,
                            ) {
                                showWhen(
                                    id = "$id.cmd.$key.shortcut.wrap",
                                    condition = itemSignal.map { !it.shortcut.isNullOrBlank() },
                                ) {
                                    inlineText(
                                        id = "$id.cmd.$key.shortcut",
                                        emphasis = TextEmphasis.Caption,
                                        tone = TextTone.Secondary,
                                        tag = "span",
                                    ) {
                                        kbd(itemSignal.map { it.shortcut.orEmpty() })
                                    }
                                }
                                button(
                                    id = "$id.cmd.$key.run",
                                    handle = itemContract.execute,
                                    label = "Run".asSignal,
                                    variant = ButtonVariant.Secondary.asSignal,
                                    accessibleLabel = itemSignal.map { "Run ${it.title}" },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Split Pane & Drawer Sheet
// -----------------------------------------------------------------------------

/**
 * Responsive container-query two-pane inspector layout pairing a primary `<section>` workspace
 * with a complementary `<aside>` detail/inspector pane.
 *
 * @param id Stable node identifier.
 * @param primaryLabel Non-blank reactive `aria-label` for the primary workspace pane.
 * @param detailLabel Non-blank reactive `aria-label` for the complementary `<aside>` inspector pane.
 * @param detailOpen Optional reactive visibility signal toggling the detail pane via [showWhen].
 * @param minPaneWidth Minimum inline track width before collapsing to a single column (defaults to `20rem`).
 * @param gap Spacing token separating the two panes.
 * @param padding Logical padding applied inside each pane.
 * @param primaryTone Reactive semantic [SurfaceTone] for the primary pane surface.
 * @param detailTone Reactive semantic [SurfaceTone] for the detail inspector `<aside>`.
 * @param containerName Non-blank CSS container query name (defaults to `"split-pane"`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer [containerBox].
 * @param primary Child topology builder populating the primary workspace pane.
 * @param detail Child topology builder populating the complementary inspector pane.
 * @throws IllegalArgumentException if [primaryLabel], [detailLabel], or [containerName] is blank.
 */
fun TopologyScope.splitPane(
    id: String,
    primaryLabel: Signal<String> = "Primary content".asSignal,
    detailLabel: Signal<String> = "Detail inspector".asSignal,
    detailOpen: Signal<Boolean>? = null,
    minPaneWidth: LengthToken = Rem(20.0),
    gap: LengthToken = Space.Md,
    padding: LengthToken = Space.Md,
    primaryTone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    detailTone: Signal<SurfaceTone> = SurfaceTone.Surface2.asSignal,
    containerName: String = "split-pane",
    modifier: StyleModifier = StyleModifier.Empty,
    primary: TopologyScope.() -> Unit,
    detail: TopologyScope.() -> Unit,
) {
    requireNonBlankIfConstant(primaryLabel) { "splitPane '$id' primaryLabel must not be blank" }
    requireNonBlankIfConstant(detailLabel) { "splitPane '$id' detailLabel must not be blank" }
    require(containerName.isNotBlank()) { "splitPane '$id' containerName must not be blank" }

    containerBox(
        id = id,
        containerName = containerName,
        modifier = modifier,
    ) {
        grid(
            id = "$id.grid",
            columns = RepeatAutoFit(minPaneWidth),
            gap = gap,
            align = FlexAlign.Stretch,
        ) {
            surface(
                id = "$id.primary",
                tone = primaryTone,
                padding = padding,
                radius = Radii.Md,
                bordered = true,
                tag = "section",
                ariaLabel = primaryLabel,
                content = primary,
            )
            if (detailOpen != null) {
                showWhen(
                    id = "$id.detail.toggle",
                    condition = detailOpen,
                ) {
                    aside(
                        id = "$id.detail",
                        ariaLabel = detailLabel,
                        tone = detailTone,
                        padding = padding,
                        content = detail,
                    )
                }
            } else {
                aside(
                    id = "$id.detail",
                    ariaLabel = detailLabel,
                    tone = detailTone,
                    padding = padding,
                    content = detail,
                )
            }
        }
    }
}

/**
 * Logical edge placement for [drawerSheet] overlays.
 */
enum class DrawerPlacement {
    /** Anchored to the inline-end edge (`inset-inline-end`) on desktop, collapsing to a bottom sheet on narrow viewports. */
    End,

    /** Anchored to the inline-start edge (`inset-inline-start`) on desktop. */
    Start,

    /** Anchored to the block-end edge as a `dvh`-safe bottom sheet across viewports. */
    Bottom,
}

/**
 * Slide-over drawer and mobile-safe bottom sheet built atop the native `<dialog>` [dialog]
 * primitive bound to an [OverlayHandle].
 *
 * @param I Intent type dispatched by [handle] and optional [closeAction].
 * @param id Stable node identifier for the `<dialog>` element.
 * @param handle Contract [OverlayHandle] controlling open/close state.
 * @param title Non-blank reactive accessible drawer title rendered in the header.
 * @param subtitle Optional reactive supporting description displayed below [title].
 * @param placement Logical edge placement ([DrawerPlacement.End] by default).
 * @param closeAction Optional contract [ActionHandle] bound to an explicit dismiss button.
 * @param closeLabel Reactive visible label for [closeAction] (defaults to `"Close"`).
 * @param modifier Token-governed [StyleModifier] overrides composed onto the `<dialog>`.
 * @param footer Optional footer topology builder for pinned sheet actions.
 * @param content Scrollable body topology builder rendered inside the `dvh`-safe [scrollBox].
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [title] or [closeLabel] (when [closeAction] is non-null) is constant and blank.
 */
fun <I : Any> TopologyScope.drawerSheet(
    id: String,
    handle: OverlayHandle<I>,
    title: Signal<String>,
    subtitle: Signal<String>? = null,
    placement: DrawerPlacement = DrawerPlacement.End,
    closeAction: ActionHandle<I>? = null,
    closeLabel: Signal<String> = "Close".asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
    footer: (TopologyScope.() -> Unit)? = null,
    content: TopologyScope.() -> Unit,
): Bound<OverlayHandle<I>> {
    requireNonBlankIfConstant(title) { "drawerSheet '$id' title must not be blank" }
    if (closeAction != null) {
        requireNonBlankIfConstant(closeLabel) { "drawerSheet '$id' closeLabel must not be blank" }
    }

    val drawerContainerName = "drawer-${placement.name.lowercase()}"
    val sheetModifier = StyleModifier.Empty.container(drawerContainerName).then(modifier)

    return dialog(
        id = id,
        handle = handle,
        title = title,
        modifier = sheetModifier,
    ) {
        column(id = "$id.stack", gap = Space.Md) {
            cardHeader(
                id = id,
                title = title,
                subtitle = subtitle,
                headingLevel = 2,
                trailing = closeAction?.let { actionHandle ->
                    {
                        button(
                            id = "$id.close",
                            handle = actionHandle,
                            label = closeLabel,
                            variant = ButtonVariant.Ghost.asSignal,
                            accessibleLabel = combine(closeLabel, title) { close, t -> "$close $t" },
                        )
                    }
                },
            )

            divider(id = "$id.header.divider")

            scrollBox(
                id = "$id.body",
                maxBlockSize = Dvh(72.0),
                axis = ScrollAxis.Block,
                padding = Space.Xs,
                content = content,
            )

            if (footer != null) {
                actionFooterRow(
                    id = id,
                    dividerId = "$id.footer.divider",
                    rowId = "$id.footer",
                    content = footer,
                )
            }
        }
    }
}
