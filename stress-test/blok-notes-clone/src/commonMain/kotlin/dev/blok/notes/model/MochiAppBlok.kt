package dev.blok.notes.model

import dev.blok.notes.theme.MochiTheme
import dev.blok.notes.ui.MochiAppView
import dev.blok.spec.BlokDefinition

/**
 * Authoritative [BlokDefinition] binding [MochiStore], [MochiContract], [MochiTheme.spec],
 * [transitionMochi], domain invariants, and the UI view entrypoint [MochiAppView].
 */
object MochiAppBlok {
    val definition: BlokDefinition<MochiStore, MochiIntent, Unit> = BlokDefinition(
        id = "dev.blok.notes.mochi",
        description = "Mochi Notes \u2014 cozy pastel notes workspace built 1:1 on Blok.",
        theme = MochiTheme.spec,
        intentCodec = MochiIntentCodec,
        createStore = { chronicle -> MochiStore(chronicle) },
        intentDescriptors = buildMochiIntentDescriptors(),
        registerInvariants = { chronicle, store -> registerMochiInvariants(chronicle, store) },
        transition = { store, intent -> transitionMochi(this, store, intent) },
        titleSignal = { store ->
            store.chronicle.computed("ui.docTitle") {
                val selected = store.selectedNote.value
                if (selected != null && selected.title.isNotBlank()) {
                    "${selected.title} \u2014 Mochi Notes"
                } else {
                    "Mochi Notes"
                }
            }
        },
        themeModeSignal = { it.themeMode },
        contractFactory = { store -> MochiContract(store) },
        fullBleedShell = true,
        buildTopology = { store ->
            val mochiContract = contract as MochiContract
            MochiAppView(store, mochiContract)
        },
    )
}
