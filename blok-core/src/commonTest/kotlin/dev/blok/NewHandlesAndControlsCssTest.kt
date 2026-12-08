@file:OptIn(BlokInternal::class)

package dev.blok

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.Signal
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.constSignal
import dev.blok.contract.AutocompleteToken
import dev.blok.contract.BlokContract
import dev.blok.contract.BooleanFieldHandle
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.FileDropHandle
import dev.blok.contract.FormHandle
import dev.blok.contract.HandleId
import dev.blok.contract.MultiChoiceHandle
import dev.blok.contract.NavigationHandle
import dev.blok.contract.NumberFieldHandle
import dev.blok.contract.SelectedFileMeta
import dev.blok.contract.TextFieldHandle
import dev.blok.spec.AutoIntentCodec
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.style.CssSynthesizer
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Serializable
private enum class ScopePermission {
    Read,
    Write,
    Admin,
}

@Serializable
private sealed interface HandleTestIntent {
    @Serializable
    data class SetEmail(val email: String) : HandleTestIntent

    @Serializable
    data class ToggleAlerts(val enabled: Boolean) : HandleTestIntent

    @Serializable
    data class NavigateTo(val path: String) : HandleTestIntent

    @Serializable
    data object SubmitProfile : HandleTestIntent

    @Serializable
    data class SetPermissions(val perms: Set<ScopePermission>) : HandleTestIntent

    @Serializable
    data class SetBudget(val amount: Double) : HandleTestIntent

    @Serializable
    data class SelectUploads(val files: List<SelectedFileMeta>) : HandleTestIntent
}

private class HandleTestStore(chronicle: Chronicle) : BlokStore(chronicle, "h") {
    val email by cell("")
    val emailError by computed { if ("@" in email.value) null else "Valid email required" }
    val alertsEnabled by cell(false)
    val currentRoute by cell("/overview")
    val dirty by cell(false)
    val valid by computed { "@" in email.value && alertsEnabled.value }
    val submitting by cell(false)
    val submitted by cell(false)
    val permissions by cell(setOf(ScopePermission.Read))
    val budget by cell(250.0)
    val uploads by cell(emptyList<SelectedFileMeta>())
    val themeMode by cell(ThemeMode.Dark)
}

private class HandleTestContract(store: HandleTestStore) : BlokContract() {
    val email: TextFieldHandle<HandleTestIntent> = textField(
        id = "field.email",
        value = store.email,
        error = store.emailError,
        hint = "Work email address",
        requiredField = true,
        autocomplete = AutocompleteToken.Email,
        description = "Contact email",
    ) { HandleTestIntent.SetEmail(it) }

    val alerts: BooleanFieldHandle<HandleTestIntent> = booleanField(
        id = "field.alerts",
        checked = store.alertsEnabled,
        description = "Enable incident alerts",
    ) { HandleTestIntent.ToggleAlerts(it) }

    val settingsNav: NavigationHandle<HandleTestIntent> = navigation(
        id = "nav.settings",
        href = "/settings",
        isCurrent = store.currentRoute.map { it == "/settings" },
        description = "Settings route",
    ) { HandleTestIntent.NavigateTo("/settings") }

    val dynamicDocsNav: NavigationHandle<HandleTestIntent> = navigation(
        id = "nav.docs",
        href = store.currentRoute.map { "https://docs.blok.dev$it" },
        external = true,
        description = "External documentation",
    )

    val profileForm: FormHandle<HandleTestIntent> = form(
        id = "form.profile",
        dirty = store.dirty,
        valid = store.valid,
        submitting = store.submitting,
        description = "Profile submission form",
    ) { HandleTestIntent.SubmitProfile }

    val manualForm: FormHandle<HandleTestIntent> = form(
        id = "form.manual",
        autoGuard = false,
        required = false,
    ) { HandleTestIntent.SubmitProfile }

    val permissions: MultiChoiceHandle<ScopePermission, HandleTestIntent> = multiChoice(
        id = "field.permissions",
        selected = store.permissions,
        options = listOf(
            ChoiceHandleOption(ScopePermission.Read, "Read", "read"),
            ChoiceHandleOption(ScopePermission.Write, "Write", "write"),
            ChoiceHandleOption(ScopePermission.Admin, "Admin", "admin"),
        ),
        description = "API token scopes",
    ) { HandleTestIntent.SetPermissions(it) }

    val budget: NumberFieldHandle<HandleTestIntent> = numberField(
        id = "field.budget",
        value = store.budget,
        min = 0.0,
        max = 10_000.0,
        step = 25.0,
        hint = "Monthly spending cap",
        description = "Monthly budget",
    ) { HandleTestIntent.SetBudget(it) }

    val uploads: FileDropHandle<HandleTestIntent> = fileDrop(
        id = "field.uploads",
        selectedFiles = store.uploads,
        accept = listOf(".json", "image/png"),
        multiple = true,
        maxBytes = 2_097_152L,
        description = "Trace uploads",
    ) { HandleTestIntent.SelectUploads(it) }
}

class NewHandlesAndControlsCssTest {

    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    @Test
    fun allNewAndUpgradedHandlesRegisterAndAutoWireFormSimulatedGuard() {
        val def = BlokDefinition<HandleTestStore, HandleTestIntent, Unit>(
            id = "blok.handles.test",
            description = "Tests all new Part 1 and Part 2 BlokContract handles",
            theme = ThemeSpec.synthesize(),
            intentCodec = AutoIntentCodec(HandleTestIntent.serializer()),
            createStore = { HandleTestStore(it) },
            intentDescriptors = emptyList(),
            registerInvariants = { chronicle, store ->
                chronicle.registerInvariant(
                    id = "inv.profile.valid",
                    description = "Profile submission requires valid email and alerts opt-in",
                ) {
                    if (store.submitted.value && ("@" !in store.email.value || !store.alertsEnabled.value)) {
                        InvariantVerdict.Fail("Email with '@' and alerts opt-in required before submitting")
                    } else {
                        InvariantVerdict.Pass
                    }
                }
            },
            transition = { store, intent ->
                when (intent) {
                    is HandleTestIntent.SetEmail -> {
                        store.email.set(intent.email)
                        store.dirty.set(true)
                    }
                    is HandleTestIntent.ToggleAlerts -> {
                        store.alertsEnabled.set(intent.enabled)
                        store.dirty.set(true)
                    }
                    is HandleTestIntent.NavigateTo -> store.currentRoute.set(intent.path)
                    HandleTestIntent.SubmitProfile -> store.submitted.set(true)
                    is HandleTestIntent.SetPermissions -> store.permissions.set(intent.perms)
                    is HandleTestIntent.SetBudget -> store.budget.set(intent.amount)
                    is HandleTestIntent.SelectUploads -> store.uploads.set(intent.files)
                }
                emptyList()
            },
            titleSignal = { constSignal("Handles Test") },
            themeModeSignal = { it.themeMode },
            contractFactory = { HandleTestContract(it) },
        )

        val instance = def.instantiate()
        val contract = instance.contract as HandleTestContract

        // Verify all 9 handles registered in order
        assertEquals(
            setOf(
                HandleId("field.email"),
                HandleId("field.alerts"),
                HandleId("nav.settings"),
                HandleId("nav.docs"),
                HandleId("form.profile"),
                HandleId("form.manual"),
                HandleId("field.permissions"),
                HandleId("field.budget"),
                HandleId("field.uploads"),
            ),
            contract.handles.keys,
        )

        // Upgraded TextFieldHandle fields
        assertEquals("Work email address", contract.email.hint)
        assertTrue(contract.email.requiredField)
        assertEquals(AutocompleteToken.Email, contract.email.autocomplete)
        assertEquals("Valid email required", instance.chronicle.readNow { contract.email.error.value })

        // BooleanFieldHandle
        assertEquals(HandleTestIntent.ToggleAlerts(true), contract.alerts.onToggle(true))
        assertFalse(instance.chronicle.readNow { contract.alerts.checked.value })

        // NavigationHandle (static & reactive)
        assertEquals("/settings", instance.chronicle.readNow { contract.settingsNav.href.value })
        assertFalse(instance.chronicle.readNow { contract.settingsNav.isCurrent.value })
        assertFalse(contract.settingsNav.external)
        assertFalse(contract.settingsNav.required)
        assertEquals(HandleTestIntent.NavigateTo("/settings"), contract.settingsNav.onNavigate?.invoke())

        assertEquals("https://docs.blok.dev/overview", instance.chronicle.readNow { contract.dynamicDocsNav.href.value })
        assertTrue(contract.dynamicDocsNav.external)
        assertNull(contract.dynamicDocsNav.onNavigate)

        // FormHandle auto-wired to SimulatedGuard via BlokContract.attachGuardFactory
        assertNotNull(contract.profileForm.guard, "autoGuard=true FormHandle must auto-wire SimulatedGuard")
        assertNull(contract.manualForm.guard, "autoGuard=false FormHandle must leave guard null")

        val initialVerdict = instance.chronicle.readNow { contract.profileForm.guard!!.value }
        assertIs<SimulationVerdict.Blocked>(initialVerdict)
        assertTrue(initialVerdict.primaryReason.contains("Email"))

        // Satisfy invariants -> FormHandle guard automatically flips to Allowed
        instance.dispatch(HandleTestIntent.SetEmail("ops@blok.dev"))
        instance.dispatch(HandleTestIntent.ToggleAlerts(true))
        instance.dispatch(HandleTestIntent.NavigateTo("/settings"))

        assertNull(instance.chronicle.readNow { contract.email.error.value })
        assertTrue(instance.chronicle.readNow { contract.settingsNav.isCurrent.value })
        assertEquals("https://docs.blok.dev/settings", instance.chronicle.readNow { contract.dynamicDocsNav.href.value })
        val allowedVerdict = instance.chronicle.readNow { contract.profileForm.guard!!.value }
        assertIs<SimulationVerdict.Allowed>(allowedVerdict)

        // Part 2 handles: MultiChoiceHandle, NumberFieldHandle, FileDropHandle
        assertEquals(3, contract.permissions.options.size)
        assertEquals(
            HandleTestIntent.SetPermissions(setOf(ScopePermission.Read, ScopePermission.Write)),
            contract.permissions.onToggle(setOf(ScopePermission.Read, ScopePermission.Write)),
        )
        assertEquals(0.0, contract.budget.min)
        assertEquals(10_000.0, contract.budget.max)
        assertEquals(25.0, contract.budget.step)
        assertEquals("Monthly spending cap", contract.budget.hint)
        assertEquals(HandleTestIntent.SetBudget(500.0), contract.budget.onChange(500.0))

        val sampleFile = SelectedFileMeta("trace.json", "application/json", 4096L)
        assertEquals(listOf(".json", "image/png"), contract.uploads.accept)
        assertTrue(contract.uploads.multiple)
        assertEquals(2_097_152L, contract.uploads.maxBytes)
        assertEquals(HandleTestIntent.SelectUploads(listOf(sampleFile)), contract.uploads.onFilesSelected(listOf(sampleFile)))
    }

    @Test
    fun autocompleteTokenAndSelectedFileMetaSerializeCleanly() {
        for (token in AutocompleteToken.entries) {
            assertTrue(token.attrValue.isNotBlank(), "AutocompleteToken.$token must have non-blank attrValue")
            val encoded = json.encodeToString(AutocompleteToken.serializer(), token)
            val decoded = json.decodeFromString(AutocompleteToken.serializer(), encoded)
            assertEquals(token, decoded)
        }
        assertEquals("off", AutocompleteToken.Off.attrValue)
        assertEquals("current-password", AutocompleteToken.CurrentPassword.attrValue)
        assertEquals("new-password", AutocompleteToken.NewPassword.attrValue)
        assertEquals("one-time-code", AutocompleteToken.OneTimeCode.attrValue)
        assertEquals("street-address", AutocompleteToken.StreetAddress.attrValue)
        assertEquals("postal-code", AutocompleteToken.PostalCode.attrValue)

        val meta = SelectedFileMeta(name = "flight-recording.json", mimeType = "application/json", sizeBytes = 128_000L)
        val encodedMeta = json.encodeToString(SelectedFileMeta.serializer(), meta)
        assertEquals(meta, json.decodeFromString(SelectedFileMeta.serializer(), encodedMeta))
    }

    @Test
    fun duplicateNewHandleIdsAreRejected() {
        val chronicle = Chronicle()
        val store = HandleTestStore(chronicle)
        assertFailsWith<IllegalArgumentException> {
            object : BlokContract() {
                val first = booleanField("dup.id", store.alertsEnabled) { HandleTestIntent.ToggleAlerts(it) }
                val second = form("dup.id") { HandleTestIntent.SubmitProfile }
            }
        }
    }

    @Test
    fun cssSynthesizerEmitsAllNewControlStylesAndAnchorPositioningWithoutFootguns() {
        val css = CssSynthesizer.synthesize(ThemeSpec.synthesize())

        val requiredSelectors = listOf(
            ".blok-prim-form",
            ".blok-prim-checkbox",
            ".blok-prim-switch",
            ".blok-prim-textarea",
            "field-sizing: content",
            ".blok-prim-select",
            ".blok-prim-link",
            ".blok-prim-file-drop",
            ".blok-prim-number",
            ".blok-field-hint",
            ".blok-field-error",
            "anchor-name:",
            "position-anchor:",
            "position-area:",
            "position-try-fallbacks:",
        )
        for (token in requiredSelectors) {
            assertTrue(css.contains(token), "Expected synthesized CSS to contain '$token'")
        }

        // Guardrails: zero raw vw/vh units, and zero overflow: hidden inside @layer blok.primitives
        assertFalse(Regex("\\d+(?:\\.\\d+)?(?:vw|vh)\\b").containsMatchIn(css), "Synthesized CSS must not use raw vw/vh units")
        val primitivesLayerStart = css.indexOf("@layer blok.primitives")
        val layoutLayerStart = css.indexOf("@layer blok.layout")
        assertTrue(primitivesLayerStart in 0 until layoutLayerStart)
        val primitivesLayer = css.substring(primitivesLayerStart, layoutLayerStart)
        assertFalse(primitivesLayer.contains("overflow: hidden"), "@layer blok.primitives must never emit overflow: hidden")
    }
}
