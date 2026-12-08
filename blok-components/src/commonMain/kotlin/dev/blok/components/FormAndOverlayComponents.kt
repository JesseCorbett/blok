package dev.blok.components

import dev.blok.chronicle.Signal
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.BooleanFieldHandle
import dev.blok.contract.Bound
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.FormHandle
import dev.blok.contract.ListHandle
import dev.blok.contract.OverlayHandle
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.LivePoliteness
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.column
import dev.blok.primitives.dialog
import dev.blok.primitives.divider
import dev.blok.primitives.form
import dev.blok.primitives.heading
import dev.blok.primitives.keyed
import dev.blok.primitives.liveRegion
import dev.blok.primitives.popover
import dev.blok.primitives.row
import dev.blok.primitives.section
import dev.blok.primitives.selectField
import dev.blok.primitives.showWhen
import dev.blok.primitives.spacer
import dev.blok.primitives.surface
import dev.blok.primitives.svg
import dev.blok.primitives.switchToggle
import dev.blok.primitives.text
import dev.blok.primitives.visuallyHidden
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.Radii
import dev.blok.style.Rem
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceLayer
import dev.blok.style.SurfaceTone
import dev.blok.topology.HeadingSectionScope
import dev.blok.topology.LayoutKind
import dev.blok.topology.TopologyScope

/**
 * Semantic urgency tone for transient notification items in [toastStack] and [notificationRegion].
 */
enum class ToastTone {
    /** Neutral informational toast without urgency styling. */
    Neutral,

    /** Informational status update backed by [SurfaceTone.Info]. */
    Info,

    /** Positive completion or verification confirmation backed by [SurfaceTone.Success]. */
    Success,

    /** Caution or degraded-state alert backed by [SurfaceTone.Warning]. */
    Warning,

    /** Error or failure notification backed by [SurfaceTone.Danger]. */
    Danger,
}

/**
 * Immutable notification item stored in `Chronicle` state and rendered by [toastStack] or
 * [notificationRegion].
 *
 * Keeping toast entries in `Chronicle` cells ensures post-commit async `EffectRuntime` completions
 * and failures remain 100% deterministic under `AsyncChaosDriver` and headless scenario tests.
 *
 * @property id Non-blank unique identifier used as the `keyed` DOM identity key.
 * @property title Non-blank concise notification heading.
 * @property message Optional supporting detail copy.
 * @property tone Semantic [ToastTone] controlling surface and badge styling.
 * @property badgeLabel Optional explicit badge text (defaults to [ToastTone.name] when null or blank).
 * @throws IllegalArgumentException if [id] or [title] is blank.
 */
data class ToastItem(
    val id: String,
    val title: String,
    val message: String = "",
    val tone: ToastTone = ToastTone.Info,
    val badgeLabel: String? = null,
) {
    init {
        require(id.isNotBlank()) { "ToastItem.id must not be blank" }
        require(title.isNotBlank()) { "ToastItem '$id' title must not be blank" }
    }
}

/**
 * Scoped per-item [BlokContract] for a keyed [ToastItem] inside [toastStack] or [notificationRegion],
 * declaring the required [dismiss] [ActionHandle] and an optional secondary [action] [ActionHandle].
 *
 * @param I Intent type dispatched when dismissing or acting on this toast.
 * @property itemKey Non-blank unique toast key matching [ToastItem.id].
 * @param onDismiss Factory producing the intent that removes this toast from `Chronicle` state.
 * @param onAction Optional factory producing a secondary toast action intent (e.g. `"Undo"` or `"Retry"`).
 * @property actionLabel Optional non-blank button label for [action] (required when [onAction] is non-null).
 * @throws IllegalArgumentException if [itemKey] is blank, or if [onAction] is non-null with a blank [actionLabel].
 */
class ToastItemContract<I : Any>(
    val itemKey: String,
    onDismiss: () -> I,
    onAction: (() -> I)? = null,
    val actionLabel: String? = null,
) : BlokContract() {
    init {
        require(itemKey.isNotBlank()) { "ToastItemContract itemKey must not be blank" }
        if (onAction != null) {
            require(!actionLabel.isNullOrBlank()) {
                "ToastItemContract '$itemKey' actionLabel must not be blank when onAction is provided"
            }
        }
    }

    /** Required contract [ActionHandle] bound to this toast's dismiss button. */
    val dismiss: ActionHandle<I> = action(
        id = "toast.$itemKey.dismiss",
        description = "Dismiss notification $itemKey",
        intent = onDismiss,
    )

    /** Optional contract [ActionHandle] bound to an inline toast CTA button (e.g. `"Undo"`). */
    val action: ActionHandle<I>? = onAction?.let { factory ->
        action(
            id = "toast.$itemKey.action",
            description = actionLabel ?: "Action for notification $itemKey",
            intent = factory,
        )
    }
}

/**
 * Action descriptor rendered as a menu item button inside [menuPopover].
 *
 * @param I Intent type dispatched when the menu item is activated.
 * @property id Non-blank identifier suffix appended to the menu popover node ID.
 * @property handle Contract [ActionHandle] bound to this menu action button.
 * @property label Reactive label signal displayed on the menu action button.
 * @property variant Visual [ButtonVariant] (defaults to [ButtonVariant.Ghost]; use [ButtonVariant.Danger] for destructive items).
 * @throws IllegalArgumentException if [id] is blank.
 */
data class MenuActionItem<I : Any>(
    val id: String,
    val handle: ActionHandle<I>,
    val label: Signal<String>,
    val variant: ButtonVariant = ButtonVariant.Ghost,
) {
    init {
        require(id.isNotBlank()) { "MenuActionItem id must not be blank" }
    }

    /**
     * Convenience constructor accepting a static non-blank [label].
     *
     * @param id Non-blank identifier suffix appended to the menu popover node ID.
     * @param handle Contract [ActionHandle] bound to this menu action button.
     * @param label Static non-blank label displayed on the menu action button.
     * @param variant Visual [ButtonVariant] (defaults to [ButtonVariant.Ghost]).
     * @throws IllegalArgumentException if [id] or [label] is blank.
     */
    constructor(
        id: String,
        handle: ActionHandle<I>,
        label: String,
        variant: ButtonVariant = ButtonVariant.Ghost,
    ) : this(id = id, handle = handle, label = constSignal(label), variant = variant) {
        require(label.isNotBlank()) { "MenuActionItem '$id' label must not be blank" }
    }
}

/**
 * Structured Handle-First form card composed from `:blok-primitives` [surface], [form], [section],
 * [divider], [row], [showWhen], [alertBanner], and [button].
 *
 * Automatically surfaces a reactive validation summary [alertBanner] whenever [FormHandle.guard]
 * (or [submitAction]'s guard) evaluates to [SimulationVerdict.Blocked], switches the primary submit
 * button text to [submittingLabel] while [FormHandle.submitting] is `true`, and opens a
 * [HeadingSectionScope.AtH2] scope so nested [formSection] calls advance headings monotonically
 * (`<h2>` -> `<h3>`) without skipping ranks.
 *
 * @param I Intent type dispatched by [handle], [submitAction], and optional [cancelAction].
 * @param id Stable node identifier.
 * @param handle Contract [FormHandle] bound to the enclosing `<form novalidate>` primitive.
 * @param title Non-blank form card heading rendered via [section].
 * @param description Optional explanatory copy displayed below the heading.
 * @param submitAction Contract [ActionHandle] bound to the primary pending-aware submit button.
 * @param submitLabel Non-blank primary submit button label when idle.
 * @param submittingLabel Non-blank submit button label shown while [FormHandle.submitting] is `true`.
 * @param cancelAction Optional contract [ActionHandle] bound to a secondary cancel button.
 * @param cancelLabel Non-blank label for [cancelAction] when provided.
 * @param showValidationSummary When `true` (default), renders a danger [alertBanner] whenever
 *   [FormHandle.guard] (or [submitAction]'s guard) is [SimulationVerdict.Blocked].
 * @param validationSummaryTitle Non-blank heading for the blocked-guard validation summary banner.
 * @param validationError Optional reactive form-level error signal rendered as a danger [alertBanner] when non-blank.
 * @param tone Semantic [SurfaceTone] applied to the outer card surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer card surface.
 * @param content Child topology builder executing in [HeadingSectionScope.AtH2] for fields and [formSection] groups.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [title], [submitLabel], [submittingLabel],
 *   [validationSummaryTitle], or (when [cancelAction] is non-null) [cancelLabel] is blank.
 */
fun <I : Any> TopologyScope.formCard(
    id: String,
    handle: FormHandle<I>,
    title: String,
    description: String? = null,
    submitAction: ActionHandle<I>,
    submitLabel: String = "Submit",
    submittingLabel: String = "Submitting...",
    cancelAction: ActionHandle<I>? = null,
    cancelLabel: String = "Cancel",
    showValidationSummary: Boolean = true,
    validationSummaryTitle: String = "Unable to submit",
    validationError: Signal<String?>? = null,
    tone: SurfaceTone = SurfaceTone.Surface1,
    modifier: StyleModifier = StyleModifier.Empty,
    content: HeadingSectionScope.AtH2.() -> Unit,
): Bound<FormHandle<I>> {
    require(title.isNotBlank()) { "formCard '$id' title must not be blank" }
    require(submitLabel.isNotBlank()) { "formCard '$id' submitLabel must not be blank" }
    require(submittingLabel.isNotBlank()) { "formCard '$id' submittingLabel must not be blank" }
    require(validationSummaryTitle.isNotBlank()) { "formCard '$id' validationSummaryTitle must not be blank" }
    if (cancelAction != null) {
        require(cancelLabel.isNotBlank()) { "formCard '$id' cancelLabel must not be blank when cancelAction is provided" }
    }

    val secondaryTone = secondaryTextToneFor(tone)
    val activeGuard = handle.guard ?: submitAction.guard
    val resolvedSubmitLabel = handle.submitting.map(label = "$id.submit.label") { isSubmitting ->
        if (isSubmitting) submittingLabel else submitLabel
    }

    var formReceipt: Bound<FormHandle<I>>? = null
    surface(
        id = id,
        tone = tone,
        padding = Space.Lg,
        radius = Radii.Md,
        bordered = true,
        tag = "div",
        modifier = modifier,
    ) {
        formReceipt = form(id = "$id.form", handle = handle) {
            section(
                id = "$id.section",
                title = title,
                padding = Space.None,
            ) {
                if (!description.isNullOrBlank()) {
                    text(
                        id = "$id.description",
                        content = description,
                        tone = secondaryTone,
                        emphasis = TextEmphasis.Body,
                        tag = "p",
                    )
                }

                if (showValidationSummary && activeGuard != null) {
                    val isBlocked = activeGuard.map(label = "$id.guard.blocked") { verdict ->
                        verdict is SimulationVerdict.Blocked
                    }
                    val blockedReason = activeGuard.map(label = "$id.guard.reason") { verdict ->
                        when (verdict) {
                            is SimulationVerdict.Blocked -> {
                                if (verdict.violations.size > 1) {
                                    verdict.violations.joinToString(" • ") { it.message }
                                } else {
                                    verdict.primaryReason
                                }
                            }
                            is SimulationVerdict.Allowed -> ""
                        }
                    }
                    showWhen(id = "$id.validation", condition = isBlocked) {
                        alertBanner(
                            id = "$id.validation.banner",
                            title = validationSummaryTitle,
                            message = blockedReason,
                            tone = BadgeTone.Danger,
                        )
                    }
                }

                if (validationError != null) {
                    val hasFormError = validationError.map(label = "$id.error.present") { !it.isNullOrBlank() }
                    val formErrorText = validationError.map(label = "$id.error.text") { it.orEmpty() }
                    showWhen(id = "$id.error", condition = hasFormError) {
                        alertBanner(
                            id = "$id.error.banner",
                            title = validationSummaryTitle,
                            message = formErrorText,
                            tone = BadgeTone.Danger,
                        )
                    }
                }

                content()

                divider(id = "$id.divider")

                row(
                    id = "$id.actions",
                    gap = Space.Sm,
                    align = FlexAlign.Center,
                    justify = FlexJustify.End,
                    wrap = true,
                ) {
                    if (cancelAction != null) {
                        button(
                            id = "$id.cancel",
                            handle = cancelAction,
                            label = cancelLabel,
                            variant = ButtonVariant.Secondary,
                        )
                    }
                    button(
                        id = "$id.submit",
                        handle = submitAction,
                        label = resolvedSubmitLabel,
                        variant = ButtonVariant.Primary,
                    )
                }
            }
        }
    }

    return checkNotNull(formReceipt) { "formCard '$id' failed to bind FormHandle '${handle.id.value}'" }
}

/**
 * Grouped section of related form fields composed from `:blok-primitives` [section], optional
 * [divider], optional [description] caption, and a vertical [column] of inputs.
 *
 * Respects phantom-typed [HeadingSectionScope] progression automatically: when called inside
 * [formCard] (which opens `AtH2`), [formSection] emits `<h3>`; when called at root [TopologyScope],
 * it emits `<h2>`.
 *
 * @param id Stable node identifier.
 * @param title Non-blank section heading text.
 * @param description Optional supporting explanation displayed beneath the section heading.
 * @param showDivider When `true`, prepends a horizontal [divider] before the section.
 * @param tone Optional [SurfaceTone] establishing a distinct inset panel context for the section.
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<section>`.
 * @param content Child topology builder emitting the section's form fields.
 * @throws IllegalArgumentException if [title] is blank.
 */
fun TopologyScope.formSection(
    id: String,
    title: String,
    description: String? = null,
    showDivider: Boolean = false,
    tone: SurfaceTone? = null,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> Unit,
) {
    require(title.isNotBlank()) { "formSection '$id' title must not be blank" }
    if (showDivider) {
        divider(id = "$id.divider")
    }

    val descTone = if (tone != null) secondaryTextToneFor(tone) else TextTone.Secondary
    val sectionPadding = if (tone != null) Space.Md else Space.None
    val renderBody: TopologyScope.() -> Unit = {
        if (!description.isNullOrBlank()) {
            text(
                id = "$id.description",
                content = description,
                tone = descTone,
                emphasis = TextEmphasis.Caption,
                tag = "p",
            )
        }
        column(id = "$id.fields", gap = Space.Sm, content = content)
    }

    when (this) {
        is HeadingSectionScope.AtH1 -> section(
            id = id,
            title = title,
            tone = tone,
            padding = sectionPadding,
            modifier = modifier,
        ) { renderBody() }

        is HeadingSectionScope.AtH2 -> section(
            id = id,
            title = title,
            tone = tone,
            padding = sectionPadding,
            modifier = modifier,
        ) { renderBody() }

        is HeadingSectionScope.AtH3 -> section(
            id = id,
            title = title,
            tone = tone,
            padding = sectionPadding,
            modifier = modifier,
        ) { renderBody() }

        is HeadingSectionScope.AtH4 -> section(
            id = id,
            title = title,
            tone = tone,
            padding = sectionPadding,
            modifier = modifier,
        ) { renderBody() }

        is HeadingSectionScope.AtH5 -> section(
            id = id,
            title = title,
            tone = tone,
            padding = sectionPadding,
            modifier = modifier,
        ) { renderBody() }

        is HeadingSectionScope.AtH6 -> section(
            id = id,
            title = title,
            tone = tone,
            padding = sectionPadding,
            modifier = modifier,
        ) { renderBody() }

        else -> section(
            id = id,
            title = title,
            tone = tone,
            padding = sectionPadding,
            modifier = modifier,
        ) { renderBody() }
    }
}

/**
 * Destructive or high-consequence confirmation modal composed from `:blok-primitives` [dialog],
 * [heading], [text], [showWhen], [alertBanner], [divider], [row], and [button].
 *
 * When [showImpactPreview] is `true` and [confirmAction] has a reactive `SimulatedGuard`
 * ([ActionHandle.guard]), the modal renders:
 * - An impact preview [alertBanner] displaying [SimulationVerdict.Allowed.summary] when the action
 *   is permitted (`Warning` tone for destructive actions, `Info` tone otherwise).
 * - A danger [alertBanner] displaying [SimulationVerdict.Blocked.primaryReason] when a domain
 *   invariant currently blocks confirmation (while the confirm button itself auto-disables).
 *
 * @param I Intent type dispatched by [overlay], [confirmAction], and [cancelAction].
 * @param id Stable node identifier.
 * @param overlay Contract [OverlayHandle] governing whether the `<dialog>` is open and its close intent.
 * @param title Non-blank modal title rendered as `<h2>` and `aria-label`.
 * @param message Reactive confirmation prompt message signal.
 * @param confirmAction Contract [ActionHandle] bound to the Danger/Primary confirm button.
 * @param confirmLabel Non-blank label for the confirm button.
 * @param cancelAction Contract [ActionHandle] bound to the Secondary cancel button.
 * @param cancelLabel Non-blank label for the cancel button.
 * @param destructive When `true` (default), styles the confirm button with [ButtonVariant.Danger]
 *   and impact previews with [BadgeTone.Warning]; when `false`, uses [ButtonVariant.Primary] and [BadgeTone.Info].
 * @param showImpactPreview When `true` (default), surfaces [ActionHandle.guard]'s allowed summary or
 *   blocked reason inside the modal via [alertBanner].
 * @param impactTitle Non-blank banner title for allowed impact previews.
 * @param blockedTitle Non-blank banner title for blocked-guard explanations.
 * @param modifier Token-governed [StyleModifier] overrides applied to [dialog].
 * @param extraContent Optional extra topology builder placed between [message] and the impact preview.
 * @return [Bound] receipt confirming [overlay] was bound to the topology.
 * @throws IllegalArgumentException if [title], [confirmLabel], [cancelLabel], [impactTitle], or
 *   [blockedTitle] is blank.
 */
fun <I : Any> TopologyScope.confirmDialog(
    id: String,
    overlay: OverlayHandle<I>,
    title: String,
    message: Signal<String>,
    confirmAction: ActionHandle<I>,
    confirmLabel: String = "Confirm",
    cancelAction: ActionHandle<I>,
    cancelLabel: String = "Cancel",
    destructive: Boolean = true,
    showImpactPreview: Boolean = true,
    impactTitle: String = "Predicted impact",
    blockedTitle: String = "Action blocked",
    modifier: StyleModifier = StyleModifier.Empty,
    extraContent: (TopologyScope.() -> Unit)? = null,
): Bound<OverlayHandle<I>> {
    require(title.isNotBlank()) { "confirmDialog '$id' title must not be blank" }
    require(confirmLabel.isNotBlank()) { "confirmDialog '$id' confirmLabel must not be blank" }
    require(cancelLabel.isNotBlank()) { "confirmDialog '$id' cancelLabel must not be blank" }
    require(impactTitle.isNotBlank()) { "confirmDialog '$id' impactTitle must not be blank" }
    require(blockedTitle.isNotBlank()) { "confirmDialog '$id' blockedTitle must not be blank" }

    return dialog(
        id = id,
        handle = overlay,
        title = title,
        modifier = modifier,
    ) {
        column(id = "$id.stack", gap = Space.Md) {
            heading(
                id = "$id.title",
                level = 2,
                text = title,
                tone = TextTone.Primary,
            )
            text(
                id = "$id.message",
                content = message,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Body,
                tag = "p",
            )
            if (extraContent != null) {
                extraContent()
            }
            val guardSignal = confirmAction.guard
            if (showImpactPreview && guardSignal != null) {
                val hasAllowedSummary = guardSignal.map(label = "$id.impact.allowed") { verdict ->
                    verdict is SimulationVerdict.Allowed && verdict.summary.isNotBlank()
                }
                val allowedSummary = guardSignal.map(label = "$id.impact.summary") { verdict ->
                    (verdict as? SimulationVerdict.Allowed)?.summary.orEmpty()
                }
                showWhen(id = "$id.impact", condition = hasAllowedSummary) {
                    alertBanner(
                        id = "$id.impact.banner",
                        title = impactTitle,
                        message = allowedSummary,
                        tone = if (destructive) BadgeTone.Warning else BadgeTone.Info,
                    )
                }

                val isBlocked = guardSignal.map(label = "$id.blocked.flag") { verdict ->
                    verdict is SimulationVerdict.Blocked
                }
                val blockedReason = guardSignal.map(label = "$id.blocked.reason") { verdict ->
                    (verdict as? SimulationVerdict.Blocked)?.primaryReason.orEmpty()
                }
                showWhen(id = "$id.blocked", condition = isBlocked) {
                    alertBanner(
                        id = "$id.blocked.banner",
                        title = blockedTitle,
                        message = blockedReason,
                        tone = BadgeTone.Danger,
                    )
                }
            }
            divider(id = "$id.divider")
            row(
                id = "$id.actions",
                gap = Space.Sm,
                align = FlexAlign.Center,
                justify = FlexJustify.End,
                wrap = true,
            ) {
                button(
                    id = "$id.cancel",
                    handle = cancelAction,
                    label = cancelLabel,
                    variant = ButtonVariant.Secondary,
                )
                button(
                    id = "$id.confirm",
                    handle = confirmAction,
                    label = confirmLabel,
                    variant = if (destructive) ButtonVariant.Danger else ButtonVariant.Primary,
                )
            }
        }
    }
}

/**
 * Convenience [confirmDialog] overload accepting a static [String] [message].
 *
 * @param I Intent type dispatched by [overlay], [confirmAction], and [cancelAction].
 * @param id Stable node identifier.
 * @param overlay Contract [OverlayHandle] governing open/close state.
 * @param title Non-blank modal title.
 * @param message Static confirmation message body.
 * @param confirmAction Contract [ActionHandle] bound to the confirm button.
 * @param confirmLabel Non-blank label for the confirm button.
 * @param cancelAction Contract [ActionHandle] bound to the cancel button.
 * @param cancelLabel Non-blank label for the cancel button.
 * @param destructive Whether to use destructive Danger/Warning styling (defaults to `true`).
 * @param showImpactPreview Whether to surface [ActionHandle.guard] impact/blocked banners inside the modal.
 * @param impactTitle Non-blank banner title for allowed impact previews.
 * @param blockedTitle Non-blank banner title for blocked-guard explanations.
 * @param modifier Token-governed [StyleModifier] overrides applied to [dialog].
 * @param extraContent Optional extra topology builder inside the dialog body.
 * @return [Bound] receipt confirming [overlay] was bound to the topology.
 */
fun <I : Any> TopologyScope.confirmDialog(
    id: String,
    overlay: OverlayHandle<I>,
    title: String,
    message: String,
    confirmAction: ActionHandle<I>,
    confirmLabel: String = "Confirm",
    cancelAction: ActionHandle<I>,
    cancelLabel: String = "Cancel",
    destructive: Boolean = true,
    showImpactPreview: Boolean = true,
    impactTitle: String = "Predicted impact",
    blockedTitle: String = "Action blocked",
    modifier: StyleModifier = StyleModifier.Empty,
    extraContent: (TopologyScope.() -> Unit)? = null,
): Bound<OverlayHandle<I>> = confirmDialog(
    id = id,
    overlay = overlay,
    title = title,
    message = constSignal(message),
    confirmAction = confirmAction,
    confirmLabel = confirmLabel,
    cancelAction = cancelAction,
    cancelLabel = cancelLabel,
    destructive = destructive,
    showImpactPreview = showImpactPreview,
    impactTitle = impactTitle,
    blockedTitle = blockedTitle,
    modifier = modifier,
    extraContent = extraContent,
)

/**
 * Universal settings row composed from `:blok-primitives` [surface], [row] (`FlexJustify.Between`),
 * a start-side title + optional [description] [column], and an end-side [control] slot that wraps
 * cleanly on narrow containers.
 *
 * @param id Stable node identifier.
 * @param title Non-blank setting label displayed at the start of the row.
 * @param description Optional supporting explanation displayed beneath [title].
 * @param tone Semantic [SurfaceTone] applied to the row surface.
 * @param bordered Whether to render a token-backed border around the row surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @param control End-side control slot (e.g. `switchToggle`, `selectField`, `button`, or badge).
 * @throws IllegalArgumentException if [title] is blank.
 */
fun TopologyScope.fieldRow(
    id: String,
    title: String,
    description: String? = null,
    tone: SurfaceTone = SurfaceTone.Surface1,
    bordered: Boolean = true,
    modifier: StyleModifier = StyleModifier.Empty,
    control: TopologyScope.() -> Unit,
) {
    require(title.isNotBlank()) { "fieldRow '$id' title must not be blank" }
    val secondaryTone = secondaryTextToneFor(tone)

    surface(
        id = id,
        tone = tone,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = bordered,
        tag = "div",
        modifier = modifier,
    ) {
        row(
            id = "$id.row",
            gap = Space.Md,
            align = FlexAlign.Center,
            justify = FlexJustify.Between,
            wrap = true,
        ) {
            column(id = "$id.copy", gap = Space.Xs) {
                text(
                    id = "$id.title",
                    content = title,
                    tone = TextTone.Primary,
                    emphasis = TextEmphasis.Label,
                    tag = "p",
                )
                if (!description.isNullOrBlank()) {
                    text(
                        id = "$id.description",
                        content = description,
                        tone = secondaryTone,
                        emphasis = TextEmphasis.Caption,
                        tag = "p",
                    )
                }
            }
            row(
                id = "$id.control",
                gap = Space.Sm,
                align = FlexAlign.Center,
                wrap = true,
                content = control,
            )
        }
    }
}

/**
 * Convenience [fieldRow] overload binding a [ChoiceHandle] directly to an end-side [selectField]
 * dropdown control.
 *
 * @param T Domain option value type selected by [handle].
 * @param I Intent type dispatched when the selection changes.
 * @param id Stable node identifier.
 * @param title Non-blank setting label displayed at the start of the row.
 * @param handle Contract [ChoiceHandle] bound to the end-side [selectField].
 * @param description Optional supporting explanation displayed beneath [title].
 * @param controlLabel Non-blank accessible `<label>` text for the `<select>` control (defaults to [title]).
 * @param hint Optional static helper text associated with the `<select>` via `aria-describedby`.
 * @param error Optional reactive validation error message signal.
 * @param tone Semantic [SurfaceTone] applied to the row surface.
 * @param bordered Whether to render a token-backed border around the row surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [title] or [controlLabel] is blank.
 */
fun <T, I : Any> TopologyScope.fieldRow(
    id: String,
    title: String,
    handle: ChoiceHandle<T, I>,
    description: String? = null,
    controlLabel: String = title,
    hint: String? = null,
    error: Signal<String?>? = null,
    tone: SurfaceTone = SurfaceTone.Surface1,
    bordered: Boolean = true,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ChoiceHandle<T, I>> {
    require(controlLabel.isNotBlank()) { "fieldRow '$id' controlLabel must not be blank" }
    var receipt: Bound<ChoiceHandle<T, I>>? = null
    fieldRow(
        id = id,
        title = title,
        description = description,
        tone = tone,
        bordered = bordered,
        modifier = modifier,
    ) {
        receipt = selectField(
            id = "$id.select",
            handle = handle,
            label = controlLabel,
            hint = hint,
            error = error,
        )
    }
    return checkNotNull(receipt) { "fieldRow '$id' failed to bind ChoiceHandle '${handle.id.value}'" }
}

/**
 * Settings toggle card composing [fieldRow] with an end-side WAI-ARIA [switchToggle] bound to a
 * [BooleanFieldHandle] for instant-effect preferences.
 *
 * @param I Intent type dispatched when the switch toggles.
 * @param id Stable node identifier.
 * @param title Non-blank setting title displayed on the start side of the card.
 * @param handle Contract [BooleanFieldHandle] bound to the end-side [switchToggle].
 * @param description Optional explanation of what enabling the setting does.
 * @param toggleLabel Non-blank accessible label for the [switchToggle] control (defaults to [title]).
 * @param hint Optional helper text associated with the switch via `aria-describedby`.
 * @param tone Semantic [SurfaceTone] applied to the card surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the card surface.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [title] or [toggleLabel] is blank.
 */
fun <I : Any> TopologyScope.settingToggleCard(
    id: String,
    title: String,
    handle: BooleanFieldHandle<I>,
    description: String? = null,
    toggleLabel: String = title,
    hint: String? = null,
    tone: SurfaceTone = SurfaceTone.Surface1,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<BooleanFieldHandle<I>> {
    require(toggleLabel.isNotBlank()) { "settingToggleCard '$id' toggleLabel must not be blank" }
    var receipt: Bound<BooleanFieldHandle<I>>? = null
    fieldRow(
        id = id,
        title = title,
        description = description,
        tone = tone,
        bordered = true,
        modifier = modifier,
    ) {
        receipt = switchToggle(
            id = "$id.toggle",
            handle = handle,
            label = toggleLabel,
            hint = hint,
        )
    }
    return checkNotNull(receipt) { "settingToggleCard '$id' failed to bind BooleanFieldHandle '${handle.id.value}'" }
}

/**
 * Accessible transient notification stack composed from `:blok-primitives` [liveRegion], [keyed],
 * [surface] (`SurfaceLayer.Overlay`), [statusBadge], [text], and Handle-First dismiss [button]s.
 *
 * Each keyed [ToastItem] binds its own [ToastItemContract], guaranteeing bijective contract
 * verification of every toast's dismiss (and optional secondary) action across `SemanticAuditor`
 * and `AsyncChaosDriver`.
 *
 * @param I Intent type dispatched by toast dismiss/action handles.
 * @param id Stable node identifier for the enclosing [liveRegion].
 * @param handle Contract [ListHandle] supplying reactive [ToastItem]s and per-item [ToastItemContract]s.
 * @param politeness Announcement urgency for the live region (defaults to [LivePoliteness.Polite]).
 * @param dismissLabel Non-blank visible text for each toast's dismiss button.
 * @param emptyText Fallback message when no toasts are active (defaults to `""`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the [liveRegion].
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [dismissLabel] is blank.
 */
fun <I : Any> TopologyScope.toastStack(
    id: String,
    handle: ListHandle<ToastItem, ToastItemContract<I>>,
    politeness: LivePoliteness = LivePoliteness.Polite,
    dismissLabel: String = "Dismiss",
    emptyText: String = "",
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ListHandle<ToastItem, ToastItemContract<I>>> {
    require(dismissLabel.isNotBlank()) { "toastStack '$id' dismissLabel must not be blank" }

    var receipt: Bound<ListHandle<ToastItem, ToastItemContract<I>>>? = null
    liveRegion(
        id = id,
        politeness = politeness,
        atomic = false,
        modifier = modifier,
    ) {
        receipt = keyed(
            id = "$id.items",
            handle = handle,
            layout = LayoutKind.Stack,
            emptyText = emptyText,
        ) { key, itemSignal, itemContract ->
            val snapshot = itemSignal.currentUntracked()
            val badgeTone = snapshot.tone.toBadgeTone()
            val surfaceTone = badgeTone.toSurfaceTone()
            val detailTone = secondaryTextToneFor(surfaceTone)

            surface(
                id = "$id.toast.$key",
                tone = surfaceTone,
                layer = SurfaceLayer.Overlay,
                padding = Space.Md,
                radius = Radii.Md,
                bordered = true,
                tag = "article",
                ariaLabel = snapshot.title,
            ) {
                column(id = "$id.toast.$key.stack", gap = Space.Xs) {
                    row(
                        id = "$id.toast.$key.header",
                        gap = Space.Sm,
                        align = FlexAlign.Center,
                        justify = FlexJustify.Between,
                        wrap = true,
                    ) {
                        row(
                            id = "$id.toast.$key.heading",
                            gap = Space.Sm,
                            align = FlexAlign.Center,
                            wrap = true,
                        ) {
                            statusBadge(
                                id = "$id.toast.$key.badge",
                                label = itemSignal.map(label = "$id.toast.$key.badge") { item ->
                                    item.badgeLabel?.takeIf { it.isNotBlank() } ?: item.tone.name
                                },
                                tone = badgeTone,
                            )
                            text(
                                id = "$id.toast.$key.title",
                                content = itemSignal.map(label = "$id.toast.$key.title") { it.title },
                                tone = TextTone.Primary,
                                emphasis = TextEmphasis.Label,
                                tag = "p",
                            )
                        }
                        row(
                            id = "$id.toast.$key.actions",
                            gap = Space.Xs,
                            align = FlexAlign.Center,
                            wrap = false,
                        ) {
                            val secondaryAction = itemContract.action
                            val secondaryLabel = itemContract.actionLabel
                            if (secondaryAction != null && !secondaryLabel.isNullOrBlank()) {
                                button(
                                    id = "$id.toast.$key.action",
                                    handle = secondaryAction,
                                    label = secondaryLabel,
                                    variant = ButtonVariant.Secondary,
                                )
                            }
                            button(
                                id = "$id.toast.$key.dismiss",
                                handle = itemContract.dismiss,
                                label = dismissLabel,
                                variant = ButtonVariant.Ghost,
                                accessibleLabel = itemSignal.map(label = "$id.toast.$key.dismiss.label") { item ->
                                    "$dismissLabel ${item.title}"
                                },
                            )
                        }
                    }
                    showWhen(
                        id = "$id.toast.$key.message.show",
                        condition = itemSignal.map(label = "$id.toast.$key.hasMessage") { it.message.isNotBlank() },
                    ) {
                        text(
                            id = "$id.toast.$key.message",
                            content = itemSignal.map(label = "$id.toast.$key.message") { it.message },
                            tone = detailTone,
                            emphasis = TextEmphasis.Body,
                            tag = "p",
                        )
                    }
                }
            }
        }
    }

    return checkNotNull(receipt) { "toastStack '$id' failed to bind ListHandle '${handle.id.value}'" }
}

/**
 * Named overlay notification region wrapping [toastStack] inside an accessible `<section>` surface
 * placed on [SurfaceLayer.Overlay].
 *
 * @param I Intent type dispatched by toast dismiss/action handles.
 * @param id Stable node identifier.
 * @param handle Contract [ListHandle] supplying reactive [ToastItem]s and per-item [ToastItemContract]s.
 * @param label Non-blank accessible `aria-label` identifying the notification region.
 * @param politeness Announcement urgency for the inner [liveRegion] (defaults to [LivePoliteness.Polite]).
 * @param dismissLabel Non-blank visible text for each toast's dismiss button.
 * @param emptyText Fallback message when no notifications are active.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer region surface.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] or [dismissLabel] is blank.
 */
fun <I : Any> TopologyScope.notificationRegion(
    id: String,
    handle: ListHandle<ToastItem, ToastItemContract<I>>,
    label: String = "Notifications",
    politeness: LivePoliteness = LivePoliteness.Polite,
    dismissLabel: String = "Dismiss",
    emptyText: String = "",
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ListHandle<ToastItem, ToastItemContract<I>>> {
    require(label.isNotBlank()) { "notificationRegion '$id' label must not be blank" }
    var receipt: Bound<ListHandle<ToastItem, ToastItemContract<I>>>? = null
    surface(
        id = id,
        tone = SurfaceTone.Canvas,
        layer = SurfaceLayer.Overlay,
        padding = Space.Sm,
        radius = Radii.None,
        bordered = false,
        tag = "section",
        ariaLabel = label,
        modifier = modifier,
    ) {
        receipt = toastStack(
            id = "$id.stack",
            handle = handle,
            politeness = politeness,
            dismissLabel = dismissLabel,
            emptyText = emptyText,
        )
    }
    return checkNotNull(receipt) { "notificationRegion '$id' failed to bind ListHandle '${handle.id.value}'" }
}

/**
 * Accessible loading state panel composed from `:blok-primitives` [surface], [liveRegion]
 * (`aria-busy="true"` by default), [column], [row], decorative [svg] progress ring, [text], and
 * reduced-motion-safe surface-token placeholder blocks.
 *
 * @param id Stable node identifier.
 * @param label Non-blank accessible loading status label.
 * @param detail Optional supporting detail copy (e.g. `"Fetching cluster telemetry..."`).
 * @param busy Reactive signal wired to `aria-busy` on the inner [liveRegion] (defaults to `constSignal(true)`).
 * @param placeholderRows Positive count of reduced-motion-safe placeholder bars (`>= 1`).
 * @param tone Semantic [SurfaceTone] applied to the outer container surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @throws IllegalArgumentException if [label] is blank or [placeholderRows] is `< 1`.
 */
fun TopologyScope.loadingState(
    id: String,
    label: String = "Loading...",
    detail: String? = null,
    busy: Signal<Boolean> = constSignal(true),
    placeholderRows: Int = 3,
    tone: SurfaceTone = SurfaceTone.Surface1,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(label.isNotBlank()) { "loadingState '$id' label must not be blank" }
    require(placeholderRows >= 1) { "loadingState '$id' placeholderRows must be >= 1, got $placeholderRows" }

    val secondaryTone = secondaryTextToneFor(tone)
    val blockTone = placeholderToneFor(tone)

    surface(
        id = id,
        tone = tone,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "section",
        ariaLabel = label,
        modifier = modifier,
    ) {
        liveRegion(
            id = "$id.live",
            politeness = LivePoliteness.Polite,
            atomic = true,
            busy = busy,
        ) {
            column(id = "$id.stack", gap = Space.Sm) {
                row(id = "$id.header", gap = Space.Sm, align = FlexAlign.Center, wrap = false) {
                    svg(
                        id = "$id.indicator",
                        viewBox = "0 0 24 24",
                        accessibleLabel = null,
                        inlineSize = Rem(1.25),
                        blockSize = Rem(1.25),
                    ) {
                        circle(
                            cx = "12",
                            cy = "12",
                            r = "9",
                            fill = "none",
                            stroke = "var(--blok-border-subtle)",
                            strokeWidth = "2.5",
                        )
                        path(
                            d = "M 12 3 A 9 9 0 0 1 21 12",
                            fill = "none",
                            stroke = "var(--blok-surface-accent, var(--blok-focus-ring))",
                            strokeWidth = "2.5",
                            strokeLinecap = "round",
                        )
                    }
                    text(
                        id = "$id.label",
                        content = label,
                        tone = TextTone.Primary,
                        emphasis = TextEmphasis.Label,
                        tag = "p",
                    )
                }
                if (!detail.isNullOrBlank()) {
                    text(
                        id = "$id.detail",
                        content = detail,
                        tone = secondaryTone,
                        emphasis = TextEmphasis.Caption,
                        tag = "p",
                    )
                }
                for (index in 0 until placeholderRows) {
                    surface(
                        id = "$id.bar.$index",
                        tone = blockTone,
                        padding = Space.Sm,
                        radius = Radii.Sm,
                        bordered = false,
                        tag = "div",
                    ) {
                        spacer(id = "$id.bar.$index.fill", size = Space.Xs)
                    }
                }
            }
        }
    }
}

/**
 * Reduced-motion-safe card placeholder composed from `:blok-primitives` [surface], [liveRegion]
 * (`aria-busy="true"` by default), [visuallyHidden], [column], [row], and surface-token skeleton
 * layout blocks with zero layout shift.
 *
 * @param id Stable node identifier.
 * @param label Non-blank accessible announcement describing what is loading.
 * @param lines Positive number of body placeholder lines (`>= 1`).
 * @param showMedia When `true`, renders a top media placeholder block.
 * @param showFooter When `true`, renders trailing action-pill placeholder blocks.
 * @param busy Reactive signal wired to `aria-busy` on the inner [liveRegion] (defaults to `constSignal(true)`).
 * @param tone Semantic [SurfaceTone] applied to the outer card surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer card surface.
 * @throws IllegalArgumentException if [label] is blank or [lines] is `< 1`.
 */
fun TopologyScope.skeletonCard(
    id: String,
    label: String = "Loading content",
    lines: Int = 3,
    showMedia: Boolean = false,
    showFooter: Boolean = false,
    busy: Signal<Boolean> = constSignal(true),
    tone: SurfaceTone = SurfaceTone.Surface1,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(label.isNotBlank()) { "skeletonCard '$id' label must not be blank" }
    require(lines >= 1) { "skeletonCard '$id' lines must be >= 1, got $lines" }

    val blockTone = placeholderToneFor(tone)

    surface(
        id = id,
        tone = tone,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "article",
        ariaLabel = label,
        modifier = modifier,
    ) {
        liveRegion(
            id = "$id.live",
            politeness = LivePoliteness.Polite,
            atomic = true,
            busy = busy,
        ) {
            visuallyHidden(id = "$id.sr", text = label)
            column(id = "$id.stack", gap = Space.Sm) {
                if (showMedia) {
                    surface(
                        id = "$id.media",
                        tone = blockTone,
                        padding = Space.Xl,
                        radius = Radii.Sm,
                        bordered = false,
                        tag = "div",
                    ) {
                        spacer(id = "$id.media.fill", size = Space.Xl)
                    }
                }
                surface(
                    id = "$id.title",
                    tone = blockTone,
                    padding = Space.Sm,
                    radius = Radii.Sm,
                    bordered = false,
                    tag = "div",
                ) {
                    spacer(id = "$id.title.fill", size = Space.Sm)
                }
                for (index in 0 until lines) {
                    surface(
                        id = "$id.line.$index",
                        tone = blockTone,
                        padding = Space.Xs,
                        radius = Radii.Sm,
                        bordered = false,
                        tag = "div",
                    ) {
                        spacer(id = "$id.line.$index.fill", size = Space.Xs)
                    }
                }
                if (showFooter) {
                    row(
                        id = "$id.footer",
                        gap = Space.Sm,
                        align = FlexAlign.Center,
                        justify = FlexJustify.End,
                    ) {
                        surface(
                            id = "$id.footer.0",
                            tone = blockTone,
                            padding = Space.Sm,
                            radius = Radii.Pill,
                            bordered = false,
                            tag = "div",
                        ) {
                            spacer(id = "$id.footer.0.fill", size = Space.Lg)
                        }
                        surface(
                            id = "$id.footer.1",
                            tone = blockTone,
                            padding = Space.Sm,
                            radius = Radii.Pill,
                            bordered = false,
                            tag = "div",
                        ) {
                            spacer(id = "$id.footer.1.fill", size = Space.Lg)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dropdown action menu composed from `:blok-primitives` [button] (`anchorId`), top-layer anchored
 * [popover] (`OverlayHandle`, matching `anchorId`), [column], and contract-bound menu action
 * [button]s.
 *
 * Uses CSS Anchor Positioning via shared [anchorId] (with safe top-layer fallback) and names the
 * inner popover `"pop.$id"` so `SemanticAuditor` scopes menu action buttons independently from
 * surrounding page buttons.
 *
 * @param I Intent type dispatched by [overlay], [triggerAction], and menu [items].
 * @param id Stable node identifier.
 * @param overlay Contract [OverlayHandle] controlling open/close state of the anchored popover.
 * @param triggerAction Contract [ActionHandle] bound to the invoker button (e.g. toggling the menu).
 * @param triggerLabel Non-blank visible label for the invoker button (e.g. `"More actions"`).
 * @param items Non-empty ordered list of [MenuActionItem] buttons rendered inside the popover.
 * @param menuLabel Non-blank accessible `aria-label` for the popover region.
 * @param triggerVariant Visual [ButtonVariant] for the invoker button (defaults to [ButtonVariant.Secondary]).
 * @param anchorId Non-blank CSS Anchor Positioning identifier shared between trigger and popover.
 * @param modifier Token-governed [StyleModifier] overrides applied to the enclosing row.
 * @return [Bound] receipt confirming [overlay] was bound to the topology.
 * @throws IllegalArgumentException if [triggerLabel], [menuLabel], or [anchorId] is blank, or if
 *   [items] is empty.
 */
fun <I : Any> TopologyScope.menuPopover(
    id: String,
    overlay: OverlayHandle<I>,
    triggerAction: ActionHandle<I>,
    triggerLabel: String,
    items: List<MenuActionItem<I>>,
    menuLabel: String = "$triggerLabel menu",
    triggerVariant: ButtonVariant = ButtonVariant.Secondary,
    anchorId: String = "$id.anchor",
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<OverlayHandle<I>> {
    require(triggerLabel.isNotBlank()) { "menuPopover '$id' triggerLabel must not be blank" }
    require(menuLabel.isNotBlank()) { "menuPopover '$id' menuLabel must not be blank" }
    require(anchorId.isNotBlank()) { "menuPopover '$id' anchorId must not be blank" }
    require(items.isNotEmpty()) { "menuPopover '$id' requires at least one MenuActionItem" }

    var receipt: Bound<OverlayHandle<I>>? = null
    row(
        id = id,
        gap = Space.Xs,
        align = FlexAlign.Center,
        wrap = false,
        modifier = modifier,
    ) {
        button(
            id = "$id.trigger",
            handle = triggerAction,
            label = triggerLabel,
            variant = triggerVariant,
            anchorId = anchorId,
        )
        receipt = popover(
            id = "pop.$id",
            handle = overlay,
            label = menuLabel,
            anchorId = anchorId,
        ) {
            column(id = "$id.items", gap = Space.Xs) {
                for (item in items) {
                    button(
                        id = "$id.item.${item.id}",
                        handle = item.handle,
                        label = item.label,
                        variant = item.variant,
                    )
                }
            }
        }
    }

    return checkNotNull(receipt) { "menuPopover '$id' failed to bind OverlayHandle '${overlay.id.value}'" }
}

private fun ToastTone.toBadgeTone(): BadgeTone = when (this) {
    ToastTone.Neutral -> BadgeTone.Neutral
    ToastTone.Info -> BadgeTone.Info
    ToastTone.Success -> BadgeTone.Success
    ToastTone.Warning -> BadgeTone.Warning
    ToastTone.Danger -> BadgeTone.Danger
}

private fun placeholderToneFor(surfaceTone: SurfaceTone): SurfaceTone =
    if (surfaceTone == SurfaceTone.Surface2) SurfaceTone.Surface1 else SurfaceTone.Surface2
