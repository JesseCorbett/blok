package dev.blok.spec

import dev.blok.BlokInternal
import dev.blok.chronicle.ReadScope
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PolymorphicKind
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.serializer

/**
 * Collects all concrete sealed subtype descriptors from a [PolymorphicKind.SEALED] [SerialDescriptor].
 */
private fun collectSealedSubtypes(descriptor: SerialDescriptor): List<SerialDescriptor> {
    if (descriptor.kind != PolymorphicKind.SEALED) return emptyList()
    val container = descriptor.getElementDescriptor(1)
    val subtypes = mutableListOf<SerialDescriptor>()
    for (i in 0 until container.elementsCount) {
        val sub = container.getElementDescriptor(i)
        if (sub.kind == PolymorphicKind.SEALED) {
            subtypes.addAll(collectSealedSubtypes(sub))
        } else {
            subtypes.add(sub)
        }
    }
    return subtypes
}

/**
 * Zero-boilerplate [IntentCodec] driven by `kotlinx.serialization` [SerialDescriptor] introspection.
 *
 * Eliminates handwritten `when (intent)` name tables and accepts payloads whose `"type"`
 * discriminator is omitted, short (e.g. `"ToggleTheme"`), or fully qualified
 * (e.g. `"dev.blok.showcase.AegisIntent.ToggleTheme"`).
 *
 * @param I The `@Serializable` intent type (typically a sealed interface or sealed class).
 * @param serializer The `kotlinx.serialization` serializer for [I].
 * @param json The [Json] configuration used for encoding and decoding intent payloads.
 */
class AutoIntentCodec<I : Any>(
    private val serializer: KSerializer<I>,
    private val json: Json = Json { encodeDefaults = true; ignoreUnknownKeys = true },
) : IntentCodec<I> {

    private val subtypes: List<SerialDescriptor> = collectSealedSubtypes(serializer.descriptor)
    private val byFullName: Map<String, SerialDescriptor> = subtypes.associateBy { it.serialName }
    private val byShortName: Map<String, SerialDescriptor> = subtypes.associateBy { it.serialName.substringAfterLast('.') }

    /**
     * Short serial names of every concrete sealed subtype discovered from [serializer]'s
     * [SerialDescriptor].
     *
     * Exposed internally for framework diagnostics, error messages, and introspection tooling.
     */
    @BlokInternal
    val subtypeNames: List<String> = subtypes.map { it.serialName.substringAfterLast('.') }

    /**
     * Resolves the short canonical name of [intent] by inspecting its serialized discriminator
     * (or falling back to [serializer]'s serial name for non-sealed intents).
     *
     * @param intent The intent instance to inspect.
     * @return The short intent name (substring after the last `'.'`).
     */
    override fun intentName(intent: I): String {
        val element = json.encodeToJsonElement(serializer, intent)
        val discriminator = json.configuration.classDiscriminator
        val typeValue = (element as? JsonObject)
            ?.get(discriminator)
            ?.let { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
        return (typeValue ?: serializer.descriptor.serialName).substringAfterLast('.')
    }

    /**
     * Serializes [intent] to a JSON string using [serializer] and [json].
     *
     * @param intent The intent instance to encode.
     * @return JSON payload string representing [intent].
     */
    override fun encodePayload(intent: I): String = json.encodeToString(serializer, intent)

    /**
     * Decodes [payloadJson] into a typed intent [I], normalizing missing or short class
     * discriminators against the sealed subtypes discovered from [serializer].
     *
     * @param intentName Short or fully qualified subtype name used when [payloadJson] omits
     *   the class discriminator.
     * @param payloadJson JSON object string (or blank string for empty-payload intents).
     * @return The decoded intent instance.
     * @throws IllegalArgumentException if [intentName] does not match any known sealed subtype.
     */
    @OptIn(BlokInternal::class)
    override fun decode(intentName: String, payloadJson: String): I {
        val discriminator = json.configuration.classDiscriminator
        val trimmed = payloadJson.trim()
        val obj = if (trimmed.isEmpty()) {
            JsonObject(emptyMap())
        } else {
            json.parseToJsonElement(trimmed).jsonObject
        }

        val existingType = (obj[discriminator] as? JsonPrimitive)
            ?.takeIf { it.isString }
            ?.content

        if (existingType != null) {
            val normalizedType = when {
                existingType in byFullName -> existingType
                existingType in byShortName -> byShortName.getValue(existingType).serialName
                else -> existingType
            }
            val patched = if (normalizedType == existingType) {
                obj
            } else {
                JsonObject(obj + (discriminator to JsonPrimitive(normalizedType)))
            }
            return json.decodeFromJsonElement(serializer, patched)
        }

        val resolvedSub = byFullName[intentName] ?: byShortName[intentName]
        if (resolvedSub != null) {
            val patched = JsonObject(obj + (discriminator to JsonPrimitive(resolvedSub.serialName)))
            return json.decodeFromJsonElement(serializer, patched)
        }

        if (serializer.descriptor.kind != PolymorphicKind.SEALED) {
            return json.decodeFromJsonElement(serializer, obj)
        }

        throw IllegalArgumentException(
            "Unknown intent '$intentName' for ${serializer.descriptor.serialName}. " +
                "Known subtypes: ${subtypeNames.joinToString(", ")}"
        )
    }
}

/**
 * Thrown by [AutoIntentCatalogBuilder.buildAndVerifyComplete] when one or more sealed Intent
 * variants lack both auto-synthesis and an explicit [AutoIntentCatalogBuilder.provide] or
 * [AutoIntentCatalogBuilder.ignore] entry.
 *
 * @property missingSubtypes Short serial names of every sealed subtype that was neither
 *   auto-synthesized, explicitly provided, nor ignored.
 */
class IncompleteIntentCoverageException(
    val missingSubtypes: List<String>,
) : IllegalStateException(
    "Incomplete intent catalog coverage. Missing descriptors for sealed subtypes: ${missingSubtypes.joinToString(", ")}"
)

/**
 * Exhaustive, [SerialDescriptor]-verified builder for [IntentDescriptor] catalogs.
 *
 * Automatically synthesizes descriptors for `data object` (`StructureKind.OBJECT`),
 * single-field `Boolean` and `SerialKind.ENUM` variants, and simple bounded combinations of
 * `Boolean`/`Enum` fields. Any remaining variants (e.g. `Int`, `String`, or state-dependent
 * payloads) must be registered via [provide] or excluded via [ignore], otherwise
 * [buildAndVerifyComplete] throws [IncompleteIntentCoverageException].
 *
 * @param Store The [BlokStore] type inspected when generating state-dependent sample intents.
 * @param I The `@Serializable` sealed intent hierarchy.
 * @param serializer The `kotlinx.serialization` serializer for the sealed intent hierarchy [I].
 * @param json The [Json] instance used when synthesizing finite-domain intent instances.
 * @throws IllegalArgumentException if [serializer]'s descriptor is not [PolymorphicKind.SEALED].
 */
class AutoIntentCatalogBuilder<Store, I : Any>(
    private val serializer: KSerializer<I>,
    private val json: Json = Json { encodeDefaults = true; ignoreUnknownKeys = true },
) {
    init {
        require(serializer.descriptor.kind == PolymorphicKind.SEALED) {
            "AutoIntentCatalogBuilder requires a @Serializable sealed class or interface serializer, " +
                "got ${serializer.descriptor.serialName} (${serializer.descriptor.kind})"
        }
    }

    private val subtypes: List<SerialDescriptor> = collectSealedSubtypes(serializer.descriptor)
    private val byFullName: Map<String, SerialDescriptor> = subtypes.associateBy { it.serialName }
    private val byShortName: Map<String, SerialDescriptor> = subtypes.associateBy { it.serialName.substringAfterLast('.') }

    private val explicitDescriptors: MutableMap<String, IntentDescriptor<Store, I>> = linkedMapOf()
    private val ignoredSubtypes: MutableSet<String> = linkedSetOf()

    /**
     * Checks whether [shortName] matches a known sealed subtype in [serializer]'s descriptor.
     *
     * Marked `@PublishedApi internal` so the reified inline overloads of [provide] and [ignore]
     * can validate `Sub::class.simpleName` before falling back to `serializer<Sub>()`.
     *
     * @param shortName Unqualified subtype name to look up.
     * @return `true` if a concrete sealed subtype with [shortName] exists.
     */
    @PublishedApi
    internal fun hasSubtype(shortName: String): Boolean = shortName in byShortName

    private fun resolveSubtype(subtypeName: String): SerialDescriptor {
        return byFullName[subtypeName]
            ?: byShortName[subtypeName]
            ?: byShortName[subtypeName.substringAfterLast('.')]
            ?: throw IllegalArgumentException(
                "Unknown subtype '$subtypeName' for ${serializer.descriptor.serialName}. " +
                    "Known subtypes: ${byShortName.keys.joinToString(", ")}"
            )
    }

    /**
     * Registers an explicit [IntentDescriptor] generator for [subtypeName] (short or qualified name).
     *
     * Replaces any prior [ignore] or [provide] entry for the resolved subtype.
     *
     * @param subtypeName Short or fully qualified serial name of the sealed subtype.
     * @param summary Human-readable summary describing this intent variant.
     * @param generator Reactive generator producing sample intents for the current store state.
     * @return This builder for fluent chaining.
     * @throws IllegalArgumentException if [subtypeName] is not a known subtype of [I].
     */
    fun provide(
        subtypeName: String,
        summary: String = formatCamelCaseLabel(subtypeName.substringAfterLast('.')),
        generator: ReadScope.(Store) -> List<I>,
    ): AutoIntentCatalogBuilder<Store, I> {
        val sub = resolveSubtype(subtypeName)
        val shortName = sub.serialName.substringAfterLast('.')
        ignoredSubtypes.remove(shortName)
        explicitDescriptors[shortName] = IntentDescriptor(
            name = shortName,
            summary = summary,
            sampleIntents = generator,
        )
        return this
    }

    /**
     * Type-safe inline overload of [provide] keyed by sealed subtype [Sub].
     *
     * Resolves the subtype name from `Sub::class.simpleName` or `serializer<Sub>().descriptor`.
     *
     * @param Sub Concrete sealed subtype of [I].
     * @param summary Optional human-readable summary; defaults to a title-cased label derived from [Sub].
     * @param generator Reactive generator producing sample [Sub] instances for the current store state.
     * @return This builder for fluent chaining.
     * @throws IllegalArgumentException if [Sub] is not a known subtype of [I].
     * @throws IllegalStateException if the subtype name cannot be determined for [Sub].
     */
    inline fun <reified Sub : I> provide(
        summary: String? = null,
        noinline generator: ReadScope.(Store) -> List<Sub>,
    ): AutoIntentCatalogBuilder<Store, I> {
        val simple = Sub::class.simpleName
        val resolvedName = if (simple != null && hasSubtype(simple)) {
            simple
        } else {
            runCatching { serializer<Sub>().descriptor.serialName.substringAfterLast('.') }
                .getOrNull()
                ?: simple
                ?: error("Cannot determine sealed subtype name for ${Sub::class}")
        }
        return provide(
            subtypeName = resolvedName,
            summary = summary ?: formatCamelCaseLabel(resolvedName),
            generator = generator,
        )
    }

    /**
     * Explicitly excludes [subtypeName] (e.g. UI-only draft mutations) from coverage enforcement.
     *
     * Removes any previously registered [provide] entry for the resolved subtype.
     *
     * @param subtypeName Short or fully qualified serial name of the sealed subtype to ignore.
     * @param reason Human-readable explanation recorded at the call site for reviewability.
     * @return This builder for fluent chaining.
     * @throws IllegalArgumentException if [subtypeName] is not a known subtype of [I].
     */
    fun ignore(
        subtypeName: String,
        reason: String = "Explicitly ignored",
    ): AutoIntentCatalogBuilder<Store, I> {
        val sub = resolveSubtype(subtypeName)
        val shortName = sub.serialName.substringAfterLast('.')
        explicitDescriptors.remove(shortName)
        ignoredSubtypes.add(shortName)
        return this
    }

    /**
     * Type-safe inline overload of [ignore] keyed by sealed subtype [Sub].
     *
     * @param Sub Concrete sealed subtype of [I] to exclude from coverage enforcement.
     * @param reason Human-readable explanation recorded at the call site for reviewability.
     * @return This builder for fluent chaining.
     * @throws IllegalArgumentException if [Sub] is not a known subtype of [I].
     * @throws IllegalStateException if the subtype name cannot be determined for [Sub].
     */
    inline fun <reified Sub : I> ignore(
        reason: String = "Explicitly ignored",
    ): AutoIntentCatalogBuilder<Store, I> {
        val simple = Sub::class.simpleName
        val resolvedName = if (simple != null && hasSubtype(simple)) {
            simple
        } else {
            runCatching { serializer<Sub>().descriptor.serialName.substringAfterLast('.') }
                .getOrNull()
                ?: simple
                ?: error("Cannot determine sealed subtype name for ${Sub::class}")
        }
        return ignore(resolvedName, reason)
    }

    /**
     * Builds the complete [IntentDescriptor] list and verifies that every sealed subtype in
     * [serializer]'s [SerialDescriptor] is either explicitly provided, ignored, or auto-synthesized.
     *
     * @return Ordered list of [IntentDescriptor]s covering all non-ignored sealed subtypes of [I].
     * @throws IncompleteIntentCoverageException listing every uncovered subtype short name.
     */
    fun buildAndVerifyComplete(): List<IntentDescriptor<Store, I>> {
        val descriptors = mutableListOf<IntentDescriptor<Store, I>>()
        val missing = mutableListOf<String>()

        for (sub in subtypes) {
            val shortName = sub.serialName.substringAfterLast('.')
            if (shortName in ignoredSubtypes) continue

            val explicit = explicitDescriptors[shortName]
            if (explicit != null) {
                descriptors.add(explicit)
                continue
            }

            val auto = tryAutoSynthesize(sub, shortName)
            if (auto != null) {
                descriptors.add(auto)
            } else {
                missing.add(shortName)
            }
        }

        if (missing.isNotEmpty()) {
            throw IncompleteIntentCoverageException(missing)
        }
        return descriptors
    }

    private fun tryAutoSynthesize(
        sub: SerialDescriptor,
        shortName: String,
    ): IntentDescriptor<Store, I>? {
        val discriminator = json.configuration.classDiscriminator

        if (sub.kind == StructureKind.OBJECT || (sub.kind == StructureKind.CLASS && sub.elementsCount == 0)) {
            val payload = JsonObject(mapOf(discriminator to JsonPrimitive(sub.serialName)))
            val instance = json.decodeFromJsonElement(serializer, payload)
            return IntentDescriptor(
                name = shortName,
                summary = formatCamelCaseLabel(shortName),
            ) { listOf(instance) }
        }

        if (sub.kind != StructureKind.CLASS) return null

        val fieldDomains = mutableListOf<Pair<String, List<JsonElement>>>()
        var totalCombinations = 1L

        for (i in 0 until sub.elementsCount) {
            val fieldName = sub.getElementName(i)
            val fieldDesc = sub.getElementDescriptor(i)
            val values = finiteDomainValues(fieldDesc) ?: return null
            fieldDomains.add(fieldName to values)
            totalCombinations *= values.size
            val maxAllowed = if (sub.elementsCount == 1) MAX_SINGLE_FIELD_VALUES else MAX_COMBINATION_VALUES
            if (totalCombinations > maxAllowed) return null
        }

        val combinations = cartesianProduct(fieldDomains)
        val instances = combinations.map { fieldValues ->
            val obj = buildMap<String, JsonElement> {
                put(discriminator, JsonPrimitive(sub.serialName))
                putAll(fieldValues)
            }
            json.decodeFromJsonElement(serializer, JsonObject(obj))
        }

        return IntentDescriptor(
            name = shortName,
            summary = formatCamelCaseLabel(shortName),
        ) { instances }
    }

    private fun finiteDomainValues(descriptor: SerialDescriptor): List<JsonElement>? {
        var unwrapped = descriptor
        while (unwrapped.isInline && unwrapped.elementsCount == 1) {
            unwrapped = unwrapped.getElementDescriptor(0)
        }

        val baseValues: List<JsonElement> = when (unwrapped.kind) {
            PrimitiveKind.BOOLEAN -> listOf(JsonPrimitive(false), JsonPrimitive(true))
            SerialKind.ENUM -> {
                if (unwrapped.elementsCount == 0) return null
                (0 until unwrapped.elementsCount).map { idx ->
                    JsonPrimitive(unwrapped.getElementName(idx))
                }
            }
            StructureKind.OBJECT -> listOf(JsonObject(emptyMap()))
            else -> return null
        }

        return if (descriptor.isNullable || unwrapped.isNullable) {
            listOf(JsonNull) + baseValues
        } else {
            baseValues
        }
    }

    private fun cartesianProduct(
        fields: List<Pair<String, List<JsonElement>>>,
    ): List<Map<String, JsonElement>> {
        var acc: List<Map<String, JsonElement>> = listOf(emptyMap())
        for ((name, values) in fields) {
            val next = ArrayList<Map<String, JsonElement>>(acc.size * values.size)
            for (prefix in acc) {
                for (value in values) {
                    next.add(prefix + (name to value))
                }
            }
            acc = next
        }
        return acc
    }

    private companion object {
        const val MAX_SINGLE_FIELD_VALUES = 128L
        const val MAX_COMBINATION_VALUES = 16L
    }
}
