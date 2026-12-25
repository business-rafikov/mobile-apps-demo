package com.businessdatamanager.core.ui.form

import com.businessdatamanager.core.model.field.FieldId
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * Encodes the inputs of a generated form as JSON, keyed by field id, for `SavedStateHandle` and drafts
 * (`claude/features/capture.md`, *Drafts*). Decoding is lenient: an unknown field, an input of an unknown kind or
 * damaged JSON is dropped instead of failing, so an old draft never blocks the form.
 */
object FormInputsCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        classDiscriminator = "kind"
    }

    fun encode(inputs: Map<FieldId, FieldInput>): String = json.encodeToString(inputs.mapKeys { (id, _) -> id.value })

    /** The inputs of [encoded] that belong to [reader]'s fields and match their types. */
    fun decode(encoded: String, reader: FormReader): Map<FieldId, FieldInput> {
        val stored = try {
            json.decodeFromString<Map<String, JsonElement>>(encoded)
        } catch (_: SerializationException) {
            emptyMap()
        } catch (_: IllegalArgumentException) {
            emptyMap()
        }
        return reader.inputFields.mapNotNull { field ->
            val element = stored[field.id.value] ?: return@mapNotNull null
            val input = try {
                json.decodeFromJsonElement(FieldInput.serializer(), element)
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
            input?.takeIf { it::class == FormReader.emptyInput(field.type)::class }?.let { field.id to it }
        }.toMap()
    }
}
