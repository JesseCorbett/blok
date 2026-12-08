package dev.blok.components

import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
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
import dev.blok.primitives.heading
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
 * [column], [row], [heading], [text], [divider], [button], [statusBadge], and [progressBar].
 *
 * Displays a structured header (title, optional subtitle, optional reactive [statusBadge]),
 * an optional custom [body] topology slot, an optional reactive [progressBar], and a Handle-First
 * action footer binding [primaryAction] alongside optional [secondaryAction] and [footer] controls.
 *
 * @param I Intent type dispatched by the bound [ActionHandle]s.
 * @param id Stable node identifier.
 * @param title Non-blank card heading.
 * @param subtitle Optional secondary descriptive subtitle (omitted when null or blank).
 * @param statusLabel Optional reactive status badge text signal.
 * @param statusTone Semantic [BadgeTone] applied to the status badge and optional progress bar.
 * @param progress Optional reactive integer progress value (`0..progressMax`).
 * @param progressLabel Accessible label for the optional progress bar (defaults to `"Progress"`).
 * @param progressMax Maximum scale value for [progress] (defaults to `100`).
 * @param progressSuffix Unit suffix appended to the progress readout (defaults to `"%"`).
 * @param primaryAction Contract [ActionHandle] bound to the primary call-to-action button.
 * @param primaryLabel Non-blank label for [primaryAction].
 * @param secondaryAction Optional contract [ActionHandle] bound to a secondary button.
 * @param secondaryLabel Label for [secondaryAction] (must be non-blank when [secondaryAction] is non-null).
 * @param tone Semantic [SurfaceTone] establishing the card surface context.
 * @param headingLevel Semantic heading rank (`1..6`, defaults to `2`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the card surface.
 * @param footer Optional extra controls rendered inside the footer action row.
 * @param body Optional custom body topology slot rendered between the header and progress/footer.
 * @return [Bound] receipt confirming [primaryAction] was bound to the topology.
 * @throws IllegalArgumentException if [title] or [primaryLabel] is blank, or if [secondaryAction]
 *   is provided with a null or blank [secondaryLabel].
 */
fun <I : Any> TopologyScope.entityCard(
    id: String,
    title: String,
    subtitle: String? = null,
    statusLabel: Signal<String>? = null,
    statusTone: BadgeTone = BadgeTone.Info,
    progress: Signal<Int>? = null,
    progressLabel: String = "Progress",
    progressMax: Int = 100,
    progressSuffix: String = "%",
    primaryAction: ActionHandle<I>,
    primaryLabel: String,
    secondaryAction: ActionHandle<I>? = null,
    secondaryLabel: String? = null,
    tone: SurfaceTone = SurfaceTone.Surface1,
    headingLevel: Int = 2,
    modifier: StyleModifier = StyleModifier.Empty,
    footer: (TopologyScope.() -> Unit)? = null,
    body: (TopologyScope.() -> Unit)? = null,
): Bound<ActionHandle<I>> {
    require(title.isNotBlank()) { "entityCard '$id' title must not be blank" }
    require(primaryLabel.isNotBlank()) { "entityCard '$id' primaryLabel must not be blank" }
    if (secondaryAction != null) {
        require(!secondaryLabel.isNullOrBlank()) {
            "entityCard '$id' secondaryLabel must not be blank when secondaryAction is provided"
        }
    }

    var primaryReceipt: Bound<ActionHandle<I>>? = null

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
        footerSlot = {
            if (secondaryAction != null && secondaryLabel != null) {
                button(
                    id = "$id.secondary",
                    handle = secondaryAction,
                    label = secondaryLabel,
                    variant = ButtonVariant.Secondary,
                )
            }
            primaryReceipt = button(
                id = "$id.primary",
                handle = primaryAction,
                label = primaryLabel,
                variant = ButtonVariant.Primary,
            )
            footer?.invoke(this)
        },
    )

    return checkNotNull(primaryReceipt) { "entityCard '$id' failed to bind primaryAction" }
}

/**
 * Informational [entityCard] overload without a required primary [ActionHandle], suitable for
 * read-only entity summaries or cards supplying custom controls via [footer] or [body].
 *
 * @param id Stable node identifier.
 * @param title Non-blank card heading.
 * @param subtitle Optional secondary descriptive subtitle.
 * @param statusLabel Optional reactive status badge text signal.
 * @param statusTone Semantic [BadgeTone] applied to the status badge and optional progress bar.
 * @param progress Optional reactive integer progress value (`0..progressMax`).
 * @param progressLabel Accessible label for the optional progress bar.
 * @param progressMax Maximum scale value for [progress].
 * @param progressSuffix Unit suffix appended to the progress readout.
 * @param tone Semantic [SurfaceTone] establishing the card surface context.
 * @param headingLevel Semantic heading rank (`1..6`, defaults to `2`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the card surface.
 * @param footer Optional custom footer topology builder.
 * @param body Optional custom body topology builder.
 * @throws IllegalArgumentException if [title] is blank.
 */
fun TopologyScope.entityCard(
    id: String,
    title: String,
    subtitle: String? = null,
    statusLabel: Signal<String>? = null,
    statusTone: BadgeTone = BadgeTone.Info,
    progress: Signal<Int>? = null,
    progressLabel: String = "Progress",
    progressMax: Int = 100,
    progressSuffix: String = "%",
    tone: SurfaceTone = SurfaceTone.Surface1,
    headingLevel: Int = 2,
    modifier: StyleModifier = StyleModifier.Empty,
    footer: (TopologyScope.() -> Unit)? = null,
    body: (TopologyScope.() -> Unit)? = null,
) {
    require(title.isNotBlank()) { "entityCard '$id' title must not be blank" }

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
        footerSlot = footer,
    )
}

private fun TopologyScope.renderEntityCardShell(
    id: String,
    title: String,
    subtitle: String?,
    statusLabel: Signal<String>?,
    statusTone: BadgeTone,
    progress: Signal<Int>?,
    progressLabel: String,
    progressMax: Int,
    progressSuffix: String,
    tone: SurfaceTone,
    headingLevel: Int,
    modifier: StyleModifier,
    body: (TopologyScope.() -> Unit)?,
    footerSlot: (TopologyScope.() -> Unit)?,
) {
    val secondaryTone = secondaryTextToneFor(tone)

    surface(
        id = id,
        tone = tone,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "article",
        ariaLabel = title,
        modifier = modifier,
    ) {
        column(id = "$id.stack", gap = Space.Md) {
            row(
                id = "$id.header",
                gap = Space.Sm,
                align = FlexAlign.Center,
                justify = FlexJustify.Between,
            ) {
                column(id = "$id.titles", gap = Space.Xs) {
                    heading(
                        id = "$id.title",
                        level = headingLevel,
                        text = title,
                        tone = TextTone.Primary,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        text(
                            id = "$id.subtitle",
                            content = subtitle,
                            tone = secondaryTone,
                            emphasis = TextEmphasis.Caption,
                            tag = "p",
                        )
                    }
                }
                if (statusLabel != null) {
                    statusBadge(
                        id = "$id.status",
                        label = statusLabel,
                        tone = statusTone,
                    )
                }
            }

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

            if (footerSlot != null) {
                divider(id = "$id.divider")

                row(
                    id = "$id.actions",
                    gap = Space.Sm,
                    align = FlexAlign.Center,
                    justify = FlexJustify.End,
                    wrap = true,
                    content = footerSlot,
                )
            }
        }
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
 * @param title Non-blank card heading.
 * @param subtitle Secondary descriptive subtitle (omitted if blank).
 * @param statusLabel Reactive status badge text signal.
 * @param statusTone Semantic [BadgeTone] applied to both the status badge and progress bar.
 * @param progress Reactive integer completion percentage (`0..100`).
 * @param primaryAction Contract [ActionHandle] bound to the primary call-to-action button.
 * @param primaryLabel Non-blank label for the primary action button.
 * @param secondaryAction Optional contract [ActionHandle] bound to a secondary button.
 * @param secondaryLabel Label for [secondaryAction] (must be non-blank when [secondaryAction] is non-null).
 * @param modifier Token-governed [StyleModifier] overrides applied to the card surface.
 * @return [Bound] receipt confirming [primaryAction] was bound to the topology.
 * @throws IllegalArgumentException if [title] or [primaryLabel] is blank, or if [secondaryAction]
 *   is provided with a null or blank [secondaryLabel].
 */
fun <I : Any> TopologyScope.workstreamCard(
    id: String,
    title: String,
    subtitle: String,
    statusLabel: Signal<String>,
    statusTone: BadgeTone = BadgeTone.Info,
    progress: Signal<Int>,
    primaryAction: ActionHandle<I>,
    primaryLabel: String,
    secondaryAction: ActionHandle<I>? = null,
    secondaryLabel: String? = null,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ActionHandle<I>> = entityCard(
    id = id,
    title = title,
    subtitle = subtitle.takeIf { it.isNotBlank() },
    statusLabel = statusLabel,
    statusTone = statusTone,
    progress = progress,
    progressLabel = "Progress",
    progressMax = 100,
    progressSuffix = "%",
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
 * [TextFieldHandle] via [textInput] alongside optional [ActionHandle] buttons.
 *
 * @param I Intent type dispatched by the bound handles.
 * @param id Stable node identifier.
 * @param searchHandle Contract [TextFieldHandle] bound to the search input.
 * @param searchLabel Non-blank accessible field label for the search input.
 * @param searchPlaceholder Placeholder hint shown inside the search input.
 * @param actions Optional `(handle, label)` action buttons rendered alongside the search input.
 * @param modifier Token-governed [StyleModifier] overrides applied to the search bar surface.
 * @return [Bound] receipt confirming [searchHandle] was bound to the topology.
 * @throws IllegalArgumentException if [searchLabel] is blank.
 */
fun <I : Any> TopologyScope.commandBar(
    id: String,
    searchHandle: TextFieldHandle<I>,
    searchLabel: String = "Filter",
    searchPlaceholder: String = "Search...",
    actions: List<Pair<ActionHandle<I>, String>> = emptyList(),
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<TextFieldHandle<I>> {
    var searchReceipt: Bound<TextFieldHandle<I>>? = null

    surface(
        id = id,
        tone = SurfaceTone.Surface2,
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
            searchReceipt = textInput(
                id = "$id.search",
                handle = searchHandle,
                label = searchLabel,
                placeholder = searchPlaceholder,
                kind = InputKind.Search,
            )
            if (actions.isNotEmpty()) {
                row(
                    id = "$id.actions",
                    gap = Space.Sm,
                    align = FlexAlign.Center,
                    wrap = true,
                ) {
                    actions.forEachIndexed { index, (handle, label) ->
                        val variant = if (index == 0) ButtonVariant.Primary else ButtonVariant.Secondary
                        button(
                            id = "$id.action.$index",
                            handle = handle,
                            label = label,
                            variant = variant,
                        )
                    }
                }
            }
        }
    }

    return checkNotNull(searchReceipt) { "commandBar '$id' failed to bind searchHandle" }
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
 * Because [execute] is registered on this per-item contract, [dev.blok.spec.SemanticAuditor]
 * verifies bijective binding for every command row and automatically attaches MVCC
 * `SimulatedGuard` evaluation when instantiated via [ListHandle].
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
 * @param title Non-blank accessible dialog title (defaults to `"Command Palette"`).
 * @param searchLabel Non-blank label for the search input (defaults to `"Search commands"`).
 * @param searchPlaceholder Placeholder hint shown inside the search input.
 * @param shortcutHint Optional keyboard shortcut cap displayed in the header (defaults to `"Cmd+K"`).
 * @param closeAction Optional contract [ActionHandle] bound to an explicit dismiss button.
 * @param closeLabel Visible label for [closeAction] (defaults to `"Close"`).
 * @param emptyText Message displayed when no commands match the current search query.
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<dialog>`.
 * @return [Bound] receipt confirming [overlayHandle] was bound to the topology.
 * @throws IllegalArgumentException if [title], [searchLabel], or [closeLabel] (when [closeAction]
 *   is non-null) is blank.
 */
fun <I : Any> TopologyScope.commandPalette(
    id: String,
    overlayHandle: OverlayHandle<I>,
    searchHandle: TextFieldHandle<I>,
    resultsHandle: ListHandle<CommandItem, CommandItemContract<I>>,
    title: String = "Command Palette",
    searchLabel: String = "Search commands",
    searchPlaceholder: String = "Type a command or search...",
    shortcutHint: String = "Cmd+K",
    closeAction: ActionHandle<I>? = null,
    closeLabel: String = "Close",
    emptyText: String = "No matching commands.",
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<OverlayHandle<I>> {
    require(title.isNotBlank()) { "commandPalette '$id' title must not be blank" }
    require(searchLabel.isNotBlank()) { "commandPalette '$id' searchLabel must not be blank" }
    if (closeAction != null) {
        require(closeLabel.isNotBlank()) { "commandPalette '$id' closeLabel must not be blank" }
    }

    return dialog(
        id = id,
        handle = overlayHandle,
        title = title,
        modifier = StyleModifier.Empty.container("command-palette").then(modifier),
    ) {
        column(id = "$id.stack", gap = Space.Md) {
            row(
                id = "$id.header",
                gap = Space.Sm,
                align = FlexAlign.Center,
                justify = FlexJustify.Between,
                wrap = true,
            ) {
                heading(
                    id = "$id.title",
                    level = 2,
                    text = title,
                    tone = TextTone.Primary,
                )
                row(
                    id = "$id.header.controls",
                    gap = Space.Sm,
                    align = FlexAlign.Center,
                ) {
                    if (shortcutHint.isNotBlank()) {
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
                            variant = ButtonVariant.Ghost,
                            accessibleLabel = constSignal("$closeLabel $title"),
                        )
                    }
                }
            }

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
                    val initialTone = itemSignal.currentUntracked().tone
                    surface(
                        id = "$id.cmd.$key",
                        tone = SurfaceTone.Surface1,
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
                                            tone = initialTone,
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
                                    label = "Run",
                                    variant = ButtonVariant.Secondary,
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
 * Uses [containerBox] and [RepeatAutoFit] so the two panes sit side-by-side when inline width
 * accommodates both tracks and collapse cleanly into a single stacked column on narrow viewports
 * without horizontal overflow.
 *
 * @param id Stable node identifier.
 * @param primaryLabel Non-blank accessible `aria-label` for the primary workspace pane.
 * @param detailLabel Non-blank accessible `aria-label` for the complementary `<aside>` inspector pane.
 * @param detailOpen Optional reactive visibility signal toggling the detail pane via [showWhen].
 * @param minPaneWidth Minimum inline track width before collapsing to a single column (defaults to `20rem`).
 * @param gap Spacing token separating the two panes.
 * @param padding Logical padding applied inside each pane.
 * @param primaryTone Semantic [SurfaceTone] for the primary pane surface.
 * @param detailTone Semantic [SurfaceTone] for the detail inspector `<aside>`.
 * @param containerName Non-blank CSS container query name (defaults to `"split-pane"`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer [containerBox].
 * @param primary Child topology builder populating the primary workspace pane.
 * @param detail Child topology builder populating the complementary inspector pane.
 * @throws IllegalArgumentException if [primaryLabel], [detailLabel], or [containerName] is blank.
 */
fun TopologyScope.splitPane(
    id: String,
    primaryLabel: String = "Primary content",
    detailLabel: String = "Detail inspector",
    detailOpen: Signal<Boolean>? = null,
    minPaneWidth: LengthToken = Rem(20.0),
    gap: LengthToken = Space.Md,
    padding: LengthToken = Space.Md,
    primaryTone: SurfaceTone = SurfaceTone.Surface1,
    detailTone: SurfaceTone = SurfaceTone.Surface2,
    containerName: String = "split-pane",
    modifier: StyleModifier = StyleModifier.Empty,
    primary: TopologyScope.() -> Unit,
    detail: TopologyScope.() -> Unit,
) {
    require(primaryLabel.isNotBlank()) { "splitPane '$id' primaryLabel must not be blank" }
    require(detailLabel.isNotBlank()) { "splitPane '$id' detailLabel must not be blank" }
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
 * Uses a named CSS container (`drawer-end`, `drawer-start`, or `drawer-bottom`) and a
 * `dvh`-bounded [scrollBox] body (`72dvh`, zero raw `vh` units) so tall filter forms and entity
 * inspectors scroll smoothly within mobile and desktop viewports while keeping header and footer
 * actions pinned in place.
 *
 * @param I Intent type dispatched by [handle] and optional [closeAction].
 * @param id Stable node identifier for the `<dialog>` element.
 * @param handle Contract [OverlayHandle] controlling open/close state.
 * @param title Non-blank accessible drawer title rendered in the header.
 * @param subtitle Optional supporting description displayed below [title].
 * @param placement Logical edge placement ([DrawerPlacement.End] by default).
 * @param closeAction Optional contract [ActionHandle] bound to an explicit dismiss button.
 * @param closeLabel Visible label for [closeAction] (defaults to `"Close"`).
 * @param modifier Token-governed [StyleModifier] overrides composed onto the `<dialog>`.
 * @param footer Optional footer topology builder for pinned sheet actions.
 * @param content Scrollable body topology builder rendered inside the `dvh`-safe [scrollBox].
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [title] is blank or [closeAction] has a blank [closeLabel].
 */
fun <I : Any> TopologyScope.drawerSheet(
    id: String,
    handle: OverlayHandle<I>,
    title: String,
    subtitle: String? = null,
    placement: DrawerPlacement = DrawerPlacement.End,
    closeAction: ActionHandle<I>? = null,
    closeLabel: String = "Close",
    modifier: StyleModifier = StyleModifier.Empty,
    footer: (TopologyScope.() -> Unit)? = null,
    content: TopologyScope.() -> Unit,
): Bound<OverlayHandle<I>> {
    require(title.isNotBlank()) { "drawerSheet '$id' title must not be blank" }
    if (closeAction != null) {
        require(closeLabel.isNotBlank()) { "drawerSheet '$id' closeLabel must not be blank" }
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
            row(
                id = "$id.header",
                gap = Space.Sm,
                align = FlexAlign.Center,
                justify = FlexJustify.Between,
                wrap = true,
            ) {
                column(id = "$id.titles", gap = Space.Xs) {
                    heading(
                        id = "$id.title",
                        level = 2,
                        text = title,
                        tone = TextTone.Primary,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        text(
                            id = "$id.subtitle",
                            content = subtitle,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                            tag = "p",
                        )
                    }
                }
                if (closeAction != null) {
                    button(
                        id = "$id.close",
                        handle = closeAction,
                        label = closeLabel,
                        variant = ButtonVariant.Ghost,
                        accessibleLabel = constSignal("$closeLabel $title"),
                    )
                }
            }

            divider(id = "$id.header.divider")

            scrollBox(
                id = "$id.body",
                maxBlockSize = Dvh(72.0),
                axis = ScrollAxis.Block,
                padding = Space.Xs,
                content = content,
            )

            if (footer != null) {
                divider(id = "$id.footer.divider")
                row(
                    id = "$id.footer",
                    gap = Space.Sm,
                    align = FlexAlign.Center,
                    justify = FlexJustify.End,
                    wrap = true,
                    content = footer,
                )
            }
        }
    }
}
