package dev.blok.docs.gallery

import dev.blok.BlokInternal
import dev.blok.components.AppShellLayout
import dev.blok.runtime.BlokSession
import dev.blok.spec.SemanticAuditor
import dev.blok.style.TargetDensity
import dev.blok.style.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(BlokInternal::class)
class UiGalleryAuditTest {

    @Test
    fun galleryPassesSemanticAuditorAcrossAllPresetsAndModes() {
        for (preset in GalleryThemePreset.entries) {
            for (mode in ThemeMode.entries) {
                val density = if (preset == GalleryThemePreset.TouchKiosk) {
                    TargetDensity.Comfortable
                } else {
                    TargetDensity.Standard
                }
                val def = createUiGalleryDefinition(
                    initialThemeMode = mode,
                    initialPreset = preset,
                    initialDensity = density,
                )
                val session = BlokSession(def)
                val activeTheme = buildGalleryThemeSpec(preset, density)
                val report = SemanticAuditor.audit(
                    root = session.instance.buildDocument(),
                    chronicle = session.chronicle,
                    theme = activeTheme,
                )

                assertTrue(
                    report.passed,
                    "Expected 0 SemanticAuditor violations for preset=${preset.name}, mode=${mode.name}, density=${density.name}, but found ${report.violations.size}:\n" +
                        report.violations.joinToString("\n") { "  - [${it.ruleId}] (${it.nodeId}): ${it.message}" },
                )
                assertTrue(report.totalNodes > 100, "Gallery should render a rich semantic tree (got ${report.totalNodes} nodes)")
                assertTrue(report.interactiveNodes > 30, "Gallery should expose interactive contract controls (got ${report.interactiveNodes})")
            }
        }
    }

    @Test
    fun galleryPassesAuditAcrossAllDensitiesAndLandmarkStates() {
        val def = createUiGalleryDefinition(initialThemeMode = ThemeMode.Dark)
        val session = BlokSession(def)

        // 1. Check all TargetDensity presets
        for (density in TargetDensity.entries) {
            session.dispatch(GalleryIntent.SetTargetDensity(density))
            val theme = buildGalleryThemeSpec(GalleryThemePreset.Precision, density)
            val report = SemanticAuditor.audit(session.instance.buildDocument(), session.chronicle, theme)
            assertTrue(
                report.passed,
                "Audit failed for density=${density.name}: ${report.violations.joinToString { "${it.ruleId}@${it.nodeId}: ${it.message}" }}",
            )
        }

        // 2. Check mainShell primitive owning single <main> landmark
        session.dispatch(GalleryIntent.SetMainLandmarkOwner(MainLandmarkOwner.MainShellPrimitive))
        val mainShellReport = SemanticAuditor.audit(session.instance.buildDocument(), session.chronicle, def.theme)
        assertTrue(
            mainShellReport.passed,
            "Audit failed when mainShell owns <main>: ${mainShellReport.violations.joinToString { "${it.ruleId}@${it.nodeId}: ${it.message}" }}",
        )

        // 3. Check all 3 AppShellLayout modes + open inspector + empty table state
        session.dispatch(GalleryIntent.SetMainLandmarkOwner(MainLandmarkOwner.AppShellComponent))
        session.dispatch(GalleryIntent.ToggleInspector(true))
        session.dispatch(GalleryIntent.ToggleTableEmpty(true))
        for (layout in AppShellLayout.entries) {
            session.dispatch(GalleryIntent.SetAppShellLayout(layout))
            val report = SemanticAuditor.audit(session.instance.buildDocument(), session.chronicle, def.theme)
            assertTrue(
                report.passed,
                "Audit failed for AppShellLayout.${layout.name}: ${report.violations.joinToString { "${it.ruleId}@${it.nodeId}: ${it.message}" }}",
            )
        }
    }

    @Test
    fun galleryInvariantsAndGuardsEnforceDomainRules() {
        val def = createUiGalleryDefinition(initialThemeMode = ThemeMode.Light)
        val session = BlokSession(def)

        // Launch Canary blocked while guardLocked == true
        val initialLaunches = session.chronicle.readNow { session.store.launchCount.value }
        session.dispatch(GalleryIntent.ExecuteGuardedLaunch)
        assertEquals(initialLaunches, session.chronicle.readNow { session.store.launchCount.value })

        // Unlock safety lock -> Launch Canary commits
        session.dispatch(GalleryIntent.ToggleGuardLock(false))
        session.dispatch(GalleryIntent.ExecuteGuardedLaunch)
        assertEquals(initialLaunches + 1, session.chronicle.readNow { session.store.launchCount.value })

        // Pagination bounds invariant blocks PrevPage on page 1, allows NextPage
        session.dispatch(GalleryIntent.PrevPage)
        assertEquals(1, session.chronicle.readNow { session.store.currentPage.value })
        session.dispatch(GalleryIntent.NextPage)
        assertEquals(2, session.chronicle.readNow { session.store.currentPage.value })
        session.dispatch(GalleryIntent.PrevPage)
        assertEquals(1, session.chronicle.readNow { session.store.currentPage.value })

        // FormCard invariant rejects short service name
        session.dispatch(GalleryIntent.SetFormCardServiceName("ab"))
        session.dispatch(GalleryIntent.SubmitFormCard)
        assertTrue(session.chronicle.readNow { session.store.formCardDirty.value })
        session.dispatch(GalleryIntent.SetFormCardServiceName("aegis-router"))
        session.dispatch(GalleryIntent.SubmitFormCard)
        assertFalse(session.chronicle.readNow { session.store.formCardDirty.value })
    }

    @Test
    fun scopedGalleryCssNeverLeaksGlobalRootSelectors() {
        for (preset in GalleryThemePreset.entries) {
            val theme = buildGalleryThemeSpec(preset, TargetDensity.Standard)
            val css = buildScopedGalleryThemeCss(theme, ThemeMode.Dark)
            assertTrue(css.contains("""[data-blok-applet="ui-gallery"]"""), "Expected scoped selector for ${preset.name}")
            assertFalse(css.contains(":root"), "Scoped gallery CSS must never emit global :root selectors (${preset.name})")
        }
    }

    @Test
    fun galleryPassesAuditAcrossInteractiveMutationsOverlaysAndFilters() {
        val def = createUiGalleryDefinition(initialThemeMode = ThemeMode.Dark)
        val session = BlokSession(def)

        // Mutate interactive primitives & components
        session.dispatch(GalleryIntent.AddQueueItem)
        session.dispatch(GalleryIntent.ReverseQueueItems)
        session.dispatch(GalleryIntent.SimulateSampleFile)
        session.dispatch(GalleryIntent.PushToast("Warning"))
        session.dispatch(GalleryIntent.AppendSparklinePoint)
        session.dispatch(GalleryIntent.RebalanceBarList)
        session.dispatch(GalleryIntent.SetDonutValue(94))
        session.dispatch(GalleryIntent.SetBillingCycle(BillingCycle.Annual))

        // Open overlays and verify audit remains clean
        session.dispatch(GalleryIntent.SetPrimDialogOpen(true))
        session.dispatch(GalleryIntent.SetPrimPopoverOpen(true))
        session.dispatch(GalleryIntent.SetConfirmDialogOpen(true))
        session.dispatch(GalleryIntent.SetMenuPopoverOpen(true))
        session.dispatch(GalleryIntent.SetCommandPaletteOpen(true))
        session.dispatch(GalleryIntent.SetDrawerOpen(true))
        session.dispatch(GalleryIntent.SetMotionDialogOpen(true))
        session.dispatch(GalleryIntent.SetMotionPopoverOpen(true))

        val openOverlaysReport = SemanticAuditor.audit(session.instance.buildDocument(), session.chronicle, def.theme)
        assertTrue(
            openOverlaysReport.passed,
            "Audit failed with open overlays: ${openOverlaysReport.violations.joinToString { "${it.ruleId}@${it.nodeId}: ${it.message}" }}",
        )

        // Filter through every category tab and search query
        for (cat in GalleryCategory.entries) {
            session.dispatch(GalleryIntent.SetCategory(cat))
            val catReport = SemanticAuditor.audit(session.instance.buildDocument(), session.chronicle, def.theme)
            assertTrue(catReport.passed, "Audit failed for category ${cat.name}: ${catReport.violations}")
        }
        session.dispatch(GalleryIntent.SetCategory(GalleryCategory.All))
        session.dispatch(GalleryIntent.SetSearchQuery("sparkline"))
        val searchReport = SemanticAuditor.audit(session.instance.buildDocument(), session.chronicle, def.theme)
        assertTrue(searchReport.passed, "Audit failed for search query: ${searchReport.violations}")
    }
}
