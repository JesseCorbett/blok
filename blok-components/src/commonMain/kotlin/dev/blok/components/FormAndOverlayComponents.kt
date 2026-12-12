package dev.blok.components

import dev.blok.chronicle.Signal
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.combine
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.isConstant
import dev.blok.chronicle.map
import dev.blok.components.builder.SemanticTone
import dev.blok.components.builder.actionFooterRow
import dev.blok.components.builder.guardAlertBanners
import dev.blok.components.builder.placeholderToneFor
import dev.blok.components.builder.requireNonBlankIfConstant
import dev.blok.components.builder.skeletonBlock
import dev.blok.components.builder.toSurfaceTone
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
import dev.blok.primitives.iconButton
import dev.blok.primitives.keyed
import dev.blok.primitives.liveRegion
import dev.blok.primitives.popover
import dev.blok.primitives.row
import dev.blok.primitives.section
import dev.blok.primitives.selectField
import dev.blok.primitives.showWhen
import dev.blok.primitives.surface
import dev.blok.primitives.svg
import dev.blok.primitives.switchToggle
import dev.blok.primitives.text
import dev.blok.primitives.visuallyHidden
import dev.blok.style.CssPosition
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.MotionPreset
import dev.blok.style.Px
import dev.blok.style.Radii
import dev.blok.style.RadiusScale
import dev.blok.style.Rem
import dev.blok.style.ShadowToken
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceLayer
import dev.blok.style.SurfaceTone
import dev.blok.topology.HeadingSectionScope
import dev.blok.topology.LayoutKind
import dev.blok.topology.TopologyScope
import dev.blok.topology.autoSection

/**
 * Semantic urgency tone for transient notification items in [toastStack] and [notificationRegion].
 */
typealias ToastTone = SemanticTone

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
 * @property badgeLabel Optional explicit badge text (defaults to [dev.blok.components.builder.SemanticTone.name] when null or blank).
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
 * @param I Covariant intent type dispatched when the menu item is activated.
 * @property id Non-blank identifier suffix appended to the menu popover node ID.
 * @property handle Contract [ActionHandle] bound to this menu action button.
 * @property label Non-blank reactive label signal displayed on the menu action button.
 * @property variant Reactive visual [ButtonVariant] (defaults to [ButtonVariant.Ghost]).
 * @throws IllegalArgumentException if [id] is blank or [label] is constant and blank.
 */
data class MenuActionItem<out I : Any>(
    val id: String,
    val handle: ActionHandle<I>,
    val label: Signal<String>,
    val variant: Signal<ButtonVariant> = ButtonVariant.Ghost.asSignal,
) {
    init {
        require(id.isNotBlank()) { "MenuActionItem id must not be blank" }
        requireNonBlankIfConstant(label) { "MenuActionItem '$id' label must not be blank" }
    }
}

/**
 * Structured Handle-First form card composed from `:blok-primitives` [surface], [form], [section],
 * [divider], [row], [showWhen], [alertBanner], and [button].
 *
 * @param I Intent type dispatched by [handle], [submitAction], and optional [cancelAction].
 * @param id Stable node identifier.
 * @param handle Contract [FormHandle] bound to the enclosing `<form novalidate>` primitive.
 * @param title Non-blank reactive form card heading rendered via [section].
 * @param description Optional reactive explanatory copy displayed below the heading.
 * @param submitAction Contract [ActionHandle] bound to the primary pending-aware submit button.
 * @param submitLabel Non-blank reactive primary submit button label when idle.
 * @param submittingLabel Non-blank reactive submit button label shown while [FormHandle.submitting] is `true`.
 * @param cancelAction Optional contract [ActionHandle] bound to a secondary cancel button.
 * @param cancelLabel Non-blank reactive label for [cancelAction] when provided.
 * @param showValidationSummary When `true` (default), renders a danger [alertBanner] whenever
 *   [FormHandle.guard] (or [submitAction]'s guard) is [SimulationVerdict.Blocked].
 * @param validationSummaryTitle Non-blank reactive heading for the blocked-guard validation summary banner.
 * @param validationError Optional reactive form-level error signal rendered as a danger [alertBanner] when non-blank.
 * @param tone Reactive semantic [SurfaceTone] applied to the outer card surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer card surface.
 * @param content Child topology builder executing in [HeadingSectionScope.AtH2] for fields and [formSection] groups.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if any required constant string parameter is blank.
 */
fun <I : Any> TopologyScope.formCard(
    id: String,
    handle: FormHandle<I>,
    title: Signal<String>,
    description: Signal<String>? = null,
    submitAction: ActionHandle<I>,
    submitLabel: Signal<String> = "Submit".asSignal,
    submittingLabel: Signal<String> = "Submitting...".asSignal,
    cancelAction: ActionHandle<I>? = null,
    cancelLabel: Signal<String> = "Cancel".asSignal,
    showValidationSummary: Boolean = true,
    validationSummaryTitle: Signal<String> = "Unable to submit".asSignal,
    validationError: Signal<String?>? = null,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
    content: HeadingSectionScope.AtH2.() -> Unit,
): Bound<FormHandle<I>> {
    requireNonBlankIfConstant(title) { "formCard '$id' title must not be blank" }
    requireNonBlankIfConstant(submitLabel) { "formCard '$id' submitLabel must not be blank" }
    requireNonBlankIfConstant(submittingLabel) { "formCard '$id' submittingLabel must not be blank" }
    requireNonBlankIfConstant(validationSummaryTitle) { "formCard '$id' validationSummaryTitle must not be blank" }
    if (cancelAction != null) {
        requireNonBlankIfConstant(cancelLabel) { "formCard '$id' cancelLabel must not be blank when cancelAction is provided" }
    }

    val activeGuard = handle.guard ?: submitAction.guard
    val resolvedSubmitLabel = combine(
        handle.submitting,
        combine(submitLabel, submittingLabel) { submit, submitting -> submit to submitting },
        label = "$id.submit.label",
    ) { isSubmitting, (submit, submitting) ->
        if (isSubmitting) submitting else submit
    }

    return surface(
        id = id,
        tone = tone,
        padding = Space.Lg,
        radius = Radii.Md,
        bordered = true,
        tag = "div",
        modifier = modifier,
    ) {
        form(id = "$id.form", handle = handle) {
            section(
                id = "$id.section",
                title = title,
                padding = Space.None,
            ) {
                description?.let { descSig ->
                    if (descSig.isConstant) {
                        if (descSig.currentUntracked().isNotBlank()) {
                            text(
                                id = "$id.description",
                                content = descSig,
                                tone = TextTone.Secondary,
                                emphasis = TextEmphasis.Body,
                                tag = "p",
                            )
                        }
                    } else {
                        showWhen(id = "$id.description.show", condition = descSig.map { it.isNotBlank() }) {
                            text(
                                id = "$id.description",
                                content = descSig,
                                tone = TextTone.Secondary,
                                emphasis = TextEmphasis.Body,
                                tag = "p",
                            )
                        }
                    }
                }

                if (showValidationSummary && activeGuard != null) {
                    guardAlertBanners(
                        id = id,
                        guard = activeGuard,
                        blockedTitle = validationSummaryTitle,
                        blockedId = "$id.validation",
                        showAllowedImpact = false,
                    )
                }

                if (validationError != null) {
                    val hasFormError = validationError.map(label = "$id.error.present") { !it.isNullOrBlank() }
                    val formErrorText = validationError.map(label = "$id.error.text") { it.orEmpty() }
                    showWhen(id = "$id.error", condition = hasFormError) {
                        alertBanner(
                            id = "$id.error.banner",
                            title = validationSummaryTitle,
                            message = formErrorText,
                            tone = BadgeTone.Danger.asSignal,
                        )
                    }
                }

                content()

                actionFooterRow(id = id) {
                    if (cancelAction != null) {
                        button(
                            id = "$id.cancel",
                            handle = cancelAction,
                            label = cancelLabel,
                            variant = ButtonVariant.Secondary.asSignal,
                        )
                    }
                    button(
                        id = "$id.submit",
                        handle = submitAction,
                        label = resolvedSubmitLabel,
                        variant = ButtonVariant.Primary.asSignal,
                    )
                }
            }
        }
    }
}

/**
 * Grouped section of related form fields composed from `:blok-primitives` [autoSection], optional
 * [divider], optional [description] caption, and a vertical [column] of inputs.
 *
 * Respects phantom-typed [HeadingSectionScope] progression automatically: when called inside
 * [formCard] (which opens `AtH2`), [formSection] emits `<h3>`; when called at root [TopologyScope],
 * it emits `<h2>`.
 *
 * @param id Stable node identifier.
 * @param title Non-blank reactive section heading text.
 * @param description Optional reactive supporting explanation displayed beneath the section heading.
 * @param showDivider When `true`, prepends a horizontal [divider] before the section.
 * @param tone Optional reactive [SurfaceTone] establishing a distinct inset panel context for the section.
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<section>`.
 * @param content Child topology builder emitting the section's form fields.
 * @throws IllegalArgumentException if [title] is constant and blank.
 */
fun TopologyScope.formSection(
    id: String,
    title: Signal<String>,
    description: Signal<String>? = null,
    showDivider: Boolean = false,
    tone: Signal<SurfaceTone>? = null,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> Unit,
) {
    requireNonBlankIfConstant(title) { "formSection '$id' title must not be blank" }
    if (showDivider) {
        divider(id = "$id.divider")
    }

    val sectionPadding = if (tone != null) Space.Md else Space.None
    autoSection(
        id = id,
        title = title,
        tone = tone,
        padding = sectionPadding,
        modifier = modifier,
    ) {
        description?.let { descSig ->
            if (descSig.isConstant) {
                if (descSig.currentUntracked().isNotBlank()) {
                    text(
                        id = "$id.description",
                        content = descSig,
                        tone = TextTone.Secondary,
                        emphasis = TextEmphasis.Caption,
                        tag = "p",
                    )
                }
            } else {
                showWhen(id = "$id.description.show", condition = descSig.map { it.isNotBlank() }) {
                    text(
                        id = "$id.description",
                        content = descSig,
                        tone = TextTone.Secondary,
                        emphasis = TextEmphasis.Caption,
                        tag = "p",
                    )
                }
            }
        }
        column(id = "$id.fields", gap = Space.Sm, content = content)
    }
}

/**
 * Destructive or high-consequence confirmation modal composed from `:blok-primitives` [dialog],
 * [heading], [text], [showWhen], [alertBanner], [divider], [row], and [button].
 *
 * @param I Intent type dispatched by [overlay], [confirmAction], and [cancelAction].
 * @param id Stable node identifier.
 * @param overlay Contract [OverlayHandle] governing whether the `<dialog>` is open and its close intent.
 * @param title Non-blank reactive modal title rendered as `<h2>` and `aria-label`.
 * @param message Reactive confirmation prompt message signal.
 * @param confirmAction Contract [ActionHandle] bound to the Danger/Primary confirm button.
 * @param confirmLabel Non-blank reactive label for the confirm button.
 * @param cancelAction Contract [ActionHandle] bound to the Secondary cancel button.
 * @param cancelLabel Non-blank reactive label for the cancel button.
 * @param destructive When `true` (default), styles the confirm button with [ButtonVariant.Danger]
 *   and impact previews with [dev.blok.components.builder.SemanticTone.Warning]; when `false`, uses [ButtonVariant.Primary] and [dev.blok.components.builder.SemanticTone.Info].
 * @param showImpactPreview When `true` (default), surfaces [ActionHandle.guard]'s allowed summary or
 *   blocked reasons inside the modal via [alertBanner].
 * @param impactTitle Non-blank reactive banner title for allowed impact previews.
 * @param blockedTitle Non-blank reactive banner title for blocked-guard explanations.
 * @param modifier Token-governed [StyleModifier] overrides applied to [dialog].
 * @param extraContent Optional extra topology builder placed between [message] and the impact preview.
 * @return [Bound] receipt confirming [overlay] was bound to the topology.
 * @throws IllegalArgumentException if any required constant label/title is blank.
 */
fun <I : Any> TopologyScope.confirmDialog(
    id: String,
    overlay: OverlayHandle<I>,
    title: Signal<String>,
    message: Signal<String>,
    confirmAction: ActionHandle<I>,
    confirmLabel: Signal<String> = "Confirm".asSignal,
    cancelAction: ActionHandle<I>,
    cancelLabel: Signal<String> = "Cancel".asSignal,
    destructive: Boolean = true,
    showImpactPreview: Boolean = true,
    impactTitle: Signal<String> = "Predicted impact".asSignal,
    blockedTitle: Signal<String> = "Action blocked".asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
    extraContent: (TopologyScope.() -> Unit)? = null,
): Bound<OverlayHandle<I>> {
    requireNonBlankIfConstant(title) { "confirmDialog '$id' title must not be blank" }
    requireNonBlankIfConstant(confirmLabel) { "confirmDialog '$id' confirmLabel must not be blank" }
    requireNonBlankIfConstant(cancelLabel) { "confirmDialog '$id' cancelLabel must not be blank" }
    requireNonBlankIfConstant(impactTitle) { "confirmDialog '$id' impactTitle must not be blank" }
    requireNonBlankIfConstant(blockedTitle) { "confirmDialog '$id' blockedTitle must not be blank" }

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
            extraContent?.invoke(this)
            val guardSignal = confirmAction.guard
            if (showImpactPreview && guardSignal != null) {
                guardAlertBanners(
                    id = id,
                    guard = guardSignal,
                    blockedTitle = blockedTitle,
                    showAllowedImpact = true,
                    impactTitle = impactTitle,
                    impactTone = (if (destructive) BadgeTone.Warning else BadgeTone.Info).asSignal,
                )
            }
            actionFooterRow(id = id) {
                button(
                    id = "$id.cancel",
                    handle = cancelAction,
                    label = cancelLabel,
                    variant = ButtonVariant.Secondary.asSignal,
                )
                button(
                    id = "$id.confirm",
                    handle = confirmAction,
                    label = confirmLabel,
                    variant = (if (destructive) ButtonVariant.Danger else ButtonVariant.Primary).asSignal,
                )
            }
        }
    }
}

/**
 * Universal settings row composed from `:blok-primitives` [surface], [row] (`FlexJustify.Between`),
 * a start-side title + optional [description] [column], and an end-side [control] slot that wraps
 * cleanly on narrow containers.
 *
 * @param R Result type returned by [control].
 * @param id Stable node identifier.
 * @param title Non-blank reactive setting label displayed at the start of the row.
 * @param description Optional reactive supporting explanation displayed beneath [title].
 * @param tone Reactive semantic [SurfaceTone] applied to the row surface.
 * @param bordered Whether to render a token-backed border around the row surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @param control End-side control slot (e.g. `switchToggle`, `selectField`, `button`, or badge).
 * @return Result returned by [control].
 * @throws IllegalArgumentException if [title] is constant and blank.
 */
fun <R> TopologyScope.fieldRow(
    id: String,
    title: Signal<String>,
    description: Signal<String>? = null,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    bordered: Boolean = true,
    modifier: StyleModifier = StyleModifier.Empty,
    control: TopologyScope.() -> R,
): R {
    requireNonBlankIfConstant(title) { "fieldRow '$id' title must not be blank" }

    return surface(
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
                description?.let { descSig ->
                    if (descSig.isConstant) {
                        if (descSig.currentUntracked().isNotBlank()) {
                            text(
                                id = "$id.description",
                                content = descSig,
                                tone = TextTone.Secondary,
                                emphasis = TextEmphasis.Caption,
                                tag = "p",
                            )
                        }
                    } else {
                        showWhen(id = "$id.description.show", condition = descSig.map { it.isNotBlank() }) {
                            text(
                                id = "$id.description",
                                content = descSig,
                                tone = TextTone.Secondary,
                                emphasis = TextEmphasis.Caption,
                                tag = "p",
                            )
                        }
                    }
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
 */
fun <T, I : Any> TopologyScope.fieldRow(
    id: String,
    title: Signal<String>,
    handle: ChoiceHandle<T, I>,
    description: Signal<String>? = null,
    controlLabel: Signal<String> = title,
    hint: Signal<String>? = null,
    error: Signal<String?>? = null,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    bordered: Boolean = true,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ChoiceHandle<T, I>> {
    requireNonBlankIfConstant(controlLabel) { "fieldRow '$id' controlLabel must not be blank" }
    return fieldRow(
        id = id,
        title = title,
        description = description,
        tone = tone,
        bordered = bordered,
        modifier = modifier,
    ) {
        selectField(
            id = "$id.select",
            handle = handle,
            label = controlLabel,
            hint = hint,
            error = error,
        )
    }
}

/**
 * Settings toggle card composing [fieldRow] with an end-side WAI-ARIA [switchToggle] bound to a
 * [BooleanFieldHandle] for instant-effect preferences.
 */
fun <I : Any> TopologyScope.settingToggleCard(
    id: String,
    title: Signal<String>,
    handle: BooleanFieldHandle<I>,
    description: Signal<String>? = null,
    toggleLabel: Signal<String> = title,
    hint: Signal<String>? = null,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<BooleanFieldHandle<I>> {
    requireNonBlankIfConstant(toggleLabel) { "settingToggleCard '$id' toggleLabel must not be blank" }
    return fieldRow(
        id = id,
        title = title,
        description = description,
        tone = tone,
        bordered = true,
        modifier = modifier,
    ) {
        switchToggle(
            id = "$id.toggle",
            handle = handle,
            label = toggleLabel,
            hint = hint,
        )
    }
}

/**
 * Accessible transient notification stack composed from `:blok-primitives` [liveRegion], [keyed],
 * [surface] (`SurfaceLayer.Overlay`), [statusBadge], [text], and Handle-First dismiss [button]s.
 *
 * Each keyed [ToastItem] binds its own [ToastItemContract], updating surface tone, badge tone,
 * badge label, title, message, and accessible labels reactively without snapshotting stale state.
 *
 * @param I Intent type dispatched by toast dismiss/action handles.
 * @param id Stable node identifier for the enclosing [liveRegion].
 * @param handle Contract [ListHandle] supplying reactive [ToastItem]s and per-item [ToastItemContract]s.
 * @param politeness Announcement urgency for the live region (defaults to [LivePoliteness.Polite]).
 * @param dismissLabel Non-blank reactive visible text for each toast's dismiss button.
 * @param emptyText Fallback message when no toasts are active (defaults to `""`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the [liveRegion].
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [dismissLabel] is constant and blank.
 */
fun <I : Any> TopologyScope.toastStack(
    id: String,
    handle: ListHandle<ToastItem, ToastItemContract<I>>,
    politeness: LivePoliteness = LivePoliteness.Polite,
    dismissLabel: Signal<String> = "Dismiss".asSignal,
    emptyText: String = "",
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ListHandle<ToastItem, ToastItemContract<I>>> {
    requireNonBlankIfConstant(dismissLabel) { "toastStack '$id' dismissLabel must not be blank" }

    return liveRegion(
        id = id,
        politeness = politeness,
        atomic = false,
        modifier = modifier,
    ) {
        keyed(
            id = "$id.items",
            handle = handle,
            layout = LayoutKind.Stack,
            emptyText = emptyText,
        ) { key, itemSignal, itemContract ->
            val badgeToneSignal = itemSignal.map(label = "$id.toast.$key.tone") { it.tone }
            val surfaceToneSignal = badgeToneSignal.map { it.toSurfaceTone() }

            surface(
                id = "$id.toast.$key",
                tone = surfaceToneSignal,
                layer = SurfaceLayer.Overlay,
                padding = Space.Md,
                radius = Radii.Md,
                bordered = true,
                tag = "article",
                ariaLabel = itemSignal.map(label = "$id.toast.$key.aria") { it.title },
                modifier = StyleModifier.Empty.animate(MotionPreset.SlideUp),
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
                                tone = badgeToneSignal,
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
                                    label = secondaryLabel.asSignal,
                                    variant = ButtonVariant.Secondary.asSignal,
                                )
                            }
                            button(
                                id = "$id.toast.$key.dismiss",
                                handle = itemContract.dismiss,
                                label = dismissLabel,
                                variant = ButtonVariant.Ghost.asSignal,
                                accessibleLabel = combine(
                                    dismissLabel,
                                    itemSignal,
                                    label = "$id.toast.$key.dismiss.label",
                                ) { label, item -> "$label ${item.title}" },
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
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Body,
                            tag = "p",
                        )
                    }
                }
            }
        }
    }
}

/**
 * Named overlay notification region wrapping [toastStack] inside an accessible `<section>` surface
 * placed on [SurfaceLayer.Overlay].
 */
fun <I : Any> TopologyScope.notificationRegion(
    id: String,
    handle: ListHandle<ToastItem, ToastItemContract<I>>,
    label: Signal<String> = "Notifications".asSignal,
    politeness: LivePoliteness = LivePoliteness.Polite,
    dismissLabel: Signal<String> = "Dismiss".asSignal,
    emptyText: String = "",
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ListHandle<ToastItem, ToastItemContract<I>>> {
    requireNonBlankIfConstant(label) { "notificationRegion '$id' label must not be blank" }
    return surface(
        id = id,
        tone = SurfaceTone.Canvas.asSignal,
        layer = SurfaceLayer.Overlay,
        padding = Space.Sm,
        radius = Radii.None,
        bordered = false,
        tag = "section",
        ariaLabel = label,
        modifier = modifier,
    ) {
        toastStack(
            id = "$id.stack",
            handle = handle,
            politeness = politeness,
            dismissLabel = dismissLabel,
            emptyText = emptyText,
        )
    }
}

/**
 * Fixed-position bottom-right toast overlay composed strictly from `:blok-primitives`
 * [liveRegion] (`role="status"`, `aria-live="polite"`, `aria-atomic="true"`), [showWhen],
 * [surface], [row], [text], optional Handle-First action [button] (e.g. `"Undo"`), and optional
 * compact dismiss [iconButton].
 *
 * The polite [liveRegion] stays mounted out-of-flow (`position: fixed`) so assistive technologies
 * reliably announce newly appearing messages when [visible] transitions from `false` to `true`,
 * while any bound [actionHandle] and [dismissHandle] remain registered in the topology graph even
 * while hidden.
 *
 * @param id Non-blank stable node identifier for the toast surface (`"$id.live"` for the polite
 *   live region, `"$id.show"` for the visibility branch, `"$id.message"` for copy, `"$id.action"`
 *   for the optional CTA, and `"$id.dismiss"` for the optional dismiss trigger).
 * @param visible Reactive boolean signal controlling whether the floating toast is visible.
 * @param message Reactive notification message displayed inside the toast.
 * @param customTone Optional reactive custom tone key registered in `ThemeSpec.customTones`
 *   (for example a dark inverse toast tone). Takes precedence over [tone] when non-null.
 * @param tone Reactive semantic [SurfaceTone] fallback when [customTone] is `null` (defaults to
 *   [SurfaceTone.Elevated]).
 * @param actionLabel Optional reactive non-blank label for [actionHandle] (required when
 *   [actionHandle] is non-null, e.g. `"Undo"`).
 * @param actionHandle Optional contract [ActionHandle] bound to an inline toast CTA button.
 * @param showAction Reactive boolean gating visibility of the inline CTA button while keeping
 *   [actionHandle] bound in the topology (defaults to `true`).
 * @param dismissHandle Optional contract [ActionHandle] bound to a compact `>= 24px` dismiss
 *   [iconButton].
 * @param dismissAccessibleLabel Non-blank reactive `aria-label` for [dismissHandle]
 *   (defaults to `"Dismiss notification"`).
 * @param leadingContent Optional leading topology builder (for example a colored status dot or SVG icon).
 * @param actionModifier Token-governed [StyleModifier] overrides applied to the inline CTA button.
 * @param modifier Token-governed [StyleModifier] overrides layered over the default bottom-right
 *   fixed positioning, elevation shadow, and entrance motion on the toast [surface].
 * @param dynamicModifier Optional reactive [Signal] of [StyleModifier] layered on top of [modifier].
 * @throws IllegalArgumentException if [id] is blank, [actionHandle] is provided with a `null` or
 *   constant-blank [actionLabel], or [dismissHandle] is provided with a constant-blank [dismissAccessibleLabel].
 */
fun TopologyScope.floatingToast(
    id: String,
    visible: Signal<Boolean>,
    message: Signal<String>,
    customTone: Signal<String?> = constSignal(null),
    tone: Signal<SurfaceTone> = SurfaceTone.Elevated.asSignal,
    actionLabel: Signal<String>? = null,
    actionHandle: ActionHandle<*>? = null,
    showAction: Signal<Boolean> = constSignal(true),
    dismissHandle: ActionHandle<*>? = null,
    dismissAccessibleLabel: Signal<String> = constSignal("Dismiss notification"),
    leadingContent: (TopologyScope.() -> Unit)? = null,
    actionModifier: StyleModifier = StyleModifier.Empty,
    modifier: StyleModifier = StyleModifier.Empty,
    dynamicModifier: Signal<StyleModifier>? = null,
) {
    require(id.isNotBlank()) { "floatingToast id must not be blank" }
    if (actionHandle != null) {
        require(actionLabel != null) {
            "floatingToast '$id' actionLabel must not be null when actionHandle is provided"
        }
        requireNonBlankIfConstant(actionLabel) {
            "floatingToast '$id' actionLabel must not be blank when actionHandle is provided"
        }
    }
    if (dismissHandle != null) {
        requireNonBlankIfConstant(dismissAccessibleLabel) {
            "floatingToast '$id' dismissAccessibleLabel must not be blank"
        }
    }

    val surfaceCustomTone: Signal<String?>? = if (customTone.isConstant && customTone.currentUntracked().isNullOrBlank()) {
        null
    } else {
        customTone
    }
    val toastSurfaceModifier = StyleModifier.Empty
        .position(CssPosition.Fixed)
        .insetBlockEnd("1.25rem")
        .insetInlineEnd("1.25rem")
        .zIndex(60)
        .maxInlineSize("min(26rem, calc(100% - 2.5rem))")
        .shadow(ShadowToken.Lg)
        .animate(MotionPreset.SlideUp)
        .then(modifier)

    liveRegion(
        id = "$id.live",
        politeness = LivePoliteness.Polite,
        atomic = true,
        modifier = StyleModifier.Empty
            .position(CssPosition.Fixed)
            .insetBlockEnd("0")
            .insetInlineEnd("0")
            .zIndex(60),
    ) {
        showWhen(
            id = "$id.show",
            condition = visible,
            flat = true,
        ) {
            surface(
                id = id,
                tone = tone,
                customTone = surfaceCustomTone,
                layer = SurfaceLayer.Overlay,
                padding = Space.Sm,
                radius = Radii.Lg,
                bordered = true,
                tag = "div",
                modifier = toastSurfaceModifier,
                dynamicModifier = dynamicModifier,
            ) {
                row(
                    id = "$id.row",
                    gap = Space.Sm,
                    align = FlexAlign.Center,
                    wrap = false,
                ) {
                    leadingContent?.invoke(this)
                    text(
                        id = "$id.message",
                        content = message,
                        tone = TextTone.Primary,
                        emphasis = TextEmphasis.Label,
                        tag = "span",
                        modifier = StyleModifier.Empty.flex("1 1 auto"),
                    )
                    if (actionHandle != null && actionLabel != null) {
                        showWhen(
                            id = "$id.action.show",
                            condition = showAction,
                            flat = true,
                        ) {
                            button(
                                id = "$id.action",
                                handle = actionHandle,
                                label = actionLabel,
                                variant = ButtonVariant.Ghost.asSignal,
                                compact = true,
                                modifier = StyleModifier.Empty
                                    .radius(RadiusScale.Pill)
                                    .flexShrink(0)
                                    .then(actionModifier),
                            )
                        }
                    }
                    if (dismissHandle != null) {
                        iconButton(
                            id = "$id.dismiss",
                            handle = dismissHandle,
                            accessibleLabel = dismissAccessibleLabel,
                            variant = ButtonVariant.Ghost.asSignal,
                            compact = true,
                            modifier = StyleModifier.Empty
                                .radius(RadiusScale.Pill)
                                .flexShrink(0),
                        ) {
                            svg(
                                id = "$id.dismiss.icon",
                                viewBox = "0 0 16 16",
                                accessibleLabel = null,
                                inlineSize = Px(12),
                                blockSize = Px(12),
                            ) {
                                path(
                                    d = "M 4 4 L 12 12 M 12 4 L 4 12",
                                    fill = "none",
                                    stroke = "currentColor",
                                    strokeWidth = "2",
                                    strokeLinecap = "round",
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Accessible loading state panel composed from `:blok-primitives` [surface], [liveRegion]
 * (`aria-busy="true"` by default), [column], [row], decorative [svg] progress ring, [text], and
 * reduced-motion-safe surface-token placeholder blocks.
 */
fun TopologyScope.loadingState(
    id: String,
    label: Signal<String> = "Loading...".asSignal,
    detail: Signal<String>? = null,
    busy: Signal<Boolean> = true.asSignal,
    placeholderRows: Int = 3,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    requireNonBlankIfConstant(label) { "loadingState '$id' label must not be blank" }
    require(placeholderRows >= 1) { "loadingState '$id' placeholderRows must be >= 1, got $placeholderRows" }

    val blockTone = tone.map { placeholderToneFor(it) }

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
                        modifier = StyleModifier.Empty.animate(MotionPreset.Spin, isStatusOrLoading = true),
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
                detail?.let { detailSig ->
                    if (detailSig.isConstant) {
                        if (detailSig.currentUntracked().isNotBlank()) {
                            text(
                                id = "$id.detail",
                                content = detailSig,
                                tone = TextTone.Secondary,
                                emphasis = TextEmphasis.Caption,
                                tag = "p",
                            )
                        }
                    } else {
                        showWhen(id = "$id.detail.show", condition = detailSig.map { it.isNotBlank() }) {
                            text(
                                id = "$id.detail",
                                content = detailSig,
                                tone = TextTone.Secondary,
                                emphasis = TextEmphasis.Caption,
                                tag = "p",
                            )
                        }
                    }
                }
                for (index in 0 until placeholderRows) {
                    skeletonBlock(
                        id = "$id.bar.$index",
                        tone = blockTone,
                        padding = Space.Sm,
                        spacerSize = Space.Xs,
                        modifier = StyleModifier.Empty.animate(MotionPreset.Shimmer, isStatusOrLoading = true),
                    )
                }
            }
        }
    }
}

/**
 * Reduced-motion-safe card placeholder composed from `:blok-primitives` [surface], [liveRegion]
 * (`aria-busy="true"` by default), [visuallyHidden], [column], [row], and surface-token skeleton
 * layout blocks with zero layout shift.
 */
fun TopologyScope.skeletonCard(
    id: String,
    label: Signal<String> = "Loading content".asSignal,
    lines: Int = 3,
    showMedia: Boolean = false,
    showFooter: Boolean = false,
    busy: Signal<Boolean> = true.asSignal,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    requireNonBlankIfConstant(label) { "skeletonCard '$id' label must not be blank" }
    require(lines >= 1) { "skeletonCard '$id' lines must be >= 1, got $lines" }

    val blockTone = tone.map { placeholderToneFor(it) }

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
                    skeletonBlock(
                        id = "$id.media",
                        tone = blockTone,
                        padding = Space.Xl,
                        spacerSize = Space.Xl,
                        modifier = StyleModifier.Empty.animate(MotionPreset.Pulse, isStatusOrLoading = true),
                    )
                }
                skeletonBlock(
                    id = "$id.title",
                    tone = blockTone,
                    padding = Space.Sm,
                    spacerSize = Space.Sm,
                    modifier = StyleModifier.Empty.animate(MotionPreset.Pulse, isStatusOrLoading = true),
                )
                for (index in 0 until lines) {
                    skeletonBlock(
                        id = "$id.line.$index",
                        tone = blockTone,
                        padding = Space.Xs,
                        spacerSize = Space.Xs,
                        modifier = StyleModifier.Empty.animate(MotionPreset.Pulse, isStatusOrLoading = true),
                    )
                }
                if (showFooter) {
                    row(
                        id = "$id.footer",
                        gap = Space.Sm,
                        align = FlexAlign.Center,
                        justify = FlexJustify.End,
                    ) {
                        skeletonBlock(
                            id = "$id.footer.0",
                            tone = blockTone,
                            padding = Space.Sm,
                            spacerSize = Space.Lg,
                            radius = Radii.Pill,
                            modifier = StyleModifier.Empty.animate(MotionPreset.Pulse, isStatusOrLoading = true),
                        )
                        skeletonBlock(
                            id = "$id.footer.1",
                            tone = blockTone,
                            padding = Space.Sm,
                            spacerSize = Space.Lg,
                            radius = Radii.Pill,
                            modifier = StyleModifier.Empty.animate(MotionPreset.Pulse, isStatusOrLoading = true),
                        )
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
 */
fun <I : Any> TopologyScope.menuPopover(
    id: String,
    overlay: OverlayHandle<I>,
    triggerAction: ActionHandle<I>,
    triggerLabel: Signal<String>,
    items: List<MenuActionItem<I>>,
    menuLabel: Signal<String> = triggerLabel.map { "$it menu" },
    triggerVariant: Signal<ButtonVariant> = ButtonVariant.Secondary.asSignal,
    anchorId: String = "$id.anchor",
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<OverlayHandle<I>> {
    requireNonBlankIfConstant(triggerLabel) { "menuPopover '$id' triggerLabel must not be blank" }
    requireNonBlankIfConstant(menuLabel) { "menuPopover '$id' menuLabel must not be blank" }
    require(anchorId.isNotBlank()) { "menuPopover '$id' anchorId must not be blank" }
    require(items.isNotEmpty()) { "menuPopover '$id' requires at least one MenuActionItem" }

    return row(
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
        popover(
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
}
