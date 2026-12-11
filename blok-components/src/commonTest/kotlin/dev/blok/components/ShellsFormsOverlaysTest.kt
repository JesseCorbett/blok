@file:OptIn(BlokInternal::class)

package dev.blok.components

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.InvariantViolation
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.TransactionOutcome
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.components.builder.ActionSpec
import dev.blok.components.builder.SemanticTone
import dev.blok.components.builder.actionFooterRow
import dev.blok.components.builder.cardFrame
import dev.blok.components.builder.cardHeader
import dev.blok.components.builder.guardAlertBanners
import dev.blok.components.builder.renderActionSpec
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.BooleanFieldHandle
import dev.blok.contract.Bound
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.FormHandle
import dev.blok.contract.HandleId
import dev.blok.contract.ListHandle
import dev.blok.contract.NavigationHandle
import dev.blok.contract.OverlayHandle
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.LivePoliteness
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.heading
import dev.blok.primitives.text
import dev.blok.primitives.textInput
import dev.blok.spec.AuditSeverity
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.spec.IntentCodec
import dev.blok.spec.SemanticAuditor
import dev.blok.style.AnimationSpec
import dev.blok.style.MotionPreset
import dev.blok.style.ScopedStyleCollector
import dev.blok.style.SurfaceLayer
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.topology.ConditionalNode
import dev.blok.topology.KeyedListNode
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.SemanticNode
import dev.blok.topology.SvgNode
import dev.blok.topology.TopologyScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private enum class AppRoute(val path: String, val title: String) {
    Overview("/overview", "Overview"),
    Settings("/settings", "Settings"),
    Audit("/audit", "Audit"),
}

private enum class SettingsTab(val label: String) {
    General("General"),
    Security("Security"),
    Billing("Billing"),
}

private enum class RegionOption(val label: String) {
    UsEast("US East"),
    EuWest("EU West"),
    ApSouth("AP South"),
}

private sealed interface ShellSuiteIntent {
    data class Navigate(val route: AppRoute) : ShellSuiteIntent
    data class SetTab(val tab: SettingsTab) : ShellSuiteIntent
    data class SetProjectName(val value: String) : ShellSuiteIntent
    data class SetRegion(val region: RegionOption) : ShellSuiteIntent
    data class ToggleAlerts(val enabled: Boolean) : ShellSuiteIntent
    data object ToggleSidebar : ShellSuiteIntent
    data object ToggleDrawer : ShellSuiteIntent
    data object CloseDrawer : ShellSuiteIntent
    data object SubmitForm : ShellSuiteIntent
    data object CancelForm : ShellSuiteIntent
    data class SetSubmitting(val busy: Boolean) : ShellSuiteIntent
    data object OpenDeleteDialog : ShellSuiteIntent
    data object CloseDeleteDialog : ShellSuiteIntent
    data object ConfirmDelete : ShellSuiteIntent
    data class SetDeleteLocked(val locked: Boolean) : ShellSuiteIntent
    data class DismissToast(val toastId: String) : ShellSuiteIntent
    data class RetryToast(val toastId: String) : ShellSuiteIntent
    data object ToggleRowMenuA : ShellSuiteIntent
    data object CloseRowMenuA : ShellSuiteIntent
    data object EditRowA : ShellSuiteIntent
    data object DeleteRowA : ShellSuiteIntent
    data object ToggleRowMenuB : ShellSuiteIntent
    data object CloseRowMenuB : ShellSuiteIntent
    data object EditRowB : ShellSuiteIntent
    data object DeleteRowB : ShellSuiteIntent
    data class SetThemeMode(val mode: ThemeMode) : ShellSuiteIntent
    data class SetLoading(val loading: Boolean) : ShellSuiteIntent
}

private object ShellSuiteCodec : IntentCodec<ShellSuiteIntent> {
    override fun intentName(intent: ShellSuiteIntent): String = intent::class.simpleName ?: "Intent"
    override fun encodePayload(intent: ShellSuiteIntent): String = "{}"
    override fun decode(intentName: String, payloadJson: String): ShellSuiteIntent = ShellSuiteIntent.ToggleSidebar
}

private class ShellSuiteStore(chronicle: Chronicle) : BlokStore(chronicle, "suite") {
    val themeMode by cell(ThemeMode.Dark)
    val route by cell(AppRoute.Overview)
    val activeTab by cell(SettingsTab.General)
    val sidebarOpen by cell(true)
    val drawerOpen by cell(false)
    val projectName by cell("")
    val region by cell(RegionOption.UsEast)
    val alertsEnabled by cell(true)
    val formDirty by cell(false)
    val formSubmitting by cell(false)
    val submittedCount by cell(0)
    val deleteDialogOpen by cell(false)
    val deleteLocked by cell(false)
    val deletedCount by cell(0)
    val loading by cell(true)
    val menuAOpen by cell(false)
    val menuBOpen by cell(false)
    val lastMenuAction by cell("")
    val toasts by cell(
        listOf(
            ToastItem("t1", "Deployment ready", "Rollout wave 1 verified.", ToastTone.Success),
            ToastItem("t2", "High latency", "p99 exceeded 250ms in EU West.", ToastTone.Warning, badgeLabel = "SLO"),
            ToastItem("t3", "Sync failed", "Retrying webhook delivery.", ToastTone.Danger),
            ToastItem("t4", "Scheduled maintenance", "Window starts 02:00 UTC.", ToastTone.Info),
            ToastItem("t5", "Audit archived", "", ToastTone.Neutral),
        ),
    )

    val formValid by computed("form.valid") { projectName.value.trim().length >= 3 }
}

private class ShellSuiteContract(store: ShellSuiteStore) : BlokContract() {
    val navOverview = navigation<ShellSuiteIntent>(
        id = "nav.overview",
        href = constSignal(AppRoute.Overview.path),
        isCurrent = store.route.map { it == AppRoute.Overview },
        description = "Go to overview",
    ) { ShellSuiteIntent.Navigate(AppRoute.Overview) }

    val navSettings = navigation<ShellSuiteIntent>(
        id = "nav.settings",
        href = constSignal(AppRoute.Settings.path),
        isCurrent = store.route.map { it == AppRoute.Settings },
        description = "Go to settings",
    ) { ShellSuiteIntent.Navigate(AppRoute.Settings) }

    val navAudit = navigation<ShellSuiteIntent>(
        id = "nav.audit",
        href = constSignal(AppRoute.Audit.path),
        isCurrent = store.route.map { it == AppRoute.Audit },
        description = "Go to audit log",
    ) { ShellSuiteIntent.Navigate(AppRoute.Audit) }

    val sideRoute = choice<AppRoute, ShellSuiteIntent>(
        id = "side.route",
        selected = store.route,
        options = AppRoute.entries.map { ChoiceHandleOption(it, it.title, it.name.lowercase()) },
        required = false,
        description = "Sidebar route selector",
    ) { ShellSuiteIntent.Navigate(it) }

    val crumbHome = navigation<ShellSuiteIntent>(
        id = "crumb.home",
        href = constSignal("/"),
        isCurrent = constSignal(false),
        description = "Home breadcrumb",
    ) { ShellSuiteIntent.Navigate(AppRoute.Overview) }

    val crumbCurrent = navigation<ShellSuiteIntent>(
        id = "crumb.current",
        href = store.route.map { it.path },
        isCurrent = constSignal(true),
        description = "Current breadcrumb",
    ) { ShellSuiteIntent.Navigate(store.route.currentUntracked()) }

    val toggleDrawer = action<ShellSuiteIntent>(
        id = "drawer.toggle",
        description = "Toggle mobile navigation drawer",
    ) { ShellSuiteIntent.ToggleDrawer }

    val drawerOverlay = overlay<ShellSuiteIntent>(
        id = "drawer.overlay",
        isOpen = store.drawerOpen,
        onClose = { ShellSuiteIntent.CloseDrawer },
        onOpen = { ShellSuiteIntent.ToggleDrawer },
        modal = true,
        required = true,
        description = "Mobile navigation drawer",
    )

    val toggleSidebar = action<ShellSuiteIntent>(
        id = "sidebar.toggle",
        description = "Toggle sidebar visibility",
    ) { ShellSuiteIntent.ToggleSidebar }

    val settingsTabs = choice<SettingsTab, ShellSuiteIntent>(
        id = "settings.tabs",
        selected = store.activeTab,
        options = SettingsTab.entries.map { ChoiceHandleOption(it, it.label, it.name.lowercase()) },
        description = "Settings sections",
    ) { ShellSuiteIntent.SetTab(it) }

    val projectForm = form<ShellSuiteIntent>(
        id = "project.form",
        dirty = store.formDirty,
        valid = store.formValid,
        submitting = store.formSubmitting,
        description = "Project configuration form",
    ) { ShellSuiteIntent.SubmitForm }

    val projectNameField = textField<ShellSuiteIntent>(
        id = "project.name",
        value = store.projectName,
        requiredField = true,
        hint = "At least 3 characters",
        description = "Project display name",
    ) { ShellSuiteIntent.SetProjectName(it) }

    val submitProject = action<ShellSuiteIntent>(
        id = "project.submit",
        pending = store.formSubmitting,
        description = "Submit project settings",
    ) { ShellSuiteIntent.SubmitForm }

    val cancelProject = action<ShellSuiteIntent>(
        id = "project.cancel",
        description = "Cancel edits",
    ) { ShellSuiteIntent.CancelForm }

    val regionChoice = choice<RegionOption, ShellSuiteIntent>(
        id = "settings.region",
        selected = store.region,
        options = RegionOption.entries.map { ChoiceHandleOption(it, it.label, it.name.lowercase()) },
        description = "Primary region",
    ) { ShellSuiteIntent.SetRegion(it) }

    val alertsToggle = booleanField<ShellSuiteIntent>(
        id = "settings.alerts",
        checked = store.alertsEnabled,
        description = "Enable incident alerts",
    ) { ShellSuiteIntent.ToggleAlerts(it) }

    val openDelete = action<ShellSuiteIntent>(
        id = "delete.open",
        description = "Open delete confirmation",
    ) { ShellSuiteIntent.OpenDeleteDialog }

    val deleteOverlay = overlay<ShellSuiteIntent>(
        id = "delete.overlay",
        isOpen = store.deleteDialogOpen,
        onClose = { ShellSuiteIntent.CloseDeleteDialog },
        onOpen = { ShellSuiteIntent.OpenDeleteDialog },
        modal = true,
        required = true,
        description = "Delete confirmation modal",
    )

    val confirmDelete = action<ShellSuiteIntent>(
        id = "delete.confirm",
        description = "Permanently delete project",
    ) { ShellSuiteIntent.ConfirmDelete }

    val cancelDelete = action<ShellSuiteIntent>(
        id = "delete.cancel",
        description = "Cancel deletion",
    ) { ShellSuiteIntent.CloseDeleteDialog }

    val toastList = list<ToastItem, ToastItemContract<ShellSuiteIntent>>(
        id = "toasts.list",
        items = store.toasts,
        keyOf = { it.id },
        itemContract = { key, itemSignal ->
            val snapshot = itemSignal.currentUntracked()
            ToastItemContract(
                itemKey = key,
                onDismiss = { ShellSuiteIntent.DismissToast(key) },
                onAction = if (snapshot.tone == ToastTone.Danger) {
                    { ShellSuiteIntent.RetryToast(key) }
                } else {
                    null
                },
                actionLabel = if (snapshot.tone == ToastTone.Danger) "Retry" else null,
            )
        },
        description = "Active toast notifications",
    )

    val menuATrigger = action<ShellSuiteIntent>(
        id = "menuA.trigger",
        description = "Toggle row A menu",
    ) { ShellSuiteIntent.ToggleRowMenuA }

    val menuAOverlay = overlay<ShellSuiteIntent>(
        id = "menuA.overlay",
        isOpen = store.menuAOpen,
        onClose = { ShellSuiteIntent.CloseRowMenuA },
        modal = false,
        required = true,
        description = "Row A actions popover",
    )

    val menuAEdit = action<ShellSuiteIntent>(
        id = "menuA.edit",
        description = "Edit row A",
    ) { ShellSuiteIntent.EditRowA }

    val menuADelete = action<ShellSuiteIntent>(
        id = "menuA.delete",
        description = "Delete row A",
    ) { ShellSuiteIntent.DeleteRowA }

    val menuBTrigger = action<ShellSuiteIntent>(
        id = "menuB.trigger",
        description = "Toggle row B menu",
    ) { ShellSuiteIntent.ToggleRowMenuB }

    val menuBOverlay = overlay<ShellSuiteIntent>(
        id = "menuB.overlay",
        isOpen = store.menuBOpen,
        onClose = { ShellSuiteIntent.CloseRowMenuB },
        modal = false,
        required = true,
        description = "Row B actions popover",
    )

    val menuBEdit = action<ShellSuiteIntent>(
        id = "menuB.edit",
        description = "Edit row B",
    ) { ShellSuiteIntent.EditRowB }

    val menuBDelete = action<ShellSuiteIntent>(
        id = "menuB.delete",
        description = "Delete row B",
    ) { ShellSuiteIntent.DeleteRowB }
}

private fun buildSuiteDefinition(
    theme: ThemeSpec,
    shellLayout: AppShellLayout = AppShellLayout.CollapsibleSidebar,
    capturedTabsReceipt: MutableList<Bound<ChoiceHandle<SettingsTab, ShellSuiteIntent>>> = mutableListOf(),
    capturedFormReceipt: MutableList<Bound<FormHandle<ShellSuiteIntent>>> = mutableListOf(),
    capturedDialogReceipt: MutableList<Bound<OverlayHandle<ShellSuiteIntent>>> = mutableListOf(),
    capturedRegionReceipt: MutableList<Bound<ChoiceHandle<RegionOption, ShellSuiteIntent>>> = mutableListOf(),
    capturedToggleReceipt: MutableList<Bound<BooleanFieldHandle<ShellSuiteIntent>>> = mutableListOf(),
    capturedToastReceipt: MutableList<Bound<ListHandle<ToastItem, ToastItemContract<ShellSuiteIntent>>>> = mutableListOf(),
    capturedMenuReceipt: MutableList<Bound<OverlayHandle<ShellSuiteIntent>>> = mutableListOf(),
): BlokDefinition<ShellSuiteStore, ShellSuiteIntent, Unit> = BlokDefinition(
    id = "blok.components.wave2a.suite",
    description = "Wave 2A navigation, shells, forms, overlays, and async feedback suite",
    theme = theme,
    intentCodec = ShellSuiteCodec,
    createStore = { ShellSuiteStore(it) },
    intentDescriptors = emptyList(),
    registerInvariants = { chronicle, store ->
        chronicle.registerInvariant(
            id = "project.name-min-length",
            description = "Project name must be at least 3 characters before submission.",
        ) {
            if (store.submittedCount.value > 0 && store.projectName.value.trim().length < 3) {
                InvariantVerdict.Fail("Project name must contain at least 3 characters.")
            } else {
                InvariantVerdict.Pass
            }
        }
        chronicle.registerInvariant(
            id = "project.delete-not-locked",
            description = "Cannot delete project while deletion protection is active.",
        ) {
            if (store.deletedCount.value > 0 && store.deleteLocked.value) {
                InvariantVerdict.Fail("Disable deletion protection before deleting this project.")
            } else {
                InvariantVerdict.Pass
            }
        }
    },
    transition = { store, intent ->
        when (intent) {
            is ShellSuiteIntent.Navigate -> store.route.set(intent.route)
            is ShellSuiteIntent.SetTab -> store.activeTab.set(intent.tab)
            is ShellSuiteIntent.SetProjectName -> {
                store.projectName.set(intent.value)
                store.formDirty.set(true)
            }
            is ShellSuiteIntent.SetRegion -> store.region.set(intent.region)
            is ShellSuiteIntent.ToggleAlerts -> store.alertsEnabled.set(intent.enabled)
            ShellSuiteIntent.ToggleSidebar -> store.sidebarOpen.update { !it }
            ShellSuiteIntent.ToggleDrawer -> store.drawerOpen.update { !it }
            ShellSuiteIntent.CloseDrawer -> store.drawerOpen.set(false)
            ShellSuiteIntent.SubmitForm -> {
                store.submittedCount.update { it + 1 }
                store.formDirty.set(false)
            }
            ShellSuiteIntent.CancelForm -> {
                store.projectName.set("")
                store.formDirty.set(false)
            }
            is ShellSuiteIntent.SetSubmitting -> store.formSubmitting.set(intent.busy)
            ShellSuiteIntent.OpenDeleteDialog -> store.deleteDialogOpen.set(true)
            ShellSuiteIntent.CloseDeleteDialog -> store.deleteDialogOpen.set(false)
            ShellSuiteIntent.ConfirmDelete -> {
                store.deletedCount.update { it + 1 }
                store.deleteDialogOpen.set(false)
            }
            is ShellSuiteIntent.SetDeleteLocked -> store.deleteLocked.set(intent.locked)
            is ShellSuiteIntent.DismissToast -> store.toasts.update { list -> list.filterNot { it.id == intent.toastId } }
            is ShellSuiteIntent.RetryToast -> store.toasts.update { list ->
                list.map { if (it.id == intent.toastId) it.copy(message = "Retry dispatched.") else it }
            }
            ShellSuiteIntent.ToggleRowMenuA -> store.menuAOpen.update { !it }
            ShellSuiteIntent.CloseRowMenuA -> store.menuAOpen.set(false)
            ShellSuiteIntent.EditRowA -> {
                store.lastMenuAction.set("editA")
                store.menuAOpen.set(false)
            }
            ShellSuiteIntent.DeleteRowA -> {
                store.lastMenuAction.set("deleteA")
                store.menuAOpen.set(false)
            }
            ShellSuiteIntent.ToggleRowMenuB -> store.menuBOpen.update { !it }
            ShellSuiteIntent.CloseRowMenuB -> store.menuBOpen.set(false)
            ShellSuiteIntent.EditRowB -> {
                store.lastMenuAction.set("editB")
                store.menuBOpen.set(false)
            }
            ShellSuiteIntent.DeleteRowB -> {
                store.lastMenuAction.set("deleteB")
                store.menuBOpen.set(false)
            }
            is ShellSuiteIntent.SetThemeMode -> store.themeMode.set(intent.mode)
            is ShellSuiteIntent.SetLoading -> store.loading.set(intent.loading)
        }
        emptyList()
    },
    titleSignal = { constSignal("Blok Control Plane") },
    themeModeSignal = { it.themeMode },
    contractFactory = { ShellSuiteContract(it) },
    projections = mapOf(
        dev.blok.contract.ProjectionId.Default to { store ->
            val c = contract as ShellSuiteContract
            appShell(
                id = "app.shell",
                layout = shellLayout,
                sidebarOpen = store.sidebarOpen,
                header = {
                    topNavBar(
                        id = "top.nav",
                        items = listOf(
                            NavLinkItem("overview", c.navOverview, "Overview".asSignal),
                            NavLinkItem("settings", c.navSettings, "Settings".asSignal),
                            NavLinkItem("audit", c.navAudit, "Audit".asSignal),
                        ),
                        brand = {
                            text("brand.name", "Blok Cloud".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                        },
                        actions = {
                            button("top.toggle.sidebar", c.toggleSidebar, "Toggle Sidebar".asSignal, ButtonVariant.Ghost.asSignal)
                            button("top.open.delete", c.openDelete, "Delete Project".asSignal, ButtonVariant.Danger.asSignal)
                        },
                        mobileDrawer = c.drawerOverlay,
                        mobileDrawerTrigger = c.toggleDrawer,
                        mobileDrawerContent = {
                            text("drawer.info", "Mobile navigation drawer ready.".asSignal, tone = TextTone.Secondary)
                        },
                    )
                },
                sidebar = {
                    sideNav(
                        id = "side.nav",
                        routeChoice = c.sideRoute,
                        routeLabel = "Workspace Sections".asSignal,
                        brand = {
                            text("side.brand", "Aegis Workspace".asSignal, emphasis = TextEmphasis.Label, tag = "span")
                        },
                    )
                },
                detail = {
                    loadingState(
                        id = "detail.loading",
                        label = "Syncing telemetry".asSignal,
                        detail = "Streaming region health snapshots...".asSignal,
                        busy = store.loading,
                        placeholderRows = 2,
                    )
                    skeletonCard(
                        id = "detail.skeleton",
                        label = "Loading cluster summary".asSignal,
                        lines = 3,
                        showMedia = true,
                        showFooter = true,
                        busy = store.loading,
                    )
                },
                footer = {
                    text("app.footer.copy", "Blok Zero-Privilege Shell".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                },
            ) {
                heading(id = "page.h1", level = 1, text = "Workspace Console".asSignal)

                breadcrumbs(
                    id = "page.crumbs",
                    items = listOf(
                        BreadcrumbItem("home", "Home".asSignal, c.crumbHome),
                        BreadcrumbItem("section", "Console".asSignal),
                        BreadcrumbItem("current", store.route.map { it.title }, c.crumbCurrent),
                    ),
                )

                capturedTabsReceipt += tabs(
                    id = "settings.tabs.widget",
                    handle = c.settingsTabs,
                    label = "Settings Categories".asSignal,
                    panels = mapOf(
                        SettingsTab.General to {
                            text("tab.general.copy", "General workspace preferences.".asSignal)
                        },
                        SettingsTab.Security to {
                            text("tab.security.copy", "MFA and API token rotation policies.".asSignal)
                        },
                        SettingsTab.Billing to {
                            text("tab.billing.copy", "Usage tiers and monthly spend caps.".asSignal)
                        },
                    ),
                )

                capturedFormReceipt += formCard(
                    id = "project.form.card",
                    handle = c.projectForm,
                    title = "Project Settings".asSignal,
                    description = "Configure core project metadata and regional defaults.".asSignal,
                    submitAction = c.submitProject,
                    submitLabel = "Save Project".asSignal,
                    submittingLabel = "Saving...".asSignal,
                    cancelAction = c.cancelProject,
                    cancelLabel = "Reset Form".asSignal,
                ) {
                    formSection(
                        id = "project.identity",
                        title = "Identity".asSignal,
                        description = "Visible across deployments and audit logs.".asSignal,
                    ) {
                        textInput(
                            id = "project.name.input",
                            handle = c.projectNameField,
                            label = "Project Name".asSignal,
                            placeholder = "aegis-prod".asSignal,
                        )
                    }

                    formSection(
                        id = "project.preferences",
                        title = "Preferences".asSignal,
                        showDivider = true,
                    ) {
                        capturedRegionReceipt += fieldRow(
                            id = "pref.region",
                            title = "Primary Region".asSignal,
                            handle = c.regionChoice,
                            description = "Default execution cluster for new services.".asSignal,
                        )
                        capturedToggleReceipt += settingToggleCard(
                            id = "pref.alerts",
                            title = "Incident Alerts".asSignal,
                            handle = c.alertsToggle,
                            description = "Notify on-call engineers when error budgets burn.".asSignal,
                        )
                        fieldRow(
                            id = "pref.menus",
                            title = "Row Actions".asSignal,
                            description = "Anchored popovers with independent button disambiguation scopes.".asSignal,
                        ) {
                            capturedMenuReceipt += menuPopover(
                                id = "rowA.menu",
                                overlay = c.menuAOverlay,
                                triggerAction = c.menuATrigger,
                                triggerLabel = "Row A Actions".asSignal,
                                items = listOf(
                                    MenuActionItem("edit", c.menuAEdit, "Edit".asSignal),
                                    MenuActionItem("delete", c.menuADelete, "Delete".asSignal, ButtonVariant.Danger.asSignal),
                                ),
                            )
                            menuPopover(
                                id = "rowB.menu",
                                overlay = c.menuBOverlay,
                                triggerAction = c.menuBTrigger,
                                triggerLabel = "Row B Actions".asSignal,
                                items = listOf(
                                    MenuActionItem("edit", c.menuBEdit, "Edit".asSignal),
                                    MenuActionItem("delete", c.menuBDelete, "Delete".asSignal, ButtonVariant.Danger.asSignal),
                                ),
                            )
                        }
                    }
                }

                capturedDialogReceipt += confirmDialog(
                    id = "confirm.delete",
                    overlay = c.deleteOverlay,
                    title = "Delete Project".asSignal,
                    message = "This action permanently removes the project and its deployments.".asSignal,
                    confirmAction = c.confirmDelete,
                    confirmLabel = "Delete Permanently".asSignal,
                    cancelAction = c.cancelDelete,
                    cancelLabel = "Keep Project".asSignal,
                    destructive = true,
                )

                capturedToastReceipt += notificationRegion(
                    id = "notifications.region",
                    handle = c.toastList,
                    label = "System Notifications".asSignal,
                    politeness = LivePoliteness.Polite,
                )
            }
        },
    ),
)

class ShellsFormsOverlaysTest {

    @Test
    fun allWave2aComponentsBindContractsAuditCleanlyAcrossThemesAndModes() {
        val themes = listOf(
            ThemeSpec.synthesize(),
            ThemeSpec.editorial(),
            ThemeSpec.saasClean(),
        )
        for (theme in themes) {
            for (mode in ThemeMode.entries) {
                val instance = buildSuiteDefinition(theme).instantiate()
                if (mode != ThemeMode.Dark) {
                    instance.dispatch(ShellSuiteIntent.SetThemeMode(mode))
                }
                val report = SemanticAuditor.audit(instance.document, instance.chronicle, theme)
                assertTrue(
                    report.passed,
                    "Expected 0 audit violations for theme '${theme.name}' in $mode mode, got: ${report.violations}",
                )
                assertNoCssFootguns(instance.document.children)
            }
        }
    }

    @Test
    fun appShellSupportsAllThreeLayoutsAndSidebarToggle() {
        val theme = ThemeSpec.synthesize()
        for (layout in AppShellLayout.entries) {
            val instance = buildSuiteDefinition(theme, shellLayout = layout).instantiate()
            val report = SemanticAuditor.audit(instance.document, instance.chronicle, theme)
            assertTrue(report.passed, "Expected layout $layout to pass audit: ${report.violations}")

            val nodes = flattenNodes(instance.document.children).associateBy { it.id.value }
            val mainNode = nodes.getValue("app.shell.main") as PrimitiveElementNode
            assertEquals("main", mainNode.tag)

            val containerNode = nodes.getValue("app.shell.container") as PrimitiveElementNode
            assertEquals("inline-size", containerNode.inlineStyles["container-type"])
            assertEquals("blok-app-shell", containerNode.inlineStyles["container-name"])

            if (layout == AppShellLayout.CollapsibleSidebar || layout == AppShellLayout.SplitMasterDetail) {
                val sidebarCond = nodes.getValue("app.shell.sidebar.visible") as ConditionalNode
                val bodyGrid = nodes.getValue("app.shell.body") as PrimitiveElementNode
                assertEquals(null, nodes["app.shell.sidebar.box"], "Sidebar must not wrap inside size-contained containerBox")
                val colsSignal = checkNotNull(bodyGrid.dynamicStyles["grid-template-columns"]) {
                    "app.shell.body should drive grid-template-columns reactively"
                }
                assertEquals("16rem minmax(0, 1fr)", instance.chronicle.readNow { colsSignal.value })
                assertTrue(instance.chronicle.readNow { sidebarCond.condition.value })
                instance.dispatch(ShellSuiteIntent.ToggleSidebar)
                assertFalse(instance.chronicle.readNow { sidebarCond.condition.value })
                assertEquals("minmax(0, 1fr)", instance.chronicle.readNow { colsSignal.value })
                val afterCollapse = SemanticAuditor.audit(instance.document, instance.chronicle, theme)
                assertTrue(afterCollapse.passed, "Audit should pass after collapsing sidebar: ${afterCollapse.violations}")
            }

            if (layout == AppShellLayout.SplitMasterDetail) {
                assertNotNull(nodes["app.shell.master"], "SplitMasterDetail should emit master surface")
                assertNotNull(nodes["app.shell.detail"], "SplitMasterDetail should emit detail aside")
            }
        }
    }

    @Test
    fun navigationTabsBreadcrumbsAndMobileDrawerUpdateReactively() {
        val theme = ThemeSpec.synthesize()
        val tabsReceipts = mutableListOf<Bound<ChoiceHandle<SettingsTab, ShellSuiteIntent>>>()
        val instance = buildSuiteDefinition(theme, capturedTabsReceipt = tabsReceipts).instantiate()
        val chronicle = instance.chronicle
        val c = instance.contract as ShellSuiteContract
        val nodes = flattenNodes(instance.document.children).associateBy { it.id.value }

        // Bound receipt check
        assertEquals(Bound<ChoiceHandle<SettingsTab, ShellSuiteIntent>>(c.settingsTabs.id), tabsReceipts.single())

        // Distinct <nav> landmarks: topNavBar, sideNav, breadcrumbs
        val topNav = nodes.getValue("top.nav.nav") as PrimitiveElementNode
        val sideNav = nodes.getValue("side.nav.nav") as PrimitiveElementNode
        val crumbsNav = nodes.getValue("page.crumbs") as PrimitiveElementNode
        assertEquals("nav", topNav.tag)
        assertEquals("nav", sideNav.tag)
        assertEquals("nav", crumbsNav.tag)
        assertEquals("Primary navigation", topNav.staticAttrs["aria-label"])
        assertEquals("Sidebar navigation", sideNav.staticAttrs["aria-label"])
        assertEquals("Breadcrumb", crumbsNav.staticAttrs["aria-label"])

        // Breadcrumbs uses ordered <ol> list and trailing aria-current="page"
        val crumbsList = nodes.getValue("page.crumbs.list") as PrimitiveElementNode
        assertEquals("ol", crumbsList.tag)
        val trailingCrumb = nodes.getValue("page.crumbs.link.current") as PrimitiveElementNode
        assertEquals("page", trailingCrumb.staticAttrs["aria-current"])

        // Active route link switches aria-current="page" reactively
        val overviewLink = nodes.getValue("top.nav.link.overview") as PrimitiveElementNode
        val settingsLink = nodes.getValue("top.nav.link.settings") as PrimitiveElementNode
        assertEquals("page", chronicle.readNow { overviewLink.dynamicAttrs.getValue("aria-current").value })
        assertNull(chronicle.readNow { settingsLink.dynamicAttrs.getValue("aria-current").value })

        instance.dispatch(ShellSuiteIntent.Navigate(AppRoute.Settings))
        assertNull(chronicle.readNow { overviewLink.dynamicAttrs.getValue("aria-current").value })
        assertEquals("page", chronicle.readNow { settingsLink.dynamicAttrs.getValue("aria-current").value })
        assertEquals("Settings", chronicle.readNow { trailingCrumb.text!!.value })

        // Mobile drawer opens and closes via OverlayHandle
        val drawerDialog = nodes.getValue("top.nav.drawer") as PrimitiveElementNode
        assertEquals("dialog", drawerDialog.tag)
        assertFalse(chronicle.readNow { drawerDialog.open!!.value })
        instance.dispatch(ShellSuiteIntent.ToggleDrawer)
        assertTrue(chronicle.readNow { drawerDialog.open!!.value })
        instance.dispatch(ShellSuiteIntent.CloseDrawer)
        assertFalse(chronicle.readNow { drawerDialog.open!!.value })

        // Tabs toggle showWhen panels and re-audit cleanly
        val generalPanel = nodes.getValue("settings.tabs.widget.panel.general") as ConditionalNode
        val securityPanel = nodes.getValue("settings.tabs.widget.panel.security") as ConditionalNode
        val billingPanel = nodes.getValue("settings.tabs.widget.panel.billing") as ConditionalNode
        assertTrue(chronicle.readNow { generalPanel.condition.value })
        assertFalse(chronicle.readNow { securityPanel.condition.value })
        assertFalse(chronicle.readNow { billingPanel.condition.value })

        instance.dispatch(ShellSuiteIntent.SetTab(SettingsTab.Security))
        assertFalse(chronicle.readNow { generalPanel.condition.value })
        assertTrue(chronicle.readNow { securityPanel.condition.value })
        val tabAudit = SemanticAuditor.audit(instance.document, chronicle, theme)
        assertTrue(tabAudit.passed, "Audit should pass after switching tabs: ${tabAudit.violations}")

        // Verify subscribeBinding tracks tab conditional reactively
        val observedBilling = mutableListOf<Boolean>()
        val sub = chronicle.subscribeBinding("test.tabs.billing") {
            observedBilling += billingPanel.condition.value
        }
        instance.dispatch(ShellSuiteIntent.SetTab(SettingsTab.Billing))
        assertEquals(listOf(false, true), observedBilling)
        sub.dispose()
    }

    @Test
    fun formCardConsumesGuardSummaryAdvancesHeadingDepthAndTracksPendingState() {
        val theme = ThemeSpec.synthesize()
        val formReceipts = mutableListOf<Bound<FormHandle<ShellSuiteIntent>>>()
        val regionReceipts = mutableListOf<Bound<ChoiceHandle<RegionOption, ShellSuiteIntent>>>()
        val toggleReceipts = mutableListOf<Bound<BooleanFieldHandle<ShellSuiteIntent>>>()

        val instance = buildSuiteDefinition(
            theme = theme,
            capturedFormReceipt = formReceipts,
            capturedRegionReceipt = regionReceipts,
            capturedToggleReceipt = toggleReceipts,
        ).instantiate()
        val chronicle = instance.chronicle
        val c = instance.contract as ShellSuiteContract
        val nodes = flattenNodes(instance.document.children).associateBy { it.id.value }

        assertEquals(Bound<FormHandle<ShellSuiteIntent>>(c.projectForm.id), formReceipts.single())
        assertEquals(Bound<ChoiceHandle<RegionOption, ShellSuiteIntent>>(c.regionChoice.id), regionReceipts.single())
        assertEquals(Bound<BooleanFieldHandle<ShellSuiteIntent>>(c.alertsToggle.id), toggleReceipts.single())

        // Heading depth: H1 (page.h1) -> H2 (project.form.card.section.heading) -> H3 (project.identity.heading & project.preferences.heading)
        val formH2 = nodes.getValue("project.form.card.section.heading") as PrimitiveElementNode
        val sectionH3 = nodes.getValue("project.identity.heading") as PrimitiveElementNode
        assertEquals("h2", formH2.tag)
        assertEquals("h3", sectionH3.tag)

        // Initially projectName is "" -> FormHandle.guard is Blocked -> validation summary alertBanner is active!
        val validationCond = nodes.getValue("project.form.card.validation") as ConditionalNode
        val validationMsg = nodes.getValue("project.form.card.validation.banner.message") as PrimitiveElementNode
        assertTrue(chronicle.readNow { validationCond.condition.value }, "Expected validation banner visible when guard blocks")
        assertTrue(
            chronicle.readNow { validationMsg.text!!.value }.contains("at least 3 characters"),
            "Expected guard violation message in validation banner",
        )

        // Entering a valid project name resolves the guard and hides the validation summary banner
        instance.dispatch(ShellSuiteIntent.SetProjectName("aegis-core"))
        assertFalse(chronicle.readNow { validationCond.condition.value }, "Validation banner should hide when guard allows")

        // Pending-aware submit button label + aria-busy
        val submitBtn = nodes.getValue("project.form.card.submit") as PrimitiveElementNode
        assertEquals("Save Project", chronicle.readNow { submitBtn.text!!.value })
        assertNull(chronicle.readNow { submitBtn.dynamicAttrs.getValue("aria-busy").value })

        instance.dispatch(ShellSuiteIntent.SetSubmitting(true))
        assertEquals("Saving...", chronicle.readNow { submitBtn.text!!.value })
        assertEquals("true", chronicle.readNow { submitBtn.dynamicAttrs.getValue("aria-busy").value })

        // settingToggleCard switchToggle reactivity
        val alertSwitch = nodes.getValue("pref.alerts.toggle") as PrimitiveElementNode
        assertEquals("switch", alertSwitch.role)
        assertEquals("true", chronicle.readNow { alertSwitch.dynamicAttrs.getValue("aria-checked").value })
        instance.dispatch(ShellSuiteIntent.ToggleAlerts(false))
        assertEquals("false", chronicle.readNow { alertSwitch.dynamicAttrs.getValue("aria-checked").value })

        val postAudit = SemanticAuditor.audit(instance.document, chronicle, theme)
        assertTrue(postAudit.passed, "Audit should pass after form & settings updates: ${postAudit.violations}")
    }

    @Test
    fun confirmDialogDisplaysGuardImpactPreviewAndBlockedReason() {
        val theme = ThemeSpec.synthesize()
        val dialogReceipts = mutableListOf<Bound<OverlayHandle<ShellSuiteIntent>>>()
        val instance = buildSuiteDefinition(theme, capturedDialogReceipt = dialogReceipts).instantiate()
        val chronicle = instance.chronicle
        val c = instance.contract as ShellSuiteContract
        val nodes = flattenNodes(instance.document.children).associateBy { it.id.value }

        assertEquals(Bound<OverlayHandle<ShellSuiteIntent>>(c.deleteOverlay.id), dialogReceipts.single())

        val dialogNode = nodes.getValue("confirm.delete") as PrimitiveElementNode
        assertEquals("dialog", dialogNode.tag)
        assertEquals("true", dialogNode.staticAttrs["aria-modal"])
        assertEquals("any", dialogNode.staticAttrs["closedby"])
        assertFalse(chronicle.readNow { dialogNode.open!!.value })

        val impactCond = nodes.getValue("confirm.delete.impact") as ConditionalNode
        val impactMsg = nodes.getValue("confirm.delete.impact.banner.message") as PrimitiveElementNode
        val blockedCond = nodes.getValue("confirm.delete.blocked") as ConditionalNode
        val blockedMsg = nodes.getValue("confirm.delete.blocked.banner.message") as PrimitiveElementNode
        val confirmBtn = nodes.getValue("confirm.delete.confirm") as PrimitiveElementNode
        val cancelBtn = nodes.getValue("confirm.delete.cancel") as PrimitiveElementNode
        assertEquals("danger", confirmBtn.staticAttrs["data-variant"])
        assertEquals("secondary", cancelBtn.staticAttrs["data-variant"])

        // When deleteLocked == false, confirmAction.guard is Allowed -> impact preview banner shows predicted deltas summary
        instance.dispatch(ShellSuiteIntent.OpenDeleteDialog)
        assertTrue(chronicle.readNow { dialogNode.open!!.value })
        assertTrue(chronicle.readNow { impactCond.condition.value }, "Expected allowed impact preview banner")
        assertFalse(chronicle.readNow { blockedCond.condition.value })
        assertTrue(chronicle.readNow { impactMsg.text!!.value }.isNotBlank())

        // When deleteLocked == true, confirmAction.guard flips to Blocked -> modal switches to danger blocked banner
        instance.dispatch(ShellSuiteIntent.SetDeleteLocked(true))
        assertFalse(chronicle.readNow { impactCond.condition.value })
        assertTrue(chronicle.readNow { blockedCond.condition.value }, "Expected blocked guard banner inside confirmDialog")
        assertTrue(
            chronicle.readNow { blockedMsg.text!!.value }.contains("deletion protection"),
            "Expected Blocked.primaryReason in confirmDialog banner",
        )

        val lockedAudit = SemanticAuditor.audit(instance.document, chronicle, theme)
        assertTrue(lockedAudit.passed, "Expected clean audit while confirmDialog is blocked: ${lockedAudit.violations}")

        // Unlock and confirm deletion
        instance.dispatch(ShellSuiteIntent.SetDeleteLocked(false))
        instance.dispatch(ShellSuiteIntent.ConfirmDelete)
        assertFalse(chronicle.readNow { dialogNode.open!!.value })
        assertEquals(1, chronicle.readNow { instance.store.deletedCount.value })
    }

    @Test
    fun toastStackMenuPopoverAndLoadingStatesWorkReactivelyAndPassAudit() {
        val theme = ThemeSpec.synthesize()
        val toastReceipts = mutableListOf<Bound<ListHandle<ToastItem, ToastItemContract<ShellSuiteIntent>>>>()
        val menuReceipts = mutableListOf<Bound<OverlayHandle<ShellSuiteIntent>>>()

        val instance = buildSuiteDefinition(
            theme = theme,
            capturedToastReceipt = toastReceipts,
            capturedMenuReceipt = menuReceipts,
        ).instantiate()
        val chronicle = instance.chronicle
        val c = instance.contract as ShellSuiteContract
        val nodes = flattenNodes(instance.document.children).associateBy { it.id.value }

        assertEquals(Bound<ListHandle<ToastItem, ToastItemContract<ShellSuiteIntent>>>(c.toastList.id), toastReceipts.single())
        assertEquals(Bound<OverlayHandle<ShellSuiteIntent>>(c.menuAOverlay.id), menuReceipts.single())

        // Toast stack liveRegion + Overlay surface + keyed items
        val liveNode = nodes.getValue("notifications.region.stack") as PrimitiveElementNode
        assertEquals("status", liveNode.role)
        assertEquals("polite", liveNode.staticAttrs["aria-live"])
        val keyedToasts = nodes.getValue("notifications.region.stack.items") as KeyedListNode<*>
        assertEquals(5, chronicle.readNow { keyedToasts.items.value.size })

        // Dismiss a toast and verify reactive update + audit
        instance.dispatch(ShellSuiteIntent.DismissToast("t1"))
        assertEquals(4, chronicle.readNow { keyedToasts.items.value.size })

        // Menu popover anchor wiring
        val triggerBtn = nodes.getValue("rowA.menu.trigger") as PrimitiveElementNode
        val popNode = nodes.getValue("pop.rowA.menu") as PrimitiveElementNode
        assertEquals("auto", popNode.staticAttrs["popover"])
        assertEquals("--blok-anchor-rowA-menu-anchor", triggerBtn.staticAttrs["data-blok-anchor-name"])
        assertEquals("--blok-anchor-rowA-menu-anchor", popNode.staticAttrs["data-blok-anchor"])
        assertEquals("--blok-anchor-rowA-menu-anchor", triggerBtn.inlineStyles["anchor-name"])
        assertEquals("--blok-anchor-rowA-menu-anchor", popNode.inlineStyles["position-anchor"])
        assertFalse(chronicle.readNow { popNode.open!!.value })

        instance.dispatch(ShellSuiteIntent.ToggleRowMenuA)
        assertTrue(chronicle.readNow { popNode.open!!.value })
        instance.dispatch(ShellSuiteIntent.EditRowA)
        assertFalse(chronicle.readNow { popNode.open!!.value })
        assertEquals("editA", chronicle.readNow { instance.store.lastMenuAction.value })

        // Loading state & skeleton card aria-busy reactivity
        val loadingLive = nodes.getValue("detail.loading.live") as PrimitiveElementNode
        val skeletonLive = nodes.getValue("detail.skeleton.live") as PrimitiveElementNode
        assertEquals("true", chronicle.readNow { loadingLive.dynamicAttrs.getValue("aria-busy").value })
        assertEquals("true", chronicle.readNow { skeletonLive.dynamicAttrs.getValue("aria-busy").value })

        instance.dispatch(ShellSuiteIntent.SetLoading(false))
        assertEquals("false", chronicle.readNow { loadingLive.dynamicAttrs.getValue("aria-busy").value })
        assertEquals("false", chronicle.readNow { skeletonLive.dynamicAttrs.getValue("aria-busy").value })

        val finalAudit = SemanticAuditor.audit(instance.document, chronicle, theme)
        assertTrue(finalAudit.passed, "Expected zero violations after interactive updates: ${finalAudit.violations}")
    }

    @Test
    fun motionPresetsAndResponsiveNavAttributesAreAppliedAndAuditCleanly() {
        val theme = ThemeSpec.synthesize()
        val instance = buildSuiteDefinition(theme).instantiate()
        val chronicle = instance.chronicle
        val doc = instance.document
        val nodes = flattenNodes(doc.children).associateBy { it.id.value }

        // 1. loadingState: indicator SVG has Spin (isStatusOrLoading = true), skeletonBlocks have Shimmer (isStatusOrLoading = true)
        val indicatorSvg = nodes.getValue("detail.loading.indicator") as SvgNode
        val indicatorAnim = indicatorSvg.modifier.animation as? AnimationSpec.Preset
        assertNotNull(indicatorAnim, "loadingState indicator should carry AnimationSpec.Preset")
        assertEquals(MotionPreset.Spin, indicatorAnim.preset)
        assertTrue(indicatorAnim.isStatusOrLoading)

        for (barIndex in 0 until 2) {
            val bar = nodes.getValue("detail.loading.bar.$barIndex") as PrimitiveElementNode
            assertEquals("shimmer", bar.staticAttrs["data-blok-motion"])
            val barAnim = bar.modifier.animation as? AnimationSpec.Preset
            assertNotNull(barAnim)
            assertEquals(MotionPreset.Shimmer, barAnim.preset)
            assertTrue(barAnim.isStatusOrLoading)
        }

        // 2. skeletonCard: skeletonBlocks carry Pulse (isStatusOrLoading = true)
        for (blockId in listOf(
            "detail.skeleton.media",
            "detail.skeleton.title",
            "detail.skeleton.line.0",
            "detail.skeleton.line.1",
            "detail.skeleton.line.2",
            "detail.skeleton.footer.0",
            "detail.skeleton.footer.1",
        )) {
            val block = nodes.getValue(blockId) as PrimitiveElementNode
            assertEquals("pulse", block.staticAttrs["data-blok-motion"], "Expected pulse motion on $blockId")
            val blockAnim = block.modifier.animation as? AnimationSpec.Preset
            assertNotNull(blockAnim)
            assertEquals(MotionPreset.Pulse, blockAnim.preset)
            assertTrue(blockAnim.isStatusOrLoading)
        }

        // 3. toastStack: each toast surface carries SlideUp motion
        val keyedToasts = nodes.getValue("notifications.region.stack.items") as KeyedListNode<ToastItem>
        val toastSig = chronicle.keyedSignal("motion.toast.t1", ToastItem("t1", "Deployed", "Region us-east", ToastTone.Success))
        val toastArticle = keyedToasts.renderItem("t1", toastSig) as PrimitiveElementNode
        assertEquals("slide-up", toastArticle.staticAttrs["data-blok-motion"])
        toastSig.dispose()

        // 4. drawerSheet: applies drawer-<placement> container name for @starting-style directional transitions
        val c = instance.contract as ShellSuiteContract
        val drawerScope = TopologyScope(id = "doc.drawer.check", theme = theme)
        drawerScope.drawerSheet(
            id = "iso.drawer.end",
            handle = c.drawerOverlay,
            title = "Inspector".asSignal,
            placement = DrawerPlacement.End,
        ) {
            text("iso.drawer.end.body", "Body".asSignal)
        }
        drawerScope.drawerSheet(
            id = "iso.drawer.start",
            handle = c.drawerOverlay,
            title = "Nav".asSignal,
            placement = DrawerPlacement.Start,
        ) {
            text("iso.drawer.start.body", "Body".asSignal)
        }
        val drawerNodes = drawerScope.buildDocument().children.filterIsInstance<PrimitiveElementNode>().associateBy { it.id.value }
        assertEquals("drawer-end", drawerNodes.getValue("iso.drawer.end").staticAttrs["data-blok-container"])
        assertEquals("drawer-start", drawerNodes.getValue("iso.drawer.start").staticAttrs["data-blok-container"])

        // 5. topNavBar: responsive visibility rules on desktop nav & mobile drawer trigger when both drawer + trigger exist
        val desktopNav = nodes.getValue("top.nav.nav") as PrimitiveElementNode
        val mobileTrigger = nodes.getValue("top.nav.drawer.trigger") as PrimitiveElementNode
        assertNotNull(desktopNav.staticAttrs["data-blok-s"], "topNavBar nav should emit data-blok-s when mobileDrawer is wired")
        assertNotNull(mobileTrigger.staticAttrs["data-blok-s"], "topNavBar drawer trigger should emit data-blok-s when mobileDrawer is wired")
        val scopedCss = ScopedStyleCollector.collectForTree(doc, theme, chronicle)
        assertTrue(scopedCss.contains(desktopNav.staticAttrs.getValue("data-blok-s")))
        assertTrue(scopedCss.contains(mobileTrigger.staticAttrs.getValue("data-blok-s")))
        assertTrue(scopedCss.contains("display: none"))

        // 6. Standalone loadingState & skeletonCard audit cleanly with zero errors and zero warnings even when busy=false
        val isolatedScope = TopologyScope(id = "doc.loading.audit", theme = theme)
        isolatedScope.loadingState(id = "iso.loading", busy = false.asSignal, placeholderRows = 2)
        isolatedScope.skeletonCard(id = "iso.skeleton", showMedia = true, showFooter = true, busy = false.asSignal)
        val isolatedAudit = SemanticAuditor.audit(isolatedScope.buildDocument(), chronicle, theme)
        assertTrue(isolatedAudit.passed, "Expected loadingState & skeletonCard audit pass: ${isolatedAudit.violations}")
        assertTrue(
            isolatedAudit.violations.none { it.severity == AuditSeverity.Warning },
            "Expected zero warnings on loadingState & skeletonCard: ${isolatedAudit.violations}",
        )
        assertTrue(isolatedAudit.violations.isEmpty(), "Expected zero total violations: ${isolatedAudit.violations}")
    }

    @Test
    fun standaloneOverloadsAndParameterValidationGuardsWorkAsExpected() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.synthesize()
        val scope = TopologyScope(
            id = "doc.guards",
            theme = theme,
            themeMode = constSignal(ThemeMode.Light),
        )

        val dummyNav = NavigationHandle<ShellSuiteIntent>(
            id = HandleId("dummy.nav"),
            href = constSignal("/"),
        )
        val dummyAction = ActionHandle<ShellSuiteIntent>(
            id = HandleId("dummy.action"),
            intent = { ShellSuiteIntent.ToggleSidebar },
        )
        val dummyOverlay = OverlayHandle<ShellSuiteIntent>(
            id = HandleId("dummy.overlay"),
            isOpen = constSignal(false),
            onClose = { ShellSuiteIntent.CloseDrawer },
        )
        val dummyRouteChoice = ChoiceHandle<AppRoute, ShellSuiteIntent>(
            id = HandleId("dummy.route"),
            selected = constSignal(AppRoute.Overview),
            options = AppRoute.entries.map { ChoiceHandleOption(it, it.title, it.name.lowercase()) },
            onSelect = { ShellSuiteIntent.Navigate(it) },
        )
        val dummyChoice = ChoiceHandle<SettingsTab, ShellSuiteIntent>(
            id = HandleId("dummy.choice"),
            selected = constSignal(SettingsTab.General),
            options = SettingsTab.entries.map { ChoiceHandleOption(it, it.label, it.name.lowercase()) },
            onSelect = { ShellSuiteIntent.SetTab(it) },
        )
        val dummyForm = FormHandle<ShellSuiteIntent>(
            id = HandleId("dummy.form"),
            onSubmit = { ShellSuiteIntent.SubmitForm },
        )
        val dummyBool = BooleanFieldHandle<ShellSuiteIntent>(
            id = HandleId("dummy.bool"),
            checked = constSignal(false),
            onToggle = { ShellSuiteIntent.ToggleAlerts(it) },
        )
        val dummyToasts = ListHandle<ToastItem, ToastItemContract<ShellSuiteIntent>>(
            id = HandleId("dummy.toasts"),
            items = constSignal(emptyList()),
            keyOf = { it.id },
            itemContract = { key, _ -> ToastItemContract(key, onDismiss = { ShellSuiteIntent.DismissToast(key) }) },
        )

        // Verify ChoiceHandle topNavBar, NavLinkItem sideNav, renderPanel tabs, non-link trailing breadcrumb, and standalone toastStack
        scope.topNavBar(
            id = "choice.top",
            routeChoice = dummyRouteChoice,
            routeLabel = "Top Routes".asSignal,
            ariaLabel = "Choice top nav".asSignal,
        )
        scope.sideNav(
            id = "links.side",
            items = listOf(NavLinkItem("home", dummyNav, "Home".asSignal)),
            ariaLabel = "Links sidebar nav".asSignal,
        )
        scope.tabs(
            id = "lambda.tabs",
            handle = dummyChoice,
            label = "Lambda Tabs".asSignal,
        ) { tab ->
            text("tab.body.${tab.name}", "Body for ${tab.label}".asSignal)
        }
        scope.breadcrumbs<ShellSuiteIntent>(
            id = "plain.crumbs",
            items = listOf(
                BreadcrumbItem("root", "Root".asSignal, dummyNav),
                BreadcrumbItem("leaf", "Leaf Page".asSignal),
            ),
            ariaLabel = "Plain Breadcrumb".asSignal,
        )
        scope.toastStack(
            id = "standalone.toasts",
            handle = dummyToasts,
            politeness = LivePoliteness.Assertive,
        )

        val doc = scope.buildDocument()
        val audit = SemanticAuditor.audit(doc, chronicle, theme)
        assertTrue(audit.passed, "Standalone overloads should pass audit: ${audit.violations}")
        assertNoCssFootguns(doc.children)

        // Parameter validation guards
        assertFailsWith<IllegalArgumentException> {
            scope.appShell("bad.shell", sidebarLabel = "   ".asSignal) { text("x", "x".asSignal) }
        }
        assertFailsWith<IllegalArgumentException> {
            scope.topNavBar<ShellSuiteIntent>("bad.top", emptyList())
        }
        assertFailsWith<IllegalArgumentException> {
            scope.sideNav<ShellSuiteIntent>("bad.side", emptyList())
        }
        assertFailsWith<IllegalArgumentException> {
            scope.tabs("bad.tabs", dummyChoice, label = "  ".asSignal) { _ -> }
        }
        assertFailsWith<IllegalArgumentException> {
            scope.breadcrumbs<ShellSuiteIntent>("bad.crumbs", emptyList())
        }
        assertFailsWith<IllegalArgumentException> {
            scope.formCard("bad.form", dummyForm, title = "  ".asSignal, submitAction = dummyAction) {}
        }
        assertFailsWith<IllegalArgumentException> {
            scope.formSection("bad.sec", title = "".asSignal) {}
        }
        assertFailsWith<IllegalArgumentException> {
            scope.confirmDialog(
                "bad.dlg",
                dummyOverlay,
                title = " ".asSignal,
                message = "msg".asSignal,
                confirmAction = dummyAction,
                cancelAction = dummyAction,
            )
        }
        assertFailsWith<IllegalArgumentException> {
            scope.fieldRow("bad.row", title = "".asSignal) {}
        }
        assertFailsWith<IllegalArgumentException> {
            scope.settingToggleCard("bad.toggle", title = "Valid".asSignal, handle = dummyBool, toggleLabel = " ".asSignal)
        }
        assertFailsWith<IllegalArgumentException> {
            ToastItem("", "Title")
        }
        assertFailsWith<IllegalArgumentException> {
            ToastItemContract<ShellSuiteIntent>(
                "k",
                onDismiss = { ShellSuiteIntent.DismissToast("k") },
                onAction = { ShellSuiteIntent.RetryToast("k") },
                actionLabel = " ",
            )
        }
        assertFailsWith<IllegalArgumentException> {
            scope.loadingState("bad.load", placeholderRows = 0)
        }
        assertFailsWith<IllegalArgumentException> {
            scope.skeletonCard("bad.skel", lines = 0)
        }
        assertFailsWith<IllegalArgumentException> {
            scope.menuPopover("bad.menu", dummyOverlay, dummyAction, triggerLabel = "Actions".asSignal, items = emptyList())
        }
    }

    @Test
    fun reactiveToastToneMultiViolationConfirmDialogAndBuilderUtilitiesWorkCleanly() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.precision()

        val toastCell = chronicle.cell(
            "toast.reg",
            listOf(ToastItem("t1", "Syncing", "Waiting", ToastTone.Info)),
        )
        val toastHandle = ListHandle<ToastItem, ToastItemContract<ShellSuiteIntent>>(
            id = HandleId("toast.reg.list"),
            items = toastCell,
            keyOf = { it.id },
            itemContract = { key, _ -> ToastItemContract(key, onDismiss = { ShellSuiteIntent.DismissToast(key) }) },
        )
        val guardBlockedCell = chronicle.cell("confirm.blocked", true)
        val guardComputed = chronicle.computed("confirm.guard") {
            if (guardBlockedCell.value) {
                SimulationVerdict.Blocked(
                    violations = listOf(
                        InvariantViolation("q", "Quorum rule", "Quorum below 3"),
                        InvariantViolation("w", "Window rule", "Drain window closed"),
                    ),
                )
            } else {
                SimulationVerdict.Allowed(
                    predictedDeltas = emptyList(),
                    summary = "Ready to apply",
                )
            }
        }
        val openCell = chronicle.cell("confirm.open", true)
        val dlgOverlay = OverlayHandle<ShellSuiteIntent>(
            id = HandleId("reg.dlg.ov"),
            isOpen = openCell,
            onClose = { ShellSuiteIntent.CloseDeleteDialog },
        )
        val confirmHandle = ActionHandle<ShellSuiteIntent>(
            id = HandleId("reg.dlg.confirm"),
            guard = guardComputed,
            intent = { ShellSuiteIntent.ConfirmDelete },
        )
        val cancelHandle = ActionHandle<ShellSuiteIntent>(
            id = HandleId("reg.dlg.cancel"),
            intent = { ShellSuiteIntent.CloseDeleteDialog },
        )

        val scope = TopologyScope(id = "doc.builder.reg", theme = theme)
        scope.toastStack(id = "reg.toasts", handle = toastHandle)
        scope.confirmDialog(
            id = "reg.confirm",
            overlay = dlgOverlay,
            title = "Confirm Shutdown".asSignal,
            message = "This will stop active nodes.".asSignal,
            confirmAction = confirmHandle,
            cancelAction = cancelHandle,
        )
        // Exercise public dev.blok.components.builder utilities
        val builderReceipt = scope.cardFrame(id = "reg.card", tone = SurfaceTone.Surface2.asSignal) {
            cardHeader(
                id = "reg.card",
                title = "Builder Card".asSignal,
                subtitle = "Composed via dev.blok.components.builder".asSignal,
                trailing = {
                    statusBadge(
                        id = "reg.card.badge",
                        label = "Beta".asSignal,
                        tone = SemanticTone.Warning.asSignal,
                    )
                },
            )
            guardAlertBanners(
                id = "reg.guard",
                guard = guardComputed,
                blockedTitle = "Blocked".asSignal,
                showAllowedImpact = true,
                impactTitle = "Allowed".asSignal,
            )
            actionFooterRow(id = "reg.card") {
                renderActionSpec(
                    id = "reg.card.done",
                    spec = ActionSpec(cancelHandle, "Done".asSignal, ButtonVariant.Secondary.asSignal),
                )
            }
        }
        assertEquals(cancelHandle.id, builderReceipt.handleId)

        val doc = scope.buildDocument()
        val nodes = flattenNodes(doc.children).associateBy { it.id.value }

        // 1. Keyed toast tone/surface updates via KeyedSignal
        val keyedToasts = nodes.getValue("reg.toasts.items") as KeyedListNode<ToastItem>
        val toastSig = chronicle.keyedSignal("k.toast.t1", ToastItem("t1", "Syncing", "Waiting", ToastTone.Info))
        val toastNode = keyedToasts.renderItem("t1", toastSig) as PrimitiveElementNode
        assertEquals("info", chronicle.readNow { toastNode.dynamicAttrs.getValue("data-blok-surface").value })
        toastSig.updateValue(ToastItem("t1", "Sync Failed", "Timeout", ToastTone.Danger))
        assertEquals("danger", chronicle.readNow { toastNode.dynamicAttrs.getValue("data-blok-surface").value })
        toastSig.dispose()

        // 2. confirmDialog + guardAlertBanners join multiple Blocked violations with " • "
        val blockedMsg = nodes.getValue("reg.confirm.blocked.banner.message") as PrimitiveElementNode
        assertEquals("Quorum below 3 • Drain window closed", chronicle.readNow { blockedMsg.text!!.value })
        val builderBlockedMsg = nodes.getValue("reg.guard.blocked.banner.message") as PrimitiveElementNode
        assertEquals("Quorum below 3 • Drain window closed", chronicle.readNow { builderBlockedMsg.text!!.value })

        assertTrue(chronicle.transact("AllowGuard") {
            guardBlockedCell.set(false)
        } is TransactionOutcome.Committed)
        val impactCond = nodes.getValue("reg.guard.impact") as ConditionalNode
        val impactMsg = nodes.getValue("reg.guard.impact.banner.message") as PrimitiveElementNode
        assertTrue(chronicle.readNow { impactCond.condition.value })
        assertEquals("Ready to apply", chronicle.readNow { impactMsg.text!!.value })
    }

    private fun flattenNodes(nodes: List<SemanticNode>): List<SemanticNode> {
        val result = mutableListOf<SemanticNode>()
        fun visit(node: SemanticNode) {
            result += node
            when (node) {
                is PrimitiveElementNode -> node.children.forEach(::visit)
                is ConditionalNode -> node.content.forEach(::visit)
                else -> Unit
            }
        }
        nodes.forEach(::visit)
        return result
    }

    private fun assertNoCssFootguns(nodes: List<SemanticNode>) {
        val rawHexRegex = Regex("#[0-9a-fA-F]{3,8}")
        val viewportUnitRegex = Regex("(?<![a-zA-Z])(vw|vh)(?![a-zA-Z])", RegexOption.IGNORE_CASE)
        val physicalProps = setOf(
            "margin-left",
            "margin-right",
            "padding-left",
            "padding-right",
            "border-left",
            "border-right",
            "left",
            "right",
        )

        fun walk(node: SemanticNode) {
            when (node) {
                is PrimitiveElementNode -> {
                    for ((prop, value) in node.inlineStyles) {
                        val lowerProp = prop.lowercase()
                        val lowerVal = value.lowercase()
                        assertFalse(lowerProp == "z-index", "Numeric z-index forbidden on ${node.id.value}")
                        assertFalse(lowerProp == "float", "CSS float forbidden on ${node.id.value}")
                        assertFalse(lowerProp in physicalProps, "Physical property '$prop' forbidden on ${node.id.value}")
                        assertFalse(
                            lowerProp == "overflow" && lowerVal == "hidden",
                            "overflow: hidden forbidden on ${node.id.value}",
                        )
                        assertFalse(
                            viewportUnitRegex.containsMatchIn(value),
                            "Raw vw/vh forbidden on ${node.id.value}: $prop=$value",
                        )
                        assertFalse(
                            rawHexRegex.containsMatchIn(value),
                            "Raw hex color forbidden on ${node.id.value}: $prop=$value",
                        )
                    }
                    node.children.forEach(::walk)
                }
                is ConditionalNode -> node.content.forEach(::walk)
                is SvgNode -> {
                    for ((prop, value) in node.inlineStyles) {
                        assertFalse(rawHexRegex.containsMatchIn(value), "Raw hex forbidden in svg style: $prop=$value")
                        assertFalse(viewportUnitRegex.containsMatchIn(value), "Raw vw/vh forbidden in svg style: $prop=$value")
                    }
                }
                else -> Unit
            }
        }

        nodes.forEach(::walk)
    }
}
