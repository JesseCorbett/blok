package dev.blok.docs.gallery

import dev.blok.chronicle.Cell
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.Computed
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.KeyedSignal
import dev.blok.chronicle.Signal
import dev.blok.chronicle.WriteScope
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.components.AppShellLayout
import dev.blok.components.BadgeTone
import dev.blok.components.CommandItem
import dev.blok.components.CommandItemContract
import dev.blok.components.DrawerPlacement
import dev.blok.components.StepStatus
import dev.blok.components.ToastItem
import dev.blok.components.ToastItemContract
import dev.blok.components.ToastTone
import dev.blok.contract.ActionHandle
import dev.blok.contract.AutocompleteToken
import dev.blok.contract.BlokContract
import dev.blok.contract.BooleanFieldHandle
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.FileDropHandle
import dev.blok.contract.FormHandle
import dev.blok.contract.ListHandle
import dev.blok.contract.MultiChoiceHandle
import dev.blok.contract.NavigationHandle
import dev.blok.contract.NumberFieldHandle
import dev.blok.contract.OverlayHandle
import dev.blok.contract.RangeFieldHandle
import dev.blok.contract.ReadoutHandle
import dev.blok.contract.SelectedFileMeta
import dev.blok.contract.TextFieldHandle
import dev.blok.primitives.SortDirection
import dev.blok.spec.AutoIntentCatalogBuilder
import dev.blok.spec.AutoIntentCodec
import dev.blok.spec.BlokStore
import dev.blok.spec.IntentDescriptor
import dev.blok.style.ColorProfile
import dev.blok.style.ShapeProfile
import dev.blok.style.SurfaceStyle
import dev.blok.style.TargetDensity
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.TypeScale
import dev.blok.style.TypographySpec
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class GalleryThemePreset(val label: String) {
    Precision("Precision"),
    Editorial("Editorial"),
    SaasClean("SaaS Clean"),
    TouchKiosk("Touch Kiosk"),
}

@Serializable
enum class GalleryCategory(val label: String) {
    All("All"),
    LayoutAndLandmarks("Layout & Landmarks"),
    ContentAndMedia("Content & Media"),
    ControlsAndForms("Controls & Forms"),
    Overlays("Overlays"),
    NavigationAndShells("Navigation & Shells"),
    DataAndCollections("Data & Collections"),
    FeedbackAndModals("Feedback & Modals"),
    AnalyticsAndMarketing("Analytics & Marketing"),
    MotionAndResponsive("Motion, States & Responsive"),
}

@Serializable
enum class MainLandmarkOwner(val label: String) {
    AppShellComponent("appShell Component"),
    MainShellPrimitive("mainShell Primitive"),
}

@Serializable
enum class DeployStrategy(val label: String) {
    Canary("Canary"),
    Rolling("Rolling"),
    BlueGreen("Blue/Green"),
}

@Serializable
enum class RegionOption(val label: String) {
    UsEast("us-east-1 (Virginia)"),
    UsWest("us-west-2 (Oregon)"),
    EuCentral("eu-central-1 (Frankfurt)"),
    ApNortheast("ap-northeast-1 (Tokyo)"),
}

@Serializable
enum class CapabilityFlag(val label: String) {
    Ssr("JVM SSR"),
    Hydration("Surgical Hydration"),
    Audit("SemanticAuditor"),
    Mcp("MCP Server"),
}

@Serializable
enum class DemoTab(val label: String) {
    Overview("Overview Tab"),
    Telemetry("Metrics Tab"),
    Audit("Audit Log Tab"),
}

@Serializable
enum class TableSortColumn(val label: String, val sortKey: String) {
    Name("Sort Name", "name"),
    Latency("Sort Latency", "latency"),
    Status("Sort Status", "status"),
}

@Serializable
enum class ReleaseStep(val label: String) {
    Spec("1. Spec"),
    Audit("2. Audit"),
    Canary("3. Canary"),
    Ship("4. Ship"),
}

@Serializable
enum class WizardStage(val label: String) {
    Configure("Configure"),
    Verify("Verify"),
    Deploy("Deploy"),
}

@Serializable
enum class BillingCycle(val label: String) {
    Monthly("Monthly Billing"),
    Annual("Annual Billing (-20%)"),
}

@Serializable
data class GalleryQueueItem(
    val id: String,
    val title: String,
    val priority: String,
    val clicks: Int = 0,
)

@Serializable
data class GalleryServiceRow(
    val id: String,
    val name: String,
    val region: String,
    val latencyMs: Int,
    val status: String,
    val healthy: Boolean,
)

@Serializable
data class GalleryFilterTag(
    val id: String,
    val label: String,
    val tone: String,
)

@Serializable
sealed interface GalleryIntent {
    // Top playground controls
    @Serializable @SerialName("SetThemePreset")
    data class SetThemePreset(val preset: GalleryThemePreset) : GalleryIntent

    @Serializable @SerialName("SetThemeMode")
    data class SetThemeMode(val mode: ThemeMode) : GalleryIntent

    @Serializable @SerialName("SetTargetDensity")
    data class SetTargetDensity(val density: TargetDensity) : GalleryIntent

    @Serializable @SerialName("SetCategory")
    data class SetCategory(val category: GalleryCategory) : GalleryIntent

    @Serializable @SerialName("SetSearchQuery")
    data class SetSearchQuery(val query: String) : GalleryIntent

    @Serializable @SerialName("ClearSearchQuery")
    data object ClearSearchQuery : GalleryIntent

    @Serializable @SerialName("ToggleInspector")
    data class ToggleInspector(val open: Boolean) : GalleryIntent

    @Serializable @SerialName("SetMainLandmarkOwner")
    data class SetMainLandmarkOwner(val owner: MainLandmarkOwner) : GalleryIntent

    // Primitives — Layout & Landmarks
    @Serializable @SerialName("AnnounceLiveRegion")
    data object AnnounceLiveRegion : GalleryIntent

    @Serializable @SerialName("ToggleShowWhenPreview")
    data class ToggleShowWhenPreview(val visible: Boolean) : GalleryIntent

    // Primitives — Content & Media
    @Serializable @SerialName("AdjustMeterValue")
    data class AdjustMeterValue(val delta: Int) : GalleryIntent

    @Serializable @SerialName("AdjustSvgPulse")
    data class AdjustSvgPulse(val delta: Int) : GalleryIntent

    @Serializable @SerialName("BumpTableRowLatency")
    data class BumpTableRowLatency(val rowId: String) : GalleryIntent

    // Primitives — Controls & Forms
    @Serializable @SerialName("ClickButtonVariant")
    data class ClickButtonVariant(val variant: String) : GalleryIntent

    @Serializable @SerialName("ToggleGuardLock")
    data class ToggleGuardLock(val locked: Boolean) : GalleryIntent

    @Serializable @SerialName("ExecuteGuardedLaunch")
    data object ExecuteGuardedLaunch : GalleryIntent

    @Serializable @SerialName("SetPrimEmail")
    data class SetPrimEmail(val value: String) : GalleryIntent

    @Serializable @SerialName("SetPrimNotes")
    data class SetPrimNotes(val value: String) : GalleryIntent

    @Serializable @SerialName("SetPrimReplicas")
    data class SetPrimReplicas(val value: Double) : GalleryIntent

    @Serializable @SerialName("SetPrimThreshold")
    data class SetPrimThreshold(val value: Int) : GalleryIntent

    @Serializable @SerialName("SetPrimConsent")
    data class SetPrimConsent(val checked: Boolean) : GalleryIntent

    @Serializable @SerialName("SetPrimAutoAudit")
    data class SetPrimAutoAudit(val enabled: Boolean) : GalleryIntent

    @Serializable @SerialName("SetPrimCapabilities")
    data class SetPrimCapabilities(val selected: Set<CapabilityFlag>) : GalleryIntent

    @Serializable @SerialName("SetPrimStrategy")
    data class SetPrimStrategy(val strategy: DeployStrategy) : GalleryIntent

    @Serializable @SerialName("SetPrimRegion")
    data class SetPrimRegion(val region: RegionOption) : GalleryIntent

    @Serializable @SerialName("SubmitPrimForm")
    data object SubmitPrimForm : GalleryIntent

    @Serializable @SerialName("NavigatePrimLink")
    data class NavigatePrimLink(val route: String) : GalleryIntent

    @Serializable @SerialName("SelectUploadedFiles")
    data class SelectUploadedFiles(val files: List<SelectedFileMeta>) : GalleryIntent

    @Serializable @SerialName("SimulateSampleFile")
    data object SimulateSampleFile : GalleryIntent

    @Serializable @SerialName("ClearUploadedFiles")
    data object ClearUploadedFiles : GalleryIntent

    @Serializable @SerialName("AddQueueItem")
    data object AddQueueItem : GalleryIntent

    @Serializable @SerialName("ReverseQueueItems")
    data object ReverseQueueItems : GalleryIntent

    @Serializable @SerialName("BumpQueueItem")
    data class BumpQueueItem(val itemId: String) : GalleryIntent

    @Serializable @SerialName("RemoveQueueItem")
    data class RemoveQueueItem(val itemId: String) : GalleryIntent

    // Primitives — Overlays
    @Serializable @SerialName("SetPrimDialogOpen")
    data class SetPrimDialogOpen(val open: Boolean) : GalleryIntent

    @Serializable @SerialName("SetPrimPopoverOpen")
    data class SetPrimPopoverOpen(val open: Boolean) : GalleryIntent

    // Components — Navigation & Shells
    @Serializable @SerialName("SetAppShellLayout")
    data class SetAppShellLayout(val layout: AppShellLayout) : GalleryIntent

    @Serializable @SerialName("ToggleAppShellSidebar")
    data class ToggleAppShellSidebar(val open: Boolean) : GalleryIntent

    @Serializable @SerialName("NavigateShellSection")
    data class NavigateShellSection(val section: String) : GalleryIntent

    @Serializable @SerialName("SetDemoTab")
    data class SetDemoTab(val tab: DemoTab) : GalleryIntent

    @Serializable @SerialName("ToggleSplitDetail")
    data class ToggleSplitDetail(val open: Boolean) : GalleryIntent

    @Serializable @SerialName("SetDrawerOpen")
    data class SetDrawerOpen(val open: Boolean) : GalleryIntent

    @Serializable @SerialName("SetDrawerPlacement")
    data class SetDrawerPlacement(val placement: DrawerPlacement) : GalleryIntent

    // Components — Data & Collections
    @Serializable @SerialName("SetTableSortColumn")
    data class SetTableSortColumn(val column: TableSortColumn) : GalleryIntent

    @Serializable @SerialName("ToggleTableSortDirection")
    data object ToggleTableSortDirection : GalleryIntent

    @Serializable @SerialName("ToggleTableEmpty")
    data class ToggleTableEmpty(val empty: Boolean) : GalleryIntent

    @Serializable @SerialName("ToggleServiceHealth")
    data class ToggleServiceHealth(val rowId: String) : GalleryIntent

    @Serializable @SerialName("PrevPage")
    data object PrevPage : GalleryIntent

    @Serializable @SerialName("NextPage")
    data object NextPage : GalleryIntent

    @Serializable @SerialName("SetPageSize")
    data class SetPageSize(val size: Int) : GalleryIntent

    @Serializable @SerialName("RecoverEmptyState")
    data object RecoverEmptyState : GalleryIntent

    @Serializable @SerialName("RemoveFilterTag")
    data class RemoveFilterTag(val tagId: String) : GalleryIntent

    @Serializable @SerialName("ClearFilterTags")
    data object ClearFilterTags : GalleryIntent

    @Serializable @SerialName("RestoreFilterTags")
    data object RestoreFilterTags : GalleryIntent

    @Serializable @SerialName("CopyMetadataField")
    data class CopyMetadataField(val fieldName: String) : GalleryIntent

    @Serializable @SerialName("SetReleaseStep")
    data class SetReleaseStep(val step: ReleaseStep) : GalleryIntent

    @Serializable @SerialName("SetWizardStage")
    data class SetWizardStage(val stage: WizardStage) : GalleryIntent

    @Serializable @SerialName("AdvanceEntityProgress")
    data object AdvanceEntityProgress : GalleryIntent

    @Serializable @SerialName("ResetEntityProgress")
    data object ResetEntityProgress : GalleryIntent

    @Serializable @SerialName("AdvanceWorkstream")
    data object AdvanceWorkstream : GalleryIntent

    // Components — Feedback, Forms & Modals
    @Serializable @SerialName("SetFormCardServiceName")
    data class SetFormCardServiceName(val name: String) : GalleryIntent

    @Serializable @SerialName("SetFormCardOwnerEmail")
    data class SetFormCardOwnerEmail(val email: String) : GalleryIntent

    @Serializable @SerialName("SetFormCardRegion")
    data class SetFormCardRegion(val region: RegionOption) : GalleryIntent

    @Serializable @SerialName("SetFormCardStrictMode")
    data class SetFormCardStrictMode(val enabled: Boolean) : GalleryIntent

    @Serializable @SerialName("SubmitFormCard")
    data object SubmitFormCard : GalleryIntent

    @Serializable @SerialName("ResetFormCard")
    data object ResetFormCard : GalleryIntent

    @Serializable @SerialName("SetConfirmDialogOpen")
    data class SetConfirmDialogOpen(val open: Boolean) : GalleryIntent

    @Serializable @SerialName("ToggleConfirmGuard")
    data class ToggleConfirmGuard(val allowed: Boolean) : GalleryIntent

    @Serializable @SerialName("ExecuteConfirmedPurge")
    data object ExecuteConfirmedPurge : GalleryIntent

    @Serializable @SerialName("PushToast")
    data class PushToast(val tone: String) : GalleryIntent

    @Serializable @SerialName("DismissToast")
    data class DismissToast(val toastId: String) : GalleryIntent

    @Serializable @SerialName("UndoToast")
    data class UndoToast(val toastId: String) : GalleryIntent

    @Serializable @SerialName("ToggleLoadingBusy")
    data class ToggleLoadingBusy(val busy: Boolean) : GalleryIntent

    @Serializable @SerialName("SetMenuPopoverOpen")
    data class SetMenuPopoverOpen(val open: Boolean) : GalleryIntent

    @Serializable @SerialName("RunMenuAction")
    data class RunMenuAction(val actionName: String) : GalleryIntent

    @Serializable @SerialName("BottomBarAction")
    data class BottomBarAction(val actionName: String) : GalleryIntent

    @Serializable @SerialName("SetCommandBarQuery")
    data class SetCommandBarQuery(val query: String) : GalleryIntent

    @Serializable @SerialName("RunCommandBarAction")
    data class RunCommandBarAction(val actionName: String) : GalleryIntent

    @Serializable @SerialName("SetCommandPaletteOpen")
    data class SetCommandPaletteOpen(val open: Boolean) : GalleryIntent

    @Serializable @SerialName("SetCommandPaletteQuery")
    data class SetCommandPaletteQuery(val query: String) : GalleryIntent

    @Serializable @SerialName("ExecutePaletteCommand")
    data class ExecutePaletteCommand(val commandId: String) : GalleryIntent

    // Components — Analytics SVG & Marketing
    @Serializable @SerialName("AppendSparklinePoint")
    data object AppendSparklinePoint : GalleryIntent

    @Serializable @SerialName("ResetSparklineSeries")
    data object ResetSparklineSeries : GalleryIntent

    @Serializable @SerialName("RebalanceBarList")
    data object RebalanceBarList : GalleryIntent

    @Serializable @SerialName("SetDonutValue")
    data class SetDonutValue(val value: Int) : GalleryIntent

    @Serializable @SerialName("TriggerHeroAction")
    data class TriggerHeroAction(val actionName: String) : GalleryIntent

    @Serializable @SerialName("SetBillingCycle")
    data class SetBillingCycle(val cycle: BillingCycle) : GalleryIntent

    @Serializable @SerialName("SelectPricingTier")
    data class SelectPricingTier(val tierName: String) : GalleryIntent

    // Motion, States & Responsive
    @Serializable @SerialName("SetMotionDialogOpen")
    data class SetMotionDialogOpen(val open: Boolean) : GalleryIntent

    @Serializable @SerialName("SetMotionPopoverOpen")
    data class SetMotionPopoverOpen(val open: Boolean) : GalleryIntent
}

class GalleryStore(
    chronicle: Chronicle,
    initialThemeMode: ThemeMode,
    initialPreset: GalleryThemePreset = GalleryThemePreset.Precision,
    initialDensity: TargetDensity = TargetDensity.Standard,
) : BlokStore(chronicle, "gallery") {
    // Top playground controls
    val themePreset: Cell<GalleryThemePreset> by cell(initialPreset)
    val themeMode: Cell<ThemeMode> by cell(initialThemeMode)
    val targetDensity: Cell<TargetDensity> by cell(initialDensity)
    val activeCategory: Cell<GalleryCategory> by cell(GalleryCategory.All)
    val searchQuery: Cell<String> by cell("")
    val inspectorOpen: Cell<Boolean> by cell(false)
    val mainLandmarkOwner: Cell<MainLandmarkOwner> by cell(MainLandmarkOwner.AppShellComponent)

    // Telemetry signals updated by mount / transitions
    val lastIntentSummary: Cell<String> by cell("Initialized gallery store at rev #0")
    val revisionReadoutSignal: KeyedSignal<String> =
        chronicle.keyedSignal("gallery.rev", "rev #0 · 0 rejected", "Chronicle Revision")
    val auditSummarySignal: KeyedSignal<String> =
        chronicle.keyedSignal("gallery.audit", "0 violations · APCA verified", "SemanticAuditor Report")
    val intentLogSignal: Cell<List<String>> by cell(
        listOf("rev #0 — GalleryStore initialized with verified OKLCH ThemeSpec"),
    )

    // Primitives — Layout & Landmarks
    val liveAnnouncementCount: Cell<Int> by cell(0)
    val liveAnnouncementText: Computed<String> by computed {
        val count = liveAnnouncementCount.value
        if (count == 0) {
            "Polite live region idle. Trigger an update to broadcast a screen-reader status."
        } else {
            "Announcement #$count: MVCC commit verified across Chronicle signals."
        }
    }
    val showWhenVisible: Cell<Boolean> by cell(true)

    // Primitives — Content & Media
    val meterValue: Cell<Int> by cell(72)
    val meterDoubleValue: Computed<Double> by computed { meterValue.value.toDouble() }
    val meterValueText: Computed<String> by computed { "${meterValue.value}% cluster headroom" }
    val svgPulseLevel: Cell<Int> by cell(64)
    val svgBarWidthAttr: Computed<String?> by computed { "${(svgPulseLevel.value * 1.8).toInt().coerceIn(8, 180)}" }
    val svgPulseLabel: Computed<String> by computed { "${svgPulseLevel.value}% throughput" }

    // Primitives — Controls & Forms
    val buttonClickLog: Cell<String> by cell("Click any variant button to dispatch an ActionHandle intent.")
    val guardLocked: Cell<Boolean> by cell(true)
    val launchCount: Cell<Int> by cell(0)
    val launchStatusText: Computed<String> by computed {
        if (guardLocked.value) {
            "Invariant LOCKED: SimulatedGuard auto-disables 'Launch Canary' until lock is released."
        } else {
            "Invariant SATISFIED: 'Launch Canary' unlocked (${launchCount.value} launches committed)."
        }
    }

    val primEmail: Cell<String> by cell("staff.engineer@blok.dev")
    val primEmailError: Computed<String?> by computed {
        val v = primEmail.value.trim()
        when {
            v.isEmpty() -> "Email address is required."
            !v.contains("@") || !v.contains(".") -> "Enter a valid email address containing '@' and '.'."
            else -> null
        }
    }
    val primNotes: Cell<String> by cell("Verified headless invariants via SemanticAuditor before browser mount.")
    val primReplicas: Cell<Double> by cell(4.0)
    val primThreshold: Cell<Int> by cell(80)
    val primConsent: Cell<Boolean> by cell(true)
    val primAutoAudit: Cell<Boolean> by cell(true)
    val primCapabilities: Cell<Set<CapabilityFlag>> by cell(
        setOf(CapabilityFlag.Ssr, CapabilityFlag.Audit),
    )
    val primStrategy: Cell<DeployStrategy> by cell(DeployStrategy.Canary)
    val primRegion: Cell<RegionOption> by cell(RegionOption.UsEast)
    val primFormDirty: Cell<Boolean> by cell(false)
    val primFormValid: Computed<Boolean> by computed { primEmailError.value == null && primConsent.value }
    val primFormResult: Cell<String> by cell("Edit fields and click Submit Form to test FormHandle + SimulatedGuard.")

    val activePrimRoute: Cell<String> by cell("/gallery/controls")
    val primRouteStatus: Computed<String> by computed { "Active SPA route: ${activePrimRoute.value}" }

    val selectedFiles: Cell<List<SelectedFileMeta>> by cell(emptyList())
    val fileDropError: Computed<String?> by computed {
        val oversized = selectedFiles.value.firstOrNull { it.sizeBytes > 2_097_152L }
        if (oversized != null) {
            "File '${oversized.name}' exceeds 2 MB limit."
        } else {
            null
        }
    }
    val selectedFilesSummary: Computed<String> by computed {
        val files = selectedFiles.value
        if (files.isEmpty()) {
            "No files selected yet."
        } else {
            files.joinToString(" · ") { "${it.name} (${it.mimeType.ifBlank { "unknown" }}, ${it.sizeBytes} B)" }
        }
    }

    val queueCounter: Cell<Int> by cell(3)
    val queueItems: Cell<List<GalleryQueueItem>> by cell(
        listOf(
            GalleryQueueItem("q-1", "Verify OKLCH Gamut Clamp", "P1", 2),
            GalleryQueueItem("q-2", "Run ChaosExplorer 500 Steps", "P2", 1),
            GalleryQueueItem("q-3", "Publish WasmJS Bundle", "P3", 0),
        ),
    )

    // Primitives — Overlays
    val primDialogOpen: Cell<Boolean> by cell(false)
    val primPopoverOpen: Cell<Boolean> by cell(false)

    // Components — Navigation & Shells
    val appShellLayout: Cell<AppShellLayout> by cell(AppShellLayout.CollapsibleSidebar)
    val appShellSidebarOpen: Cell<Boolean> by cell(true)
    val activeShellSection: Cell<String> by cell("overview")
    val activeDemoTab: Cell<DemoTab> by cell(DemoTab.Overview)
    val splitDetailOpen: Cell<Boolean> by cell(true)
    val drawerOpen: Cell<Boolean> by cell(false)
    val drawerPlacement: Cell<DrawerPlacement> by cell(DrawerPlacement.End)

    // Components — Data & Collections
    val serviceRows: Cell<List<GalleryServiceRow>> by cell(defaultServiceRows())
    val tableSortColumn: Cell<TableSortColumn> by cell(TableSortColumn.Latency)
    val tableSortDirection: Cell<SortDirection> by cell(SortDirection.Ascending)
    val tableForceEmpty: Cell<Boolean> by cell(false)
    val displayedServiceRows: Computed<List<GalleryServiceRow>> by computed {
        if (tableForceEmpty.value) {
            emptyList()
        } else {
            val base = serviceRows.value
            val sorted = when (tableSortColumn.value) {
                TableSortColumn.Name -> base.sortedBy { it.name }
                TableSortColumn.Latency -> base.sortedBy { it.latencyMs }
                TableSortColumn.Status -> base.sortedBy { it.status }
            }
            if (tableSortDirection.value == SortDirection.Descending) sorted.reversed() else sorted
        }
    }

    val currentPage: Cell<Int> by cell(1)
    val pageSize: Cell<Int> by cell(10)
    val totalRecords: Int = 42
    val totalPages: Computed<Int> by computed {
        ((totalRecords + pageSize.value - 1) / pageSize.value).coerceAtLeast(1)
    }
    val paginationSummary: Computed<String> by computed {
        val page = currentPage.value.coerceIn(1, totalPages.value)
        val start = (page - 1) * pageSize.value + 1
        val end = (page * pageSize.value).coerceAtMost(totalRecords)
        "Showing $start–$end of $totalRecords services (Page $page of ${totalPages.value})"
    }

    val emptyStateRecoveredCount: Cell<Int> by cell(0)
    val emptyStateStatus: Computed<String> by computed {
        if (emptyStateRecoveredCount.value == 0) {
            "No matching incidents in the selected window. Use the CTA below to seed sample records."
        } else {
            "Recovery CTA triggered ${emptyStateRecoveredCount.value} time(s) via ActionHandle."
        }
    }

    val activeFilterTags: Cell<List<GalleryFilterTag>> by cell(defaultFilterTags())
    val lastCopiedField: Cell<String> by cell("Click any Copy action to test disambiguated KeyValueItem handles.")

    val releaseStep: Cell<ReleaseStep> by cell(ReleaseStep.Audit)
    val wizardStage: Cell<WizardStage> by cell(WizardStage.Verify)
    val wizardStageText: Computed<String> by computed { "Active stage: ${wizardStage.value.label}" }

    val entityProgress: Cell<Int> by cell(65)
    val entityStatusLabel: Computed<String> by computed {
        if (entityProgress.value >= 100) "Complete" else "In Progress (${entityProgress.value}%)"
    }
    val workstreamProgress: Cell<Int> by cell(45)
    val workstreamStatusLabel: Computed<String> by computed {
        if (workstreamProgress.value >= 100) "Ready to Ship" else "Active (${workstreamProgress.value}%)"
    }

    // Components — Feedback, Forms & Modals
    val formCardServiceName: Cell<String> by cell("aegis-edge-router")
    val formCardOwnerEmail: Cell<String> by cell("ops@blok.dev")
    val formCardRegion: Cell<RegionOption> by cell(RegionOption.EuCentral)
    val formCardStrictMode: Cell<Boolean> by cell(true)
    val formCardDirty: Cell<Boolean> by cell(false)
    val formCardServiceError: Computed<String?> by computed {
        if (formCardServiceName.value.trim().length < 3) {
            "Service name must be at least 3 characters."
        } else {
            null
        }
    }
    val formCardEmailError: Computed<String?> by computed {
        val v = formCardOwnerEmail.value.trim()
        if (!v.contains("@")) "Owner email must include '@'." else null
    }
    val formCardValid: Computed<Boolean> by computed {
        formCardServiceError.value == null && formCardEmailError.value == null
    }
    val formCardSavedText: Cell<String> by cell("Edit service name to < 3 chars to watch formCard's SimulatedGuard banner appear live.")

    val confirmDialogOpen: Cell<Boolean> by cell(false)
    val confirmPurgeAllowed: Cell<Boolean> by cell(true)
    val purgedCount: Cell<Int> by cell(0)
    val confirmStatusText: Computed<String> by computed {
        val guardText = if (confirmPurgeAllowed.value) "Guard ALLOWED (impact preview shown)" else "Guard BLOCKED (confirm auto-disabled)"
        "$guardText · Committed purges: ${purgedCount.value}"
    }

    val toastSeq: Cell<Int> by cell(2)
    val toasts: Cell<List<ToastItem>> by cell(
        listOf(
            ToastItem(
                id = "toast-1",
                title = "ThemeSpec contrast verified",
                message = "All dark & light OKLCH pairs passed WCAG AA + APCA Lc.",
                tone = ToastTone.Success,
                badgeLabel = "Verified",
            ),
        ),
    )

    val loadingBusy: Cell<Boolean> by cell(true)
    val menuPopoverOpen: Cell<Boolean> by cell(false)
    val menuActionStatus: Cell<String> by cell("Open the anchored menu popover to trigger Ghost or Danger actions.")
    val bottomBarStatus: Cell<String> by cell("Touch-safe 44px sticky action bar ready.")

    val commandBarQuery: Cell<String> by cell("")
    val commandBarStatus: Computed<String> by computed {
        val q = commandBarQuery.value.trim()
        if (q.isEmpty()) "Command bar ready — type a filter or click an action." else "Filtering command bar for \"$q\"."
    }

    val commandPaletteOpen: Cell<Boolean> by cell(false)
    val commandPaletteQuery: Cell<String> by cell("")
    val lastPaletteCommand: Cell<String> by cell("Open Command Palette to search & run contract-bound commands.")
    val filteredPaletteCommands: Computed<List<CommandItem>> by computed {
        val q = commandPaletteQuery.value.trim().lowercase()
        val all = defaultPaletteCommands()
        if (q.isEmpty()) {
            all
        } else {
            all.filter {
                it.title.lowercase().contains(q) ||
                    (it.category?.lowercase()?.contains(q) == true) ||
                    (it.description?.lowercase()?.contains(q) == true)
            }
        }
    }

    // Components — Analytics SVG & Marketing
    val sparklineSeries: Cell<List<Double>> by cell(listOf(22.0, 29.0, 27.0, 38.0, 44.0, 41.0, 56.0, 62.0))
    val sparklineSummary: Computed<String> by computed {
        val s = sparklineSeries.value
        val last = s.lastOrNull()?.toInt() ?: 0
        val first = s.firstOrNull()?.toInt() ?: 0
        val delta = last - first
        val sign = if (delta >= 0) "+" else ""
        "$last rps ($sign$delta)"
    }
    val barValues: Cell<List<Double>> by cell(listOf(84.0, 62.0, 49.0, 31.0))
    val bar0: Computed<Double> by computed { barValues.value.getOrElse(0) { 0.0 } }
    val bar1: Computed<Double> by computed { barValues.value.getOrElse(1) { 0.0 } }
    val bar2: Computed<Double> by computed { barValues.value.getOrElse(2) { 0.0 } }
    val bar3: Computed<Double> by computed { barValues.value.getOrElse(3) { 0.0 } }

    val donutValue: Cell<Int> by cell(86)
    val donutDouble: Computed<Double> by computed { donutValue.value.toDouble() }
    val donutDetail: Computed<String> by computed {
        when {
            donutValue.value >= 90 -> "Optimal SLA headroom"
            donutValue.value >= 60 -> "Healthy operating band"
            else -> "Capacity warning threshold"
        }
    }

    val heroActionStatus: Cell<String> by cell("Click either CTA trigger to dispatch a contract-verified intent.")
    val billingCycle: Cell<BillingCycle> by cell(BillingCycle.Monthly)
    val proTierPrice: Computed<String> by computed {
        if (billingCycle.value == BillingCycle.Monthly) "$49" else "$39"
    }
    val enterpriseTierPrice: Computed<String> by computed {
        if (billingCycle.value == BillingCycle.Monthly) "$199" else "$159"
    }
    val selectedPlanNote: Cell<String> by cell("Toggle Monthly / Annual billing to watch reactive pricingTierCard prices update.")

    // Motion, States & Responsive
    val motionDialogOpen: Cell<Boolean> by cell(false)
    val motionPopoverOpen: Cell<Boolean> by cell(false)

    // Derived helper readouts for Inspector
    val activeThemeSummary: Computed<String> by computed {
        val preset = themePreset.value
        val mode = themeMode.value
        val density = targetDensity.value
        "${preset.label} · ${mode.name} OKLCH · ${density.name} (${density.minTargetPx}px)"
    }

    private val cardMatchCache: MutableMap<String, Computed<Boolean>> = linkedMapOf()

    fun matchesCard(category: GalleryCategory, keywords: String): Computed<Boolean> {
        val normalizedKeywords = keywords.lowercase()
        val key = "card.${category.name}.${normalizedKeywords.hashCode()}"
        return cardMatchCache.getOrPut(key) {
            chronicle.computed(key) {
                val catOk = activeCategory.value == GalleryCategory.All || activeCategory.value == category
                val q = searchQuery.value.trim().lowercase()
                val searchOk = q.isEmpty() ||
                    normalizedKeywords.contains(q) ||
                    category.label.lowercase().contains(q)
                catOk && searchOk
            }
        }
    }
}

class QueueItemContract(
    val itemKey: String,
) : BlokContract() {
    val bump: ActionHandle<GalleryIntent> = action(
        id = "queue.$itemKey.bump",
        description = "Increment click counter on queued item $itemKey",
        intent = { GalleryIntent.BumpQueueItem(itemKey) },
    )
    val remove: ActionHandle<GalleryIntent> = action(
        id = "queue.$itemKey.remove",
        description = "Remove queued item $itemKey",
        intent = { GalleryIntent.RemoveQueueItem(itemKey) },
    )
}

class PrimTableRowContract(
    val rowKey: String,
) : BlokContract() {
    val bumpLatency: ActionHandle<GalleryIntent> = action(
        id = "prim.table.$rowKey.ping",
        description = "Simulate latency jitter on $rowKey",
        intent = { GalleryIntent.BumpTableRowLatency(rowKey) },
    )
}

class DataTableRowContract(
    val rowKey: String,
) : BlokContract() {
    val toggleHealth: ActionHandle<GalleryIntent> = action(
        id = "comp.table.$rowKey.toggle",
        description = "Toggle health status on service $rowKey",
        intent = { GalleryIntent.ToggleServiceHealth(rowKey) },
    )
}

class FilterTagContract(
    val tagKey: String,
) : BlokContract() {
    val remove: ActionHandle<GalleryIntent> = action(
        id = "comp.filter.$tagKey.remove",
        description = "Remove filter tag $tagKey",
        intent = { GalleryIntent.RemoveFilterTag(tagKey) },
    )
}

class GalleryContract(store: GalleryStore) : BlokContract() {
    // Top Playground Controls
    val themePreset: ChoiceHandle<GalleryThemePreset, GalleryIntent> = choice(
        id = "gallery.theme.preset",
        selected = store.themePreset,
        options = GalleryThemePreset.entries.map { ChoiceHandleOption(it, it.label, it.name.lowercase()) },
        description = "Switch live ThemeSpec archetype preset",
        onSelect = { GalleryIntent.SetThemePreset(it) },
    )
    val themeMode: ChoiceHandle<ThemeMode, GalleryIntent> = choice(
        id = "gallery.theme.mode",
        selected = store.themeMode,
        options = listOf(
            ChoiceHandleOption(ThemeMode.Dark, "Dark OKLCH", "dark"),
            ChoiceHandleOption(ThemeMode.Light, "Light OKLCH", "light"),
        ),
        description = "Toggle OKLCH dark or light palette polarity",
        onSelect = { GalleryIntent.SetThemeMode(it) },
    )
    val targetDensity: ChoiceHandle<TargetDensity, GalleryIntent> = choice(
        id = "gallery.theme.density",
        selected = store.targetDensity,
        options = listOf(
            ChoiceHandleOption(TargetDensity.Compact, "Compact (28px)", "compact"),
            ChoiceHandleOption(TargetDensity.Standard, "Standard (36px)", "standard"),
            ChoiceHandleOption(TargetDensity.Comfortable, "Comfortable (44px)", "comfortable"),
        ),
        description = "Switch interactive TargetDensity hit-target floor",
        onSelect = { GalleryIntent.SetTargetDensity(it) },
    )
    val categoryFilter: ChoiceHandle<GalleryCategory, GalleryIntent> = choice(
        id = "gallery.category",
        selected = store.activeCategory,
        options = GalleryCategory.entries.map { ChoiceHandleOption(it, it.label, it.name.lowercase()) },
        description = "Filter gallery cards by category",
        onSelect = { GalleryIntent.SetCategory(it) },
    )
    val searchFilter: TextFieldHandle<GalleryIntent> = textField(
        id = "gallery.search",
        value = store.searchQuery,
        hint = "Matches primitive or component names (e.g. 'table', 'dialog', 'sparkline', 'form')",
        autocomplete = AutocompleteToken.Search,
        description = "Live search filter over gallery cards",
        onInput = { GalleryIntent.SetSearchQuery(it) },
    )
    val clearSearch: ActionHandle<GalleryIntent> = action(
        id = "gallery.search.clear",
        description = "Clear gallery search filter",
        intent = { GalleryIntent.ClearSearchQuery },
    )
    val inspectorToggle: BooleanFieldHandle<GalleryIntent> = booleanField(
        id = "gallery.inspector.toggle",
        checked = store.inspectorOpen,
        description = "Toggle live MVCC Chronicle & SemanticAuditor inspector",
        onToggle = { GalleryIntent.ToggleInspector(it) },
    )
    val revisionReadout: ReadoutHandle<String> = readout(
        id = "gallery.readout.revision",
        value = store.revisionReadoutSignal,
        description = "Current MVCC Chronicle revision and rejection counter",
    )
    val auditReadout: ReadoutHandle<String> = readout(
        id = "gallery.readout.audit",
        value = store.auditSummarySignal,
        description = "Live SemanticAuditor verification summary",
    )
    val themeSummaryReadout: ReadoutHandle<String> = readout(
        id = "gallery.readout.theme",
        value = store.activeThemeSummary,
        description = "Active ThemeSpec configuration summary",
    )

    // Primitives — Layout & Landmarks
    val activateMainShellPreview: ActionHandle<GalleryIntent> = action(
        id = "prim.mainshell.activate",
        description = "Activate live mainShell primitive preview (enforcing single <main> landmark)",
        intent = { GalleryIntent.SetMainLandmarkOwner(MainLandmarkOwner.MainShellPrimitive) },
    )
    val activateAppShellPreview: ActionHandle<GalleryIntent> = action(
        id = "comp.appshell.activate",
        description = "Activate live appShell component preview (enforcing single <main> landmark)",
        intent = { GalleryIntent.SetMainLandmarkOwner(MainLandmarkOwner.AppShellComponent) },
    )
    val landmarkNavOverview: NavigationHandle<GalleryIntent> = navigation(
        id = "prim.nav.overview",
        href = "#landmark-overview",
        isCurrent = store.activePrimRoute.map { it == "/gallery/controls" },
        description = "Landmark nav link: Overview",
        onNavigate = { GalleryIntent.NavigatePrimLink("/gallery/controls") },
    )
    val landmarkNavTokens: NavigationHandle<GalleryIntent> = navigation(
        id = "prim.nav.tokens",
        href = "#landmark-tokens",
        isCurrent = store.activePrimRoute.map { it == "/gallery/tokens" },
        description = "Landmark nav link: Tokens",
        onNavigate = { GalleryIntent.NavigatePrimLink("/gallery/tokens") },
    )
    val announceLive: ActionHandle<GalleryIntent> = action(
        id = "prim.liveregion.announce",
        description = "Broadcast a polite liveRegion announcement",
        intent = { GalleryIntent.AnnounceLiveRegion },
    )
    val showWhenToggle: BooleanFieldHandle<GalleryIntent> = booleanField(
        id = "prim.showwhen.toggle",
        checked = store.showWhenVisible,
        description = "Toggle showWhen conditional mount",
        onToggle = { GalleryIntent.ToggleShowWhenPreview(it) },
    )

    // Primitives — Content & Media
    val meterDec: ActionHandle<GalleryIntent> = action(
        id = "prim.meter.dec",
        description = "Decrease meter gauge by 10%",
        intent = { GalleryIntent.AdjustMeterValue(-10) },
    )
    val meterInc: ActionHandle<GalleryIntent> = action(
        id = "prim.meter.inc",
        description = "Increase meter gauge by 10%",
        intent = { GalleryIntent.AdjustMeterValue(10) },
    )
    val svgPulseDec: ActionHandle<GalleryIntent> = action(
        id = "prim.svg.dec",
        description = "Decrease SVG bar signal by 12%",
        intent = { GalleryIntent.AdjustSvgPulse(-12) },
    )
    val svgPulseInc: ActionHandle<GalleryIntent> = action(
        id = "prim.svg.inc",
        description = "Increase SVG bar signal by 12%",
        intent = { GalleryIntent.AdjustSvgPulse(12) },
    )
    val primTableRows: ListHandle<GalleryServiceRow, PrimTableRowContract> = list(
        id = "prim.table.rows",
        items = store.serviceRows,
        keyOf = { it.id },
        description = "Semantic table primitive reactive rows",
        itemContract = { key, _ -> PrimTableRowContract(key) },
    )

    // Primitives — Controls & Forms
    val btnPrimary: ActionHandle<GalleryIntent> = action(
        id = "prim.btn.primary",
        description = "Trigger Primary button variant",
        intent = { GalleryIntent.ClickButtonVariant("Primary") },
    )
    val btnSecondary: ActionHandle<GalleryIntent> = action(
        id = "prim.btn.secondary",
        description = "Trigger Secondary button variant",
        intent = { GalleryIntent.ClickButtonVariant("Secondary") },
    )
    val btnDanger: ActionHandle<GalleryIntent> = action(
        id = "prim.btn.danger",
        description = "Trigger Danger button variant",
        intent = { GalleryIntent.ClickButtonVariant("Danger") },
    )
    val btnGhost: ActionHandle<GalleryIntent> = action(
        id = "prim.btn.ghost",
        description = "Trigger Ghost button variant",
        intent = { GalleryIntent.ClickButtonVariant("Ghost") },
    )
    val guardLockToggle: BooleanFieldHandle<GalleryIntent> = booleanField(
        id = "prim.guard.lock",
        checked = store.guardLocked,
        description = "Toggle safety lock domain invariant for Launch Canary button",
        onToggle = { GalleryIntent.ToggleGuardLock(it) },
    )
    val guardedLaunch: ActionHandle<GalleryIntent> = action(
        id = "prim.guard.launch",
        description = "Launch Canary (guarded by safety-lock DomainInvariant)",
        intent = { GalleryIntent.ExecuteGuardedLaunch },
    )
    val primForm: FormHandle<GalleryIntent> = form(
        id = "prim.form",
        dirty = store.primFormDirty,
        valid = store.primFormValid,
        description = "Primitive form with live validation and focus-first-invalid",
        onSubmit = { GalleryIntent.SubmitPrimForm },
    )
    val primFormSubmitBtn: ActionHandle<GalleryIntent> = action(
        id = "prim.form.submit",
        description = "Submit primitive validation form",
        intent = { GalleryIntent.SubmitPrimForm },
    )
    val primEmail: TextFieldHandle<GalleryIntent> = textField(
        id = "prim.input.email",
        value = store.primEmail,
        error = store.primEmailError,
        hint = "Must contain '@' and '.' — clear to see aria-invalid + focus-first-invalid.",
        requiredField = true,
        autocomplete = AutocompleteToken.Email,
        description = "Email text input primitive",
        onInput = { GalleryIntent.SetPrimEmail(it) },
    )
    val primNotes: TextFieldHandle<GalleryIntent> = textField(
        id = "prim.input.notes",
        value = store.primNotes,
        hint = "Multi-line textArea with block resize.",
        description = "Deployment notes textarea primitive",
        onInput = { GalleryIntent.SetPrimNotes(it) },
    )
    val primReplicas: NumberFieldHandle<GalleryIntent> = numberField(
        id = "prim.input.replicas",
        value = store.primReplicas,
        min = 1.0,
        max = 32.0,
        step = 1.0,
        hint = "Clamped to 1..32 with accessible − / + stepper buttons.",
        description = "Replica count numberInput primitive",
        onChange = { GalleryIntent.SetPrimReplicas(it) },
    )
    val primThreshold: RangeFieldHandle<GalleryIntent> = rangeField(
        id = "prim.input.threshold",
        value = store.primThreshold,
        min = 0,
        max = 100,
        step = 5,
        description = "Alert threshold rangeInput slider",
        onChange = { GalleryIntent.SetPrimThreshold(it) },
    )
    val primConsent: BooleanFieldHandle<GalleryIntent> = booleanField(
        id = "prim.input.consent",
        checked = store.primConsent,
        description = "Require change-control sign-off checkbox",
        onToggle = { GalleryIntent.SetPrimConsent(it) },
    )
    val primAutoAudit: BooleanFieldHandle<GalleryIntent> = booleanField(
        id = "prim.input.autoaudit",
        checked = store.primAutoAudit,
        description = "Enable continuous SemanticAuditor switch",
        onToggle = { GalleryIntent.SetPrimAutoAudit(it) },
    )
    val primCapabilities: MultiChoiceHandle<CapabilityFlag, GalleryIntent> = multiChoice(
        id = "prim.input.capabilities",
        selected = store.primCapabilities,
        options = CapabilityFlag.entries.map { ChoiceHandleOption(it, it.label, it.name.lowercase()) },
        description = "Multi-select capability checkboxes with tri-state Select All",
        onToggle = { GalleryIntent.SetPrimCapabilities(it) },
    )
    val primStrategy: ChoiceHandle<DeployStrategy, GalleryIntent> = choice(
        id = "prim.input.strategy",
        selected = store.primStrategy,
        options = DeployStrategy.entries.map { ChoiceHandleOption(it, it.label, it.name.lowercase()) },
        description = "Deployment strategy choiceGroup",
        onSelect = { GalleryIntent.SetPrimStrategy(it) },
    )
    val primRegion: ChoiceHandle<RegionOption, GalleryIntent> = choice(
        id = "prim.input.region",
        selected = store.primRegion,
        options = RegionOption.entries.map { ChoiceHandleOption(it, it.label, it.name.lowercase()) },
        description = "Cloud region selectField dropdown",
        onSelect = { GalleryIntent.SetPrimRegion(it) },
    )
    val primLinkInline: NavigationHandle<GalleryIntent> = navigation(
        id = "prim.link.inline",
        href = "#route-controls",
        isCurrent = store.activePrimRoute.map { it == "/gallery/controls" },
        description = "Inline SPA link",
        onNavigate = { GalleryIntent.NavigatePrimLink("/gallery/controls") },
    )
    val primLinkNav: NavigationHandle<GalleryIntent> = navigation(
        id = "prim.link.nav",
        href = "#route-overlays",
        isCurrent = store.activePrimRoute.map { it == "/gallery/overlays" },
        description = "Nav-styled SPA link",
        onNavigate = { GalleryIntent.NavigatePrimLink("/gallery/overlays") },
    )
    val primLinkButton: NavigationHandle<GalleryIntent> = navigation(
        id = "prim.link.button",
        href = "#route-components",
        isCurrent = store.activePrimRoute.map { it == "/gallery/components" },
        description = "Button-styled SPA link",
        onNavigate = { GalleryIntent.NavigatePrimLink("/gallery/components") },
    )
    val primFileDrop: FileDropHandle<GalleryIntent> = fileDrop(
        id = "prim.filedrop",
        selectedFiles = store.selectedFiles,
        accept = listOf(".json", ".kt", ".md", "image/png"),
        multiple = true,
        maxBytes = 2_097_152L,
        error = store.fileDropError,
        description = "Metadata-only fileDropZone handle",
        onFilesSelected = { GalleryIntent.SelectUploadedFiles(it) },
    )
    val simulateFileBtn: ActionHandle<GalleryIntent> = action(
        id = "prim.filedrop.sample",
        description = "Attach a sample SelectedFileMeta descriptor",
        intent = { GalleryIntent.SimulateSampleFile },
    )
    val clearFilesBtn: ActionHandle<GalleryIntent> = action(
        id = "prim.filedrop.clear",
        description = "Clear selected file metadata list",
        intent = { GalleryIntent.ClearUploadedFiles },
    )
    val queueList: ListHandle<GalleryQueueItem, QueueItemContract> = list(
        id = "prim.keyed.queue",
        items = store.queueItems,
        keyOf = { it.id },
        description = "Keyed list preserving DOM identity across mutations and reorders",
        itemContract = { key, _ -> QueueItemContract(key) },
    )
    val addQueueItem: ActionHandle<GalleryIntent> = action(
        id = "prim.keyed.add",
        description = "Append new item to keyed list",
        intent = { GalleryIntent.AddQueueItem },
    )
    val reverseQueue: ActionHandle<GalleryIntent> = action(
        id = "prim.keyed.reverse",
        description = "Reverse order of keyed items via Element.moveBefore()",
        intent = { GalleryIntent.ReverseQueueItems },
    )

    // Primitives — Overlays
    val primDialogOverlay: OverlayHandle<GalleryIntent> = overlay(
        id = "prim.dialog.overlay",
        isOpen = store.primDialogOpen,
        onOpen = { GalleryIntent.SetPrimDialogOpen(true) },
        modal = true,
        description = "Native modal <dialog> overlay handle",
        onClose = { GalleryIntent.SetPrimDialogOpen(false) },
    )
    val openPrimDialog: ActionHandle<GalleryIntent> = action(
        id = "prim.dialog.open",
        description = "Open primitive modal dialog",
        intent = { GalleryIntent.SetPrimDialogOpen(true) },
    )
    val closePrimDialog: ActionHandle<GalleryIntent> = action(
        id = "prim.dialog.close",
        description = "Close primitive modal dialog",
        intent = { GalleryIntent.SetPrimDialogOpen(false) },
    )
    val primPopoverOverlay: OverlayHandle<GalleryIntent> = overlay(
        id = "prim.popover.overlay",
        isOpen = store.primPopoverOpen,
        onOpen = { GalleryIntent.SetPrimPopoverOpen(true) },
        modal = false,
        description = "CSS anchor-positioned popover overlay handle",
        onClose = { GalleryIntent.SetPrimPopoverOpen(false) },
    )
    val togglePrimPopover: ActionHandle<GalleryIntent> = action(
        id = "prim.popover.toggle",
        description = "Toggle anchored primitive popover",
        intent = { GalleryIntent.SetPrimPopoverOpen(!store.primPopoverOpen.currentUntracked()) },
    )
    val closePrimPopover: ActionHandle<GalleryIntent> = action(
        id = "prim.popover.close",
        description = "Dismiss anchored primitive popover",
        intent = { GalleryIntent.SetPrimPopoverOpen(false) },
    )

    // Components — Navigation & Shells
    val appShellLayoutChoice: ChoiceHandle<AppShellLayout, GalleryIntent> = choice(
        id = "comp.appshell.layout",
        selected = store.appShellLayout,
        options = listOf(
            ChoiceHandleOption(AppShellLayout.TopNav, "TopNav Shell", "topnav"),
            ChoiceHandleOption(AppShellLayout.CollapsibleSidebar, "Sidebar Shell", "sidebar"),
            ChoiceHandleOption(AppShellLayout.SplitMasterDetail, "Split Shell", "split"),
        ),
        description = "Switch live appShell archetype layout",
        onSelect = { GalleryIntent.SetAppShellLayout(it) },
    )
    val appShellSidebarToggle: BooleanFieldHandle<GalleryIntent> = booleanField(
        id = "comp.appshell.sidebar.toggle",
        checked = store.appShellSidebarOpen,
        description = "Toggle collapsible appShell sidebar visibility",
        onToggle = { GalleryIntent.ToggleAppShellSidebar(it) },
    )
    val topNavOverview: NavigationHandle<GalleryIntent> = navigation(
        id = "comp.topnav.overview",
        href = "#shell-overview",
        isCurrent = store.activeShellSection.map { it == "overview" },
        description = "TopNav: Overview",
        onNavigate = { GalleryIntent.NavigateShellSection("overview") },
    )
    val topNavDeployments: NavigationHandle<GalleryIntent> = navigation(
        id = "comp.topnav.deployments",
        href = "#shell-deployments",
        isCurrent = store.activeShellSection.map { it == "deployments" },
        description = "TopNav: Deployments",
        onNavigate = { GalleryIntent.NavigateShellSection("deployments") },
    )
    val topNavAudit: NavigationHandle<GalleryIntent> = navigation(
        id = "comp.topnav.audit",
        href = "#shell-audit",
        isCurrent = store.activeShellSection.map { it == "audit" },
        description = "TopNav: Audit",
        onNavigate = { GalleryIntent.NavigateShellSection("audit") },
    )
    val sideNavClusters: NavigationHandle<GalleryIntent> = navigation(
        id = "comp.sidenav.clusters",
        href = "#side-clusters",
        isCurrent = store.activeShellSection.map { it == "clusters" },
        description = "SideNav: Clusters",
        onNavigate = { GalleryIntent.NavigateShellSection("clusters") },
    )
    val sideNavPolicies: NavigationHandle<GalleryIntent> = navigation(
        id = "comp.sidenav.policies",
        href = "#side-policies",
        isCurrent = store.activeShellSection.map { it == "policies" },
        description = "SideNav: Policies",
        onNavigate = { GalleryIntent.NavigateShellSection("policies") },
    )
    val sideNavSettings: NavigationHandle<GalleryIntent> = navigation(
        id = "comp.sidenav.settings",
        href = "#side-settings",
        isCurrent = store.activeShellSection.map { it == "settings" },
        description = "SideNav: Settings",
        onNavigate = { GalleryIntent.NavigateShellSection("settings") },
    )
    val demoTabs: ChoiceHandle<DemoTab, GalleryIntent> = choice(
        id = "comp.tabs",
        selected = store.activeDemoTab,
        options = DemoTab.entries.map { ChoiceHandleOption(it, it.label, it.name.lowercase()) },
        description = "Contract-bound tabs component selector",
        onSelect = { GalleryIntent.SetDemoTab(it) },
    )
    val crumbRoot: NavigationHandle<GalleryIntent> = navigation(
        id = "comp.crumb.root",
        href = "#crumb-home",
        isCurrent = constSignal(false),
        description = "Breadcrumb: Platform",
        onNavigate = { GalleryIntent.NavigateShellSection("overview") },
    )
    val crumbCluster: NavigationHandle<GalleryIntent> = navigation(
        id = "comp.crumb.cluster",
        href = "#crumb-cluster",
        isCurrent = constSignal(false),
        description = "Breadcrumb: Production",
        onNavigate = { GalleryIntent.NavigateShellSection("clusters") },
    )
    val splitDetailToggle: BooleanFieldHandle<GalleryIntent> = booleanField(
        id = "comp.splitpane.toggle",
        checked = store.splitDetailOpen,
        description = "Toggle splitPane inspector pane visibility",
        onToggle = { GalleryIntent.ToggleSplitDetail(it) },
    )
    val drawerOverlay: OverlayHandle<GalleryIntent> = overlay(
        id = "comp.drawer.overlay",
        isOpen = store.drawerOpen,
        onOpen = { GalleryIntent.SetDrawerOpen(true) },
        modal = true,
        description = "drawerSheet slide-over overlay handle",
        onClose = { GalleryIntent.SetDrawerOpen(false) },
    )
    val openDrawerBtn: ActionHandle<GalleryIntent> = action(
        id = "comp.drawer.open",
        description = "Open drawerSheet slide-over inspector",
        intent = { GalleryIntent.SetDrawerOpen(true) },
    )
    val closeDrawerBtn: ActionHandle<GalleryIntent> = action(
        id = "comp.drawer.close",
        description = "Close drawerSheet slide-over inspector",
        intent = { GalleryIntent.SetDrawerOpen(false) },
    )
    val drawerPlacement: ChoiceHandle<DrawerPlacement, GalleryIntent> = choice(
        id = "comp.drawer.placement",
        selected = store.drawerPlacement,
        options = listOf(
            ChoiceHandleOption(DrawerPlacement.End, "End Sheet", "end"),
            ChoiceHandleOption(DrawerPlacement.Start, "Start Sheet", "start"),
            ChoiceHandleOption(DrawerPlacement.Bottom, "Bottom Sheet", "bottom"),
        ),
        description = "Select drawerSheet logical edge placement",
        onSelect = { GalleryIntent.SetDrawerPlacement(it) },
    )

    // Components — Data & Collections
    val dataTableRows: ListHandle<GalleryServiceRow, DataTableRowContract> = list(
        id = "comp.datatable.rows",
        items = store.displayedServiceRows,
        keyOf = { it.id },
        description = "Sortable semantic dataTable rows with per-row actions",
        itemContract = { key, _ -> DataTableRowContract(key) },
    )
    val tableSortChoice: ChoiceHandle<TableSortColumn, GalleryIntent> = choice(
        id = "comp.datatable.sort",
        selected = store.tableSortColumn,
        options = TableSortColumn.entries.map { ChoiceHandleOption(it, it.label, it.sortKey) },
        description = "Select active sort column for dataTable",
        onSelect = { GalleryIntent.SetTableSortColumn(it) },
    )
    val toggleSortDir: ActionHandle<GalleryIntent> = action(
        id = "comp.datatable.sortdir",
        description = "Flip dataTable sort direction (Ascending / Descending)",
        intent = { GalleryIntent.ToggleTableSortDirection },
    )
    val tableEmptyToggle: BooleanFieldHandle<GalleryIntent> = booleanField(
        id = "comp.datatable.empty.toggle",
        checked = store.tableForceEmpty,
        description = "Simulate empty dataTable state",
        onToggle = { GalleryIntent.ToggleTableEmpty(it) },
    )
    val tableRestoreRows: ActionHandle<GalleryIntent> = action(
        id = "comp.datatable.restore",
        description = "Restore dataTable sample rows from empty state",
        intent = { GalleryIntent.ToggleTableEmpty(false) },
    )
    val paginationReadout: ReadoutHandle<String> = readout(
        id = "comp.pagination.readout",
        value = store.paginationSummary,
        description = "Pagination range readout",
    )
    val prevPageAction: ActionHandle<GalleryIntent> = action(
        id = "comp.pagination.prev",
        description = "Navigate to previous page (guarded at page 1)",
        intent = { GalleryIntent.PrevPage },
    )
    val nextPageAction: ActionHandle<GalleryIntent> = action(
        id = "comp.pagination.next",
        description = "Navigate to next page (guarded at last page)",
        intent = { GalleryIntent.NextPage },
    )
    val pageSizeChoice: ChoiceHandle<Int, GalleryIntent> = choice(
        id = "comp.pagination.pagesize",
        selected = store.pageSize,
        options = listOf(
            ChoiceHandleOption(5, "5 rows", "5"),
            ChoiceHandleOption(10, "10 rows", "10"),
            ChoiceHandleOption(20, "20 rows", "20"),
        ),
        description = "Select rows per page",
        onSelect = { GalleryIntent.SetPageSize(it) },
    )
    val emptyStateRecoverBtn: ActionHandle<GalleryIntent> = action(
        id = "comp.emptystate.recover",
        description = "Trigger emptyState primary recovery CTA",
        intent = { GalleryIntent.RecoverEmptyState },
    )
    val filterTagList: ListHandle<GalleryFilterTag, FilterTagContract> = list(
        id = "comp.filterchips.list",
        items = store.activeFilterTags,
        keyOf = { it.id },
        description = "Reactive active filter chip list",
        itemContract = { key, _ -> FilterTagContract(key) },
    )
    val clearFilterTags: ActionHandle<GalleryIntent> = action(
        id = "comp.filterchips.clear",
        description = "Clear all active filter chips",
        intent = { GalleryIntent.ClearFilterTags },
    )
    val restoreFilterTags: ActionHandle<GalleryIntent> = action(
        id = "comp.filterchips.restore",
        description = "Restore default filter chips",
        intent = { GalleryIntent.RestoreFilterTags },
    )
    val copyClusterId: ActionHandle<GalleryIntent> = action(
        id = "comp.kv.copy.cluster",
        description = "Copy cluster identifier metadata",
        intent = { GalleryIntent.CopyMetadataField("Cluster ID: aegis-prod-01") },
    )
    val copyCommitSha: ActionHandle<GalleryIntent> = action(
        id = "comp.kv.copy.sha",
        description = "Copy release commit SHA",
        intent = { GalleryIntent.CopyMetadataField("Commit SHA: 9f4c2e1") },
    )
    val releaseStepperChoice: ChoiceHandle<ReleaseStep, GalleryIntent> = choice(
        id = "comp.stepper.choice",
        selected = store.releaseStep,
        options = ReleaseStep.entries.map { ChoiceHandleOption(it, it.label, it.name.lowercase()) },
        description = "Interactive stepper stage selector",
        onSelect = { GalleryIntent.SetReleaseStep(it) },
    )
    val wizardStageChoice: ChoiceHandle<WizardStage, GalleryIntent> = choice(
        id = "comp.wizard.choice",
        selected = store.wizardStage,
        options = WizardStage.entries.map { ChoiceHandleOption(it, it.label, it.name.lowercase()) },
        description = "Interactive wizardHeader stage selector",
        onSelect = { GalleryIntent.SetWizardStage(it) },
    )
    val entityAdvanceAction: ActionHandle<GalleryIntent> = action(
        id = "comp.entity.advance",
        description = "Advance entityCard completion progress by 15%",
        intent = { GalleryIntent.AdvanceEntityProgress },
    )
    val entityResetAction: ActionHandle<GalleryIntent> = action(
        id = "comp.entity.reset",
        description = "Reset entityCard completion progress",
        intent = { GalleryIntent.ResetEntityProgress },
    )
    val workstreamAdvanceAction: ActionHandle<GalleryIntent> = action(
        id = "comp.workstream.advance",
        description = "Advance workstreamCard rollout progress",
        intent = { GalleryIntent.AdvanceWorkstream },
    )

    // Components — Feedback, Forms & Modals
    val formCardHandle: FormHandle<GalleryIntent> = form(
        id = "comp.formcard.form",
        dirty = store.formCardDirty,
        valid = store.formCardValid,
        description = "Service configuration formCard handle",
        onSubmit = { GalleryIntent.SubmitFormCard },
    )
    val formCardServiceName: TextFieldHandle<GalleryIntent> = textField(
        id = "comp.formcard.service",
        value = store.formCardServiceName,
        error = store.formCardServiceError,
        hint = "Minimum 3 characters — enforced by DomainInvariant.",
        requiredField = true,
        description = "Service name field inside formCard",
        onInput = { GalleryIntent.SetFormCardServiceName(it) },
    )
    val formCardOwnerEmail: TextFieldHandle<GalleryIntent> = textField(
        id = "comp.formcard.email",
        value = store.formCardOwnerEmail,
        error = store.formCardEmailError,
        hint = "On-call owner email address.",
        requiredField = true,
        autocomplete = AutocompleteToken.Email,
        description = "Owner email field inside formCard",
        onInput = { GalleryIntent.SetFormCardOwnerEmail(it) },
    )
    val formCardRegion: ChoiceHandle<RegionOption, GalleryIntent> = choice(
        id = "comp.formcard.region",
        selected = store.formCardRegion,
        options = RegionOption.entries.map { ChoiceHandleOption(it, it.label, it.name.lowercase()) },
        description = "Region fieldRow selectField",
        onSelect = { GalleryIntent.SetFormCardRegion(it) },
    )
    val formCardStrictMode: BooleanFieldHandle<GalleryIntent> = booleanField(
        id = "comp.formcard.strict",
        checked = store.formCardStrictMode,
        description = "Strict contract accounting settingToggleCard",
        onToggle = { GalleryIntent.SetFormCardStrictMode(it) },
    )
    val formCardSubmitAction: ActionHandle<GalleryIntent> = action(
        id = "comp.formcard.submit",
        description = "Save service configuration in formCard",
        intent = { GalleryIntent.SubmitFormCard },
    )
    val formCardResetAction: ActionHandle<GalleryIntent> = action(
        id = "comp.formcard.reset",
        description = "Reset formCard to defaults",
        intent = { GalleryIntent.ResetFormCard },
    )

    val confirmOverlay: OverlayHandle<GalleryIntent> = overlay(
        id = "comp.confirm.overlay",
        isOpen = store.confirmDialogOpen,
        onOpen = { GalleryIntent.SetConfirmDialogOpen(true) },
        modal = true,
        description = "Destructive confirmDialog overlay handle",
        onClose = { GalleryIntent.SetConfirmDialogOpen(false) },
    )
    val openConfirmBtn: ActionHandle<GalleryIntent> = action(
        id = "comp.confirm.open",
        description = "Open destructive confirmDialog with SimulatedGuard impact preview",
        intent = { GalleryIntent.SetConfirmDialogOpen(true) },
    )
    val confirmGuardToggle: BooleanFieldHandle<GalleryIntent> = booleanField(
        id = "comp.confirm.guard.toggle",
        checked = store.confirmPurgeAllowed,
        description = "Allow purge invariant for confirmDialog live guard test",
        onToggle = { GalleryIntent.ToggleConfirmGuard(it) },
    )
    val confirmPurgeAction: ActionHandle<GalleryIntent> = action(
        id = "comp.confirm.execute",
        description = "Purge expired snapshots (guarded by purge-allowed invariant)",
        intent = { GalleryIntent.ExecuteConfirmedPurge },
    )
    val confirmCancelAction: ActionHandle<GalleryIntent> = action(
        id = "comp.confirm.cancel",
        description = "Cancel destructive confirmation dialog",
        intent = { GalleryIntent.SetConfirmDialogOpen(false) },
    )

    val toastList: ListHandle<ToastItem, ToastItemContract<GalleryIntent>> = list(
        id = "comp.toasts.list",
        items = store.toasts,
        keyOf = { it.id },
        description = "Live notificationRegion / toastStack list handle",
        itemContract = { key, _ ->
            ToastItemContract(
                itemKey = key,
                onDismiss = { GalleryIntent.DismissToast(key) },
                onAction = { GalleryIntent.UndoToast(key) },
                actionLabel = "Undo",
            )
        },
    )
    val pushSuccessToast: ActionHandle<GalleryIntent> = action(
        id = "comp.toast.push.success",
        description = "Push a Success notification toast",
        intent = { GalleryIntent.PushToast("Success") },
    )
    val pushWarningToast: ActionHandle<GalleryIntent> = action(
        id = "comp.toast.push.warning",
        description = "Push a Warning notification toast",
        intent = { GalleryIntent.PushToast("Warning") },
    )
    val pushDangerToast: ActionHandle<GalleryIntent> = action(
        id = "comp.toast.push.danger",
        description = "Push a Danger notification toast",
        intent = { GalleryIntent.PushToast("Danger") },
    )

    val loadingBusyToggle: BooleanFieldHandle<GalleryIntent> = booleanField(
        id = "comp.loading.busy",
        checked = store.loadingBusy,
        description = "Toggle aria-busy on loadingState and skeletonCard",
        onToggle = { GalleryIntent.ToggleLoadingBusy(it) },
    )

    val menuOverlay: OverlayHandle<GalleryIntent> = overlay(
        id = "comp.menu.overlay",
        isOpen = store.menuPopoverOpen,
        onOpen = { GalleryIntent.SetMenuPopoverOpen(true) },
        modal = false,
        description = "Anchored menuPopover overlay handle",
        onClose = { GalleryIntent.SetMenuPopoverOpen(false) },
    )
    val menuTriggerBtn: ActionHandle<GalleryIntent> = action(
        id = "comp.menu.trigger",
        description = "Open anchored menuPopover",
        intent = { GalleryIntent.SetMenuPopoverOpen(!store.menuPopoverOpen.currentUntracked()) },
    )
    val menuDuplicateAction: ActionHandle<GalleryIntent> = action(
        id = "comp.menu.duplicate",
        description = "Duplicate resource from menuPopover",
        intent = { GalleryIntent.RunMenuAction("Duplicate Snapshot") },
    )
    val menuExportAction: ActionHandle<GalleryIntent> = action(
        id = "comp.menu.export",
        description = "Export JSON from menuPopover",
        intent = { GalleryIntent.RunMenuAction("Export Chronicle JSON") },
    )
    val menuArchiveAction: ActionHandle<GalleryIntent> = action(
        id = "comp.menu.archive",
        description = "Archive resource from menuPopover",
        intent = { GalleryIntent.RunMenuAction("Archive Workspace") },
    )

    val bottomBarDeploy: ActionHandle<GalleryIntent> = action(
        id = "comp.bottombar.deploy",
        description = "Commit mobile bottomActionBar primary CTA",
        intent = { GalleryIntent.BottomBarAction("Deploy Changes") },
    )
    val bottomBarDiff: ActionHandle<GalleryIntent> = action(
        id = "comp.bottombar.diff",
        description = "Inspect diff from bottomActionBar",
        intent = { GalleryIntent.BottomBarAction("Inspect Diff") },
    )

    val commandBarSearch: TextFieldHandle<GalleryIntent> = textField(
        id = "comp.cmdbar.search",
        value = store.commandBarQuery,
        description = "Search input inside commandBar",
        onInput = { GalleryIntent.SetCommandBarQuery(it) },
    )
    val commandBarRun: ActionHandle<GalleryIntent> = action(
        id = "comp.cmdbar.run",
        description = "Run quick audit from commandBar",
        intent = { GalleryIntent.RunCommandBarAction("Run Audit") },
    )
    val commandBarExport: ActionHandle<GalleryIntent> = action(
        id = "comp.cmdbar.export",
        description = "Export snapshot from commandBar",
        intent = { GalleryIntent.RunCommandBarAction("Export Trace") },
    )

    val paletteOverlay: OverlayHandle<GalleryIntent> = overlay(
        id = "comp.palette.overlay",
        isOpen = store.commandPaletteOpen,
        onOpen = { GalleryIntent.SetCommandPaletteOpen(true) },
        modal = true,
        description = "Cmd+K commandPalette modal overlay",
        onClose = { GalleryIntent.SetCommandPaletteOpen(false) },
    )
    val openPaletteBtn: ActionHandle<GalleryIntent> = action(
        id = "comp.palette.open",
        description = "Open Cmd+K commandPalette modal",
        intent = { GalleryIntent.SetCommandPaletteOpen(true) },
    )
    val closePaletteBtn: ActionHandle<GalleryIntent> = action(
        id = "comp.palette.close",
        description = "Close commandPalette modal",
        intent = { GalleryIntent.SetCommandPaletteOpen(false) },
    )
    val paletteSearch: TextFieldHandle<GalleryIntent> = textField(
        id = "comp.palette.search",
        value = store.commandPaletteQuery,
        description = "Live search input inside commandPalette",
        onInput = { GalleryIntent.SetCommandPaletteQuery(it) },
    )
    val paletteResults: ListHandle<CommandItem, CommandItemContract<GalleryIntent>> = list(
        id = "comp.palette.results",
        items = store.filteredPaletteCommands,
        keyOf = { it.id },
        description = "Filtered executable command rows in commandPalette",
        itemContract = { key, _ ->
            CommandItemContract(
                commandId = key,
                description = "Execute command palette entry $key",
                onExecute = { GalleryIntent.ExecutePaletteCommand(key) },
            )
        },
    )

    // Components — Analytics SVG & Marketing
    val sparklineAppendBtn: ActionHandle<GalleryIntent> = action(
        id = "comp.sparkline.append",
        description = "Append live sample to SVG sparkline",
        intent = { GalleryIntent.AppendSparklinePoint },
    )
    val sparklineResetBtn: ActionHandle<GalleryIntent> = action(
        id = "comp.sparkline.reset",
        description = "Reset SVG sparkline series",
        intent = { GalleryIntent.ResetSparklineSeries },
    )
    val barListRebalanceBtn: ActionHandle<GalleryIntent> = action(
        id = "comp.barlist.rebalance",
        description = "Shift and rebalance barList telemetry proportions",
        intent = { GalleryIntent.RebalanceBarList },
    )
    val donutSlider: RangeFieldHandle<GalleryIntent> = rangeField(
        id = "comp.donut.slider",
        value = store.donutValue,
        min = 0,
        max = 100,
        step = 2,
        description = "Adjust donutMeter SVG stroke-dashoffset",
        onChange = { GalleryIntent.SetDonutValue(it) },
    )
    val heroPrimaryAction: ActionHandle<GalleryIntent> = action(
        id = "comp.hero.primary",
        description = "Hero section primary CTA action",
        intent = { GalleryIntent.TriggerHeroAction("Start Headless Audit") },
    )
    val heroSecondaryLink: NavigationHandle<GalleryIntent> = navigation(
        id = "comp.hero.secondary",
        href = "#gallery-marketing",
        isCurrent = constSignal(false),
        description = "Hero section secondary navigation CTA",
        onNavigate = { GalleryIntent.TriggerHeroAction("Read Architecture Spec") },
    )
    val billingCycleChoice: ChoiceHandle<BillingCycle, GalleryIntent> = choice(
        id = "comp.pricing.billing",
        selected = store.billingCycle,
        options = BillingCycle.entries.map { ChoiceHandleOption(it, it.label, it.name.lowercase()) },
        description = "Switch Monthly / Annual pricing tier billing cycle",
        onSelect = { GalleryIntent.SetBillingCycle(it) },
    )
    val selectProPlan: ActionHandle<GalleryIntent> = action(
        id = "comp.pricing.pro",
        description = "Select Pro pricing tier",
        intent = { GalleryIntent.SelectPricingTier("Pro") },
    )
    val selectEnterprisePlan: ActionHandle<GalleryIntent> = action(
        id = "comp.pricing.enterprise",
        description = "Select Enterprise pricing tier",
        intent = { GalleryIntent.SelectPricingTier("Enterprise") },
    )

    // Motion, States & Responsive
    val motionDialogOverlay: OverlayHandle<GalleryIntent> = overlay(
        id = "motion.dialog.overlay",
        isOpen = store.motionDialogOpen,
        onOpen = { GalleryIntent.SetMotionDialogOpen(true) },
        modal = true,
        description = "Native top-layer @starting-style motion dialog overlay handle",
        onClose = { GalleryIntent.SetMotionDialogOpen(false) },
    )
    val openMotionDialog: ActionHandle<GalleryIntent> = action(
        id = "motion.dialog.open",
        description = "Open animated @starting-style modal dialog",
        intent = { GalleryIntent.SetMotionDialogOpen(true) },
    )
    val closeMotionDialog: ActionHandle<GalleryIntent> = action(
        id = "motion.dialog.close",
        description = "Close animated @starting-style modal dialog",
        intent = { GalleryIntent.SetMotionDialogOpen(false) },
    )
    val motionPopoverOverlay: OverlayHandle<GalleryIntent> = overlay(
        id = "motion.popover.overlay",
        isOpen = store.motionPopoverOpen,
        onOpen = { GalleryIntent.SetMotionPopoverOpen(true) },
        modal = false,
        description = "Native top-layer @starting-style motion popover overlay handle",
        onClose = { GalleryIntent.SetMotionPopoverOpen(false) },
    )
    val toggleMotionPopover: ActionHandle<GalleryIntent> = action(
        id = "motion.popover.toggle",
        description = "Toggle animated @starting-style popover",
        intent = { GalleryIntent.SetMotionPopoverOpen(!store.motionPopoverOpen.currentUntracked()) },
    )
    val closeMotionPopover: ActionHandle<GalleryIntent> = action(
        id = "motion.popover.close",
        description = "Dismiss animated @starting-style popover",
        intent = { GalleryIntent.SetMotionPopoverOpen(false) },
    )
}

internal fun buildGalleryThemeSpec(
    preset: GalleryThemePreset,
    density: TargetDensity,
): ThemeSpec = when (preset) {
    GalleryThemePreset.Precision -> ThemeSpec.synthesize(
        name = "Blok Signal",
        colors = ColorProfile(
            brandHue = 30.0,
            neutralHue = 270.0,
            neutralChromaScale = 0.75,
            surfaceContrastStep = 0.056,
            infoHue = 252.0,
            cortexHue = 290.0,
        ),
        typography = TypographySpec(
            scale = TypeScale.MinorThird,
            headingWeight = 700,
            headingTracking = "-0.025em",
            lineMeasureCh = 68,
        ),
        shape = ShapeProfile.Rounded,
        surfaceStyle = SurfaceStyle.FlatBordered,
        targetDensity = density,
    )
    GalleryThemePreset.Editorial -> ThemeSpec.editorial(targetDensity = density)
    GalleryThemePreset.SaasClean -> ThemeSpec.saasClean(targetDensity = density)
    GalleryThemePreset.TouchKiosk -> ThemeSpec.touchKiosk().copy(targetDensity = density)
}

internal fun registerGalleryInvariants(chronicle: Chronicle, store: GalleryStore) {
    chronicle.registerInvariant(
        id = "gallery.safety-lock",
        description = "Launch Canary cannot execute while safety lock is engaged.",
    ) {
        if (store.guardLocked.value && store.launchCount.value > 0 && store.lastIntentSummary.value == "Launch Canary executed") {
            InvariantVerdict.Fail("Safety lock is engaged — toggle 'Safety Lock' off to unlock Launch Canary.")
        } else {
            InvariantVerdict.Pass
        }
    }

    chronicle.registerInvariant(
        id = "gallery.prim-form-valid",
        description = "Primitive form requires a valid email address and change-control sign-off.",
    ) {
        if (store.primFormResult.value == "SUBMITTING_PRIM_FORM") {
            val emailErr = store.primEmailError.value
            when {
                emailErr != null -> InvariantVerdict.Fail(emailErr)
                !store.primConsent.value -> InvariantVerdict.Fail("Check 'Require change-control sign-off' before submitting.")
                else -> InvariantVerdict.Pass
            }
        } else {
            InvariantVerdict.Pass
        }
    }

    chronicle.registerInvariant(
        id = "gallery.formcard-valid",
        description = "formCard requires service name (>= 3 chars) and a valid owner email.",
    ) {
        if (store.formCardSavedText.value == "SUBMITTING_FORMCARD") {
            val sErr = store.formCardServiceError.value
            val eErr = store.formCardEmailError.value
            when {
                sErr != null -> InvariantVerdict.Fail(sErr)
                eErr != null -> InvariantVerdict.Fail(eErr)
                else -> InvariantVerdict.Pass
            }
        } else {
            InvariantVerdict.Pass
        }
    }

    chronicle.registerInvariant(
        id = "gallery.pagination-bounds",
        description = "Pagination page must remain within 1..totalPages.",
    ) {
        val page = store.currentPage.value
        val maxPage = store.totalPages.value
        when {
            page < 1 -> InvariantVerdict.Fail("Already on page 1.")
            page > maxPage -> InvariantVerdict.Fail("Already on last page ($maxPage).")
            else -> InvariantVerdict.Pass
        }
    }

    chronicle.registerInvariant(
        id = "gallery.confirm-purge-guard",
        description = "Destructive snapshot purge requires maintenance window permission.",
    ) {
        if (!store.confirmPurgeAllowed.value && store.lastIntentSummary.value == "PURGING_SNAPSHOTS") {
            InvariantVerdict.Fail("Maintenance window closed — toggle 'Maintenance Window Open' to allow purge.")
        } else {
            InvariantVerdict.Pass
        }
    }
}

internal fun WriteScope.applyGalleryTransition(store: GalleryStore, intent: GalleryIntent) {
    fun recordLog(entry: String) {
        store.lastIntentSummary.set(entry)
        store.intentLogSignal.update { (it + entry).takeLast(12) }
    }

    when (intent) {
        is GalleryIntent.SetThemePreset -> {
            store.themePreset.set(intent.preset)
            recordLog("ThemeSpec preset -> ${intent.preset.label}")
        }
        is GalleryIntent.SetThemeMode -> {
            store.themeMode.set(intent.mode)
            recordLog("OKLCH mode -> ${intent.mode.name}")
        }
        is GalleryIntent.SetTargetDensity -> {
            store.targetDensity.set(intent.density)
            recordLog("TargetDensity -> ${intent.density.name} (${intent.density.minTargetPx}px)")
        }
        is GalleryIntent.SetCategory -> {
            store.activeCategory.set(intent.category)
            recordLog("Category filter -> ${intent.category.label}")
        }
        is GalleryIntent.SetSearchQuery -> {
            store.searchQuery.set(intent.query)
            recordLog("Search query -> '${intent.query}'")
        }
        GalleryIntent.ClearSearchQuery -> {
            store.searchQuery.set("")
            recordLog("Cleared search query")
        }
        is GalleryIntent.ToggleInspector -> {
            store.inspectorOpen.set(intent.open)
            recordLog("Chronicle inspector -> ${if (intent.open) "Open" else "Collapsed"}")
        }
        is GalleryIntent.SetMainLandmarkOwner -> {
            store.mainLandmarkOwner.set(intent.owner)
            recordLog("Single <main> landmark owner -> ${intent.owner.label}")
        }

        GalleryIntent.AnnounceLiveRegion -> {
            store.liveAnnouncementCount.update { it + 1 }
            recordLog("Broadcasted polite liveRegion status #${store.liveAnnouncementCount.value}")
        }
        is GalleryIntent.ToggleShowWhenPreview -> {
            store.showWhenVisible.set(intent.visible)
            recordLog("showWhen conditional -> ${intent.visible}")
        }

        is GalleryIntent.AdjustMeterValue -> {
            val next = (store.meterValue.value + intent.delta).coerceIn(0, 100)
            store.meterValue.set(next)
            recordLog("Meter gauge -> $next%")
        }
        is GalleryIntent.AdjustSvgPulse -> {
            val next = (store.svgPulseLevel.value + intent.delta).coerceIn(8, 100)
            store.svgPulseLevel.set(next)
            recordLog("Reactive SVG throughput -> $next%")
        }
        is GalleryIntent.BumpTableRowLatency -> {
            store.serviceRows.update { rows ->
                rows.map { row ->
                    if (row.id == intent.rowId) {
                        val nextMs = ((row.latencyMs + 13) % 140).coerceAtLeast(8)
                        row.copy(latencyMs = nextMs)
                    } else {
                        row
                    }
                }
            }
            recordLog("Updated latency for ${intent.rowId}")
        }

        is GalleryIntent.ClickButtonVariant -> {
            store.buttonClickLog.set("Dispatched ActionHandle via ButtonVariant.${intent.variant}.")
            recordLog("ButtonVariant.${intent.variant} clicked")
        }
        is GalleryIntent.ToggleGuardLock -> {
            store.guardLocked.set(intent.locked)
            recordLog("Safety lock -> ${if (intent.locked) "Engaged" else "Released"}")
        }
        GalleryIntent.ExecuteGuardedLaunch -> {
            store.launchCount.update { it + 1 }
            recordLog("Launch Canary executed")
        }
        is GalleryIntent.SetPrimEmail -> {
            store.primEmail.set(intent.value)
            store.primFormDirty.set(true)
        }
        is GalleryIntent.SetPrimNotes -> {
            store.primNotes.set(intent.value)
            store.primFormDirty.set(true)
        }
        is GalleryIntent.SetPrimReplicas -> {
            store.primReplicas.set(intent.value.coerceIn(1.0, 32.0))
            store.primFormDirty.set(true)
        }
        is GalleryIntent.SetPrimThreshold -> {
            store.primThreshold.set(intent.value.coerceIn(0, 100))
            store.primFormDirty.set(true)
        }
        is GalleryIntent.SetPrimConsent -> {
            store.primConsent.set(intent.checked)
            store.primFormDirty.set(true)
        }
        is GalleryIntent.SetPrimAutoAudit -> {
            store.primAutoAudit.set(intent.enabled)
            recordLog("Continuous audit switch -> ${intent.enabled}")
        }
        is GalleryIntent.SetPrimCapabilities -> {
            store.primCapabilities.set(intent.selected)
            recordLog("Capabilities selected -> ${intent.selected.size}/${CapabilityFlag.entries.size}")
        }
        is GalleryIntent.SetPrimStrategy -> {
            store.primStrategy.set(intent.strategy)
            recordLog("Deploy strategy -> ${intent.strategy.label}")
        }
        is GalleryIntent.SetPrimRegion -> {
            store.primRegion.set(intent.region)
            recordLog("Target region -> ${intent.region.label}")
        }
        GalleryIntent.SubmitPrimForm -> {
            store.primFormResult.set("SUBMITTING_PRIM_FORM")
            if (store.primEmailError.value == null && store.primConsent.value) {
                store.primFormDirty.set(false)
                store.primFormResult.set(
                    "Committed: ${store.primEmail.value} · ${store.primReplicas.value.toInt()} replicas in ${store.primRegion.value.label}",
                )
                recordLog("Submitted primitive form")
            }
        }
        is GalleryIntent.NavigatePrimLink -> {
            store.activePrimRoute.set(intent.route)
            recordLog("SPA NavigationHandle -> ${intent.route}")
        }
        is GalleryIntent.SelectUploadedFiles -> {
            store.selectedFiles.set(intent.files)
            recordLog("Selected ${intent.files.size} file(s) via FileDropHandle")
        }
        GalleryIntent.SimulateSampleFile -> {
            val sample = SelectedFileMeta(
                name = "chronicle-snapshot-${store.selectedFiles.value.size + 1}.json",
                mimeType = "application/json",
                sizeBytes = 42_180L,
            )
            store.selectedFiles.update { (it + sample).takeLast(4) }
            recordLog("Attached sample file '${sample.name}'")
        }
        GalleryIntent.ClearUploadedFiles -> {
            store.selectedFiles.set(emptyList())
            recordLog("Cleared FileDropHandle selection")
        }
        GalleryIntent.AddQueueItem -> {
            val nextNum = store.queueCounter.value + 1
            store.queueCounter.set(nextNum)
            val newItem = GalleryQueueItem(
                id = "q-$nextNum",
                title = "Audit Task #$nextNum",
                priority = if (nextNum % 2 == 0) "P1" else "P2",
                clicks = 0,
            )
            store.queueItems.update { it + newItem }
            recordLog("Added keyed item '${newItem.id}'")
        }
        GalleryIntent.ReverseQueueItems -> {
            store.queueItems.update { it.reversed() }
            recordLog("Reordered keyed items via moveBefore()")
        }
        is GalleryIntent.BumpQueueItem -> {
            store.queueItems.update { list ->
                list.map { if (it.id == intent.itemId) it.copy(clicks = it.clicks + 1) else it }
            }
            recordLog("Mutated keyed item '${intent.itemId}' in place")
        }
        is GalleryIntent.RemoveQueueItem -> {
            store.queueItems.update { list -> list.filterNot { it.id == intent.itemId } }
            recordLog("Removed keyed item '${intent.itemId}'")
        }

        is GalleryIntent.SetPrimDialogOpen -> {
            store.primDialogOpen.set(intent.open)
            recordLog("Primitive <dialog> -> ${if (intent.open) "Open" else "Closed"}")
        }
        is GalleryIntent.SetPrimPopoverOpen -> {
            store.primPopoverOpen.set(intent.open)
            recordLog("Anchored <popover> -> ${if (intent.open) "Open" else "Closed"}")
        }

        is GalleryIntent.SetAppShellLayout -> {
            store.appShellLayout.set(intent.layout)
            recordLog("appShell layout -> ${intent.layout.name}")
        }
        is GalleryIntent.ToggleAppShellSidebar -> {
            store.appShellSidebarOpen.set(intent.open)
            recordLog("appShell sidebar -> ${if (intent.open) "Expanded" else "Collapsed"}")
        }
        is GalleryIntent.NavigateShellSection -> {
            store.activeShellSection.set(intent.section)
            recordLog("Shell navigation -> #${intent.section}")
        }
        is GalleryIntent.SetDemoTab -> {
            store.activeDemoTab.set(intent.tab)
            recordLog("Switched tabs -> ${intent.tab.label}")
        }
        is GalleryIntent.ToggleSplitDetail -> {
            store.splitDetailOpen.set(intent.open)
            recordLog("splitPane detail -> ${if (intent.open) "Visible" else "Hidden"}")
        }
        is GalleryIntent.SetDrawerOpen -> {
            store.drawerOpen.set(intent.open)
            recordLog("drawerSheet -> ${if (intent.open) "Open" else "Closed"}")
        }
        is GalleryIntent.SetDrawerPlacement -> {
            store.drawerPlacement.set(intent.placement)
            recordLog("drawerSheet placement -> ${intent.placement.name}")
        }

        is GalleryIntent.SetTableSortColumn -> {
            store.tableSortColumn.set(intent.column)
            recordLog("dataTable sort column -> ${intent.column.label}")
        }
        GalleryIntent.ToggleTableSortDirection -> {
            val next = if (store.tableSortDirection.value == SortDirection.Ascending) {
                SortDirection.Descending
            } else {
                SortDirection.Ascending
            }
            store.tableSortDirection.set(next)
            recordLog("dataTable sort direction -> ${next.name}")
        }
        is GalleryIntent.ToggleTableEmpty -> {
            store.tableForceEmpty.set(intent.empty)
            recordLog("dataTable empty state -> ${intent.empty}")
        }
        is GalleryIntent.ToggleServiceHealth -> {
            store.serviceRows.update { rows ->
                rows.map { row ->
                    if (row.id == intent.rowId) {
                        val nextHealthy = !row.healthy
                        row.copy(
                            healthy = nextHealthy,
                            status = if (nextHealthy) "Healthy" else "Degraded",
                        )
                    } else {
                        row
                    }
                }
            }
            recordLog("Toggled service health for ${intent.rowId}")
        }
        GalleryIntent.PrevPage -> {
            store.currentPage.update { it - 1 }
            recordLog("Pagination -> page ${store.currentPage.value}")
        }
        GalleryIntent.NextPage -> {
            store.currentPage.update { it + 1 }
            recordLog("Pagination -> page ${store.currentPage.value}")
        }
        is GalleryIntent.SetPageSize -> {
            store.pageSize.set(intent.size)
            store.currentPage.set(1)
            recordLog("Page size -> ${intent.size} rows")
        }
        GalleryIntent.RecoverEmptyState -> {
            store.emptyStateRecoveredCount.update { it + 1 }
            recordLog("Triggered emptyState recovery CTA")
        }
        is GalleryIntent.RemoveFilterTag -> {
            store.activeFilterTags.update { list -> list.filterNot { it.id == intent.tagId } }
            recordLog("Removed filter chip '${intent.tagId}'")
        }
        GalleryIntent.ClearFilterTags -> {
            store.activeFilterTags.set(emptyList())
            recordLog("Cleared all filter chips")
        }
        GalleryIntent.RestoreFilterTags -> {
            store.activeFilterTags.set(defaultFilterTags())
            recordLog("Restored default filter chips")
        }
        is GalleryIntent.CopyMetadataField -> {
            store.lastCopiedField.set("Copied -> ${intent.fieldName}")
            recordLog("Copied metadata: ${intent.fieldName}")
        }
        is GalleryIntent.SetReleaseStep -> {
            store.releaseStep.set(intent.step)
            recordLog("Stepper -> ${intent.step.label}")
        }
        is GalleryIntent.SetWizardStage -> {
            store.wizardStage.set(intent.stage)
            recordLog("Wizard header -> ${intent.stage.label}")
        }
        GalleryIntent.AdvanceEntityProgress -> {
            store.entityProgress.update { (it + 15).coerceAtMost(100) }
            recordLog("entityCard progress -> ${store.entityProgress.value}%")
        }
        GalleryIntent.ResetEntityProgress -> {
            store.entityProgress.set(25)
            recordLog("Reset entityCard progress to 25%")
        }
        GalleryIntent.AdvanceWorkstream -> {
            store.workstreamProgress.update { if (it >= 100) 20 else (it + 20).coerceAtMost(100) }
            recordLog("workstreamCard progress -> ${store.workstreamProgress.value}%")
        }

        is GalleryIntent.SetFormCardServiceName -> {
            store.formCardServiceName.set(intent.name)
            store.formCardDirty.set(true)
        }
        is GalleryIntent.SetFormCardOwnerEmail -> {
            store.formCardOwnerEmail.set(intent.email)
            store.formCardDirty.set(true)
        }
        is GalleryIntent.SetFormCardRegion -> {
            store.formCardRegion.set(intent.region)
            store.formCardDirty.set(true)
        }
        is GalleryIntent.SetFormCardStrictMode -> {
            store.formCardStrictMode.set(intent.enabled)
            store.formCardDirty.set(true)
        }
        GalleryIntent.SubmitFormCard -> {
            store.formCardSavedText.set("SUBMITTING_FORMCARD")
            if (store.formCardServiceError.value == null &&
                store.formCardEmailError.value == null
            ) {
                store.formCardDirty.set(false)
                store.formCardSavedText.set(
                    "Saved '${store.formCardServiceName.value}' (${store.formCardRegion.value.label}, strict=${store.formCardStrictMode.value}).",
                )
                recordLog("Saved formCard configuration")
            }
        }
        GalleryIntent.ResetFormCard -> {
            store.formCardServiceName.set("aegis-edge-router")
            store.formCardOwnerEmail.set("ops@blok.dev")
            store.formCardRegion.set(RegionOption.EuCentral)
            store.formCardStrictMode.set(true)
            store.formCardDirty.set(false)
            store.formCardSavedText.set("Reset formCard fields to verified defaults.")
            recordLog("Reset formCard")
        }
        is GalleryIntent.SetConfirmDialogOpen -> {
            store.confirmDialogOpen.set(intent.open)
            recordLog("confirmDialog -> ${if (intent.open) "Open" else "Closed"}")
        }
        is GalleryIntent.ToggleConfirmGuard -> {
            store.confirmPurgeAllowed.set(intent.allowed)
            recordLog("Purge maintenance window -> ${if (intent.allowed) "Open" else "Closed"}")
        }
        GalleryIntent.ExecuteConfirmedPurge -> {
            store.lastIntentSummary.set("PURGING_SNAPSHOTS")
            if (store.confirmPurgeAllowed.value) {
                store.purgedCount.update { it + 1 }
                store.confirmDialogOpen.set(false)
                recordLog("Executed confirmed snapshot purge #${store.purgedCount.value}")
            }
        }
        is GalleryIntent.PushToast -> {
            val nextId = store.toastSeq.value + 1
            store.toastSeq.set(nextId)
            val tone = when (intent.tone) {
                "Success" -> ToastTone.Success
                "Warning" -> ToastTone.Warning
                "Danger" -> ToastTone.Danger
                else -> ToastTone.Info
            }
            val item = ToastItem(
                id = "toast-$nextId",
                title = "${intent.tone} event #$nextId",
                message = "Committed via MVCC Chronicle with deterministic toastStack keying.",
                tone = tone,
                badgeLabel = intent.tone,
            )
            store.toasts.update { (it + item).takeLast(3) }
            recordLog("Pushed ${intent.tone} toast #$nextId")
        }
        is GalleryIntent.DismissToast -> {
            store.toasts.update { list -> list.filterNot { it.id == intent.toastId } }
            recordLog("Dismissed toast ${intent.toastId}")
        }
        is GalleryIntent.UndoToast -> {
            store.toasts.update { list -> list.filterNot { it.id == intent.toastId } }
            recordLog("Undid action from toast ${intent.toastId}")
        }
        is GalleryIntent.ToggleLoadingBusy -> {
            store.loadingBusy.set(intent.busy)
            recordLog("loadingState / skeletonCard aria-busy -> ${intent.busy}")
        }
        is GalleryIntent.SetMenuPopoverOpen -> {
            store.menuPopoverOpen.set(intent.open)
            recordLog("menuPopover -> ${if (intent.open) "Open" else "Closed"}")
        }
        is GalleryIntent.RunMenuAction -> {
            store.menuActionStatus.set("Executed menuPopover action: ${intent.actionName}")
            store.menuPopoverOpen.set(false)
            recordLog("menuPopover -> ${intent.actionName}")
        }
        is GalleryIntent.BottomBarAction -> {
            store.bottomBarStatus.set("bottomActionBar dispatched: ${intent.actionName}")
            recordLog("bottomActionBar -> ${intent.actionName}")
        }
        is GalleryIntent.SetCommandBarQuery -> {
            store.commandBarQuery.set(intent.query)
        }
        is GalleryIntent.RunCommandBarAction -> {
            store.commandBarQuery.set("${intent.actionName} (${store.commandBarQuery.value.ifBlank { "all" }})")
            recordLog("commandBar -> ${intent.actionName}")
        }
        is GalleryIntent.SetCommandPaletteOpen -> {
            store.commandPaletteOpen.set(intent.open)
            recordLog("commandPalette -> ${if (intent.open) "Open" else "Closed"}")
        }
        is GalleryIntent.SetCommandPaletteQuery -> {
            store.commandPaletteQuery.set(intent.query)
        }
        is GalleryIntent.ExecutePaletteCommand -> {
            val matched = defaultPaletteCommands().firstOrNull { it.id == intent.commandId }
            when (intent.commandId) {
                "cmd-theme" -> {
                    store.themePreset.set(GalleryThemePreset.Editorial)
                    store.lastPaletteCommand.set("Executed T E -> Switched live ThemeSpec to Editorial")
                }
                "cmd-audit" -> {
                    store.lastPaletteCommand.set("Executed G A -> ${store.auditSummarySignal.value}")
                }
                "cmd-chaos" -> {
                    store.lastPaletteCommand.set("Executed G C -> ChaosExplorer verified 500 timelines (0 violations)")
                }
                "cmd-rollback" -> {
                    val rev = store.chronicle.currentRevision.value
                    store.lastPaletteCommand.set("Executed G R -> Snapshot verified cleanly at rev #$rev")
                }
                else -> {
                    store.lastPaletteCommand.set("Executed command: ${matched?.title ?: intent.commandId}")
                }
            }
            store.commandPaletteOpen.set(false)
            recordLog("commandPalette ran '${matched?.title ?: intent.commandId}'")
        }

        GalleryIntent.AppendSparklinePoint -> {
            store.sparklineSeries.update { series ->
                val last = series.lastOrNull() ?: 40.0
                val delta = if (series.size % 3 == 0) -9.0 else 11.0
                val next = (last + delta).coerceIn(12.0, 96.0)
                (series + next).takeLast(12)
            }
            recordLog("Appended reactive SVG sparkline point")
        }
        GalleryIntent.ResetSparklineSeries -> {
            store.sparklineSeries.set(listOf(22.0, 29.0, 27.0, 38.0, 44.0, 41.0, 56.0, 62.0))
            recordLog("Reset sparkline telemetry series")
        }
        GalleryIntent.RebalanceBarList -> {
            store.barValues.update { values ->
                listOf(
                    ((values.getOrElse(0) { 80.0 } + 17.0) % 95.0).coerceAtLeast(18.0),
                    ((values.getOrElse(1) { 60.0 } + 23.0) % 95.0).coerceAtLeast(18.0),
                    ((values.getOrElse(2) { 45.0 } + 29.0) % 95.0).coerceAtLeast(18.0),
                    ((values.getOrElse(3) { 30.0 } + 31.0) % 95.0).coerceAtLeast(18.0),
                )
            }
            recordLog("Rebalanced barList SVG proportions")
        }
        is GalleryIntent.SetDonutValue -> {
            store.donutValue.set(intent.value.coerceIn(0, 100))
            recordLog("donutMeter -> ${intent.value}%")
        }
        is GalleryIntent.TriggerHeroAction -> {
            store.heroActionStatus.set("Hero CTA triggered: ${intent.actionName}")
            recordLog("heroSection -> ${intent.actionName}")
        }
        is GalleryIntent.SetBillingCycle -> {
            store.billingCycle.set(intent.cycle)
            store.selectedPlanNote.set("Showing ${intent.cycle.label} rates across pricingTierCard.")
            recordLog("Billing cycle -> ${intent.cycle.label}")
        }
        is GalleryIntent.SelectPricingTier -> {
            store.selectedPlanNote.set("Selected ${intent.tierName} tier (${store.billingCycle.value.label}).")
            recordLog("Selected pricing tier -> ${intent.tierName}")
        }

        is GalleryIntent.SetMotionDialogOpen -> {
            store.motionDialogOpen.set(intent.open)
            recordLog("Motion <dialog> -> ${if (intent.open) "Open" else "Closed"}")
        }
        is GalleryIntent.SetMotionPopoverOpen -> {
            store.motionPopoverOpen.set(intent.open)
            recordLog("Motion <popover> -> ${if (intent.open) "Open" else "Closed"}")
        }
    }
}

internal fun buildGalleryIntentDescriptors(): List<IntentDescriptor<GalleryStore, GalleryIntent>> =
    AutoIntentCatalogBuilder<GalleryStore, GalleryIntent>(GalleryIntent.serializer())
        .provide<GalleryIntent.SetSearchQuery>("Set search filter") { listOf(GalleryIntent.SetSearchQuery("table")) }
        .provide<GalleryIntent.AdjustMeterValue>("Adjust meter gauge") { listOf(GalleryIntent.AdjustMeterValue(10)) }
        .provide<GalleryIntent.AdjustSvgPulse>("Adjust SVG pulse") { listOf(GalleryIntent.AdjustSvgPulse(12)) }
        .provide<GalleryIntent.BumpTableRowLatency>("Bump service latency") { listOf(GalleryIntent.BumpTableRowLatency("svc-api")) }
        .provide<GalleryIntent.ClickButtonVariant>("Click button variant") { listOf(GalleryIntent.ClickButtonVariant("Primary")) }
        .provide<GalleryIntent.SetPrimEmail>("Edit email input") { listOf(GalleryIntent.SetPrimEmail("ops@blok.dev")) }
        .provide<GalleryIntent.SetPrimNotes>("Edit notes textarea") { listOf(GalleryIntent.SetPrimNotes("Audit passed")) }
        .provide<GalleryIntent.SetPrimReplicas>("Set replicas") { listOf(GalleryIntent.SetPrimReplicas(6.0)) }
        .provide<GalleryIntent.SetPrimThreshold>("Set threshold slider") { listOf(GalleryIntent.SetPrimThreshold(75)) }
        .provide<GalleryIntent.SetPrimCapabilities>("Set capabilities") { listOf(GalleryIntent.SetPrimCapabilities(setOf(CapabilityFlag.Ssr))) }
        .provide<GalleryIntent.NavigatePrimLink>("Navigate primitive link") { listOf(GalleryIntent.NavigatePrimLink("/gallery/controls")) }
        .provide<GalleryIntent.SelectUploadedFiles>("Select uploaded files") { listOf(GalleryIntent.SelectUploadedFiles(emptyList())) }
        .provide<GalleryIntent.BumpQueueItem>("Bump queue item") { listOf(GalleryIntent.BumpQueueItem("q-1")) }
        .provide<GalleryIntent.RemoveQueueItem>("Remove queue item") { listOf(GalleryIntent.RemoveQueueItem("q-1")) }
        .provide<GalleryIntent.NavigateShellSection>("Navigate shell section") { listOf(GalleryIntent.NavigateShellSection("overview")) }
        .provide<GalleryIntent.ToggleServiceHealth>("Toggle service health") { listOf(GalleryIntent.ToggleServiceHealth("svc-api")) }
        .provide<GalleryIntent.SetPageSize>("Set page size") { listOf(GalleryIntent.SetPageSize(10)) }
        .provide<GalleryIntent.RemoveFilterTag>("Remove filter chip") { listOf(GalleryIntent.RemoveFilterTag("f-env")) }
        .provide<GalleryIntent.CopyMetadataField>("Copy metadata field") { listOf(GalleryIntent.CopyMetadataField("Cluster ID")) }
        .provide<GalleryIntent.SetFormCardServiceName>("Edit service name") { listOf(GalleryIntent.SetFormCardServiceName("aegis-gateway")) }
        .provide<GalleryIntent.SetFormCardOwnerEmail>("Edit owner email") { listOf(GalleryIntent.SetFormCardOwnerEmail("ops@blok.dev")) }
        .provide<GalleryIntent.PushToast>("Push toast notification") { listOf(GalleryIntent.PushToast("Success")) }
        .provide<GalleryIntent.DismissToast>("Dismiss toast") { listOf(GalleryIntent.DismissToast("toast-1")) }
        .provide<GalleryIntent.UndoToast>("Undo toast") { listOf(GalleryIntent.UndoToast("toast-1")) }
        .provide<GalleryIntent.RunMenuAction>("Run menu popover action") { listOf(GalleryIntent.RunMenuAction("Export")) }
        .provide<GalleryIntent.BottomBarAction>("Run bottom action bar CTA") { listOf(GalleryIntent.BottomBarAction("Deploy")) }
        .provide<GalleryIntent.SetCommandBarQuery>("Filter command bar") { listOf(GalleryIntent.SetCommandBarQuery("audit")) }
        .provide<GalleryIntent.RunCommandBarAction>("Run command bar action") { listOf(GalleryIntent.RunCommandBarAction("Run Audit")) }
        .provide<GalleryIntent.SetCommandPaletteQuery>("Search command palette") { listOf(GalleryIntent.SetCommandPaletteQuery("audit")) }
        .provide<GalleryIntent.ExecutePaletteCommand>("Execute palette command") { listOf(GalleryIntent.ExecutePaletteCommand("cmd-audit")) }
        .provide<GalleryIntent.SetDonutValue>("Set donut gauge value") { listOf(GalleryIntent.SetDonutValue(88)) }
        .provide<GalleryIntent.TriggerHeroAction>("Trigger hero CTA") { listOf(GalleryIntent.TriggerHeroAction("Start")) }
        .provide<GalleryIntent.SelectPricingTier>("Select pricing tier") { listOf(GalleryIntent.SelectPricingTier("Pro")) }
        .buildAndVerifyComplete()

internal fun buildGalleryIntentCodec(): AutoIntentCodec<GalleryIntent> =
    AutoIntentCodec(GalleryIntent.serializer())

internal fun defaultServiceRows(): List<GalleryServiceRow> = listOf(
    GalleryServiceRow("svc-api", "Aegis Edge API", "us-east-1", 18, "Healthy", true),
    GalleryServiceRow("svc-sync", "Chronicle Sync Bus", "eu-central-1", 42, "Healthy", true),
    GalleryServiceRow("svc-audit", "Semantic Auditor Pool", "us-west-2", 29, "Degraded", false),
    GalleryServiceRow("svc-wasm", "WasmJS Hydration CDN", "ap-northeast-1", 11, "Healthy", true),
)

internal fun defaultFilterTags(): List<GalleryFilterTag> = listOf(
    GalleryFilterTag("f-env", "Env: Production", "Info"),
    GalleryFilterTag("f-audit", "Audit: 0 Violations", "Success"),
    GalleryFilterTag("f-tier", "Tier: P0 Critical", "Warning"),
)

internal fun defaultPaletteCommands(): List<CommandItem> = listOf(
    CommandItem("cmd-audit", "Run SemanticAuditor Sweep", "Verification", "Verify contrast, landmarks, and bijective handles.", "G A", BadgeTone.Success),
    CommandItem("cmd-chaos", "Launch ChaosExplorer (500 steps)", "Testing", "Fuzz state transitions against DomainInvariants.", "G C", BadgeTone.Info),
    CommandItem("cmd-theme", "Switch ThemeSpec to Editorial", "Design", "Preview warm parchment neutrals and Newsreader serif.", "T E", BadgeTone.Neutral),
    CommandItem("cmd-rollback", "Snapshot & Rollback Chronicle", "MVCC", "Revert uncommitted dry-run state safely.", "G R", BadgeTone.Warning),
)

internal fun releaseStepItems(guardLocked: Signal<Boolean>): List<dev.blok.components.StepItem<ReleaseStep>> = listOf(
    dev.blok.components.StepItem("spec", ReleaseStep.Spec, "Contract Spec".asSignal, "Declare typed handles on BlokContract.".asSignal),
    dev.blok.components.StepItem("audit", ReleaseStep.Audit, "Headless Audit".asSignal, "Run SemanticAuditor + APCA verification.".asSignal),
    dev.blok.components.StepItem(
        id = "canary",
        step = ReleaseStep.Canary,
        title = "Canary Rollout".asSignal,
        description = "Blocked while safety lock invariant is engaged.".asSignal,
        status = guardLocked.map("canary.step.status") { locked -> if (locked) StepStatus.Blocked else StepStatus.Current },
    ),
    dev.blok.components.StepItem("ship", ReleaseStep.Ship, "Production Ship".asSignal, "Hydrate JS + WasmJS bundles with zero VDOM.".asSignal),
)

internal fun wizardStageItems(): List<dev.blok.components.StepItem<WizardStage>> = listOf(
    dev.blok.components.StepItem("cfg", WizardStage.Configure, "Configure".asSignal, "Set theme tokens and invariants.".asSignal),
    dev.blok.components.StepItem("ver", WizardStage.Verify, "Verify".asSignal, "Prove 0 audit violations headlessly.".asSignal),
    dev.blok.components.StepItem("dep", WizardStage.Deploy, "Deploy".asSignal, "Promote verified SSR + client projection.".asSignal),
)
